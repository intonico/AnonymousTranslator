package org.intonico.anonymoustranslator.mixin.client.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = {"vazkii.patchouli.client.book.gui.BookTextRenderer"}, remap = false)
public class PatchouliBookTextRendererMixin {

    @ModifyVariable(
            method = {"<init>(Lvazkii/patchouli/client/book/gui/GuiBook;Lnet/minecraft/network/chat/Component;II)V"},
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            remap = false,
            require = 0
    )
    private static Component anonymoustranslator$ctorShort(Component text) {
        return anonymoustranslator$bookText(text);
    }

    @ModifyVariable(
            method = {"<init>(Lvazkii/patchouli/client/book/gui/GuiBook;Lnet/minecraft/network/chat/Component;IIIII)V"},
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            remap = false,
            require = 0
    )
    private static Component anonymoustranslator$ctorFull(Component text) {
        return anonymoustranslator$bookText(text);
    }

    @Unique
    private static Component anonymoustranslator$bookText(Component component) {
        if (component == null
                || TextLayout.isPreserved(component)
                || TranslationManager.isModNameLine(component)
                || !TranslationManager.shouldTranslateLiterals()) {
            return component;
        }
        if (anonymoustranslator$containsKnownTranslatable(component)) {
            return component;
        }

        String original;
        TranslationManager.pushSkipLiterals();
        try {
            original = component.getString();
        } finally {
            TranslationManager.popSkipLiterals();
        }
        if (original.isEmpty() || TranslationManager.isAlreadyInTargetScript(original)) {
            return component;
        }

        String prepared = TranslationManager.prepareBookText(original);
        String translated = TranslationManager.lookupLiteral(prepared, true);
        if (translated == null || translated.equals(original) || translated.equals(prepared)) {
            return component;
        }
        return Component.literal(translated).setStyle(TranslationManager.readableStyle(component.getStyle(), translated));
    }

    @Unique
    private static boolean anonymoustranslator$containsKnownTranslatable(Component comp) {
        if (comp == null) {
            return false;
        }
        if (comp.getContents() instanceof TranslatableContents tc) {
            if (TranslationManager.isKeyExcluded(tc.getKey())
                    || TranslationManager.isKeyManaged(tc.getKey())
                    || TranslationManager.isKeyKnownTranslatable(tc.getKey())) {
                return true;
            }
        }
        for (Component sib : comp.getSiblings()) {
            if (anonymoustranslator$containsKnownTranslatable(sib)) {
                return true;
            }
        }
        return false;
    }
}