package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.StringSplitter;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StringSplitter.class)
public class TextHandlerMixin {

    @Inject(
            method = {
                    "splitLines(Ljava/lang/String;ILnet/minecraft/network/chat/Style;ZLnet/minecraft/client/StringSplitter$LinePosConsumer;)V",
                    "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;Ljava/util/function/BiConsumer;)V"
            },
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$pushWrap(CallbackInfo ci) {
        TranslationManager.pushWrapping();
    }

    @Inject(
            method = {
                    "splitLines(Ljava/lang/String;ILnet/minecraft/network/chat/Style;ZLnet/minecraft/client/StringSplitter$LinePosConsumer;)V",
                    "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;Ljava/util/function/BiConsumer;)V"
            },
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$popWrap(CallbackInfo ci) {
        TranslationManager.popWrapping();
    }

    @Inject(
            method = {
                    "splitLines(Ljava/lang/String;ILnet/minecraft/network/chat/Style;)Ljava/util/List;",
                    "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;)Ljava/util/List;",
                    "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/FormattedText;)Ljava/util/List;"
            },
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$pushWrapReturn(CallbackInfoReturnable<?> cir) {
        TranslationManager.pushWrapping();
    }

    @Inject(
            method = {
                    "splitLines(Ljava/lang/String;ILnet/minecraft/network/chat/Style;)Ljava/util/List;",
                    "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;)Ljava/util/List;",
                    "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/FormattedText;)Ljava/util/List;"
            },
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$popWrapReturn(CallbackInfoReturnable<?> cir) {
        TranslationManager.popWrapping();
    }
}