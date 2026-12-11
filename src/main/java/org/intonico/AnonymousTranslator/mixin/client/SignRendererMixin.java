package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.renderer.blockentity.SignRenderer;
import org.intonico.anonymoustranslator.MultiplayerGuard;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SignRenderer.class)
public class SignRendererMixin {

    @Unique
    private boolean anonymoustranslator$skippedSign = false;

    @Inject(
            method = "renderSignText(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/SignText;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IIIZ)V",
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$beforeSignText(CallbackInfo ci) {
        if (!MultiplayerGuard.shouldTranslateSigns()) {
            this.anonymoustranslator$skippedSign = true;
            TranslationManager.pushSkipLiterals();
        }
    }

    @Inject(
            method = "renderSignText(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/SignText;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IIIZ)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$afterSignText(CallbackInfo ci) {
        if (this.anonymoustranslator$skippedSign) {
            this.anonymoustranslator$skippedSign = false;
            TranslationManager.popSkipLiterals();
        }
    }
}