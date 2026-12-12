// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/ReiTextFieldMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"me.shedaniel.rei.impl.client.gui.widget.basewidgets.TextFieldWidget"}, remap = false)
public class ReiTextFieldMixin {

    @Unique
    private int anonymoustranslator$skipDepth = 0;

    @Inject(
            method = {
                    "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "m_88315_(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "method_25394(Lnet/minecraft/class_332;IIF)V"
            },
            at = {@At("HEAD")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$beforeRender(CallbackInfo ci) {
        TranslationManager.pushSkipLiterals();
        this.anonymoustranslator$skipDepth++;
    }

    @Inject(
            method = {
                    "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "m_88315_(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "method_25394(Lnet/minecraft/class_332;IIF)V"
            },
            at = {@At("RETURN")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$afterRender(CallbackInfo ci) {
        if (this.anonymoustranslator$skipDepth > 0) {
            this.anonymoustranslator$skipDepth--;
            TranslationManager.popSkipLiterals();
        }
    }
}