package org.intonico.anonymoustranslator.mixin.client.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.TextureLabelHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"dev.ftb.mods.ftblibrary.icon.ImageIcon"}, remap = false)
public class FtbImageIconMixin {

    @Inject(
            method = {
                    "draw(Lnet/minecraft/client/gui/GuiGraphics;IIII)V",
                    "draw(Lnet/minecraft/class_332;IIII)V"
            },
            at = {@At("RETURN")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$overlay(GuiGraphics graphics, int x, int y, int w, int h, CallbackInfo ci) {
        String path = anonymoustranslator$path();
        if (path == null || !path.replace('\\', '/').toLowerCase(Locale.ROOT).contains("/textures/text/")) {
            return;
        }
        String original = TextureLabelHelper.labelFromPath(path);
        String translated = TextureLabelHelper.translateLabel(path);
        if (original == null || translated == null || translated.equalsIgnoreCase(original)) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null) {
            return;
        }
        TranslationManager.pushSkipLiterals();
        try {
            int textWidth = client.font.width(translated);
            if (w > 4 && textWidth > w && textWidth > 0) {
                float scale = Math.max(0.65F, (float) (w - 2) / (float) textWidth);
                PoseStack pose = graphics.pose();
                pose.pushPose();
                pose.translate(x + w / 2.0D, y + Math.max(0, h - Math.round(10.0F * scale)), 0.0D);
                pose.scale(scale, scale, 1.0F);
                graphics.drawString(client.font, translated, -textWidth / 2, 0, -1, true);
                pose.popPose();
            } else {
                graphics.drawString(client.font, translated, x + Math.max(0, (w - textWidth) / 2), y + Math.max(0, h - 10), -1, true);
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    @Unique
    private String anonymoustranslator$path() {
        try {
            Method method = getClass().getMethod("getResourceLocation");
            Object id = method.invoke(this);
            if (id != null) {
                return id.toString();
            }
        } catch (ReflectiveOperationException ignored) {}

        try {
            Field field = getClass().getField("texture");
            Object value = field.get(this);
            return (value == null) ? "" : value.toString();
        } catch (ReflectiveOperationException ignored) {
            return "";
        }
    }
}