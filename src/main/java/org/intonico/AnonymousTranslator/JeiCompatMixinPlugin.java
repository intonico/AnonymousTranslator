package org.intonico.anonymoustranslator;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public class JeiCompatMixinPlugin implements IMixinConfigPlugin {
    private static final String BILINGUAL_SEARCH_OWNER = "org/intonico/anonymoustranslator/client/BilingualSearchManager";
    private static final String COLLECTION_RET = ")Ljava/util/Collection;";
    private static final String SET_RET = ")Ljava/util/Set;";
    private static final String LIST_RET = ")Ljava/util/List;";

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (targetClass == null || targetClass.methods == null || mixinClassName == null) {
            return;
        }
        if (mixinClassName.endsWith(".JeiIngredientFilterMixin")) {
            for (MethodNode mn : targetClass.methods) {
                if (hasOwnHandlerCall(mn, targetClass.name, "anonymoustranslator$onRebuildStart")
                        || hasOwnHandlerCall(mn, targetClass.name, "anonymoustranslator$beforeAddIngredient")) {
                    injectStaticBeforeReturns(mn, "popIndexing", "()V");
                }
            }
        } else if (mixinClassName.endsWith(".JeiStartupMixin")) {
            for (MethodNode mn : targetClass.methods) {
                if (hasOwnHandlerCall(mn, targetClass.name, "anonymoustranslator$beforeStart")) {
                    injectStaticBeforeReturns(mn, "popIndexing", "()V");
                }
            }
        } else if (mixinClassName.endsWith(".JeiPrefixedSearchableMixin")) {
            for (MethodNode mn : targetClass.methods) {
                if (hasOwnHandlerCall(mn, targetClass.name, "anonymoustranslator$beforeGetStrings") && mn.desc != null) {
                    if (mn.desc.endsWith(COLLECTION_RET)) {
                        injectEndJeiGetStringsBeforeAReturn(mn, "endJeiGetStrings", "(Ljava/util/Collection;)Ljava/util/Collection;");
                    } else if (mn.desc.endsWith(SET_RET)) {
                        injectEndJeiGetStringsBeforeAReturn(mn, "endJeiGetStringsSet", "(Ljava/util/Collection;)Ljava/util/Set;");
                    } else if (mn.desc.endsWith(LIST_RET)) {
                        injectEndJeiGetStringsBeforeAReturn(mn, "endJeiGetStringsList", "(Ljava/util/Collection;)Ljava/util/List;");
                    } else {
                        injectStaticBeforeReturns(mn, "cancelJeiGetStrings", "()V");
                    }
                }
            }
        }
    }

    private static boolean hasOwnHandlerCall(MethodNode mn, String ownerInternalName, String handlerSuffix) {
        if (mn == null || mn.instructions == null) {
            return false;
        }
        for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof MethodInsnNode call
                    && ownerInternalName.equals(call.owner)
                    && call.name != null
                    && (call.name.equals(handlerSuffix) || call.name.endsWith("$" + handlerSuffix))) {
                return true;
            }
        }
        return false;
    }

    private static void injectStaticBeforeReturns(MethodNode mn, String methodName, String methodDesc) {
        for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; ) {
            AbstractInsnNode next = insn.getNext();
            if (isReturnOpcode(insn.getOpcode())) {
                mn.instructions.insertBefore(insn, new MethodInsnNode(
                        Opcodes.INVOKESTATIC,
                        BILINGUAL_SEARCH_OWNER,
                        methodName,
                        methodDesc,
                        false
                ));
            }
            insn = next;
        }
    }

    private static void injectEndJeiGetStringsBeforeAReturn(MethodNode mn, String methodName, String methodDesc) {
        for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; ) {
            AbstractInsnNode next = insn.getNext();
            if (insn.getOpcode() == Opcodes.ARETURN) {
                mn.instructions.insertBefore(insn, new MethodInsnNode(
                        Opcodes.INVOKESTATIC,
                        BILINGUAL_SEARCH_OWNER,
                        methodName,
                        methodDesc,
                        false
                ));
            }
            insn = next;
        }
    }

    private static boolean isReturnOpcode(int opcode) {
        return opcode >= Opcodes.IRETURN && opcode <= Opcodes.RETURN;
    }
}