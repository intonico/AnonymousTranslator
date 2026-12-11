package org.intonico.anonymoustranslator.mixin.client.compat;

import net.minecraft.network.chat.Style;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"vazkii.patchouli.common.book.Book"}, remap = false)
public class PatchouliBookMixin {

    @Inject(method = {"getFontStyle()Lnet/minecraft/class_2583;"}, at = {@At("HEAD")}, cancellable = true, remap = false, require = 0)
    private void anonymoustranslator$fontIntermediary(CallbackInfoReturnable<Object> cir) {
        anonymoustranslator$useDefaultFont(cir);
    }

    @Inject(method = {"getFontStyle()Lnet/minecraft/network/chat/Style;"}, at = {@At("HEAD")}, cancellable = true, remap = false, require = 0)
    private void anonymoustranslator$fontMojmap(CallbackInfoReturnable<Object> cir) {
        anonymoustranslator$useDefaultFont(cir);
    }

    @Unique
    private static void anonymoustranslator$useDefaultFont(CallbackInfoReturnable<Object> cir) {
        if (TranslationManager.shouldUseReadableBookFont()) {
            cir.setReturnValue(Style.EMPTY);
        }
    }
}