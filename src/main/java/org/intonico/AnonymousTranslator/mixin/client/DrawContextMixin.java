package org.intonico.anonymoustranslator.mixin.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.intonico.anonymoustranslator.ModFilterManager;
import org.intonico.anonymoustranslator.MultiplayerGuard;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.intonico.anonymoustranslator.client.LiveEditorManager;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GuiGraphics.class)
public abstract class DrawContextMixin {

    @Unique
    private static final ThreadLocal<Deque<Long>> anonymoustranslator$ignoredTooltipStack =
            ThreadLocal.withInitial(ArrayDeque::new);

    @Unique
    private static final ThreadLocal<long[]> anonymoustranslator$tooltipDepthState =
            ThreadLocal.withInitial(() -> new long[]{ -1L, 0L });

    @Inject(
            method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I",
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$beforeDrawComponent(CallbackInfoReturnable<Integer> cir) {
        TranslationManager.pushVisible();
    }

    @Inject(
            method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$afterDrawComponent(CallbackInfoReturnable<Integer> cir) {
        TranslationManager.popVisible();
    }

    @ModifyVariable(
            method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I",
            at = @At("HEAD"),
            argsOnly = true,
            require = 0
    )
    private Component anonymoustranslator$drawComponent(Component text) {
        TranslationManager.pushVisible();
        try {
            return org.intonico.anonymoustranslator.client.ComponentTranslator.translateComponent(text);
        } finally {
            TranslationManager.popVisible();
        }
    }

    @Inject(
            method = "drawWordWrap(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/FormattedText;IIII)V",
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$beforeDrawWordWrap(CallbackInfo ci) {
        TranslationManager.pushVisible();
    }

    @Inject(
            method = "drawWordWrap(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/FormattedText;IIII)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$afterDrawWordWrap(CallbackInfo ci) {
        TranslationManager.popVisible();
    }

    @ModifyVariable(
            method = "drawWordWrap(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/FormattedText;IIII)V",
            at = @At("HEAD"),
            argsOnly = true,
            require = 0
    )
    private FormattedText anonymoustranslator$drawWordWrap(FormattedText text) {
        if (text == null) return null;
        TranslationManager.pushVisible();
        try {
            return TranslationManager.translatingVisitable(text);
        } finally {
            TranslationManager.popVisible();
        }
    }

    @ModifyVariable(
            method = "renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V",
            at = @At("HEAD"),
            argsOnly = true,
            require = 0
    )
    private List<FormattedCharSequence> anonymoustranslator$renderTooltipOrdered(List<FormattedCharSequence> lines) {
        boolean outermost = anonymoustranslator$enterTooltipRender();
        if (!outermost || anonymoustranslator$isTooltipIgnored()) {
            return lines;
        }
        if (!BilingualSearchManager.isIndexing() && !TranslationManager.isScreenProtectedContext()
                && !anonymoustranslator$isTooltipFromItemStack()) {
            LiveEditorManager.captureGeneralOrderedTooltip(lines);
        }
        return TextLayout.translateAndWrapOrdered(lines);
    }

    @Inject(
            method = "renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$afterRenderTooltipOrdered(CallbackInfo ci) {
        anonymoustranslator$exitTooltipRender();
    }

    @ModifyVariable(
            method = "renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;II)V",
            at = @At("HEAD"),
            argsOnly = true,
            require = 0
    )
    private List<FormattedCharSequence> anonymoustranslator$renderTooltipPositioned(List<FormattedCharSequence> lines) {
        boolean outermost = anonymoustranslator$enterTooltipRender();
        if (!outermost || anonymoustranslator$isTooltipIgnored()) {
            return lines;
        }
        if (!BilingualSearchManager.isIndexing() && !TranslationManager.isScreenProtectedContext()
                && !anonymoustranslator$isTooltipFromItemStack()) {
            LiveEditorManager.captureGeneralOrderedTooltip(lines);
        }
        return TextLayout.translateAndWrapOrdered(lines);
    }

    @Inject(
            method = "renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;II)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$afterRenderTooltipPositioned(CallbackInfo ci) {
        anonymoustranslator$exitTooltipRender();
    }

    @ModifyVariable(
            method = "renderComponentTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V",
            at = @At("HEAD"),
            argsOnly = true,
            require = 0
    )
    private List<Component> anonymoustranslator$renderComponentTooltip(List<Component> lines) {
        boolean outermost = anonymoustranslator$enterTooltipRender();
        if (!outermost || anonymoustranslator$isTooltipIgnored()) {
            return lines;
        }
        if (!BilingualSearchManager.isIndexing() && !TranslationManager.isScreenProtectedContext()
                && !anonymoustranslator$isTooltipFromItemStack()) {
            LiveEditorManager.captureGeneralTooltip(lines);
        }
        return anonymoustranslator$maybeAppendGeneralInspector(TextLayout.translateAndWrapTooltip(lines));
    }

    @Inject(
            method = "renderComponentTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$afterRenderComponentTooltip(CallbackInfo ci) {
        anonymoustranslator$exitTooltipRender();
    }

    @ModifyVariable(
            method = "renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;II)V",
            at = @At("HEAD"),
            argsOnly = true,
            require = 0
    )
    private List<Component> anonymoustranslator$renderTooltipOptional(List<Component> lines) {
        boolean outermost = anonymoustranslator$enterTooltipRender();
        if (!outermost || anonymoustranslator$isTooltipIgnored()) {
            return lines;
        }
        if (!BilingualSearchManager.isIndexing() && !TranslationManager.isScreenProtectedContext()
                && !anonymoustranslator$isTooltipFromItemStack()) {
            LiveEditorManager.captureGeneralTooltip(lines);
        }
        return anonymoustranslator$maybeAppendGeneralInspector(TextLayout.translateAndWrapTooltip(lines));
    }

    @Inject(
            method = "renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;II)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$afterRenderTooltipOptional(CallbackInfo ci) {
        anonymoustranslator$exitTooltipRender();
    }

    @Inject(
            method = "renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;Lnet/minecraft/world/item/ItemStack;II)V",
            at = @At("HEAD"),
            require = 0,
            remap = false
    )
    private void anonymoustranslator$beforeForgeItemTooltip(
            Font font, List<Component> lines, Optional<TooltipComponent> image, ItemStack stack, int x, int y, CallbackInfo ci
    ) {
        anonymoustranslator$pushTooltipContext(ModFilterManager.isItemIgnored(stack), stack != null && !stack.isEmpty());
    }

    @ModifyVariable(
            method = "renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;Lnet/minecraft/world/item/ItemStack;II)V",
            at = @At("HEAD"),
            argsOnly = true,
            require = 0,
            remap = false
    )
    private List<Component> anonymoustranslator$renderForgeItemTooltip(List<Component> lines) {
        boolean outermost = anonymoustranslator$enterTooltipRender();
        if (!outermost || anonymoustranslator$isTooltipIgnored()) {
            return lines;
        }
        if (!BilingualSearchManager.isIndexing() && !TranslationManager.isScreenProtectedContext()
                && !anonymoustranslator$isTooltipFromItemStack()) {
            LiveEditorManager.captureGeneralTooltip(lines);
        }
        return anonymoustranslator$maybeAppendGeneralInspector(TextLayout.translateAndWrapTooltip(lines));
    }

    @Inject(
            method = "renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;Lnet/minecraft/world/item/ItemStack;II)V",
            at = @At("RETURN"),
            require = 0,
            remap = false
    )
    private void anonymoustranslator$afterForgeItemTooltip(CallbackInfo ci) {
        anonymoustranslator$exitTooltipRender();
        anonymoustranslator$popTooltipContext();
    }

    @Inject(
            method = "renderComponentTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;IILnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"),
            require = 0,
            remap = false
    )
    private void anonymoustranslator$beforeForgeTooltip(
            Font font, List<? extends FormattedText> lines, int x, int y, ItemStack stack, CallbackInfo ci
    ) {
        anonymoustranslator$pushTooltipContext(ModFilterManager.isItemIgnored(stack), stack != null && !stack.isEmpty());
    }

    @ModifyVariable(
            method = "renderComponentTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;IILnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"),
            argsOnly = true,
            require = 0,
            remap = false
    )
    private List<? extends FormattedText> anonymoustranslator$renderForgeComponentTooltip(List<? extends FormattedText> lines) {
        boolean outermost = anonymoustranslator$enterTooltipRender();
        if (!outermost || anonymoustranslator$isTooltipIgnored()) {
            return lines;
        }
        boolean fromItem = anonymoustranslator$isTooltipFromItemStack();
        if (!BilingualSearchManager.isIndexing() && !TranslationManager.isScreenProtectedContext() && !fromItem) {
            anonymoustranslator$captureFormattedList(lines);
        }
        List<? extends FormattedText> wrapped = TextLayout.translateAndWrapFormatted(lines);
        if (fromItem || !MultiplayerGuard.isInspectorEnabled()
                || BilingualSearchManager.isIndexing() || TranslationManager.isScreenProtectedContext()) {
            return wrapped;
        }
        List<Component> asComponents = new ArrayList<>(wrapped.size());
        for (FormattedText ft : wrapped) {
            if (ft instanceof Component c) {
                asComponents.add(c);
            } else if (ft != null) {
                asComponents.add(Component.literal(ft.getString()));
            }
        }
        return anonymoustranslator$maybeAppendGeneralInspector(asComponents);
    }

    @Inject(
            method = "renderComponentTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;IILnet/minecraft/world/item/ItemStack;)V",
            at = @At("RETURN"),
            require = 0,
            remap = false
    )
    private void anonymoustranslator$afterForgeTooltip(CallbackInfo ci) {
        anonymoustranslator$exitTooltipRender();
        anonymoustranslator$popTooltipContext();
    }

    @Unique
    private static boolean anonymoustranslator$enterTooltipRender() {
        long[] state = anonymoustranslator$tooltipDepthState.get();
        int epoch = TranslationManager.tickEpoch();
        if (state[0] != epoch) {
            state[0] = epoch;
            state[1] = 0L;
        }
        boolean outermost = (state[1] == 0L);
        state[1]++;
        return outermost;
    }

    @Unique
    private static void anonymoustranslator$exitTooltipRender() {
        long[] state = anonymoustranslator$tooltipDepthState.get();
        if (state[0] == TranslationManager.tickEpoch() && state[1] > 0L) {
            state[1]--;
            if (state[1] == 0L) {
                anonymoustranslator$tooltipDepthState.remove();
            }
        } else {
            anonymoustranslator$tooltipDepthState.remove();
        }
    }

    @Unique
    private static List<Component> anonymoustranslator$maybeAppendGeneralInspector(List<Component> lines) {
        if (lines == null || lines.isEmpty()
                || !MultiplayerGuard.isInspectorEnabled()
                || BilingualSearchManager.isIndexing()
                || TranslationManager.isScreenProtectedContext()) {
            return lines;
        }
        TranslationManager.pushSkipLiterals();
        try {
            int checkStart = Math.max(0, lines.size() - 4);
            for (int i = checkStart; i < lines.size(); i++) {
                if (lines.get(i).getString().contains("AnonymousTranslator Inspector")) {
                    return lines;
                }
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }

        List<LiveEditorManager.EditableLine> captured = LiveEditorManager.getLines();
        if (captured == null || captured.isEmpty()) {
            return lines;
        }
        LiveEditorManager.EditableLine first = captured.get(0);
        String key = first.cacheKey();
        String status;
        if (TranslationManager.hasCached(key)) {
            String tier = TranslationManager.getSourceTier(key);
            status = TranslationManager.SOURCE_MANUAL.equals(tier) ? "§d[แก้เอง]"
                    : (TranslationManager.SOURCE_AI.equals(tier) ? "§a[AI]" : "§7[Google]");
        } else if (first.altCacheKey() != null && TranslationManager.hasCached(first.altCacheKey())) {
            status = "§a[Multi-Span]";
        } else {
            status = "§8[ยังไม่แปล]";
        }

        String shortKey = key.length() > 30 ? key.substring(0, 30) + "..." : key;
        List<Component> out = new ArrayList<>(lines.size() + 2);
        out.addAll(lines);
        out.add(TextLayout.preservedLiteral("§8─── 🔍 AnonymousTranslator Inspector ───"));
        out.add(TextLayout.preservedLiteral("§7Key: §f" + shortKey + " " + status));
        return out;
    }

    @Unique
    private static void anonymoustranslator$pushTooltipContext(boolean ignored, boolean fromItemStack) {
        Deque<Long> stack = anonymoustranslator$ignoredTooltipStack.get();
        int epoch = TranslationManager.tickEpoch();
        if (!stack.isEmpty() && (int) (stack.peekFirst() >>> 2) != epoch) {
            stack.clear();
        }
        long flags = (ignored ? 1L : 0L) | (fromItemStack ? 2L : 0L);
        stack.push((((long) epoch) << 2) | flags);
        if (ignored) {
            TranslationManager.pushSkipLiterals();
        }
    }

    @Unique
    private static boolean anonymoustranslator$isTooltipIgnored() {
        Deque<Long> stack = anonymoustranslator$ignoredTooltipStack.get();
        if (stack.isEmpty()) {
            return false;
        }
        long top = stack.peekFirst();
        if ((int) (top >>> 2) != TranslationManager.tickEpoch()) {
            stack.clear();
            anonymoustranslator$ignoredTooltipStack.remove();
            return false;
        }
        return (top & 1L) != 0L;
    }

    @Unique
    private static boolean anonymoustranslator$isTooltipFromItemStack() {
        Deque<Long> stack = anonymoustranslator$ignoredTooltipStack.get();
        if (stack.isEmpty()) {
            return false;
        }
        long top = stack.peekFirst();
        if ((int) (top >>> 2) != TranslationManager.tickEpoch()) {
            stack.clear();
            anonymoustranslator$ignoredTooltipStack.remove();
            return false;
        }
        return (top & 2L) != 0L;
    }

    @Unique
    private static void anonymoustranslator$popTooltipContext() {
        Deque<Long> stack = anonymoustranslator$ignoredTooltipStack.get();
        if (!stack.isEmpty()) {
            long top = stack.pop();
            if ((top & 1L) != 0L) {
                TranslationManager.popSkipLiterals();
            }
            if (stack.isEmpty()) {
                anonymoustranslator$ignoredTooltipStack.remove();
            }
        }
    }

    @Unique
    private static void anonymoustranslator$captureFormattedList(List<? extends FormattedText> lines) {
        if (lines == null || lines.isEmpty()) return;
        List<Component> comps = new ArrayList<>(lines.size());
        TranslationManager.pushSkipLiterals();
        try {
            for (FormattedText ft : lines) {
                if (ft instanceof Component c) {
                    comps.add(c);
                } else if (ft != null) {
                    comps.add(Component.literal(ft.getString()));
                }
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }
        LiveEditorManager.captureGeneralTooltip(comps);
    }
}