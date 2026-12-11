package org.intonico.anonymoustranslator.mixin.client.compat;

import java.lang.reflect.Field;
import net.minecraft.network.chat.Component;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.ComponentTranslator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"dev.ftb.mods.ftblibrary.ui.TextField"}, remap = false)
public abstract class FtbTextFieldMixin {

    @ModifyVariable(
            method = {
                    "setText(Lnet/minecraft/network/chat/Component;)Ldev/ftb/mods/ftblibrary/ui/TextField;",
                    "setText(Lnet/minecraft/class_2561;)Ldev/ftb/mods/ftblibrary/ui/TextField;"
            },
            at = @At("HEAD"),
            argsOnly = true,
            remap = false,
            require = 0
    )
    private Component anonymoustranslator$translateComponentText(Component text) {
        anonymoustranslator$fitMaxWidth();
        return ComponentTranslator.translateComponent(text);
    }

    @Inject(
            method = {"reflow()Ldev/ftb/mods/ftblibrary/ui/TextField;"},
            at = {@At("HEAD")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$beforeWrap(CallbackInfoReturnable<?> cir) {
        anonymoustranslator$fitMaxWidth();
        TranslationManager.pushSkipLiterals();
    }

    @Inject(
            method = {"reflow()Ldev/ftb/mods/ftblibrary/ui/TextField;"},
            at = {@At("RETURN")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$afterWrap(CallbackInfoReturnable<?> cir) {
        TranslationManager.popSkipLiterals();
    }

    @ModifyVariable(
            method = {"setText(Ljava/lang/String;)Ldev/ftb/mods/ftblibrary/ui/TextField;"},
            at = @At("HEAD"),
            argsOnly = true,
            remap = false,
            require = 0
    )
    private String anonymoustranslator$setText(String text) {
        anonymoustranslator$fitMaxWidth();
        return TranslationManager.lookupFtbRawText(text);
    }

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
        TranslationManager.popSkipLiterals();
    }

    @Unique
    private void anonymoustranslator$fitMaxWidth() {
        int maxWidth = anonymoustranslator$intField("maxWidth");
        if (maxWidth <= 0) {
            return;
        }
        int parentWidth = anonymoustranslator$parentWidth();
        if (parentWidth < 80) {
            return;
        }
        int posX = Math.max(0, anonymoustranslator$intField("posX"));
        int available = parentWidth - posX - 8;
        if (available < 60) {
            return;
        }
        if (maxWidth > available) {
            anonymoustranslator$setInt("maxWidth", available);
        }
    }

    @Unique
    private int anonymoustranslator$parentWidth() {
        Object parent = anonymoustranslator$field("parent");
        if (parent == null) {
            return 0;
        }
        try {
            Field field = anonymoustranslator$findField(parent.getClass(), "width");
            return (field == null) ? 0 : field.getInt(parent);
        } catch (ReflectiveOperationException ignored) {
            return 0;
        }
    }

    @Unique
    private int anonymoustranslator$intField(String name) {
        try {
            Field field = anonymoustranslator$findField(getClass(), name);
            return (field == null) ? 0 : field.getInt(this);
        } catch (ReflectiveOperationException ignored) {
            return 0;
        }
    }

    @Unique
    private void anonymoustranslator$setInt(String name, int value) {
        try {
            Field field = anonymoustranslator$findField(getClass(), name);
            if (field != null) {
                field.setInt(this, value);
            }
        } catch (ReflectiveOperationException ignored) {}
    }

    @Unique
    private Object anonymoustranslator$field(String name) {
        try {
            Field field = anonymoustranslator$findField(getClass(), name);
            return (field == null) ? null : field.get(this);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    @Unique
    private static Field anonymoustranslator$findField(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null && current != Object.class) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }
}