package org.intonico.anonymoustranslator.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.ComponentTranslator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(AbstractContainerScreen.class)
public class HandledScreenMixin {

    @Shadow
    protected int imageWidth;

    @Redirect(
            method = "renderLabels(Lnet/minecraft/client/gui/GuiGraphics;II)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I",
                    ordinal = 0
            ),
            require = 0
    )
    private int anonymoustranslator$fitTitle(GuiGraphics context, Font font, Component text, int x, int y, int color, boolean shadow) {
        Component translated = ComponentTranslator.translateComponent(text);
        int width = font.width((FormattedText) translated);
        int containerW = (this.imageWidth > 0) ? this.imageWidth : 176;

        int drawX = x;
        String enTitle = anonymoustranslator$resolveEnglishTitle(text, translated);
        if (enTitle != null && !enTitle.isBlank()) {
            TranslationManager.pushSkipLiterals();
            int enWidth;
            try {
                enWidth = font.width(enTitle);
            } finally {
                TranslationManager.popSkipLiterals();
            }
            int expectedCenteredX = (containerW - enWidth) / 2;
            if (Math.abs(x - expectedCenteredX) <= 2) {
                drawX = Math.max(8, (containerW - width) / 2);
            }
        }

        int max = Math.max(64, containerW - Math.max(0, drawX) - 8);
        if (width <= max || width <= 0) {
            return context.drawString(font, translated, drawX, y, color, shadow);
        }
        float scale = Math.max(0.7F, (float) max / (float) width);
        float yOffset = (1.0F - scale) * 4.0F;
        PoseStack matrices = context.pose();
        matrices.pushPose();
        matrices.translate((float) drawX, (float) y + yOffset, 0.0F);
        matrices.scale(scale, scale, 1.0F);
        int result = context.drawString(font, translated, 0, 0, color, shadow);
        matrices.popPose();
        return result;
    }

    @Unique
    private static String anonymoustranslator$resolveEnglishTitle(Component original, Component translated) {
        if (original != null && original.getContents() instanceof TranslatableContents tc && tc.getArgs().length == 0) {
            String en = TranslationManager.getEnglishTranslation(tc.getKey());
            if (en != null && !en.isBlank()) {
                return en;
            }
        }
        if (translated != null) {
            TranslationManager.pushSkipLiterals();
            try {
                String plain = translated.getString();
                String rev = TranslationManager.lookupEnglishForTranslated(plain);
                if (rev != null && !rev.isBlank()) {
                    return rev;
                }
            } finally {
                TranslationManager.popSkipLiterals();
            }
        }
        return null;
    }
}