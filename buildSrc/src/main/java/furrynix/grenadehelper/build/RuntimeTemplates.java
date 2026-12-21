package furrynix.grenadehelper.build;

import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.StringConcatFactory;
import java.nio.charset.StandardCharsets;

public final class RuntimeTemplates {
    private RuntimeTemplates() {}

    public static String decode(String value, int key, int mode) {
        char[] input = value.toCharArray();
        byte[] bytes = new byte[input.length / 2];
        int shift = ((key >>> 2) & 7) + 1;
        for (int i = 0; i < bytes.length; i++) {
            int encoded = (Character.digit(input[i * 2], 16) << 4)
                    | Character.digit(input[i * 2 + 1], 16);
            int decoded;
            switch (mode) {
                case 0 -> decoded = encoded ^ key;
                case 1 -> decoded = (((encoded >>> shift) | (encoded << (8 - shift))) & 0xff) ^ key;
                case 2 -> {
                    int byteValue = (encoded ^ key) & 0xff;
                    int rotated = ((byteValue >>> shift) | (byteValue << (8 - shift))) & 0xff;
                    decoded = (rotated - key) & 0xff;
                }
                case 3 -> {
                    int byteValue = (encoded ^ key) & 0xff;
                    decoded = ((byteValue >>> shift) | (byteValue << (8 - shift))) & 0xff;
                }
                default -> throw new IllegalArgumentException();
            }
            bytes[i] = (byte) decoded;
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    public static CallSite bootstrap(
            MethodHandles.Lookup lookup,
            String invokedName,
            MethodType callSiteType,
            String ownerCipher,
            int ownerKey,
            int ownerMode,
            String memberCipher,
            int memberKey,
            int memberMode,
            int opcode,
            String descriptorCipher,
            int descriptorKey,
            int descriptorMode) throws Throwable {
        String ownerName = decode(ownerCipher, ownerKey, ownerMode).replace('/', '.');
        String memberName = decode(memberCipher, memberKey, memberMode);
        String descriptor = decode(descriptorCipher, descriptorKey, descriptorMode);
        ClassLoader loader = lookup.lookupClass().getClassLoader();
        Class<?> owner = Class.forName(ownerName, false, loader);
        MethodType methodType = MethodType.fromMethodDescriptorString(descriptor, loader);
        MethodHandle target;
        if (opcode == 184) {
            target = lookup.findStatic(owner, memberName, methodType);
        } else if (opcode == 182 || opcode == 185) {
            target = lookup.findVirtual(owner, memberName, methodType);
        } else {
            throw new LinkageError();
        }
        return new ConstantCallSite(target.asType(callSiteType));
    }

    public static CallSite concat(
            MethodHandles.Lookup lookup,
            String invokedName,
            MethodType callSiteType,
            String recipeCipher,
            int key,
            int mode,
            String stringMask,
            Object... constants) throws Throwable {
        Object[] decoded = constants.clone();
        for (int i = 0; i < decoded.length; i++) {
            if (stringMask.charAt(i) == '1') {
                decoded[i] = decode((String) decoded[i], key, mode);
            }
        }
        String recipe = decode(recipeCipher, key, mode);
        return StringConcatFactory.makeConcatWithConstants(
                lookup, invokedName, callSiteType, recipe, decoded);
    }
}
