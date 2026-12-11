package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import org.intonico.anonymoustranslator.MultiplayerGuard;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public class GuiMixin {

    @Unique
    private boolean anonymoustranslator$skippedScoreboard = false;

    @Inject(
            method = "displayScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/scores/Objective;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$beforeScoreboard(CallbackInfo ci) {
        if (!MultiplayerGuard.shouldTranslateScoreboard()) {
            this.anonymoustranslator$skippedScoreboard = true;
            TranslationManager.pushSkipLiterals();
        }
    }

    @Inject(
            method = "displayScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/scores/Objective;)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$afterScoreboard(CallbackInfo ci) {
        if (this.anonymoustranslator$skippedScoreboard) {
            this.anonymoustranslator$skippedScoreboard = false;
            TranslationManager.popSkipLiterals();
        }
    }

    @ModifyVariable(
            method = "setOverlayMessage(Lnet/minecraft/network/chat/Component;Z)V",
            at = @At("HEAD"),
            argsOnly = true,
            require = 0
    )
    private Component anonymoustranslator$guardActionBar(Component component) {
        if (component == null || TextLayout.isPreserved(component) || MultiplayerGuard.shouldTranslateActionBar()) {
            return component;
        }
        Component copy = component.copy();
        TextLayout.markPreserved(copy);
        return copy;
    }
}