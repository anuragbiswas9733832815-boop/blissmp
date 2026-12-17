package com.blissmp.obfuscator;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Per-class multi-key UTF-16 string encryption pass.
 *
 * <p>Every class containing non-empty string constants receives its own unique
 * {@code private static synthetic} decryptor method with distinct randomized salts
 * and step multipliers so no single global decryptor can be hooked. Each string
 * literal is encrypted with its own pair of 16-bit keys.</p>
 */
final class StringEncryptionPass {

    private static final int MAX_STRING_LEN = 16000;
    private static final String DECRYPTOR_DESC = "(Ljava/lang/String;II)Ljava/lang/String;";

    private StringEncryptionPass() {
    }

    /**
     * Encrypts string constants in {@code cn} and returns the injected decryptor
     * method name (or {@code null} if no strings were encrypted in this class).
     */
    static String apply(ClassNode cn, Set<String> protectedInternal, Random rng, ObfuscationStats stats) {
        if ((cn.access & (Opcodes.ACC_ANNOTATION | Opcodes.ACC_MODULE)) != 0) {
            return null;
        }
        boolean isInterface = (cn.access & Opcodes.ACC_INTERFACE) != 0;
        boolean isProtected = protectedInternal.contains(cn.name);

        // Move static final String ConstantValue fields into <clinit> so they get encrypted too.
        // On non-protected internal classes, relocate ALL static final String constants (even if
        // ProGuard's -allowaccessmodification promoted them to public). On protected API/entrypoint
        // classes, only relocate non-public constants so external compile-time APIs stay intact.
        relocateStringConstantsToClinit(cn, isProtected);

        List<LdcInsnNode> targets = new ArrayList<>();
        for (MethodNode mn : cn.methods) {
            if (mn.instructions == null) {
                continue;
            }
            for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof LdcInsnNode ldc
                        && ldc.cst instanceof String s
                        && !s.isEmpty()
                        && s.length() <= MAX_STRING_LEN) {
                    targets.add(ldc);
                }
            }
        }
        if (targets.isEmpty()) {
            return null;
        }

        int classSalt = nonZero(rng);
        int stepA = (rng.nextInt(120) * 2) + 3;
        int stepB = (rng.nextInt(120) * 2) + 5;
        String decryptorName = uniqueMethodName(cn, rng);

        for (MethodNode mn : cn.methods) {
            if (mn.instructions == null) {
                continue;
            }
            AbstractInsnNode cursor = mn.instructions.getFirst();
            while (cursor != null) {
                AbstractInsnNode next = cursor.getNext();
                if (cursor instanceof LdcInsnNode ldc
                        && ldc.cst instanceof String plain
                        && !plain.isEmpty()
                        && plain.length() <= MAX_STRING_LEN) {
                    int k1 = rng.nextInt(0x7FFE) + 1;
                    int k2 = rng.nextInt(0x7FFE) + 1;
                    String encrypted = transform(plain, k1, k2, stepA, stepB, classSalt);

                    InsnList replacement = new InsnList();
                    replacement.add(new LdcInsnNode(encrypted));
                    replacement.add(pushInt(k1));
                    replacement.add(pushInt(k2));
                    replacement.add(new MethodInsnNode(
                            Opcodes.INVOKESTATIC, cn.name, decryptorName, DECRYPTOR_DESC, isInterface));
                    mn.instructions.insertBefore(ldc, replacement);
                    mn.instructions.remove(ldc);
                    stats.incStringsEncrypted();
                }
                cursor = next;
            }
        }

        cn.methods.add(buildDecryptorMethod(decryptorName, stepA, stepB, classSalt));
        stats.incStringDecryptorsInjected();
        return decryptorName;
    }

    private static void relocateStringConstantsToClinit(ClassNode cn, boolean isProtectedClass) {
        List<FieldNode> movable = new ArrayList<>();
        for (FieldNode fn : cn.fields) {
            boolean isStaticFinal = (fn.access & (Opcodes.ACC_STATIC | Opcodes.ACC_FINAL))
                    == (Opcodes.ACC_STATIC | Opcodes.ACC_FINAL);
            boolean isPublic = (fn.access & Opcodes.ACC_PUBLIC) != 0;
            if (isStaticFinal && (!isProtectedClass || !isPublic)
                    && fn.value instanceof String s
                    && !s.isEmpty() && s.length() <= MAX_STRING_LEN) {
                movable.add(fn);
            }
        }
        if (movable.isEmpty()) {
            return;
        }
        MethodNode clinit = getOrCreateClinit(cn);
        InsnList prefix = new InsnList();
        for (FieldNode fn : movable) {
            String value = (String) fn.value;
            fn.value = null;
            prefix.add(new LdcInsnNode(value));
            prefix.add(new FieldInsnNode(Opcodes.PUTSTATIC, cn.name, fn.name, fn.desc));
        }
        clinit.instructions.insert(prefix);
    }

    static MethodNode getOrCreateClinit(ClassNode cn) {
        for (MethodNode mn : cn.methods) {
            if ("<clinit>".equals(mn.name) && "()V".equals(mn.desc)) {
                return mn;
            }
        }
        MethodNode clinit = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.instructions.add(new InsnNode(Opcodes.RETURN));
        cn.methods.add(clinit);
        return clinit;
    }

    /** Symmetric XOR cipher used at both build time and runtime inside the injected decryptor. */
    static String transform(String input, int k1, int k2, int stepA, int stepB, int classSalt) {
        char[] chars = input.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            int mask = ((k1 * stepA + i * 17) ^ (k2 + i * stepB) ^ classSalt ^ ((i & 7) * 0x9E37));
            chars[i] = (char) (chars[i] ^ (mask & 0xFFFF));
        }
        return new String(chars);
    }

    private static MethodNode buildDecryptorMethod(String name, int stepA, int stepB, int classSalt) {
        MethodNode mn = new MethodNode(
                Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC,
                name, DECRYPTOR_DESC, null, null);
        InsnList insns = mn.instructions;

        LabelNode loopStart = new LabelNode();
        LabelNode loopDone = new LabelNode();

        // char[] a = s.toCharArray(); int n = a.length; int i = 0;
        insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
        insns.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/String", "toCharArray", "()[C", false));
        insns.add(new VarInsnNode(Opcodes.ASTORE, 3));
        insns.add(new VarInsnNode(Opcodes.ALOAD, 3));
        insns.add(new InsnNode(Opcodes.ARRAYLENGTH));
        insns.add(new VarInsnNode(Opcodes.ISTORE, 4));
        insns.add(new InsnNode(Opcodes.ICONST_0));
        insns.add(new VarInsnNode(Opcodes.ISTORE, 5));

        // while (i < n)
        insns.add(loopStart);
        insns.add(new VarInsnNode(Opcodes.ILOAD, 5));
        insns.add(new VarInsnNode(Opcodes.ILOAD, 4));
        insns.add(new JumpInsnNode(Opcodes.IF_ICMPGE, loopDone));

        // a[i] = (char) (a[i] ^ (mask & 0xFFFF))
        insns.add(new VarInsnNode(Opcodes.ALOAD, 3));
        insns.add(new VarInsnNode(Opcodes.ILOAD, 5));
        insns.add(new InsnNode(Opcodes.DUP2));
        insns.add(new InsnNode(Opcodes.CALOAD));

        // (k1 * stepA + i * 17)
        insns.add(new VarInsnNode(Opcodes.ILOAD, 1));
        insns.add(pushInt(stepA));
        insns.add(new InsnNode(Opcodes.IMUL));
        insns.add(new VarInsnNode(Opcodes.ILOAD, 5));
        insns.add(new IntInsnNode(Opcodes.BIPUSH, 17));
        insns.add(new InsnNode(Opcodes.IMUL));
        insns.add(new InsnNode(Opcodes.IADD));

        // ^ (k2 + i * stepB)
        insns.add(new VarInsnNode(Opcodes.ILOAD, 2));
        insns.add(new VarInsnNode(Opcodes.ILOAD, 5));
        insns.add(pushInt(stepB));
        insns.add(new InsnNode(Opcodes.IMUL));
        insns.add(new InsnNode(Opcodes.IADD));
        insns.add(new InsnNode(Opcodes.IXOR));

        // ^ classSalt
        insns.add(new LdcInsnNode(classSalt));
        insns.add(new InsnNode(Opcodes.IXOR));

        // ^ ((i & 7) * 0x9E37)
        insns.add(new VarInsnNode(Opcodes.ILOAD, 5));
        insns.add(new IntInsnNode(Opcodes.BIPUSH, 7));
        insns.add(new InsnNode(Opcodes.IAND));
        insns.add(new LdcInsnNode(0x9E37));
        insns.add(new InsnNode(Opcodes.IMUL));
        insns.add(new InsnNode(Opcodes.IXOR));

        // & 0xFFFF
        insns.add(new LdcInsnNode(0xFFFF));
        insns.add(new InsnNode(Opcodes.IAND));

        insns.add(new InsnNode(Opcodes.IXOR));
        insns.add(new InsnNode(Opcodes.I2C));
        insns.add(new InsnNode(Opcodes.CASTORE));

        insns.add(new IincInsnNode(5, 1));
        insns.add(new JumpInsnNode(Opcodes.GOTO, loopStart));

        // return new String(a);
        insns.add(loopDone);
        insns.add(new TypeInsnNode(Opcodes.NEW, "java/lang/String"));
        insns.add(new InsnNode(Opcodes.DUP));
        insns.add(new VarInsnNode(Opcodes.ALOAD, 3));
        insns.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/String", "<init>", "([C)V", false));
        insns.add(new InsnNode(Opcodes.ARETURN));

        mn.maxLocals = 6;
        mn.maxStack = 8;
        return mn;
    }

    static AbstractInsnNode pushInt(int value) {
        if (value >= -1 && value <= 5) {
            return new InsnNode(Opcodes.ICONST_0 + value);
        }
        if (value >= Byte.MIN_VALUE && value <= Byte.MAX_VALUE) {
            return new IntInsnNode(Opcodes.BIPUSH, value);
        }
        if (value >= Short.MIN_VALUE && value <= Short.MAX_VALUE) {
            return new IntInsnNode(Opcodes.SIPUSH, value);
        }
        return new LdcInsnNode(value);
    }

    private static int nonZero(Random rng) {
        int v = rng.nextInt();
        return v == 0 ? 0x4F1BBCDC : v;
    }

    private static String uniqueMethodName(ClassNode cn, Random rng) {
        Set<String> existing = new HashSet<>();
        for (MethodNode m : cn.methods) {
            existing.add(m.name);
        }
        char[] alphabet = {'l', 'o', '0', '1'};
        for (int attempt = 0; attempt < 256; attempt++) {
            StringBuilder sb = new StringBuilder(6);
            sb.append(rng.nextBoolean() ? 'l' : 'o');
            for (int i = 0; i < 5; i++) {
                sb.append(alphabet[rng.nextInt(alphabet.length)]);
            }
            String candidate = sb.toString();
            if (!existing.contains(candidate)) {
                return candidate;
            }
        }
        return "l0o0l0_" + Math.abs(rng.nextInt(10000));
    }
}
