package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugScreenOverlay.class)
public class DebugHudMixin {

    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void anonymoustranslator$enterDebugOverlay(CallbackInfo ci) {
        TranslationManager.pushSkipLiterals();
    }

    @Inject(method = "render", at = @At("RETURN"), require = 0)
    private void anonymoustranslator$exitDebugOverlay(CallbackInfo ci) {
        TranslationManager.popSkipLiterals();
    }
}