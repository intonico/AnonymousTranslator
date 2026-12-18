package org.intonico.anonymoustranslator.mixin.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.MultiplayerGuard;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.ComponentTranslator;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatComponent.class)
public abstract class ChatHudMixin {

    @Shadow
    private int chatScrollbarPos;

    @Shadow
    public abstract void scrollChat(int posDelta);

    @Unique
    private int anonymoustranslator$layoutGeneration = -1;

    @Unique
    private boolean anonymoustranslator$wasProtected = false;

    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void anonymoustranslator$onRender(CallbackInfo ci) {
        if (TranslationManager.isScreenProtectedContext()) {
            this.anonymoustranslator$wasProtected = true;
            return;
        }
        int generation = TranslationManager.layoutGeneration();
        if (this.anonymoustranslator$layoutGeneration != generation || this.anonymoustranslator$wasProtected) {
            this.anonymoustranslator$layoutGeneration = generation;
            this.anonymoustranslator$wasProtected = false;
            try {
                int savedScroll = this.chatScrollbarPos;
                ((ChatComponent) (Object) this).rescaleChat();
                if (savedScroll > 0 && this.chatScrollbarPos == 0) {
                    this.scrollChat(savedScroll);
                }
            } catch (Exception ignored) {}
        }
    }

    @Redirect(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"
            ),
            require = 0
    )
    private List<FormattedCharSequence> anonymoustranslator$wrapChatComponents(FormattedText text, int width, Font font) {
        if (text instanceof Component comp && TextLayout.isPreserved(comp)) {
            return ComponentRenderUtils.wrapComponents(comp, width, font);
        }

        String chatMode = MultiplayerGuard.effectiveChatMode();
        if ("off".equals(chatMode)) {
            TranslationManager.pushSkipLiterals();
            try {
                return ComponentRenderUtils.wrapComponents(text, width, font);
            } finally {
                TranslationManager.popSkipLiterals();
            }
        }

        if ("ondemand".equals(chatMode) && text instanceof Component comp) {
            String plain;
            TranslationManager.pushSkipLiterals();
            try {
                plain = comp.getString();
            } finally {
                TranslationManager.popSkipLiterals();
            }

            FormattedText targetText = comp;
            if (AnonymousTranslatorConfig.get().enabled
                    && TranslationManager.isTranslationActive()
                    && !TranslationManager.isPeekingOriginal()
                    && anonymoustranslator$shouldAttachOnDemandButton(plain)) {
                targetText = comp.copy().append(MultiplayerGuard.createTranslateChatButton(plain));
            }

            TranslationManager.pushSkipLiterals();
            try {
                Minecraft mc = Minecraft.getInstance();
                if (mc == null || Boolean.TRUE.equals(mc.options.chatColors().get())) {
                    List<FormattedCharSequence> thaiLines = TextLayout.splitComponentThai(targetText, font, width);
                    if (thaiLines != null && !thaiLines.isEmpty()) {
                        return thaiLines;
                    }
                }
                return ComponentRenderUtils.wrapComponents(targetText, width, font);
            } finally {
                TranslationManager.popSkipLiterals();
            }
        }

        FormattedText translated = (text instanceof Component comp)
                ? ComponentTranslator.translateComponent(comp)
                : TranslationManager.translatingVisitable(text);

        Minecraft mc = Minecraft.getInstance();
        if (translated != null && (mc == null || Boolean.TRUE.equals(mc.options.chatColors().get()))) {
            List<FormattedCharSequence> thaiLines = TextLayout.splitComponentThai(translated, font, width);
            if (thaiLines != null && !thaiLines.isEmpty()) {
                return thaiLines;
            }
        }

        TranslationManager.pushSkipLiterals();
        try {
            return ComponentRenderUtils.wrapComponents(translated, width, font);
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    @Unique
    private static boolean anonymoustranslator$shouldAttachOnDemandButton(String plain) {
        if (plain == null) return false;
        String trimmed = plain.trim();
        if (trimmed.length() < 3) return false;
        if (trimmed.contains("[แปล]") || trimmed.contains("[แปลแช็ต]")) return false;
        if (TranslationManager.isAlreadyInTargetScript(trimmed)
                || TranslationManager.isKnownTranslatedOutput(trimmed)) {
            return false;
        }
        return TranslationManager.isTranslatableLiteralText(trimmed) || anonymoustranslator$containsMultiLetters(trimmed);
    }

    @Unique
    private static boolean anonymoustranslator$containsMultiLetters(String text) {
        int run = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (Character.isLetter(cp)) {
                run++;
                if (run >= 2) return true;
            } else {
                run = 0;
            }
            i += Character.charCount(cp);
        }
        return false;
    }
}