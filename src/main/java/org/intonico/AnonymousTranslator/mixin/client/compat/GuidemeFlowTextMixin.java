package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"guideme.document.flow.LytFlowText"}, remap = false)
public class GuidemeFlowTextMixin {

    @Inject(method = {"setText(Ljava/lang/String;)V"}, at = {@At("HEAD")}, remap = false, require = 0)
    private void anonymoustranslator$enqueueOnSetText(String value, CallbackInfo ci) {
        if (value != null && value.trim().length() >= 2) {
            TranslationManager.lookupLiteral(value, true);
        }
    }

    @Inject(method = {"of(Ljava/lang/String;)Lguideme/document/flow/LytFlowText;"}, at = {@At("HEAD")}, remap = false, require = 0)
    private static void anonymoustranslator$enqueueOnOf(String value, CallbackInfoReturnable<?> cir) {
        if (value != null && value.trim().length() >= 2) {
            TranslationManager.lookupLiteral(value, true);
        }
    }

    @Inject(method = {"getText()Ljava/lang/String;"}, at = {@At("RETURN")}, cancellable = true, remap = false, require = 0)
    private void anonymoustranslator$getText(CallbackInfoReturnable<String> cir) {
        String original = cir.getReturnValue();
        if (original == null || original.trim().length() < 2 || TranslationManager.isPeekingOriginal()) {
            return;
        }
        String translated = TranslationManager.lookupLiteral(original, true);
        if (translated != null && !translated.equals(original)) {
            cir.setReturnValue(translated);
        }
    }
}