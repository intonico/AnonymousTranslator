package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import org.intonico.anonymoustranslator.MultiplayerGuard;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
public class PlayerTabOverlayMixin {

    @Unique
    private boolean anonymoustranslator$skippedTab = false;

    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$beforeRender(CallbackInfo ci) {
        if (!MultiplayerGuard.shouldTranslateTabList()) {
            this.anonymoustranslator$skippedTab = true;
            TranslationManager.pushSkipLiterals();
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$afterRender(CallbackInfo ci) {
        if (this.anonymoustranslator$skippedTab) {
            this.anonymoustranslator$skippedTab = false;
            TranslationManager.popSkipLiterals();
        }
    }
}