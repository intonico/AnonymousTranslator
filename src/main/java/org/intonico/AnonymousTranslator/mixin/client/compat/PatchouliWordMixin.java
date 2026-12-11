package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = {"vazkii.patchouli.client.book.text.Word"}, remap = false)
public class PatchouliWordMixin {

    @ModifyVariable(
            method = {"render(Lnet/minecraft/class_332;Lnet/minecraft/class_327;Lnet/minecraft/class_2583;II)V"},
            at = @At("HEAD"),
            argsOnly = true,
            index = 3,
            remap = false,
            require = 0
    )
    private Object anonymoustranslator$styleIntermediary(@Coerce Object style) {
        return TranslationManager.readableBookFontStyle(style);
    }

    @ModifyVariable(
            method = {"render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Style;II)V"},
            at = @At("HEAD"),
            argsOnly = true,
            index = 3,
            remap = false,
            require = 0
    )
    private Object anonymoustranslator$styleMojmap(@Coerce Object style) {
        return TranslationManager.readableBookFontStyle(style);
    }
}