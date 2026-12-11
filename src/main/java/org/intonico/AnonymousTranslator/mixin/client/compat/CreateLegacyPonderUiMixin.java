package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"com.simibubi.create.foundation.ponder.ui.PonderUI"}, remap = false)
public class CreateLegacyPonderUiMixin {

    @Inject(
            method = {
                    "renderWindow(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "renderWindowForeground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "renderWindow(Lnet/minecraft/class_332;IIF)V",
                    "renderWindowForeground(Lnet/minecraft/class_332;IIF)V"
            },
            at = {@At("HEAD")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$beforeRenderWindow(CallbackInfo ci) {
        TranslationManager.pushVisible();
    }

    @Inject(
            method = {
                    "renderWindow(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "renderWindowForeground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "renderWindow(Lnet/minecraft/class_332;IIF)V",
                    "renderWindowForeground(Lnet/minecraft/class_332;IIF)V"
            },
            at = {@At("RETURN")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$afterRenderWindow(CallbackInfo ci) {
        TranslationManager.popVisible();
    }
}