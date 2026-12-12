// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/AdvancementToastMixin.java ---

package org.intonico.anonymoustranslator.mixin.client;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(AdvancementToast.class)
public class AdvancementToastMixin {

    @Redirect(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/components/toasts/ToastComponent;J)Lnet/minecraft/client/gui/components/toasts/Toast$Visibility;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Font;split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;"
            ),
            require = 0
    )
    private List<FormattedCharSequence> anonymoustranslator$capToastLines(Font font, FormattedText text, int width) {
        List<FormattedCharSequence> lines = font.split(text, width);
        if (!AnonymousTranslatorConfig.get().enabled || lines.size() <= 2) {
            return lines;
        }
        FormattedCharSequence secondWithEllipsis = FormattedCharSequence.composite(
                lines.get(1),
                Component.literal("…").withStyle(Style.EMPTY).getVisualOrderText()
        );
        return List.of(lines.get(0), secondWithEllipsis);
    }
}