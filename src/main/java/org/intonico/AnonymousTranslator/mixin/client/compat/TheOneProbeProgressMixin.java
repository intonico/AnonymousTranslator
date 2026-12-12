// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/TheOneProbeProgressMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"mcjty.theoneprobe.apiimpl.elements.ElementProgress"}, remap = false)
public class TheOneProbeProgressMixin {

    @Inject(
            method = {
                    "render(Lnet/minecraft/client/gui/GuiGraphics;II)V",
                    "render(Lnet/minecraft/class_332;II)V"
            },
            at = {@At("HEAD")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$beforeRender(CallbackInfo ci) {
        TranslationManager.pushVisible();
    }

    @Inject(
            method = {
                    "render(Lnet/minecraft/client/gui/GuiGraphics;II)V",
                    "render(Lnet/minecraft/class_332;II)V"
            },
            at = {@At("RETURN")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$afterRender(CallbackInfo ci) {
        TranslationManager.popVisible();
    }
}