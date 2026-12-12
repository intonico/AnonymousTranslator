// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/LdLibWidgetMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget"}, remap = false)
public class LdLibWidgetMixin {

    @Unique
    private int anonymoustranslator$skipDepth = 0;

    @Inject(
            method = {
                    "drawInBackground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "drawInForeground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "drawInBackground(Lnet/minecraft/class_332;IIF)V",
                    "drawInForeground(Lnet/minecraft/class_332;IIF)V"
            },
            at = {@At("HEAD")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$beforeDraw(CallbackInfo ci) {
        TranslationManager.pushSkipLiterals();
        this.anonymoustranslator$skipDepth++;
    }

    @Inject(
            method = {
                    "drawInBackground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "drawInForeground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "drawInBackground(Lnet/minecraft/class_332;IIF)V",
                    "drawInForeground(Lnet/minecraft/class_332;IIF)V"
            },
            at = {@At("RETURN")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$afterDraw(CallbackInfo ci) {
        if (this.anonymoustranslator$skipDepth > 0) {
            this.anonymoustranslator$skipDepth--;
            TranslationManager.popSkipLiterals();
        }
    }
}