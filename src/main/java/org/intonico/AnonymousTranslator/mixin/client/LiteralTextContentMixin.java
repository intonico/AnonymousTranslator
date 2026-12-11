package org.intonico.anonymoustranslator.mixin.client;

import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.LiteralContents;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LiteralContents.class)
public abstract class LiteralTextContentMixin {

    @Inject(
            method = "visit(Lnet/minecraft/network/chat/FormattedText$ContentConsumer;)Ljava/util/Optional;",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private <T> void anonymoustranslator$visit(FormattedText.ContentConsumer<T> visitor, CallbackInfoReturnable<Optional<T>> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread()) {
            return;
        }
        if (BilingualSearchManager.isIndexing() && !AnonymousTranslatorConfig.get().translateWhileIndexing) {
            return;
        }
        String original = ((LiteralContents) (Object) this).text();
        String translated = TranslationManager.lookupLiteral(original, false);
        if (translated != null && !translated.equals(original)) {
            cir.setReturnValue(visitor.accept(translated));
        }
    }

    @Inject(
            method = "visit(Lnet/minecraft/network/chat/FormattedText$StyledContentConsumer;Lnet/minecraft/network/chat/Style;)Ljava/util/Optional;",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private <T> void anonymoustranslator$visitStyled(
            FormattedText.StyledContentConsumer<T> visitor, Style style, CallbackInfoReturnable<Optional<T>> cir
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread()) {
            return;
        }
        if (BilingualSearchManager.isIndexing() && !AnonymousTranslatorConfig.get().translateWhileIndexing) {
            return;
        }
        String original = ((LiteralContents) (Object) this).text();
        String translated = TranslationManager.lookupLiteral(original, false);
        if (translated != null && !translated.equals(original)) {
            cir.setReturnValue(visitor.accept(TranslationManager.readableStyle(style, translated), translated));
        }
    }
}