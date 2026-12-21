package furrynix.grenadehelper.build;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ClasspathHierarchy implements AutoCloseable {
    private final Map<String, byte[]> localClasses;
    private final Map<String, TypeInfo> classpathCache = new HashMap<>();
    private final Set<String> missing = new HashSet<>();
    private final URLClassLoader classpathLoader;

    ClasspathHierarchy(Map<String, byte[]> localClasses, Collection<Path> classpath) throws IOException {
        this.localClasses = Map.copyOf(localClasses);
        List<URL> urls = new ArrayList<>();
        for (Path entry : classpath) {
            if (Files.exists(entry)) {
                urls.add(entry.toUri().toURL());
            }
        }
        this.classpathLoader = new URLClassLoader(
                urls.toArray(URL[]::new), ClassLoader.getPlatformClassLoader());
    }

    String commonSuperClass(String first, String second) {
        if (first.equals(second)) return first;
        if (isArray(first) || isArray(second)) return commonArrayType(first, second);
        if (isAssignable(first, second, new HashSet<>())) return first;
        if (isAssignable(second, first, new HashSet<>())) return second;

        TypeInfo firstInfo = info(first);
        TypeInfo secondInfo = info(second);
        if (firstInfo == null || secondInfo == null
                || firstInfo.isInterface() || secondInfo.isInterface()) {
            return "java/lang/Object";
        }

        String parent = firstInfo.superName();
        while (parent != null) {
            if (isAssignable(parent, second, new HashSet<>())) return parent;
            TypeInfo parentInfo = info(parent);
            parent = parentInfo == null ? null : parentInfo.superName();
        }
        return "java/lang/Object";
    }

    ClassLoader verifierClassLoader() {
        return new LocalClassLoader(localClasses, classpathLoader);
    }

    private String commonArrayType(String first, String second) {
        if (!isArray(first) || !isArray(second)) {
            String other = isArray(first) ? second : first;
            if (other.equals("java/lang/Object")
                    || other.equals("java/lang/Cloneable")
                    || other.equals("java/io/Serializable")) {
                return other;
            }
            return "java/lang/Object";
        }

        String firstComponent = first.substring(1);
        String secondComponent = second.substring(1);
        if (firstComponent.equals(secondComponent)) return first;

        boolean firstReference = isReferenceDescriptor(firstComponent);
        boolean secondReference = isReferenceDescriptor(secondComponent);
        if (!firstReference || !secondReference) return "java/lang/Object";

        String firstName = descriptorName(firstComponent);
        String secondName = descriptorName(secondComponent);
        String commonName = commonSuperClass(firstName, secondName);
        String commonDescriptor = isArray(commonName)
                ? commonName
                : "L" + commonName + ";";
        return "[" + commonDescriptor;
    }

    private boolean isAssignable(String target, String source, Set<String> visited) {
        if (target.equals(source) || target.equals("java/lang/Object")) return true;
        if (isArray(source)) {
            return target.equals("java/lang/Cloneable") || target.equals("java/io/Serializable");
        }
        if (isArray(target)) return false;

        if (!visited.add(source)) return false;
        TypeInfo sourceInfo = info(source);
        if (sourceInfo == null) return false;
        for (String interfaceName : sourceInfo.interfaces()) {
            if (isAssignable(target, interfaceName, visited)) return true;
        }
        return sourceInfo.superName() != null
                && isAssignable(target, sourceInfo.superName(), visited);
    }

    private TypeInfo info(String internalName) {
        TypeInfo cached = classpathCache.get(internalName);
        if (cached != null) return cached;
        if (missing.contains(internalName)) return null;

        byte[] bytes = localClasses.get(internalName);
        if (bytes == null) {
            String resource = internalName + ".class";
            try (InputStream input = classpathLoader.getResourceAsStream(resource)) {
                if (input != null) bytes = input.readAllBytes();
            } catch (IOException ignored) {
                // Continue to the platform loader below.
            }
            if (bytes == null) {
                try (InputStream input = ClassLoader.getSystemResourceAsStream(resource)) {
                    if (input != null) bytes = input.readAllBytes();
                } catch (IOException ignored) {
                    // A missing optional class resolves conservatively to Object.
                }
            }
        }
        if (bytes == null) {
            missing.add(internalName);
            return null;
        }

        ClassNode node = new ClassNode(Opcodes.ASM9);
        new ClassReader(bytes).accept(
                node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        TypeInfo result = new TypeInfo(
                node.superName, List.copyOf(node.interfaces), (node.access & Opcodes.ACC_INTERFACE) != 0);
        classpathCache.put(internalName, result);
        return result;
    }

    private static boolean isArray(String name) {
        return name.startsWith("[");
    }

    private static boolean isReferenceDescriptor(String descriptor) {
        return descriptor.startsWith("[") || descriptor.startsWith("L");
    }

    private static String descriptorName(String descriptor) {
        if (descriptor.startsWith("[")) return descriptor;
        if (descriptor.startsWith("L") && descriptor.endsWith(";")) {
            return descriptor.substring(1, descriptor.length() - 1);
        }
        throw new IllegalArgumentException("Not a reference descriptor: " + descriptor);
    }

    @Override
    public void close() throws IOException {
        classpathLoader.close();
    }

    private record TypeInfo(String superName, List<String> interfaces, boolean isInterface) {}

    private static final class LocalClassLoader extends ClassLoader {
        private final Map<String, byte[]> definitions;

        LocalClassLoader(Map<String, byte[]> definitions, ClassLoader parent) {
            super(parent);
            this.definitions = definitions;
        }

        @Override
        protected synchronized Class<?> loadClass(String name, boolean resolve)
                throws ClassNotFoundException {
            String internalName = name.replace('.', '/');
            if (definitions.containsKey(internalName)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    byte[] bytes = definitions.get(internalName);
                    loaded = defineClass(name, bytes, 0, bytes.length);
                }
                if (resolve) resolveClass(loaded);
                return loaded;
            }
            return super.loadClass(name, resolve);
        }
    }
}
