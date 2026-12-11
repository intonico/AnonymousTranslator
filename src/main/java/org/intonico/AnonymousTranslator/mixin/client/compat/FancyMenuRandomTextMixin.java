package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"de.keksuccino.fancymenu.customization.placeholder.placeholders.other.RandomTextPlaceholder"}, remap = false)
public class FancyMenuRandomTextMixin {

    @Inject(
            method = {"getReplacementFor(Lde/keksuccino/fancymenu/customization/placeholder/DeserializedPlaceholderString;)Ljava/lang/String;"},
            at = {@At("RETURN")},
            cancellable = true,
            remap = false,
            require = 0
    )
    private void anonymoustranslator$translateRandomText(@Coerce Object placeholder, CallbackInfoReturnable<String> cir) {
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