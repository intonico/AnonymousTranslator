// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/TextHandlerMixin.java ---

package org.intonico.anonymoustranslator.mixin.client;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StringSplitter.class)
public class TextHandlerMixin {

    @Unique
    private static final ThreadLocal<Boolean> anonymoustranslator$inSplitHook = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Unique
    private static final ThreadLocal<Deque<Long>> anonymoustranslator$wrapPushStack = ThreadLocal.withInitial(ArrayDeque::new);

    @Inject(
            method = "splitLines(Ljava/lang/String;ILnet/minecraft/network/chat/Style;ZLnet/minecraft/client/StringSplitter$LinePosConsumer;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$pushWrapOffset(CallbackInfo ci) {
        anonymoustranslator$pushWrapBalanced(true);
    }

    @Inject(
            method = "splitLines(Ljava/lang/String;ILnet/minecraft/network/chat/Style;ZLnet/minecraft/client/StringSplitter$LinePosConsumer;)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$popWrapOffset(CallbackInfo ci) {
        anonymoustranslator$popWrapBalanced();
    }

    @Inject(
            method = "splitLines(Ljava/lang/String;ILnet/minecraft/network/chat/Style;)Ljava/util/List;",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void anonymoustranslator$splitStringList(
            String text, int maxWidth, Style style, CallbackInfoReturnable<List<FormattedText>> cir
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (text != null && maxWidth > 8 && mc != null && mc.isSameThread()
                && !Boolean.TRUE.equals(anonymoustranslator$inSplitHook.get())) {
            anonymoustranslator$inSplitHook.set(Boolean.TRUE);
            try {
                String target = text;
                if (!BilingualSearchManager.isIndexing() && TranslationManager.shouldTranslateLiterals()) {
                    TranslationManager.pushVisible();
                    try {
                        String translated = TranslationManager.lookupLiteral(text, true);
                        if (translated != null && !translated.equals(text)) {
                            target = translated;
                        }
                    } finally {
                        TranslationManager.popVisible();
                    }
                }
                Style safeStyle = (style == null) ? Style.EMPTY : style;
                Style readable = TranslationManager.readableStyle(safeStyle, target);
                if (TextLayout.containsThai(target)) {
                    List<FormattedText> thai = TextLayout.splitFormattedTextThai(Component.literal(target).setStyle(readable), readable, maxWidth);
                    if (thai != null && !thai.isEmpty()) {
                        anonymoustranslator$pushWrapBalanced(false);
                        cir.setReturnValue(thai);
                        return;
                    }
                } else if (!target.equals(text)) {
                    anonymoustranslator$pushWrapBalanced(false);
                    cir.setReturnValue(((StringSplitter) (Object) this).splitLines(target, maxWidth, readable));
                    return;
                }
            } finally {
                anonymoustranslator$inSplitHook.remove();
            }
        }
        anonymoustranslator$pushWrapBalanced(true);
    }

    @Inject(
            method = "splitLines(Ljava/lang/String;ILnet/minecraft/network/chat/Style;)Ljava/util/List;",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$popWrapStringList(CallbackInfoReturnable<List<FormattedText>> cir) {
        anonymoustranslator$popWrapBalanced();
    }

    @Inject(
            method = "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;)Ljava/util/List;",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void anonymoustranslator$splitFormattedList(
            FormattedText text, int maxWidth, Style style, CallbackInfoReturnable<List<FormattedText>> cir
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (text != null && maxWidth > 8 && mc != null && mc.isSameThread()
                && !Boolean.TRUE.equals(anonymoustranslator$inSplitHook.get())) {
            anonymoustranslator$inSplitHook.set(Boolean.TRUE);
            try {
                FormattedText target = anonymoustranslator$maybeTranslateFormatted(text);
                Style safeStyle = (style == null) ? Style.EMPTY : style;
                if (TextLayout.containsThai(anonymoustranslator$safePlain(target))) {
                    List<FormattedText> thai = TextLayout.splitFormattedTextThai(target, safeStyle, maxWidth);
                    if (thai != null && !thai.isEmpty()) {
                        anonymoustranslator$pushWrapBalanced(false);
                        cir.setReturnValue(thai);
                        return;
                    }
                } else if (target != text) {
                    anonymoustranslator$pushWrapBalanced(false);
                    cir.setReturnValue(((StringSplitter) (Object) this).splitLines(target, maxWidth, safeStyle));
                    return;
                }
            } finally {
                anonymoustranslator$inSplitHook.remove();
            }
        }
        anonymoustranslator$pushWrapBalanced(true);
    }

    @Inject(
            method = "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;)Ljava/util/List;",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$popWrapFormattedList(CallbackInfoReturnable<List<FormattedText>> cir) {
        anonymoustranslator$popWrapBalanced();
    }

    @Inject(
            method = "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;Ljava/util/function/BiConsumer;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void anonymoustranslator$splitFormattedConsumer(
            FormattedText text, int maxWidth, Style style, BiConsumer<FormattedText, Boolean> consumer, CallbackInfo ci
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (text != null && consumer != null && maxWidth > 8 && mc != null && mc.isSameThread()
                && !Boolean.TRUE.equals(anonymoustranslator$inSplitHook.get())) {
            anonymoustranslator$inSplitHook.set(Boolean.TRUE);
            try {
                FormattedText target = anonymoustranslator$maybeTranslateFormatted(text);
                Style safeStyle = (style == null) ? Style.EMPTY : style;
                if (TextLayout.containsThai(anonymoustranslator$safePlain(target))) {
                    List<FormattedText> thai = TextLayout.splitFormattedTextThai(target, safeStyle, maxWidth);
                    if (thai != null && !thai.isEmpty()) {
                        for (int i = 0; i < thai.size(); i++) {
                            consumer.accept(thai.get(i), i > 0);
                        }
                        anonymoustranslator$pushWrapBalanced(false);
                        ci.cancel();
                        return;
                    }
                } else if (target != text) {
                    ((StringSplitter) (Object) this).splitLines(target, maxWidth, safeStyle, consumer);
                    anonymoustranslator$pushWrapBalanced(false);
                    ci.cancel();
                    return;
                }
            } finally {
                anonymoustranslator$inSplitHook.remove();
            }
        }
        anonymoustranslator$pushWrapBalanced(true);
    }

    @Inject(
            method = "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;Ljava/util/function/BiConsumer;)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$popWrapFormattedConsumer(CallbackInfo ci) {
        anonymoustranslator$popWrapBalanced();
    }

    @Inject(
            method = "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/FormattedText;)Ljava/util/List;",
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$pushWrapPrefixList(CallbackInfoReturnable<List<FormattedText>> cir) {
        anonymoustranslator$pushWrapBalanced(true);
    }

    @Inject(
            method = "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/FormattedText;)Ljava/util/List;",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$popWrapPrefixList(CallbackInfoReturnable<List<FormattedText>> cir) {
        anonymoustranslator$popWrapBalanced();
    }

    @Unique
    private static FormattedText anonymoustranslator$maybeTranslateFormatted(FormattedText text) {
        if (text instanceof Component comp && TextLayout.isPreserved(comp)) {
            return text;
        }
        if (BilingualSearchManager.isIndexing() || !TranslationManager.shouldTranslateLiterals()) {
            return text;
        }
        TranslationManager.pushVisible();
        try {
            return TranslationManager.translatingVisitable(text);
        } finally {
            TranslationManager.popVisible();
        }
    }

    @Unique
    private static String anonymoustranslator$safePlain(FormattedText text) {
        TranslationManager.pushSkipLiterals();
        try {
            return text.getString();
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    @Unique
    private static void anonymoustranslator$pushWrapBalanced(boolean push) {
        Deque<Long> stack = anonymoustranslator$wrapPushStack.get();
        int epoch = TranslationManager.tickEpoch();
        if (!stack.isEmpty() && (int) (stack.peekFirst() >>> 1) != epoch) {
            stack.clear();
        }
        stack.push((((long) epoch) << 1) | (push ? 1L : 0L));
        if (push) {
            TranslationManager.pushWrapping();
        }
    }

    @Unique
    private static void anonymoustranslator$popWrapBalanced() {
        Deque<Long> stack = anonymoustranslator$wrapPushStack.get();
        if (!stack.isEmpty()) {
            long top = stack.pop();
            if ((top & 1L) != 0L) {
                TranslationManager.popWrapping();
            }
            if (stack.isEmpty()) {
                anonymoustranslator$wrapPushStack.remove();
            }
        }
    }
}