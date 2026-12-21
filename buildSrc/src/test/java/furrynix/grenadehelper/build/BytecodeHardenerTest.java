package furrynix.grenadehelper.build;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BytecodeHardenerTest {
    @Test
    void encryptsStringsAndIndirectionPreservesBehaviorAndVerifies() throws Exception {
        String internalName = "example/Sensitive";
        byte[] original = sampleClass(internalName);
        try (ClasspathHierarchy hierarchy =
                     new ClasspathHierarchy(Map.of(internalName, original), List.of())) {
            byte[] hardened = new BytecodeHardener().transform(
                    original, Set.of(), Set.of(internalName), hierarchy);

            String constants = new String(hardened, StandardCharsets.ISO_8859_1);
            assertFalse(constants.contains("https://api.example/functions/v1/share-config"));
            assertFalse(constants.contains("prefix="));
            assertFalse(constants.contains("SHA-256"));

            int[] indyCalls = {0};
            new ClassReader(hardened).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(
                        int access, String name, String descriptor,
                        String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitInvokeDynamicInsn(
                                String name, String descriptor, Handle bootstrapMethodHandle,
                                Object... bootstrapMethodArguments) {
                            indyCalls[0]++;
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            assertTrue(indyCalls[0] >= 3);

            try (ClasspathHierarchy hardenedHierarchy =
                     new ClasspathHierarchy(Map.of(internalName, hardened), List.of())) {
                BytecodeVerifier.verify(hardened, internalName + ".class");
                BytecodeVerifier.verifyWithClasspath(
                        hardened, internalName + ".class",
                        hardenedHierarchy.verifierClassLoader());
                Class<?> type = hardenedHierarchy.verifierClassLoader()
                        .loadClass("example.Sensitive");
                assertEquals(
                        "https://api.example/functions/v1/share-config",
                        type.getMethod("endpoint").invoke(null));
                assertEquals(137, type.getMethod("threshold").invoke(null));
                assertEquals("prefix=one", type.getMethod("concat", String.class)
                        .invoke(null, "one"));
                assertEquals("SHA-256", type.getMethod("digest").invoke(null));
                assertEquals(29, type.getMethod("choose", boolean.class).invoke(null, true));
                assertEquals(117, type.getMethod("choose", boolean.class).invoke(null, false));
            }
        }
    }

    private static byte[] sampleClass(String name) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                name, null, "java/lang/Object", null);

        MethodVisitor constructor = writer.visitMethod(
                Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(
                Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(0, 0);
        constructor.visitEnd();

        MethodVisitor endpoint = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "endpoint",
                "()Ljava/lang/String;", null, null);
        endpoint.visitCode();
        endpoint.visitLdcInsn("https://api.example/functions/v1/share-config");
        endpoint.visitInsn(Opcodes.ARETURN);
        endpoint.visitMaxs(0, 0);
        endpoint.visitEnd();

        MethodVisitor threshold = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "threshold", "()I", null, null);
        threshold.visitCode();
        threshold.visitIntInsn(Opcodes.SIPUSH, 137);
        threshold.visitInsn(Opcodes.IRETURN);
        threshold.visitMaxs(0, 0);
        threshold.visitEnd();

        MethodVisitor concat = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "concat",
                "(Ljava/lang/String;)Ljava/lang/String;", null, null);
        concat.visitCode();
        Handle concatBootstrap = new Handle(
                Opcodes.H_INVOKESTATIC,
                "java/lang/invoke/StringConcatFactory",
                "makeConcatWithConstants",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;"
                        + "Ljava/lang/invoke/MethodType;Ljava/lang/String;[Ljava/lang/Object;)"
                        + "Ljava/lang/invoke/CallSite;",
                false);
        concat.visitVarInsn(Opcodes.ALOAD, 0);
        concat.visitInvokeDynamicInsn(
                "makeConcatWithConstants",
                "(Ljava/lang/String;)Ljava/lang/String;",
                concatBootstrap,
                "prefix=\u0001");
        concat.visitInsn(Opcodes.ARETURN);
        concat.visitMaxs(0, 0);
        concat.visitEnd();

        MethodVisitor digest = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "digest",
                "()Ljava/lang/String;", null, new String[]{"java/security/NoSuchAlgorithmException"});
        digest.visitCode();
        digest.visitLdcInsn("SHA-256");
        digest.visitMethodInsn(
                Opcodes.INVOKESTATIC, "java/security/MessageDigest", "getInstance",
                "(Ljava/lang/String;)Ljava/security/MessageDigest;", false);
        digest.visitMethodInsn(
                Opcodes.INVOKEVIRTUAL, "java/security/MessageDigest", "getAlgorithm",
                "()Ljava/lang/String;", false);
        digest.visitInsn(Opcodes.ARETURN);
        digest.visitMaxs(0, 0);
        digest.visitEnd();

        MethodVisitor choose = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "choose", "(Z)I", null, null);
        choose.visitCode();
        var fallback = new org.objectweb.asm.Label();
        var result = new org.objectweb.asm.Label();
        choose.visitVarInsn(Opcodes.ILOAD, 0);
        choose.visitJumpInsn(Opcodes.IFEQ, fallback);
        choose.visitIntInsn(Opcodes.BIPUSH, 29);
        choose.visitJumpInsn(Opcodes.GOTO, result);
        choose.visitLabel(fallback);
        choose.visitIntInsn(Opcodes.BIPUSH, 117);
        choose.visitLabel(result);
        choose.visitInsn(Opcodes.IRETURN);
        choose.visitMaxs(0, 0);
        choose.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }
}
