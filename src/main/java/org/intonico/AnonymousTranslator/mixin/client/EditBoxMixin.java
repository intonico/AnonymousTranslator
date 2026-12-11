package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EditBox.class)
public class EditBoxMixin {

    @Unique
    private int anonymoustranslator$skipDepth = 0;

    @Inject(method = "renderWidget(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("HEAD"), require = 0)
    private void anonymoustranslator$skipStart(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        TranslationManager.pushSkipLiterals();
        this.anonymoustranslator$skipDepth++;
    }

    @Inject(method = "renderWidget(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("RETURN"), require = 0)
    private void anonymoustranslator$skipEnd(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (this.anonymoustranslator$skipDepth > 0) {
            this.anonymoustranslator$skipDepth--;
            TranslationManager.popSkipLiterals();
        }
    }
}