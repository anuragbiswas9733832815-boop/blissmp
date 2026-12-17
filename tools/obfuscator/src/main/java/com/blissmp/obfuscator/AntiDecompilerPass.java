package com.blissmp.obfuscator;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.Set;

/**
 * Applies {@code ACC_SYNTHETIC} hardening to private internal methods and fields
 * so decompilers that hide synthetic members omit internal logic.
 *
 * <p>Paper/Bukkit safety guarantee: NEVER marks {@code @EventHandler} (or any
 * annotated) methods, constructors, enum methods, or plugin main-class members
 * as synthetic or bridge, because Paper's {@code JavaPluginLoader} ignores
 * synthetic/bridge listener methods.</p>
 */
final class AntiDecompilerPass {

    private AntiDecompilerPass() {
    }

    static void apply(ClassNode cn, Set<String> protectedInternalNames, ObfuscationStats stats) {
        if ((cn.access & (Opcodes.ACC_ANNOTATION | Opcodes.ACC_MODULE | Opcodes.ACC_ENUM)) != 0) {
            return;
        }
        if (protectedInternalNames.contains(cn.name)) {
            return;
        }
        for (FieldNode fn : cn.fields) {
            boolean isPrivate = (fn.access & Opcodes.ACC_PRIVATE) != 0;
            boolean alreadySynthetic = (fn.access & Opcodes.ACC_SYNTHETIC) != 0;
            boolean annotated = fn.visibleAnnotations != null && !fn.visibleAnnotations.isEmpty();
            if (isPrivate && !alreadySynthetic && !annotated) {
                fn.access |= Opcodes.ACC_SYNTHETIC;
                stats.incSyntheticMembersMarked();
            }
        }
        for (MethodNode mn : cn.methods) {
            if ("<init>".equals(mn.name) || "<clinit>".equals(mn.name)) {
                continue;
            }
            boolean isPrivate = (mn.access & Opcodes.ACC_PRIVATE) != 0;
            boolean alreadySynthetic = (mn.access & Opcodes.ACC_SYNTHETIC) != 0;
            boolean annotated = (mn.visibleAnnotations != null && !mn.visibleAnnotations.isEmpty())
                    || (mn.invisibleAnnotations != null && !mn.invisibleAnnotations.isEmpty());
            if (isPrivate && !alreadySynthetic && !annotated) {
                mn.access |= Opcodes.ACC_SYNTHETIC;
                stats.incSyntheticMembersMarked();
            }
        }
    }
}
