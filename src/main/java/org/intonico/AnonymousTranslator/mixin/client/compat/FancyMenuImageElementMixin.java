package org.intonico.anonymoustranslator.mixin.client.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Field;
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
@Mixin(targets = {"de.keksuccino.fancymenu.customization.element.elements.image.ImageElement"}, remap = false)
public class FancyMenuImageElementMixin {

    @Inject(
            method = {
                    "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "m_88315_(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "method_25394(Lnet/minecraft/class_332;IIF)V"
            },
            at = {@At("HEAD")},
            cancellable = true,
            remap = false,
            require = 0
    )
    private void anonymoustranslator$replaceLabel(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        anonymoustranslator$tryReplaceLabel(graphics, ci);
    }

    @Inject(
            method = {
                    "renderInternal(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
                    "renderInternal(Lnet/minecraft/class_332;IIF)V"
            },
            at = {@At("HEAD")},
            cancellable = true,
            remap = false,
            require = 0
    )
    private void anonymoustranslator$replaceLabelInternal(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        anonymoustranslator$tryReplaceLabel(graphics, ci);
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
    private void anonymoustranslator$subtitle(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        anonymoustranslator$tryDrawSubtitle(graphics);
    }

    @Unique
    private void anonymoustranslator$tryReplaceLabel(GuiGraphics context, CallbackInfo ci) {
        String path = anonymoustranslator$path();
        if (!TextureLabelHelper.shouldReplaceTexture(path) || anonymoustranslator$isDecorativeAsset(path)) {
            return;
        }
        String original = TextureLabelHelper.labelFromPath(path);
        String translated = TextureLabelHelper.translateLabel(path);
        if (translated == null || original == null || original.length() < 3 || translated.equals(original)) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null) {
            return;
        }
        int w = anonymoustranslator$intMethod("getAbsoluteWidth");
        int h = anonymoustranslator$intMethod("getAbsoluteHeight");
        if (w <= 0 || h <= 0) {
            return;
        }
        int x = anonymoustranslator$intMethod("getAbsoluteX");
        int y = anonymoustranslator$intMethod("getAbsoluteY");

        TranslationManager.pushSkipLiterals();
        try {
            context.fill(x, y, x + w, y + h, -870704614);
            int textWidth = client.font.width(translated);
            int max = Math.max(8, w - 4);
            float scale = (textWidth > max && textWidth > 0) ? Math.max(0.7F, ((float) max / (float) textWidth)) : 1.0F;
            int textY = y + Math.max(1, (h - Math.round(9.0F * scale)) / 2);
            PoseStack matrices = context.pose();
            matrices.pushPose();
            matrices.translate(x + w / 2.0D, textY, 0.0D);
            matrices.scale(scale, scale, 1.0F);
            context.drawString(client.font, translated, -textWidth / 2, 0, -14336, false);
            matrices.popPose();
        } finally {
            TranslationManager.popSkipLiterals();
        }
        ci.cancel();
    }

    @Unique
    private void anonymoustranslator$tryDrawSubtitle(GuiGraphics context) {
        String path = anonymoustranslator$path();
        if (path == null || !path.replace('\\', '/').toLowerCase(Locale.ROOT).contains("/textures/text/")) {
            return;
        }
        String translated = TextureLabelHelper.translateLabel(path);
        String original = TextureLabelHelper.labelFromPath(path);
        if (translated == null || original == null || translated.equalsIgnoreCase(original)) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null) {
            return;
        }
        int x = anonymoustranslator$intMethod("getAbsoluteX");
        int y = anonymoustranslator$intMethod("getAbsoluteY");
        int w = anonymoustranslator$intMethod("getAbsoluteWidth");
        int h = anonymoustranslator$intMethod("getAbsoluteHeight");
        if (w <= 0 || h <= 0) {
            return;
        }
        TranslationManager.pushSkipLiterals();
        try {
            int textWidth = client.font.width(translated);
            context.drawString(client.font, translated, x + Math.max(0, (w - textWidth) / 2), y + h - 10, -14336, true);
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    @Unique
    private static boolean anonymoustranslator$isDecorativeAsset(String path) {
        String lower = path.replace('\\', '/').toLowerCase(Locale.ROOT);
        return lower.contains("_bg") || lower.contains("background")
                || lower.contains("frame") || lower.contains("border")
                || lower.contains("panel") || lower.contains("box")
                || lower.contains("slot") || lower.contains("icon");
    }

    @Unique
    private String anonymoustranslator$path() {
        Object texture = anonymoustranslator$invoke("getTextureResource");
        if (texture != null) {
            String fromTexture = anonymoustranslator$describe(texture);
            if (fromTexture != null && !fromTexture.isBlank()) {
                return fromTexture;
            }
        }
        Object supplier = anonymoustranslator$field("textureSupplier");
        if (supplier != null) {
            String fromSupplier = anonymoustranslator$describe(supplier);
            if (fromSupplier != null && !fromSupplier.isBlank()) {
                return fromSupplier;
            }
        }
        Object source = anonymoustranslator$field("source");
        return (source == null) ? "" : source.toString();
    }

    @Unique
    private String anonymoustranslator$describe(Object value) {
        if (value == null) {
            return "";
        }
        for (String name : new String[]{"getResourceLocation", "getLocation", "getSourceLocation", "getSource", "toString"}) {
            try {
                Object result = name.equals("toString")
                        ? value.toString()
                        : value.getClass().getMethod(name).invoke(value);
                if (result != null) {
                    String text = result.toString();
                    if (text.contains("label") || text.contains("textures/text") || text.contains(".png")) {
                        return text;
                    }
                }
            } catch (ReflectiveOperationException ignored) {}
        }
        return value.toString();
    }

    @Unique
    private Object anonymoustranslator$invoke(String name) {
        try {
            return getClass().getMethod(name).invoke(this);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    @Unique
    private Object anonymoustranslator$field(String name) {
        Class<?> type = getClass();
        while (type != null && type != Object.class) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(this);
            } catch (ReflectiveOperationException ignored) {
                type = type.getSuperclass();
            }
        }
        return null;
    }

    @Unique
    private int anonymoustranslator$intMethod(String name) {
        try {
            Object value = getClass().getMethod(name).invoke(this);
            if (value instanceof Number number) {
                return number.intValue();
            }
            return 0;
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }
}