package org.intonico.anonymoustranslator.mixin.client.compat;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = {"dev.shadowsoffire.attributeslib.client.AttributesGui"}, remap = false)
public class AttributesGuiMixin {

    @Redirect(
            method = {
                    "renderEntry(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/ai/attributes/AttributeInstance;IIII)V",
                    "renderEntry(Lnet/minecraft/class_332;Lnet/minecraft/class_1324;IIII)V"
            },
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Font;split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;",
                    remap = true
            ),
            remap = false,
            require = 0
    )
    private List<FormattedCharSequence> anonymoustranslator$capAttributeLines(Font font, FormattedText text, int width) {
        int effectiveWidth = Math.max(width, 66);
        List<FormattedCharSequence> lines = font.split(text, effectiveWidth);
        if (lines.size() <= 2) {
            return lines;
        }
        FormattedCharSequence secondWithEllipsis = FormattedCharSequence.composite(
                lines.get(1),
                Component.literal("…").withStyle(Style.EMPTY).getVisualOrderText()
        );
        return List.of(lines.get(0), secondWithEllipsis);
    }
}