package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"de.keksuccino.fancymenu.util.rendering.text.markdown.MarkdownRenderer"}, remap = false)
public class FancyMenuMarkdownMixin {

    @Inject(
            method = {"buildRenderText()Ljava/lang/String;"},
            at = {@At("RETURN")},
            cancellable = true,
            remap = false,
            require = 0
    )
    private void anonymoustranslator$translateMarkdownText(CallbackInfoReturnable<String> cir) {
        String original = cir.getReturnValue();
        if (original == null || original.isEmpty()) {
            return;
        }
        String translated = TranslationManager.lookupDrawnLiteral(original);
        if (translated != null && !translated.equals(original)) {
            cir.setReturnValue(translated);
        }
    }
}