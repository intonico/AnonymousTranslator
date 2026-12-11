package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.ComponentTranslator;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MutableComponent.class)
public abstract class MutableComponentMixin {

    @Shadow
    private Language decomposedWith;

    @Unique
    private int anonymoustranslator$generation = -1;

    @Inject(method = "getVisualOrderText()Lnet/minecraft/util/FormattedCharSequence;", at = @At("HEAD"), require = 0)
    private void anonymoustranslator$invalidateVisualOrder(CallbackInfoReturnable<FormattedCharSequence> cir) {
        int gen = TranslationManager.layoutGeneration();
        if (this.anonymoustranslator$generation != gen) {
            this.anonymoustranslator$generation = gen;
            this.decomposedWith = null;
        }
    }

    @Inject(method = "getVisualOrderText()Lnet/minecraft/util/FormattedCharSequence;", at = @At("RETURN"), require = 0)
    private void anonymoustranslator$preserveProtectedVisualOrder(CallbackInfoReturnable<FormattedCharSequence> cir) {
        FormattedCharSequence seq = cir.getReturnValue();
        if (seq != null && (Object) this instanceof Component comp && ComponentTranslator.isProtectedOrExcluded(comp)) {
            TextLayout.markPreserved(seq);
        }
    }
}