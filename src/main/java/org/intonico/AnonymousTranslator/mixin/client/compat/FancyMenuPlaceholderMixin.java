package org.intonico.anonymoustranslator.mixin.client.compat;

import java.util.Locale;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"de.keksuccino.fancymenu.customization.placeholder.PlaceholderParser"}, remap = false)
public class FancyMenuPlaceholderMixin {

    @Inject(method = {"replacePlaceholders(Ljava/lang/String;Z)Ljava/lang/String;"}, at = {@At("RETURN")}, cancellable = true, remap = false, require = 0)
    private static void anonymoustranslator$afterPlaceholders(String text, boolean flag, CallbackInfoReturnable<String> cir) {
        String value = cir.getReturnValue();
        String translated = anonymoustranslator$translateIfText(value);
        if (translated != null && !translated.equals(value)) {
            cir.setReturnValue(translated);
        }
    }

    @Inject(method = {"replacePlaceholders(Ljava/lang/String;Ljava/util/HashMap;Z)Ljava/lang/String;"}, at = {@At("RETURN")}, cancellable = true, remap = false, require = 0)
    private static void anonymoustranslator$afterPlaceholdersMap(String text, @Coerce Object map, boolean flag, CallbackInfoReturnable<String> cir) {
        String value = cir.getReturnValue();
        String translated = anonymoustranslator$translateIfText(value);
        if (translated != null && !translated.equals(value)) {
            cir.setReturnValue(translated);
        }
    }

    @Unique
    private static String anonymoustranslator$translateIfText(String value) {
        if (value == null || value.isBlank() || !TranslationManager.shouldTranslateLiterals()) {
            return value;
        }
        if (anonymoustranslator$looksLikeAssetOrPath(value)) {
            return value;
        }
        return TranslationManager.lookupLiteral(value, true);
    }

    @Unique
    private static boolean anonymoustranslator$looksLikeAssetOrPath(String value) {
        String trimmed = value.trim();
        if (trimmed.indexOf('\\') >= 0) {
            return true;
        }
        if (trimmed.indexOf('/') >= 0 && trimmed.indexOf(' ') < 0) {
            return true;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png")
                || lower.endsWith(".jpg")
                || lower.endsWith(".jpeg")
                || lower.endsWith(".ogg")
                || lower.endsWith(".wav")
                || lower.endsWith(".json")
                || lower.endsWith(".txt")
                || lower.endsWith(".fmc");
    }
}