package org.intonico.anonymoustranslator.mixin.client.compat;

import net.minecraft.network.chat.FormattedText;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"dev.ftb.mods.ftblibrary.ui.Theme"}, remap = false)
public class FtbThemeMixin {

    @ModifyVariable(method = {"getStringWidth(Ljava/lang/String;)I"}, at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private String anonymoustranslator$widthString(String text) {
        return TranslationManager.applyCachedTranslation(text);
    }

    @Inject(
            method = {
                    "drawString(Lnet/minecraft/client/gui/GuiGraphics;Ljava/lang/String;IIILdev/ftb/mods/ftblibrary/icon/Color4I;I)I",
                    "drawString(Lnet/minecraft/client/gui/GuiGraphics;Ljava/lang/String;IIII)I",
                    "drawString(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/network/chat/FormattedText;IILdev/ftb/mods/ftblibrary/icon/Color4I;I)I",
                    "drawString(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/network/chat/FormattedText;III)I",
                    "drawString(Lnet/minecraft/class_332;Ljava/lang/String;IIILdev/ftb/mods/ftblibrary/icon/Color4I;I)I",
                    "drawString(Lnet/minecraft/class_332;Ljava/lang/String;IIII)I",
                    "drawString(Lnet/minecraft/class_332;Lnet/minecraft/class_5348;IILdev/ftb/mods/ftblibrary/icon/Color4I;I)I",
                    "drawString(Lnet/minecraft/class_332;Lnet/minecraft/class_5348;III)I"
            },
            at = {@At("HEAD")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$beforeDrawString(CallbackInfoReturnable<Integer> cir) {
        TranslationManager.pushVisible();
    }

    @Inject(
            method = {
                    "drawString(Lnet/minecraft/client/gui/GuiGraphics;Ljava/lang/String;IIILdev/ftb/mods/ftblibrary/icon/Color4I;I)I",
                    "drawString(Lnet/minecraft/client/gui/GuiGraphics;Ljava/lang/String;IIII)I",
                    "drawString(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/network/chat/FormattedText;IILdev/ftb/mods/ftblibrary/icon/Color4I;I)I",
                    "drawString(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/network/chat/FormattedText;III)I",
                    "drawString(Lnet/minecraft/class_332;Ljava/lang/String;IIILdev/ftb/mods/ftblibrary/icon/Color4I;I)I",
                    "drawString(Lnet/minecraft/class_332;Ljava/lang/String;IIII)I",
                    "drawString(Lnet/minecraft/class_332;Lnet/minecraft/class_5348;IILdev/ftb/mods/ftblibrary/icon/Color4I;I)I",
                    "drawString(Lnet/minecraft/class_332;Lnet/minecraft/class_5348;III)I"
            },
            at = {@At("RETURN")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$afterDrawString(CallbackInfoReturnable<Integer> cir) {
        TranslationManager.popVisible();
    }

    @ModifyVariable(
            method = {
                    "drawString(Lnet/minecraft/client/gui/GuiGraphics;Ljava/lang/String;IIILdev/ftb/mods/ftblibrary/icon/Color4I;I)I",
                    "drawString(Lnet/minecraft/client/gui/GuiGraphics;Ljava/lang/String;IIII)I",
                    "drawString(Lnet/minecraft/class_332;Ljava/lang/String;IIILdev/ftb/mods/ftblibrary/icon/Color4I;I)I",
                    "drawString(Lnet/minecraft/class_332;Ljava/lang/String;IIII)I"
            },
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            remap = false,
            require = 0
    )
    private String anonymoustranslator$drawString(String text) {
        TranslationManager.pushVisible();
        try {
            return TranslationManager.lookupDrawnLiteral(text);
        } finally {
            TranslationManager.popVisible();
        }
    }

    @ModifyVariable(
            method = {
                    "drawString(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/network/chat/FormattedText;IILdev/ftb/mods/ftblibrary/icon/Color4I;I)I",
                    "drawString(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/network/chat/FormattedText;III)I",
                    "drawString(Lnet/minecraft/class_332;Lnet/minecraft/class_5348;IILdev/ftb/mods/ftblibrary/icon/Color4I;I)I",
                    "drawString(Lnet/minecraft/class_332;Lnet/minecraft/class_5348;III)I"
            },
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            remap = false,
            require = 0
    )
    private FormattedText anonymoustranslator$drawFormatted(FormattedText text) {
        TranslationManager.pushVisible();
        try {
            return TranslationManager.translatingVisitable(text);
        } finally {
            TranslationManager.popVisible();
        }
    }
}