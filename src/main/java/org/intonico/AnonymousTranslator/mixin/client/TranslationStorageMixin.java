package org.intonico.anonymoustranslator.mixin.client;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FormattedCharSequence;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.ComponentTranslator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLanguage.class)
public class TranslationStorageMixin {

    @Unique
    private static final ThreadLocal<Deque<Long>> anonymoustranslator$skipReorderStack =
            ThreadLocal.withInitial(ArrayDeque::new);

    @Inject(
            method = "loadFrom(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/List;Z)Lnet/minecraft/client/resources/language/ClientLanguage;",
            at = @At("HEAD")
    )
    private static void anonymoustranslator$onLanguageLoadStart(
            ResourceManager resourceManager, List<String> definitions, boolean rightToLeft, CallbackInfoReturnable<ClientLanguage> cir
    ) {
        TranslationManager.beginLanguageLoad(definitions);
        TranslationManager.loadVanillaKeys(resourceManager);
    }

    @Inject(method = "appendFrom(Ljava/lang/String;Ljava/util/List;Ljava/util/Map;)V", at = @At("HEAD"))
    private static void anonymoustranslator$beforeFileLoad(
            String langCode, List<Resource> resources, Map<String, String> translationMap, CallbackInfo ci
    ) {
        TranslationManager.captureEnglishIfNeeded(langCode, translationMap);
    }

    @Inject(method = "appendFrom(Ljava/lang/String;Ljava/util/List;Ljava/util/Map;)V", at = @At("RETURN"))
    private static void anonymoustranslator$afterEnglishLoad(
            String langCode, List<Resource> resources, Map<String, String> translationMap, CallbackInfo ci
    ) {
        if ("en_us".equalsIgnoreCase(langCode)) {
            TranslationManager.captureEnglishIfNeeded("en_us_loaded", translationMap);
        }
    }

    @Inject(method = "getOrDefault(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", at = @At("RETURN"), cancellable = true)
    private void anonymoustranslator$onGet(String key, String fallback, CallbackInfoReturnable<String> cir) {
        String originalText = cir.getReturnValue();
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread()) {
            if (TranslationManager.isPeekingOriginal()) {
                String en = TranslationManager.getEnglishTranslation(key);
                if (en != null && !en.isBlank()) {
                    cir.setReturnValue(en);
                }
                return;
            }
            if (!TranslationManager.isTranslationActive() || TranslationManager.isKeyExcluded(key)) {
                return;
            }
            String cached = TranslationManager.getCachedValue(key);
            if (cached != null && !cached.isBlank()) {
                cir.setReturnValue(cached);
            }
            return;
        }
        String translated = TranslationManager.lookup(key, originalText);
        if (translated != null && !translated.equals(originalText)) {
            cir.setReturnValue(translated);
        }
    }

    @Inject(method = "getVisualOrder", at = @At("HEAD"))
    private void anonymoustranslator$beforeReorder(FormattedText text, CallbackInfoReturnable<FormattedCharSequence> cir) {
        Minecraft mc = Minecraft.getInstance();
        boolean offThread = (mc == null || !mc.isSameThread());
        boolean skip = offThread || ((text instanceof Component comp) && ComponentTranslator.isProtectedOrExcluded(comp));
        Deque<Long> stack = anonymoustranslator$skipReorderStack.get();
        int epoch = TranslationManager.tickEpoch();
        if (!offThread && !stack.isEmpty() && (int) (stack.peekFirst() >>> 1) != epoch) {
            stack.clear();
        }
        stack.push((((long) epoch) << 1) | (skip ? 1L : 0L));
        if (skip) {
            TranslationManager.pushSkipLiterals();
        }
    }

    @Inject(method = "getVisualOrder", at = @At("RETURN"))
    private void anonymoustranslator$afterReorder(FormattedText text, CallbackInfoReturnable<FormattedCharSequence> cir) {
        Deque<Long> stack = anonymoustranslator$skipReorderStack.get();
        if (!stack.isEmpty()) {
            long top = stack.pop();
            if ((top & 1L) != 0L) {
                TranslationManager.popSkipLiterals();
            }
            if (stack.isEmpty()) {
                anonymoustranslator$skipReorderStack.remove();
            }
        }
    }

    @ModifyVariable(method = "getVisualOrder", at = @At("HEAD"), argsOnly = true)
    private FormattedText anonymoustranslator$reorder(FormattedText text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread()) {
            return text;
        }
        return TranslationManager.translatingVisitable(text);
    }
}