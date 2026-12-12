// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/TextVisitFactoryMixin.java ---

package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.util.StringDecomposer;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.ModFilterManager;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(StringDecomposer.class)
public class TextVisitFactoryMixin {

    @ModifyVariable(
            method = "iterateFormatted(Ljava/lang/String;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private static String anonymoustranslator$formatted(String text) {
        return anonymoustranslator$maybeEnqueue(text);
    }

    @ModifyVariable(
            method = "iterate(Ljava/lang/String;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private static String anonymoustranslator$forwards(String text) {
        return anonymoustranslator$maybeEnqueue(text);
    }

    @Unique
    private static String anonymoustranslator$maybeEnqueue(String text) {
        if (text == null || text.length() < 2) {
            return text;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread()) {
            return text;
        }
        if (BilingualSearchManager.isIndexing() && !AnonymousTranslatorConfig.get().translateWhileIndexing) {
            return text;
        }
        if (mc.screen != null) {
            Object focused = mc.screen.getFocused();
            if (focused instanceof EditBox box && box.canConsumeInput()) {
                String value = box.getValue();
                if (value != null && !value.isEmpty() && value.contains(text)) {
                    return text;
                }
            } else if (focused != null) {
                String customValue = ModFilterManager.extractFocusedTextInputValue(focused);
                if (customValue != null && !customValue.isEmpty() && customValue.contains(text)) {
                    return text;
                }
            }
        }
        return TranslationManager.enqueueLiteralUnchanged(text);
    }
}