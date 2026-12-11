package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TranslatableContents.class)
public abstract class TranslatableContentsMixin {

    @Shadow
    private Language decomposedWith;

    @Unique
    private int anonymoustranslator$generation = -1;

    @Inject(method = "decompose()V", at = @At("HEAD"), require = 0)
    private void anonymoustranslator$invalidateOnLayoutChange(CallbackInfo ci) {
        int gen = TranslationManager.layoutGeneration();
        if (this.anonymoustranslator$generation != gen) {
            this.anonymoustranslator$generation = gen;
            this.decomposedWith = null;
        }
    }
}