package com.blissmp.obfuscator;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.Random;

/**
 * Replaces integer and long bytecode constants with randomized runtime
 * XOR/arithmetic expressions, preventing static constant searches (slot IDs,
 * custom model data, prices, cooldowns, string decryptor keys).
 */
final class NumberObfuscationPass {

    // Guard well below JVM's 65,535-byte Code attribute limit.
    private static final int MAX_METHOD_INSNS = 1500;
    private static final int MAX_CLINIT_INSNS = 180;

    private NumberObfuscationPass() {
    }

    static void apply(ClassNode cn, String skipMethodName, Random rng, ObfuscationStats stats) {
        if ((cn.access & (Opcodes.ACC_ANNOTATION | Opcodes.ACC_MODULE)) != 0) {
            return;
        }
        for (MethodNode mn : cn.methods) {
            if (mn.instructions == null || mn.instructions.size() == 0) {
                continue;
            }
            if (skipMethodName != null && skipMethodName.equals(mn.name)) {
                continue;
            }
            int limit = "<clinit>".equals(mn.name) ? MAX_CLINIT_INSNS : MAX_METHOD_INSNS;
            if (mn.instructions.size() > limit) {
                continue;
            }
            obfuscateMethod(mn, rng, stats);
        }
    }

    private static void obfuscateMethod(MethodNode mn, Random rng, ObfuscationStats stats) {
        int budget = 220; // cap expansions per method to keep bytecode compact & fast
        AbstractInsnNode cursor = mn.instructions.getFirst();
        while (cursor != null && budget > 0) {
            AbstractInsnNode next = cursor.getNext();
            Integer intVal = extractIntConstant(cursor);
            if (intVal != null) {
                InsnList expr = buildObfuscatedInt(intVal, rng);
                mn.instructions.insertBefore(cursor, expr);
                mn.instructions.remove(cursor);
                stats.incNumbersObfuscated();
                budget--;
            } else if (cursor instanceof LdcInsnNode ldc && ldc.cst instanceof Long longVal) {
                InsnList expr = buildObfuscatedLong(longVal, rng);
                mn.instructions.insertBefore(cursor, expr);
                mn.instructions.remove(cursor);
                stats.incNumbersObfuscated();
                budget--;
            }
            cursor = next;
        }
    }

    private static Integer extractIntConstant(AbstractInsnNode insn) {
        int op = insn.getOpcode();
        if (op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5) {
            // Focus on non-zero/interesting constants or all small ints except ubiquitous 0/1
            int v = op - Opcodes.ICONST_0;
            return (v == 0 || v == 1) ? null : v;
        }
        if (insn instanceof IntInsnNode intInsn
                && (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH)) {
            return intInsn.operand;
        }
        if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof Integer i) {
            return i;
        }
        return null;
    }

    private static InsnList buildObfuscatedInt(int value, Random rng) {
        InsnList list = new InsnList();
        int k1 = rng.nextInt();
        int k2 = rng.nextInt();
        if (rng.nextBoolean()) {
            // ((value ^ k1 ^ k2) ^ k1) ^ k2 == value
            int encoded = value ^ k1 ^ k2;
            list.add(new LdcInsnNode(encoded));
            list.add(new LdcInsnNode(k1));
            list.add(new InsnNode(Opcodes.IXOR));
            list.add(new LdcInsnNode(k2));
            list.add(new InsnNode(Opcodes.IXOR));
        } else {
            // (((value ^ k1) - k2) + k2) ^ k1 == value (mod 2^32)
            int encoded = (value ^ k1) - k2;
            list.add(new LdcInsnNode(encoded));
            list.add(new LdcInsnNode(k2));
            list.add(new InsnNode(Opcodes.IADD));
            list.add(new LdcInsnNode(k1));
            list.add(new InsnNode(Opcodes.IXOR));
        }
        return list;
    }

    private static InsnList buildObfuscatedLong(long value, Random rng) {
        InsnList list = new InsnList();
        long k1 = rng.nextLong();
        long k2 = rng.nextLong();
        long encoded = (value ^ k1) - k2;
        list.add(new LdcInsnNode(encoded));
        list.add(new LdcInsnNode(k2));
        list.add(new InsnNode(Opcodes.LADD));
        list.add(new LdcInsnNode(k1));
        list.add(new InsnNode(Opcodes.LXOR));
        return list;
    }
}
