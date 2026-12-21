package furrynix.grenadehelper.build;

import org.gradle.api.GradleException;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.util.CheckClassAdapter;

import java.io.PrintWriter;
import java.io.StringWriter;

final class BytecodeVerifier {
    private BytecodeVerifier() {}

    static void verify(byte[] bytecode, String className) {
        verifyWithLoader(bytecode, className, null);
    }

    static void verifyWithClasspath(byte[] bytecode, String className, ClassLoader loader) {
        verifyWithLoader(bytecode, className, loader);
    }

    private static void verifyWithLoader(byte[] bytecode, String className, ClassLoader loader) {
        ClassNode node = new ClassNode(org.objectweb.asm.Opcodes.ASM9);
        new ClassReader(bytecode).accept(node, 0);
        for (MethodNode method : node.methods) {
            try {
                new Analyzer<BasicValue>(new BasicInterpreter())
                        .analyze(node.name, method);
            } catch (Throwable failure) {
                int instruction = failure instanceof AnalyzerException analyzerFailure
                        && analyzerFailure.node != null
                        ? method.instructions.indexOf(analyzerFailure.node) : -1;
                throw new GradleException(
                        "ASM dataflow verification failed for " + className + "."
                                + method.name + method.desc + " at instruction " + instruction,
                        failure);
            }
        }
        StringWriter diagnostic = new StringWriter();
        try (PrintWriter output = new PrintWriter(diagnostic)) {
            ClassReader reader = new ClassReader(bytecode);
            if (loader == null) {
                CheckClassAdapter.verify(reader, false, output);
            } else {
                CheckClassAdapter.verify(reader, loader, false, output);
            }
        } catch (Throwable failure) {
            throw new GradleException("ASM verification failed for " + className, failure);
        }
        String errors = diagnostic.toString().trim();
        if (!errors.isEmpty()) {
            throw new GradleException(
                    "ASM verification reported errors for " + className + System.lineSeparator() + errors);
        }
    }
}
