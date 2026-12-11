package org.intonico.anonymoustranslator.mixin.client;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(I18n.class)
public class I18nMixin {

    @Inject(method = "get(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;", at = @At("RETURN"), cancellable = true)
    private static void anonymoustranslator$formatted(String key, Object[] args, CallbackInfoReturnable<String> cir) {
        if (!AnonymousTranslatorConfig.get().enabled || "en".equalsIgnoreCase(TranslationManager.getGoogleLang())) {
            return;
        }
        if (TranslationManager.isKeyExcluded(key)) {
            return;
        }

        String original = cir.getReturnValue();
        if (original == null || original.isEmpty()) {
            return;
        }

        boolean hasArgs = (args != null && args.length > 0);
        if (TranslationManager.isPeekingOriginal()) {
            String en = TranslationManager.getEnglishTranslation(key);
            if (en != null && !en.isBlank()) {
                if (!hasArgs) {
                    cir.setReturnValue(en);
                } else if (original.startsWith("Format error: ")) {
                    cir.setReturnValue(anonymoustranslator$safeFormat(en, args, original));
                }
            }
            return;
        }

        String cached = TranslationManager.getCachedValue(key);
        if (cached != null && !cached.isBlank()) {
            if (original.startsWith("Format error: ")) {
                if (!hasArgs) {
                    cir.setReturnValue(cached);
                } else {
                    String en = TranslationManager.getEnglishTranslation(key);
                    if (en != null && !en.isBlank()) {
                        cir.setReturnValue(anonymoustranslator$safeFormat(en, args, cached));
                    }
                }
            }
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread()) {
            return;
        }
        if (TranslationManager.isAlreadyInTargetScript(original)) {
            return;
        }

        if (!TranslationManager.isKeyManaged(key)) {
            if (!hasArgs) {
                String translated = TranslationManager.lookup(key, original);
                if (translated != null && !translated.equals(original)) {
                    cir.setReturnValue(translated);
                    return;
                }
            }
            if (!TranslationManager.isKeyManaged(key)
                    && !TranslationManager.isKeyFormat(key)
                    && TranslationManager.getEnglishTranslation(key) == null) {
                String literal = TranslationManager.lookupLiteral(original, true);
                if (literal != null && !literal.equals(original)) {
                    cir.setReturnValue(literal);
                }
            }
        }
    }

    @Unique
    private static String anonymoustranslator$safeFormat(String pattern, Object[] args, String fallback) {
        try {
            return String.format(Locale.ROOT, pattern, args);
        } catch (Exception e) {
            return fallback;
        }
    }
}