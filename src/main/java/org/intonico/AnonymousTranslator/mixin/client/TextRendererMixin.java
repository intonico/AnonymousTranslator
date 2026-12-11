package org.intonico.anonymoustranslator.mixin.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.intonico.anonymoustranslator.client.ComponentTranslator;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Font.class)
public abstract class TextRendererMixin {

    @Unique
    private static final String ANONYMOUSTRANSLATOR_TAG_PREFIX = "§x§4§1§5§4§0§";

    @Unique
    private static final String ANONYMOUSTRANSLATOR_TAG_HEADER = "§x§4§1§5§4";

    @Unique
    private static final ThreadLocal<Boolean> anonymoustranslator$inThaiSplit = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Inject(method = "renderText(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)F", at = @At("HEAD"))
    private void anonymoustranslator$pushVisibleString(CallbackInfoReturnable<Float> cir) {
        TranslationManager.pushVisible();
    }

    @Inject(method = "renderText(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)F", at = @At("RETURN"))
    private void anonymoustranslator$popVisibleString(CallbackInfoReturnable<Float> cir) {
        TranslationManager.popVisible();
    }

    @Inject(method = "renderText(Lnet/minecraft/util/FormattedCharSequence;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)F", at = @At("HEAD"))
    private void anonymoustranslator$pushVisibleOrdered(CallbackInfoReturnable<Float> cir) {
        TranslationManager.pushVisible();
    }

    @Inject(method = "renderText(Lnet/minecraft/util/FormattedCharSequence;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)F", at = @At("RETURN"))
    private void anonymoustranslator$popVisibleOrdered(CallbackInfoReturnable<Float> cir) {
        TranslationManager.popVisible();
    }

    @Inject(
            method = "drawInBatch8xOutline(Lnet/minecraft/util/FormattedCharSequence;FFIILorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$pushVisibleOutline(CallbackInfo ci) {
        TranslationManager.pushVisible();
    }

    @Inject(
            method = "drawInBatch8xOutline(Lnet/minecraft/util/FormattedCharSequence;FFIILorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$popVisibleOutline(CallbackInfo ci) {
        TranslationManager.popVisible();
    }

    @ModifyVariable(method = "renderText(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)F", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private String anonymoustranslator$drawString(String text) {
        return TranslationManager.lookupDrawnLiteral(text);
    }

    @ModifyVariable(method = "renderText(Lnet/minecraft/util/FormattedCharSequence;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)F", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private FormattedCharSequence anonymoustranslator$drawOrdered(FormattedCharSequence text) {
        return TranslationManager.translateFormattedCharSequence(text);
    }

    @ModifyVariable(
            method = "drawInBatch8xOutline(Lnet/minecraft/util/FormattedCharSequence;FFIILorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            require = 0
    )
    private FormattedCharSequence anonymoustranslator$drawOutlineOrdered(FormattedCharSequence text) {
        return TranslationManager.translateFormattedCharSequence(text);
    }

    @ModifyVariable(method = "width(Ljava/lang/String;)I", at = @At("HEAD"), argsOnly = true)
    private String anonymoustranslator$widthString(String text) {
        return TranslationManager.applyCachedTranslation(text);
    }

    @ModifyVariable(method = "width(Lnet/minecraft/network/chat/FormattedText;)I", at = @At("HEAD"), argsOnly = true, require = 0)
    private FormattedText anonymoustranslator$widthFormattedText(FormattedText text) {
        return anonymoustranslator$cachedVisitable(text);
    }

    @ModifyVariable(method = "width(Lnet/minecraft/util/FormattedCharSequence;)I", at = @At("HEAD"), argsOnly = true, require = 0)
    private FormattedCharSequence anonymoustranslator$widthOrdered(FormattedCharSequence text) {
        return anonymoustranslator$cachedOrdered((Font) (Object) this, text);
    }

    @ModifyVariable(method = "split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;", at = @At("HEAD"), argsOnly = true)
    private FormattedText anonymoustranslator$split(FormattedText text) {
        boolean pushVis = !BilingualSearchManager.isIndexing();
        if (pushVis) {
            TranslationManager.pushVisible();
        }
        try {
            return TranslationManager.translatingVisitable(text);
        } finally {
            if (pushVis) {
                TranslationManager.popVisible();
            }
        }
    }

    @Inject(
            method = "split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void anonymoustranslator$splitThai(FormattedText text, int maxWidth, CallbackInfoReturnable<List<FormattedCharSequence>> cir) {
        if (text == null || maxWidth <= 8 || Boolean.TRUE.equals(anonymoustranslator$inThaiSplit.get())) {
            return;
        }
        anonymoustranslator$inThaiSplit.set(Boolean.TRUE);
        try {
            List<FormattedCharSequence> thaiLines = TextLayout.splitComponentThai(text, (Font) (Object) this, maxWidth);
            if (thaiLines != null && !thaiLines.isEmpty()) {
                cir.setReturnValue(thaiLines);
            }
        } finally {
            anonymoustranslator$inThaiSplit.remove();
        }
    }

    @Inject(
            method = "split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$markWrappedSplitFragments(
            FormattedText text, int maxWidth, CallbackInfoReturnable<List<FormattedCharSequence>> cir
    ) {
        List<FormattedCharSequence> lines = cir.getReturnValue();
        if (lines != null && lines.size() > 1) {
            for (FormattedCharSequence seq : lines) {
                TextLayout.markPreserved(seq);
            }
        }
    }

    @Unique
    private static FormattedText anonymoustranslator$cachedVisitable(FormattedText text) {
        if (text == null || text instanceof Component || !TranslationManager.shouldTranslateLiterals()) {
            return text;
        }
        TranslationManager.pushSkipLiterals();
        String full;
        try {
            full = text.getString();
        } finally {
            TranslationManager.popSkipLiterals();
        }
        if (full.length() < 2) {
            return text;
        }
        String cached = TranslationManager.applyCachedTranslation(full);
        if (cached.equals(full)) {
            return text;
        }
        Style[] style = { Style.EMPTY };
        TranslationManager.pushSkipLiterals();
        try {
            text.visit((s, ignored) -> {
                style[0] = s;
                return Optional.empty();
            }, Style.EMPTY);
        } finally {
            TranslationManager.popSkipLiterals();
        }
        final Style readable = TranslationManager.readableStyle(style[0], cached);
        return new FormattedText() {
            @Override
            public <T> Optional<T> visit(FormattedText.ContentConsumer<T> visitor) {
                return visitor.accept(cached);
            }

            @Override
            public <T> Optional<T> visit(FormattedText.StyledContentConsumer<T> visitor, Style base) {
                return visitor.accept(readable, cached);
            }
        };
    }

    @Unique
    private static FormattedCharSequence anonymoustranslator$cachedOrdered(Font font, FormattedCharSequence text) {
        if (text == null || !TranslationManager.shouldTranslateLiterals() || TextLayout.isPreserved(text)) {
            return text;
        }
        StringBuilder builder = new StringBuilder();
        List<String> runs = new ArrayList<>();
        StringBuilder currentRun = new StringBuilder();
        Style[] firstStyle = { Style.EMPTY };
        Style[] lastStyle = { null };
        boolean[] hasIcon = { false };

        text.accept((index, current, codePoint) -> {
            Style safe = (current == null) ? Style.EMPTY : current;
            if (builder.length() == 0) {
                firstStyle[0] = safe;
                lastStyle[0] = safe;
            } else if (!Objects.equals(lastStyle[0], safe)) {
                runs.add(currentRun.toString());
                currentRun.setLength(0);
                lastStyle[0] = safe;
            }
            if (TranslationManager.isIconFont(safe.getFont())
                    || (codePoint >= 0xE000 && codePoint <= 0xF8FF)
                    || (codePoint >= 0xF0000 && codePoint <= 0xFFFFD)
                    || (codePoint >= 0x100000 && codePoint <= 0x10FFFD)) {
                hasIcon[0] = true;
            }
            builder.appendCodePoint(codePoint);
            currentRun.appendCodePoint(codePoint);
            return true;
        });

        if (currentRun.length() > 0) {
            runs.add(currentRun.toString());
        }

        if (hasIcon[0] || builder.length() < 2) {
            return text;
        }

        String original = builder.toString();
        String resolved = null;

        if (runs.size() <= 1) {
            String cached = TranslationManager.applyCachedTranslation(original);
            if (!cached.equals(original)) {
                resolved = cached;
            }
        } else {
            String manual = TranslationManager.getManualOverrideValue(original);
            if (manual != null && !manual.equals(original)) {
                resolved = manual;
            } else if (runs.size() <= 16
                    && !original.contains(ANONYMOUSTRANSLATOR_TAG_HEADER)
                    && !original.contains("§x§7§C§A§F")) {
                StringBuilder tagged = new StringBuilder(original.length() + runs.size() * 16);
                for (int i = 0; i < runs.size(); i++) {
                    tagged.append(ANONYMOUSTRANSLATOR_TAG_PREFIX).append(Character.toUpperCase(Character.forDigit(i, 16)));
                    tagged.append(runs.get(i));
                }
                String taggedStr = tagged.toString();
                String hit = TranslationManager.applyCachedTranslation(taggedStr);
                if (!hit.equals(taggedStr)) {
                    String stripped = ComponentTranslator.stripSpanTags(hit);
                    if (stripped != null && !stripped.isBlank() && !stripped.equals(original)) {
                        resolved = stripped;
                    }
                }
            }
        }

        if (resolved == null || resolved.equals(original)) {
            return text;
        }

        TranslationManager.pushSkipLiterals();
        boolean overflows;
        try {
            int origW = font.width(original);
            int transW = font.width(resolved);
            overflows = (transW > origW * 3.0F + 64.0F);
        } finally {
            TranslationManager.popSkipLiterals();
        }
        if (overflows) {
            return text;
        }

        return Component.literal(resolved)
                .setStyle(TranslationManager.readableStyle(firstStyle[0], resolved))
                .getVisualOrderText();
    }
}