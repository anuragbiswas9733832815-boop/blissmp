package com.blissmp.obfuscator;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Injects mathematically always-false opaque-predicate branches backed by a
 * per-class {@code private static synthetic int} salt field initialized in
 * {@code <clinit>}.
 *
 * <p>For every 32-bit signed integer {@code x}, {@code (x * (x + 1)) & 1} is
 * guaranteed to equal {@code 0} (even under 32-bit overflow). Because {@code x}
 * is read from a non-final static field, static decompilers cannot fold the
 * branch away and emit noisy bogus control flow.</p>
 */
final class FlowObfuscationPass {

    private static final int MAX_METHOD_INSNS = 1400;

    private FlowObfuscationPass() {
    }

    static void apply(ClassNode cn, String skipMethodName, Random rng, ObfuscationStats stats) {
        if ((cn.access & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ANNOTATION | Opcodes.ACC_MODULE)) != 0) {
            return;
        }
        List<MethodNode> eligible = new ArrayList<>();
        for (MethodNode mn : cn.methods) {
            if (isEligible(mn, skipMethodName)) {
                eligible.add(mn);
            }
        }
        if (eligible.isEmpty()) {
            return;
        }
        String saltField = injectSaltField(cn, rng);
        for (MethodNode mn : eligible) {
            injectOpaqueGuard(cn.name, saltField, mn, rng);
            stats.incOpaquePredicatesInjected();
        }
    }

    private static boolean isEligible(MethodNode mn, String skipMethodName) {
        if ((mn.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) {
            return false;
        }
        if ("<init>".equals(mn.name) || "<clinit>".equals(mn.name)) {
            return false;
        }
        if (skipMethodName != null && skipMethodName.equals(mn.name)) {
            return false;
        }
        return mn.instructions != null
                && mn.instructions.size() >= 4
                && mn.instructions.size() <= MAX_METHOD_INSNS;
    }

    private static String injectSaltField(ClassNode cn, Random rng) {
        String fieldName = uniqueFieldName(cn, rng);
        cn.fields.add(new FieldNode(
                Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC,
                fieldName, "I", null, null));
        MethodNode clinit = StringEncryptionPass.getOrCreateClinit(cn);
        int initVal = rng.nextInt() | 1;
        InsnList init = new InsnList();
        init.add(new LdcInsnNode(initVal));
        init.add(new FieldInsnNode(Opcodes.PUTSTATIC, cn.name, fieldName, "I"));
        clinit.instructions.insert(init);
        return fieldName;
    }

    private static void injectOpaqueGuard(String owner, String saltField, MethodNode mn, Random rng) {
        LabelNode continueLabel = new LabelNode();
        InsnList guard = new InsnList();

        int mask = rng.nextInt();
        // Variant A: (((salt ^ mask) * ((salt ^ mask) + 1)) & 1) != 0 -> always false
        // Variant B: ((salt * (salt - 1)) & 1) != 0 -> always false
        guard.add(new FieldInsnNode(Opcodes.GETSTATIC, owner, saltField, "I"));
        if (rng.nextBoolean()) {
            guard.add(new LdcInsnNode(mask));
            guard.add(new InsnNode(Opcodes.IXOR));
            guard.add(new InsnNode(Opcodes.DUP));
            guard.add(new InsnNode(Opcodes.ICONST_1));
            guard.add(new InsnNode(Opcodes.IADD));
        } else {
            guard.add(new InsnNode(Opcodes.DUP));
            guard.add(new InsnNode(Opcodes.ICONST_1));
            guard.add(new InsnNode(Opcodes.ISUB));
        }
        guard.add(new InsnNode(Opcodes.IMUL));
        guard.add(new InsnNode(Opcodes.ICONST_1));
        guard.add(new InsnNode(Opcodes.IAND));
        guard.add(new JumpInsnNode(Opcodes.IFEQ, continueLabel));
        guard.add(new InsnNode(Opcodes.ACONST_NULL));
        guard.add(new InsnNode(Opcodes.ATHROW));
        guard.add(continueLabel);

        mn.instructions.insert(guard);
    }

    private static String uniqueFieldName(ClassNode cn, Random rng) {
        Set<String> existing = new HashSet<>();
        for (FieldNode f : cn.fields) {
            existing.add(f.name);
        }
        char[] alphabet = {'l', 'o', '0', '1'};
        for (int attempt = 0; attempt < 256; attempt++) {
            StringBuilder sb = new StringBuilder(6);
            sb.append(rng.nextBoolean() ? 'o' : 'l');
            for (int i = 0; i < 5; i++) {
                sb.append(alphabet[rng.nextInt(alphabet.length)]);
            }
            String candidate = sb.toString();
            if (!existing.contains(candidate)) {
                return candidate;
            }
        }
        return "o0l0o0_" + Math.abs(rng.nextInt(10000));
    }
}
