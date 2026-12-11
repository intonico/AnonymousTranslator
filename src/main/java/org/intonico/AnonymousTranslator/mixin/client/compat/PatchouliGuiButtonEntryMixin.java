package org.intonico.anonymoustranslator.mixin.client.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = {"vazkii.patchouli.client.book.gui.button.GuiButtonEntry"}, remap = false)
public class PatchouliGuiButtonEntryMixin {

    @Redirect(
            method = {"m_87963_(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", "renderWidget(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I", remap = true),
            remap = false,
            require = 0
    )
    private int anonymoustranslator$fitName(GuiGraphics graphics, Font font, Component text, int x, int y, int color, boolean shadow) {
        int max = Math.max(48, ((AbstractWidget) (Object) this).getWidth() - 24);
        int width = font.width((FormattedText) text);
        if (width <= max || width <= 0) {
            return graphics.drawString(font, text, x, y, color, shadow);
        }

        float scale = Math.max(0.7F, (float) max / (float) width);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate((float) x, (float) y, 0.0F);
        pose.scale(scale, scale, 1.0F);
        int result = graphics.drawString(font, text, 0, 0, color, shadow);
        pose.popPose();
        return result;
    }
}