package furrynix.grenadehelper.build;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.util.CheckClassAdapter;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class BytecodeHardener {
    private static final int ASM = Opcodes.ASM9;
    private static final String TEMPLATE_OWNER =
            Type.getInternalName(RuntimeTemplates.class);
    private static final String DECODE_DESC =
            "(Ljava/lang/String;II)Ljava/lang/String;";
    private static final String BOOTSTRAP_DESC =
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;"
                    + "Ljava/lang/invoke/MethodType;Ljava/lang/String;II"
                    + "Ljava/lang/String;IIILjava/lang/String;II)"
                    + "Ljava/lang/invoke/CallSite;";
    private static final String CONCAT_DESC =
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;"
                    + "Ljava/lang/invoke/MethodType;Ljava/lang/String;II"
                    + "Ljava/lang/String;[Ljava/lang/Object;)"
                    + "Ljava/lang/invoke/CallSite;";

    private final SecureRandom random = new SecureRandom();

    byte[] transform(
            byte[] original,
            Set<String> authClasses,
            Set<String> criticalClasses,
            ClasspathHierarchy hierarchy) {
        ClassNode node = new ClassNode(ASM);
        new ClassReader(original).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (isMixin(node)) {
            return original;
        }

        boolean critical = criticalClasses.contains(node.name);
        int stringKey = random.nextInt(1, 256);
        int stringMode = random.nextInt(4);
        String decodeName = uniqueName(node, "$fc$decode");
        String bootstrapName = uniqueName(node, "$fc$link");
        String concatName = uniqueName(node, "$fc$concat");
        boolean needsDecoder = false;
        boolean needsBootstrap = false;
        boolean needsConcat = false;
        boolean changed = false;

        List<FieldNode> stringFields = new ArrayList<>();
        for (FieldNode field : node.fields) {
            if (field.value instanceof String value && !value.isEmpty()) {
                field.value = null;
                stringFields.add(field);
                needsDecoder = true;
                changed = true;
            }
        }

        for (MethodNode method : node.methods) {
            if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) continue;

            if (critical && shouldAddOpaquePredicate(method)) {
                shuffleControlFlow(node, method);
                changed = true;
            }

            for (AbstractInsnNode instruction = method.instructions.getFirst();
                 instruction != null; ) {
                AbstractInsnNode next = instruction.getNext();

                if (instruction instanceof LdcInsnNode ldc) {
                    if (ldc.cst instanceof String value && !value.isEmpty()) {
                        method.instructions.insertBefore(
                                instruction, encryptedString(
                                        node.name, value, stringKey, stringMode, decodeName));
                        method.instructions.remove(instruction);
                        needsDecoder = true;
                        changed = true;
                        instruction = next;
                        continue;
                    }
                    if (critical && ldc.cst instanceof Integer value && shouldEncode(value)) {
                        replaceInteger(method, ldc, value);
                        changed = true;
                        instruction = next;
                        continue;
                    }
                    if (critical && ldc.cst instanceof Long value && value != 0L && value != 1L) {
                        replaceLong(method, ldc, value);
                        changed = true;
                        instruction = next;
                        continue;
                    }
                } else if (critical && instruction instanceof IntInsnNode intInsn
                        && (intInsn.getOpcode() == Opcodes.BIPUSH
                        || intInsn.getOpcode() == Opcodes.SIPUSH)
                        && shouldEncode(intInsn.operand)) {
                    replaceInteger(method, intInsn, intInsn.operand);
                    changed = true;
                    instruction = next;
                    continue;
                } else if (critical && instruction.getOpcode() >= Opcodes.ICONST_M1
                        && instruction.getOpcode() <= Opcodes.ICONST_5) {
                    int value = instruction.getOpcode() - Opcodes.ICONST_0;
                    if (shouldEncode(value)) {
                        replaceInteger(method, instruction, value);
                        changed = true;
                        instruction = next;
                        continue;
                    }
                }

                if (instruction instanceof InvokeDynamicInsnNode indy
                        && isStringConcat(indy)) {
                    Object[] arguments = indy.bsmArgs;
                    String recipe = arguments.length > 0 && arguments[0] instanceof String text
                            ? text : "";
                    StringBuilder mask = new StringBuilder();
                    Object[] encodedArguments = new Object[Math.max(0, arguments.length - 1)];
                    for (int i = 1; i < arguments.length; i++) {
                        Object value = arguments[i];
                        if (value instanceof String text) {
                            mask.append('1');
                            encodedArguments[i - 1] = encrypt(text, stringKey, stringMode);
                        } else {
                            mask.append('0');
                            encodedArguments[i - 1] = value;
                        }
                    }
                    Object[] bootstrapArguments = new Object[4 + encodedArguments.length];
                    bootstrapArguments[0] = encrypt(recipe, stringKey, stringMode);
                    bootstrapArguments[1] = stringKey;
                    bootstrapArguments[2] = stringMode;
                    bootstrapArguments[3] = mask.toString();
                    System.arraycopy(encodedArguments, 0, bootstrapArguments, 4,
                            encodedArguments.length);
                    Handle bootstrap = new Handle(
                            Opcodes.H_INVOKESTATIC, node.name, concatName, CONCAT_DESC, false);
                    InvokeDynamicInsnNode replacement = new InvokeDynamicInsnNode(
                            indy.name, indy.desc, bootstrap, bootstrapArguments);
                    method.instructions.set(indy, replacement);
                    needsDecoder = true;
                    needsConcat = true;
                    changed = true;
                    instruction = next;
                    continue;
                }

                if (instruction instanceof MethodInsnNode call
                        && shouldIndirect(call, authClasses)) {
                    String callSiteDescriptor = call.desc;
                    if (call.getOpcode() != Opcodes.INVOKESTATIC) {
                        Type[] originalArguments = Type.getArgumentTypes(call.desc);
                        Type[] callArguments = new Type[originalArguments.length + 1];
                        callArguments[0] = Type.getObjectType(call.owner);
                        System.arraycopy(originalArguments, 0, callArguments, 1,
                                originalArguments.length);
                        callSiteDescriptor = Type.getMethodDescriptor(
                                Type.getReturnType(call.desc), callArguments);
                    }
                    Object[] bootstrapArguments = new Object[]{
                            encrypt(call.owner, stringKey, stringMode),
                            stringKey,
                            stringMode,
                            encrypt(call.name, stringKey, stringMode),
                            stringKey,
                            stringMode,
                            call.getOpcode(),
                            encrypt(call.desc, stringKey, stringMode),
                            stringKey,
                            stringMode
                    };
                    Handle bootstrap = new Handle(
                            Opcodes.H_INVOKESTATIC, node.name, bootstrapName,
                            BOOTSTRAP_DESC, false);
                    method.instructions.set(call, new InvokeDynamicInsnNode(
                            "x", callSiteDescriptor, bootstrap, bootstrapArguments));
                    needsDecoder = true;
                    needsBootstrap = true;
                    changed = true;
                    instruction = next;
                    continue;
                }
                instruction = next;
            }
        }

        if (!stringFields.isEmpty()) {
            MethodNode initializer = classInitializer(node);
            InsnList assignments = new InsnList();
            for (FieldNode field : stringFields) {
                assignments.add(encryptedString(
                        node.name, (String) originalFieldValue(original, node.name, field.name),
                        stringKey, stringMode, decodeName));
                assignments.add(new org.objectweb.asm.tree.FieldInsnNode(
                        Opcodes.PUTSTATIC, node.name, field.name, field.desc));
            }
            initializer.instructions.insert(assignments);
        }

        if (!changed) return original;

        if (needsDecoder) {
            node.methods.add(copyTemplateMethod("decode", decodeName, node.name, decodeName));
        }
        if (needsBootstrap) {
            node.methods.add(copyTemplateMethod("bootstrap", bootstrapName, node.name, decodeName));
        }
        if (needsConcat) {
            node.methods.add(copyTemplateMethod("concat", concatName, node.name, decodeName));
        }

        ClassWriter writer = new HierarchyClassWriter(
                ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS, hierarchy);
        node.accept(new CheckClassAdapter(writer, false));
        return writer.toByteArray();
    }

    private static Object originalFieldValue(byte[] original, String owner, String fieldName) {
        ClassNode originalNode = new ClassNode(ASM);
        new ClassReader(original).accept(originalNode, ClassReader.SKIP_CODE);
        for (FieldNode field : originalNode.fields) {
            if (field.name.equals(fieldName) && field.value instanceof String value) return value;
        }
        throw new IllegalStateException("Lost constant value for " + owner + "." + fieldName);
    }

    private static MethodNode classInitializer(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.name.equals("<clinit>") && method.desc.equals("()V")) return method;
        }
        MethodNode initializer = new MethodNode(
                ASM, Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        initializer.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(initializer);
        return initializer;
    }

    private static boolean shouldAddOpaquePredicate(MethodNode method) {
        if (method.name.equals("<init>") || method.name.equals("<clinit>")
                || (method.access & Opcodes.ACC_SYNCHRONIZED) != 0) return false;
        int executable = 0;
        for (AbstractInsnNode instruction : method.instructions) {
            if (instruction.getOpcode() >= 0 && ++executable >= 6) return true;
        }
        return false;
    }

    private static boolean isMixin(ClassNode owner) {
        String annotation = "Lorg/spongepowered/asm/mixin/Mixin;";
        return owner.visibleAnnotations != null && owner.visibleAnnotations.stream().anyMatch(a -> a.desc.equals(annotation))
                || owner.invisibleAnnotations != null && owner.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals(annotation));
    }

    private void shuffleControlFlow(ClassNode owner, MethodNode method) {
        LabelNode entry = new LabelNode();
        method.instructions.insert(entry);
        if (canShuffle(method)) {
            var blocks = splitBlocks(method.instructions, entry);
            for (int i = 0; i + 1 < blocks.size(); i++) {
                InsnList block = blocks.get(i);
                if (fallsThrough(block.getLast().getOpcode())) {
                    block.add(new JumpInsnNode(Opcodes.GOTO, (LabelNode) blocks.get(i + 1).getFirst()));
                }
            }
            Collections.shuffle(blocks, random);
            for (InsnList block : blocks) {
                method.instructions.add(block);
            }
        }

        int shift = random.nextInt(1, 32);
        InsnList guard = new InsnList();
        guard.add(new LdcInsnNode(Type.getObjectType(owner.name)));
        guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/System", "identityHashCode",
                "(Ljava/lang/Object;)I", false));
        guard.add(new InsnNode(Opcodes.DUP));
        guard.add(new IntInsnNode(Opcodes.BIPUSH, shift));
        guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Integer", "rotateLeft", "(II)I", false));
        guard.add(new IntInsnNode(Opcodes.BIPUSH, shift));
        guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Integer", "rotateRight", "(II)I", false));
        guard.add(new JumpInsnNode(Opcodes.IF_ICMPEQ, entry));
        guard.add(new InsnNode(Opcodes.ACONST_NULL));
        guard.add(new InsnNode(Opcodes.ATHROW));
        method.instructions.insert(guard);
    }

    private static boolean canShuffle(MethodNode method) {
        if (!method.tryCatchBlocks.isEmpty() || method.visibleLocalVariableAnnotations != null
                || method.invisibleLocalVariableAnnotations != null) {
            return false;
        }
        // Shuffling must not move protected ranges or introduce backward jumps with an uninitialized value.
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() == Opcodes.NEW || insn.getOpcode() == Opcodes.JSR || insn.getOpcode() == Opcodes.RET) {
                return false;
            }
        }
        return true;
    }

    private static List<InsnList> splitBlocks(InsnList input, LabelNode entry) {
        List<InsnList> blocks = new ArrayList<>();
        InsnList block = new InsnList();
        blocks.add(block);
        for (AbstractInsnNode insn : input.toArray()) {
            if (block.size() != 0 && insn instanceof LabelNode && insn != entry) {
                block = new InsnList();
                blocks.add(block);
            }
            if (block.size() == 0 && !(insn instanceof LabelNode)) {
                block.add(new LabelNode());
            }
            input.remove(insn);
            block.add(insn);
            int opcode = insn.getOpcode();
            if (input.size() != 0 && (insn instanceof JumpInsnNode || !fallsThrough(opcode))) {
                block = new InsnList();
                blocks.add(block);
            }
        }
        return blocks;
    }

    private static boolean fallsThrough(int opcode) {
        return opcode != Opcodes.GOTO && opcode != Opcodes.ATHROW
                && opcode != Opcodes.TABLESWITCH && opcode != Opcodes.LOOKUPSWITCH
                && (opcode < Opcodes.IRETURN || opcode > Opcodes.RETURN);
    }

    private static boolean shouldEncode(int value) {
        return value < -1 || value > 1;
    }

    private void replaceInteger(MethodNode method, AbstractInsnNode instruction, int value) {
        int key = random.nextInt();
        InsnList replacement = new InsnList();
        replacement.add(new LdcInsnNode(value ^ key));
        replacement.add(new LdcInsnNode(key));
        replacement.add(new InsnNode(Opcodes.IXOR));
        method.instructions.insertBefore(instruction, replacement);
        method.instructions.remove(instruction);
    }

    private void replaceLong(MethodNode method, AbstractInsnNode instruction, long value) {
        long key = random.nextLong();
        InsnList replacement = new InsnList();
        replacement.add(new LdcInsnNode(value ^ key));
        replacement.add(new LdcInsnNode(key));
        replacement.add(new InsnNode(Opcodes.LXOR));
        method.instructions.insertBefore(instruction, replacement);
        method.instructions.remove(instruction);
    }

    private static boolean isStringConcat(InvokeDynamicInsnNode indy) {
        return indy.bsm.getOwner().equals("java/lang/invoke/StringConcatFactory")
                && indy.bsm.getName().equals("makeConcatWithConstants")
                && indy.bsmArgs.length > 0
                && indy.bsmArgs[0] instanceof String;
    }

    private static boolean shouldIndirect(MethodInsnNode call, Set<String> authClasses) {
        int opcode = call.getOpcode();
        if (opcode != Opcodes.INVOKESTATIC
                && opcode != Opcodes.INVOKEVIRTUAL
                && opcode != Opcodes.INVOKEINTERFACE) return false;
        if (authClasses.contains(call.owner)) return true;
        return call.owner.startsWith("java/security/")
                || call.owner.startsWith("javax/crypto/")
                || call.owner.startsWith("java/net/http/");
    }

    private static InsnList encryptedString(
            String owner, String value, int key, int mode, String decodeName) {
        String encrypted = encrypt(value, key, mode);
        InsnList instructions = new InsnList();
        instructions.add(new LdcInsnNode(encrypted));
        instructions.add(new LdcInsnNode(key));
        instructions.add(new LdcInsnNode(mode));
        instructions.add(new MethodInsnNode(
                Opcodes.INVOKESTATIC, owner, decodeName, DECODE_DESC, false));
        return instructions;
    }

    private static String encrypt(String value, int key, int mode) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        int shift = ((key >>> 2) & 7) + 1;
        StringBuilder encoded = new StringBuilder(bytes.length * 2);
        for (byte item : bytes) {
            int valueByte = Byte.toUnsignedInt(item);
            int transformed;
            switch (mode) {
                case 0 -> transformed = valueByte ^ key;
                case 1 -> transformed = rotateLeft8(valueByte ^ key, shift);
                case 2 -> transformed = rotateLeft8((valueByte + key) & 0xff, shift) ^ key;
                case 3 -> transformed = rotateLeft8(valueByte, shift) ^ key;
                default -> throw new IllegalStateException();
            }
            encoded.append(Character.forDigit((transformed >>> 4) & 0xf, 16));
            encoded.append(Character.forDigit(transformed & 0xf, 16));
        }
        return encoded.toString();
    }

    private static int rotateLeft8(int value, int distance) {
        value &= 0xff;
        return ((value << distance) | (value >>> (8 - distance))) & 0xff;
    }

    private static MethodNode copyTemplateMethod(
            String sourceName, String targetName, String owner, String decodeName) {
        ClassNode template = new ClassNode(ASM);
        try (var input = RuntimeTemplates.class.getResourceAsStream("RuntimeTemplates.class")) {
            if (input == null) throw new IllegalStateException("Missing runtime template bytecode");
            new ClassReader(input).accept(template, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot load runtime template bytecode", exception);
        }

        for (MethodNode method : template.methods) {
            if (!method.name.equals(sourceName)) continue;
            MethodNode copy = new MethodNode(
                    ASM, Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC
                            | (sourceName.equals("concat") ? Opcodes.ACC_VARARGS : 0),
                    targetName, method.desc, method.signature,
                    method.exceptions == null ? null : method.exceptions.toArray(String[]::new));
            method.accept(copy);
            for (AbstractInsnNode instruction : copy.instructions) {
                if (instruction instanceof MethodInsnNode call
                        && call.owner.equals(TEMPLATE_OWNER)
                        && call.name.equals("decode")) {
                    call.owner = owner;
                    call.name = decodeName;
                }
            }
            return copy;
        }
        throw new IllegalStateException("Missing template method " + sourceName);
    }

    private static String uniqueName(ClassNode node, String prefix) {
        String candidate = prefix;
        int suffix = 0;
        while (hasMethod(node, candidate)) candidate = prefix + Integer.toHexString(++suffix);
        return candidate;
    }

    private static boolean hasMethod(ClassNode node, String name) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name)) return true;
        }
        return false;
    }

    private static final class HierarchyClassWriter extends ClassWriter {
        private final ClasspathHierarchy hierarchy;

        HierarchyClassWriter(int flags, ClasspathHierarchy hierarchy) {
            super(flags);
            this.hierarchy = hierarchy;
        }

        @Override
        protected String getCommonSuperClass(String type1, String type2) {
            return hierarchy.commonSuperClass(type1, type2);
        }
    }
}
