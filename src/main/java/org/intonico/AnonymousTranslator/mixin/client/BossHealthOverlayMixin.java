package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.gui.components.BossHealthOverlay;
import org.intonico.anonymoustranslator.MultiplayerGuard;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BossHealthOverlay.class)
public class BossHealthOverlayMixin {

    @Unique
    private boolean anonymoustranslator$skippedBoss = false;

    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$beforeRender(CallbackInfo ci) {
        if (!MultiplayerGuard.shouldTranslateBossBar()) {
            this.anonymoustranslator$skippedBoss = true;
            TranslationManager.pushSkipLiterals();
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$afterRender(CallbackInfo ci) {
        if (this.anonymoustranslator$skippedBoss) {
            this.anonymoustranslator$skippedBoss = false;
            TranslationManager.popSkipLiterals();
        }
    }
}