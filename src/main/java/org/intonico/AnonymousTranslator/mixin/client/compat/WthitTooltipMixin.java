// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/WthitTooltipMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"mcp.mobius.waila.gui.hud.TooltipRenderer"}, remap = false)
public class WthitTooltipMixin {

    @Unique
    private int anonymoustranslator$visibleDepth = 0;

    @Inject(
            method = {
                    "endBuild()V",
                    "draw(Lnet/minecraft/client/gui/GuiGraphics;)V",
                    "draw(Lnet/minecraft/class_332;)V",
                    "render(Lnet/minecraft/client/gui/GuiGraphics;)V",
                    "render(Lnet/minecraft/client/gui/GuiGraphics;F)V",
                    "render(Lnet/minecraft/class_332;)V",
                    "render(Lnet/minecraft/class_332;F)V"
            },
            at = {@At("HEAD")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$beforeWthit(CallbackInfo ci) {
        TranslationManager.pushVisible();
        this.anonymoustranslator$visibleDepth++;
    }

    @Inject(
            method = {
                    "endBuild()V",
                    "draw(Lnet/minecraft/client/gui/GuiGraphics;)V",
                    "draw(Lnet/minecraft/class_332;)V",
                    "render(Lnet/minecraft/client/gui/GuiGraphics;)V",
                    "render(Lnet/minecraft/client/gui/GuiGraphics;F)V",
                    "render(Lnet/minecraft/class_332;)V",
                    "render(Lnet/minecraft/class_332;F)V"
            },
            at = {@At("RETURN")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$afterWthit(CallbackInfo ci) {
        if (this.anonymoustranslator$visibleDepth > 0) {
            this.anonymoustranslator$visibleDepth--;
            TranslationManager.popVisible();
        }
    }
}