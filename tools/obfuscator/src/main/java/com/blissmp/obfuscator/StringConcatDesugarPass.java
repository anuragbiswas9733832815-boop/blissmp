package com.blissmp.obfuscator;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Desugars Java 9–21 {@code StringConcatFactory.makeConcatWithConstants} /
 * {@code makeConcat} {@code invokedynamic} sites into explicit {@link StringBuilder}
 * appends.
 *
 * <p>Why this matters: {@code javac} compiles {@code "points::" + uuid} into an
 * {@code invokedynamic} bootstrap argument rather than an {@code LDC} instruction.
 * Without desugaring first, string-concatenation fragments would stay plaintext inside
 * the {@code BootstrapMethods} constant pool even after {@code LDC} encryption.</p>
 */
final class StringConcatDesugarPass {

    private static final String CONCAT_FACTORY = "java/lang/invoke/StringConcatFactory";
    private static final String SB = "java/lang/StringBuilder";
    private static final int MAX_METHOD_INSNS = 2200;

    private StringConcatDesugarPass() {
    }

    static void apply(ClassNode cn, ObfuscationStats stats) {
        if ((cn.access & (Opcodes.ACC_ANNOTATION | Opcodes.ACC_MODULE)) != 0) {
            return;
        }
        for (MethodNode mn : cn.methods) {
            if (mn.instructions == null || mn.instructions.size() == 0
                    || mn.instructions.size() > MAX_METHOD_INSNS) {
                continue;
            }
            processMethod(mn, stats);
        }
    }

    private static void processMethod(MethodNode mn, ObfuscationStats stats) {
        int nextLocal = computeNextFreeLocal(mn);
        AbstractInsnNode cursor = mn.instructions.getFirst();
        while (cursor != null) {
            AbstractInsnNode next = cursor.getNext();
            if (cursor instanceof InvokeDynamicInsnNode indy
                    && isSupportedConcat(indy)) {
                nextLocal = rewriteConcat(mn, indy, nextLocal);
                stats.incConcatSitesDesugared();
            }
            cursor = next;
        }
        if (nextLocal > mn.maxLocals) {
            mn.maxLocals = nextLocal;
        }
    }

    private static boolean isSupportedConcat(InvokeDynamicInsnNode indy) {
        Handle bsm = indy.bsm;
        if (bsm == null || !CONCAT_FACTORY.equals(bsm.getOwner())) {
            return false;
        }
        String name = bsm.getName();
        if ("makeConcat".equals(name)) {
            return Type.getReturnType(indy.desc).equals(Type.getType(String.class));
        }
        if (!"makeConcatWithConstants".equals(name)) {
            return false;
        }
        if (!Type.getReturnType(indy.desc).equals(Type.getType(String.class))) {
            return false;
        }
        if (indy.bsmArgs == null || indy.bsmArgs.length < 1 || !(indy.bsmArgs[0] instanceof String)) {
            return false;
        }
        for (int i = 1; i < indy.bsmArgs.length; i++) {
            Object arg = indy.bsmArgs[i];
            if (!(arg instanceof String || arg instanceof Integer || arg instanceof Long
                    || arg instanceof Float || arg instanceof Double)) {
                return false;
            }
        }
        return true;
    }

    private static int rewriteConcat(MethodNode mn, InvokeDynamicInsnNode indy, int baseLocal) {
        Type[] argTypes = Type.getArgumentTypes(indy.desc);
        int[] argLocals = new int[argTypes.length];
        int localCursor = baseLocal;
        for (int i = 0; i < argTypes.length; i++) {
            argLocals[i] = localCursor;
            localCursor += argTypes[i].getSize();
        }

        InsnList out = new InsnList();

        // Pop dynamic arguments from the operand stack in reverse order.
        for (int i = argTypes.length - 1; i >= 0; i--) {
            out.add(new VarInsnNode(argTypes[i].getOpcode(Opcodes.ISTORE), argLocals[i]));
        }

        // new StringBuilder()
        out.add(new TypeInsnNode(Opcodes.NEW, SB));
        out.add(new InsnNode(Opcodes.DUP));
        out.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, SB, "<init>", "()V", false));

        if ("makeConcat".equals(indy.bsm.getName())) {
            for (int i = 0; i < argTypes.length; i++) {
                appendLocal(out, argTypes[i], argLocals[i]);
            }
        } else {
            String recipe = (String) indy.bsmArgs[0];
            int argIdx = 0;
            int constIdx = 1;
            StringBuilder literal = new StringBuilder();
            for (int i = 0; i < recipe.length(); i++) {
                char c = recipe.charAt(i);
                if (c == '\u0001') {
                    flushLiteral(out, literal);
                    if (argIdx < argTypes.length) {
                        appendLocal(out, argTypes[argIdx], argLocals[argIdx]);
                        argIdx++;
                    }
                } else if (c == '\u0002') {
                    flushLiteral(out, literal);
                    if (constIdx < indy.bsmArgs.length) {
                        appendConstant(out, indy.bsmArgs[constIdx++]);
                    }
                } else {
                    literal.append(c);
                }
            }
            flushLiteral(out, literal);
        }

        out.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, SB, "toString", "()Ljava/lang/String;", false));
        mn.instructions.insertBefore(indy, out);
        mn.instructions.remove(indy);
        return localCursor;
    }

    private static void flushLiteral(InsnList out, StringBuilder literal) {
        if (literal.isEmpty()) {
            return;
        }
        out.add(new LdcInsnNode(literal.toString()));
        out.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, SB, "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false));
        literal.setLength(0);
    }

    private static void appendLocal(InsnList out, Type type, int slot) {
        out.add(new VarInsnNode(type.getOpcode(Opcodes.ILOAD), slot));
        String appendDesc = switch (type.getSort()) {
            case Type.BOOLEAN -> "(Z)Ljava/lang/StringBuilder;";
            case Type.CHAR -> "(C)Ljava/lang/StringBuilder;";
            case Type.BYTE, Type.SHORT, Type.INT -> "(I)Ljava/lang/StringBuilder;";
            case Type.LONG -> "(J)Ljava/lang/StringBuilder;";
            case Type.FLOAT -> "(F)Ljava/lang/StringBuilder;";
            case Type.DOUBLE -> "(D)Ljava/lang/StringBuilder;";
            default -> "Ljava/lang/String;".equals(type.getDescriptor())
                    ? "(Ljava/lang/String;)Ljava/lang/StringBuilder;"
                    : "(Ljava/lang/Object;)Ljava/lang/StringBuilder;";
        };
        out.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, SB, "append", appendDesc, false));
    }

    private static void appendConstant(InsnList out, Object constant) {
        out.add(new LdcInsnNode(constant));
        String appendDesc;
        if (constant instanceof String) {
            appendDesc = "(Ljava/lang/String;)Ljava/lang/StringBuilder;";
        } else if (constant instanceof Integer) {
            appendDesc = "(I)Ljava/lang/StringBuilder;";
        } else if (constant instanceof Long) {
            appendDesc = "(J)Ljava/lang/StringBuilder;";
        } else if (constant instanceof Float) {
            appendDesc = "(F)Ljava/lang/StringBuilder;";
        } else if (constant instanceof Double) {
            appendDesc = "(D)Ljava/lang/StringBuilder;";
        } else {
            appendDesc = "(Ljava/lang/Object;)Ljava/lang/StringBuilder;";
        }
        out.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, SB, "append", appendDesc, false));
    }

    static int computeNextFreeLocal(MethodNode mn) {
        int next = (mn.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (Type arg : Type.getArgumentTypes(mn.desc)) {
            next += arg.getSize();
        }
        for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof VarInsnNode varInsn) {
                int size = (varInsn.getOpcode() == Opcodes.LLOAD
                        || varInsn.getOpcode() == Opcodes.DLOAD
                        || varInsn.getOpcode() == Opcodes.LSTORE
                        || varInsn.getOpcode() == Opcodes.DSTORE) ? 2 : 1;
                next = Math.max(next, varInsn.var + size);
            } else if (insn instanceof IincInsnNode iinc) {
                next = Math.max(next, iinc.var + 1);
            }
        }
        return next;
    }
}
