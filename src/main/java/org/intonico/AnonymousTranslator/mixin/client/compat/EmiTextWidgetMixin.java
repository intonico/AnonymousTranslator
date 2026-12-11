package org.intonico.anonymoustranslator.mixin.client.compat;

import net.minecraft.util.FormattedCharSequence;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"dev.emi.emi.api.widget.TextWidget"}, remap = false)
public class EmiTextWidgetMixin {

    @Unique
    private int anonymoustranslator$generation = -1;

    @Unique
    private FormattedCharSequence anonymoustranslator$originalText;

    @Unique
    private FormattedCharSequence anonymoustranslator$lastAppliedText;

    @Mutable
    @Shadow
    @Final
    protected FormattedCharSequence text;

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
    private void anonymoustranslator$translate(CallbackInfo ci) {
        if (this.text == null) {
            return;
        }
        if (this.anonymoustranslator$originalText == null
                || (this.text != this.anonymoustranslator$originalText && this.text != this.anonymoustranslator$lastAppliedText)) {
            this.anonymoustranslator$originalText = this.text;
            this.anonymoustranslator$generation = -1;
        }

        int generation = TranslationManager.layoutGeneration();
        if (this.anonymoustranslator$generation == generation) {
            return;
        }
        this.anonymoustranslator$generation = generation;

        if (TranslationManager.isPeekingOriginal() || !TranslationManager.shouldTranslateLiterals()) {
            this.text = this.anonymoustranslator$originalText;
            this.anonymoustranslator$lastAppliedText = this.anonymoustranslator$originalText;
            return;
        }

        FormattedCharSequence translated = TranslationManager.translateFormattedCharSequence(this.anonymoustranslator$originalText);
        if (translated != null && translated != this.anonymoustranslator$originalText) {
            TextLayout.markPreserved(translated);
            this.text = translated;
            this.anonymoustranslator$lastAppliedText = translated;
        } else {
            this.text = this.anonymoustranslator$originalText;
            this.anonymoustranslator$lastAppliedText = this.anonymoustranslator$originalText;
        }
    }
}