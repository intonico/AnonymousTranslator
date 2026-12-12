// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/AbstractButtonMixin.java ---

package org.intonico.anonymoustranslator.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.ComponentTranslator;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractWidget.class)
public abstract class AbstractButtonMixin {

    @Unique
    private static final float ANONYMOUSTRANSLATOR_MIN_BUTTON_SCALE = 0.72F;

    @Unique
    private static final ThreadLocal<Boolean> anonymoustranslator$inScrollingString = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Shadow
    protected static void renderScrollingString(
            GuiGraphics guiGraphics, Font font, Component text, int minX, int minY, int maxX, int maxY, int color
    ) {}

    @Inject(
            method = "renderScrollingString(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIII)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private static void anonymoustranslator$fitButtonText(
            GuiGraphics graphics, Font font, Component text, int minX, int minY, int maxX, int maxY, int color, CallbackInfo ci
    ) {
        if (text == null || font == null || !AnonymousTranslatorConfig.get().enabled
                || Boolean.TRUE.equals(anonymoustranslator$inScrollingString.get())) {
            return;
        }

        TranslationManager.pushVisible();
        try {
            Component translated = (!TextLayout.isPreserved(text) && TranslationManager.shouldTranslateLiterals())
                    ? ComponentTranslator.translateComponent(text)
                    : text;

            int avail = maxX - minX;
            int width = font.width((FormattedText) translated);
            if (avail < 20 || width <= 0) {
                return;
            }

            if (width <= avail) {
                if (translated != text) {
                    int y = (minY + maxY - 9) / 2 + 1;
                    graphics.drawCenteredString(font, translated, (minX + maxX) / 2, y, color);
                    ci.cancel();
                }
                return;
            }

            float scale = (float) avail / (float) width;
            if (scale >= ANONYMOUSTRANSLATOR_MIN_BUTTON_SCALE) {
                float centerX = (minX + maxX) / 2.0F;
                float centerY = (minY + maxY) / 2.0F;
                PoseStack pose = graphics.pose();
                pose.pushPose();
                pose.translate(centerX, centerY, 0.0F);
                pose.scale(scale, scale, 1.0F);
                graphics.drawCenteredString(font, translated, 0, -4, color);
                pose.popPose();
                ci.cancel();
                return;
            }

            if (translated != text) {
                anonymoustranslator$inScrollingString.set(Boolean.TRUE);
                try {
                    renderScrollingString(graphics, font, translated, minX, minY, maxX, maxY, color);
                } finally {
                    anonymoustranslator$inScrollingString.remove();
                }
                ci.cancel();
            }
        } finally {
            TranslationManager.popVisible();
        }
    }
}