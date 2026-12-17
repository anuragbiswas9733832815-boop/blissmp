package com.blissmp.obfuscator;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Strips debug metadata ({@code SourceFile}, {@code SourceDebugExtension},
 * {@code LineNumberTable}, {@code LocalVariableTable}, and {@code MethodParameters})
 * so decompilers cannot recover original file names, line numbers, or variable names.
 */
final class MetadataStripPass {

    private MetadataStripPass() {
    }

    static void apply(ClassNode cn, ObfuscationStats stats) {
        int removed = 0;
        if (cn.sourceFile != null) {
            cn.sourceFile = null;
            removed++;
        }
        if (cn.sourceDebug != null) {
            cn.sourceDebug = null;
            removed++;
        }
        for (MethodNode mn : cn.methods) {
            if (mn.localVariables != null && !mn.localVariables.isEmpty()) {
                removed += mn.localVariables.size();
                mn.localVariables = null;
            }
            if (mn.parameters != null && !mn.parameters.isEmpty()) {
                removed += mn.parameters.size();
                mn.parameters = null;
            }
            if (mn.instructions != null) {
                AbstractInsnNode cursor = mn.instructions.getFirst();
                while (cursor != null) {
                    AbstractInsnNode next = cursor.getNext();
                    if (cursor instanceof LineNumberNode) {
                        mn.instructions.remove(cursor);
                        removed++;
                    }
                    cursor = next;
                }
            }
        }
        stats.addDebugItemsStripped(removed);
    }
}
