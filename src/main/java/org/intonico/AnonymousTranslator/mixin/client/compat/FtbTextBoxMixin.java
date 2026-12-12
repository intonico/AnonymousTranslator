// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/FtbTextBoxMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"dev.ftb.mods.ftblibrary.ui.TextBox"}, remap = false)
public class FtbTextBoxMixin {

    @Unique
    private int anonymoustranslator$skipDepth = 0;

    @Inject(
            method = {
                    "draw(Lnet/minecraft/client/gui/GuiGraphics;Ldev/ftb/mods/ftblibrary/ui/Theme;IIII)V",
                    "draw(Lnet/minecraft/class_332;Ldev/ftb/mods/ftblibrary/ui/Theme;IIII)V"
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
                    "draw(Lnet/minecraft/client/gui/GuiGraphics;Ldev/ftb/mods/ftblibrary/ui/Theme;IIII)V",
                    "draw(Lnet/minecraft/class_332;Ldev/ftb/mods/ftblibrary/ui/Theme;IIII)V"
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