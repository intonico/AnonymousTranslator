// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/CreateGoggleOverlayMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
        targets = {
                "com.simibubi.create.content.equipment.goggles.GoggleOverlayRenderer",
                "com.simibubi.create.content.equipment.blueprint.BlueprintOverlayRenderer"
        },
        remap = false
)
public class CreateGoggleOverlayMixin {

    @Unique
    private static final ThreadLocal<Integer> anonymoustranslator$depth = ThreadLocal.withInitial(() -> 0);

    @Inject(
            method = {
                    "renderOverlay(Lnet/minecraftforge/client/gui/overlay/ForgeGui;Lnet/minecraft/client/gui/GuiGraphics;FII)V",
                    "renderOverlay(Lcom/mojang/blaze3d/vertex/PoseStack;FII)V"
            },
            at = {@At("HEAD")},
            remap = false,
            require = 0
    )
    private static void anonymoustranslator$beforeRenderOverlay(CallbackInfo ci) {
        TranslationManager.pushVisible();
        anonymoustranslator$depth.set(anonymoustranslator$depth.get() + 1);
    }

    @Inject(
            method = {
                    "renderOverlay(Lnet/minecraftforge/client/gui/overlay/ForgeGui;Lnet/minecraft/client/gui/GuiGraphics;FII)V",
                    "renderOverlay(Lcom/mojang/blaze3d/vertex/PoseStack;FII)V"
            },
            at = {@At("RETURN")},
            remap = false,
            require = 0
    )
    private static void anonymoustranslator$afterRenderOverlay(CallbackInfo ci) {
        int d = anonymoustranslator$depth.get();
        if (d > 0) {
            if (d == 1) {
                anonymoustranslator$depth.remove();
            } else {
                anonymoustranslator$depth.set(d - 1);
            }
            TranslationManager.popVisible();
        }
    }
}