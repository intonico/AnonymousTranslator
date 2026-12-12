// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/FancyMenuTextElementMixin.java ---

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
                "de.keksuccino.fancymenu.customization.element.elements.text.v2.TextElement",
                "de.keksuccino.fancymenu.customization.element.elements.text.v2.TextElement$MarkdownRendererEntry"
        },
        remap = false
)
public class FancyMenuTextElementMixin {

    @Unique
    private int anonymoustranslator$visibleDepth = 0;

    @Inject(
            method = {
                    "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "m_88315_(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "method_25394(Lnet/minecraft/class_332;IIF)V",
                    "renderEntry(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "renderEntry(Lnet/minecraft/class_332;IIF)V"
            },
            at = {@At("HEAD")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$beforeRender(CallbackInfo ci) {
        TranslationManager.pushVisible();
        this.anonymoustranslator$visibleDepth++;
    }

    @Inject(
            method = {
                    "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "m_88315_(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "method_25394(Lnet/minecraft/class_332;IIF)V",
                    "renderEntry(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "renderEntry(Lnet/minecraft/class_332;IIF)V"
            },
            at = {@At("RETURN")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$afterRender(CallbackInfo ci) {
        if (this.anonymoustranslator$visibleDepth > 0) {
            this.anonymoustranslator$visibleDepth--;
            TranslationManager.popVisible();
        }
    }
}