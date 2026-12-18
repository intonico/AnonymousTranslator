package org.intonico.anonymoustranslator.mixin.client;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.intonico.anonymoustranslator.AICascadeManager;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {

    @Unique
    private static final Pattern ANONYMOUSTRANSLATOR_OUTGOING_PREFIX = Pattern.compile(
            "^@(en|ja|jp|ko|zh|zh-cn|zh-tw|ru|fr|de|es|th)\\s+(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    @Unique
    private static final String[] ANONYMOUSTRANSLATOR_OUTGOING_LANGS = {"en", "ja", "ko", "zh-CN"};

    @Unique
    private static int anonymoustranslator$defaultTargetIdx = 0;

    @Shadow
    protected EditBox input;

    @Unique
    private Button anonymoustranslator$translateBtn;

    @Unique
    private int anonymoustranslator$reqToken = 0;

    @Unique
    private boolean anonymoustranslator$translating = false;

    @Unique
    private int anonymoustranslator$skipDepth = 0;

    @Unique
    private int anonymoustranslator$hoverPopped = 0;

    protected ChatScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init()V", at = @At("RETURN"), require = 0)
    private void anonymoustranslator$addTranslateButton(CallbackInfo ci) {
        if (!AnonymousTranslatorConfig.get().enabled || this.input == null) {
            return;
        }
        int btnW = 72;
        this.input.setWidth(Math.max(80, this.input.getWidth() - (btnW + 6)));
        String label = this.anonymoustranslator$translating ? "§e⏳ แปล..." : anonymoustranslator$buttonLabel();
        this.anonymoustranslator$translateBtn = Button.builder(
                        TextLayout.preservedLiteral(label),
                        b -> anonymoustranslator$onClickTranslateButton()
                )
                .bounds(this.width - btnW - 4, this.height - 14, btnW, 13)
                .build();
        this.anonymoustranslator$translateBtn.active = !this.anonymoustranslator$translating;
        this.addRenderableWidget(this.anonymoustranslator$translateBtn);
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("HEAD"), require = 0)
    private void anonymoustranslator$beforeRenderChatScreen(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (AnonymousTranslatorConfig.get().safeScreenProtection) {
            TranslationManager.pushSkipLiterals();
            this.anonymoustranslator$skipDepth++;
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;renderComponentHoverEffect(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Style;II)V",
                    shift = At.Shift.BEFORE
            ),
            require = 0
    )
    private void anonymoustranslator$beforeRenderHover(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (this.anonymoustranslator$skipDepth > 0) {
            this.anonymoustranslator$skipDepth--;
            TranslationManager.popSkipLiterals();
            this.anonymoustranslator$hoverPopped++;
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;renderComponentHoverEffect(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Style;II)V",
                    shift = At.Shift.AFTER
            ),
            require = 0
    )
    private void anonymoustranslator$afterRenderHover(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (this.anonymoustranslator$hoverPopped > 0) {
            this.anonymoustranslator$hoverPopped--;
            TranslationManager.pushSkipLiterals();
            this.anonymoustranslator$skipDepth++;
        }
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("RETURN"), require = 0)
    private void anonymoustranslator$afterRenderChatScreen(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        this.anonymoustranslator$hoverPopped = 0;
        while (this.anonymoustranslator$skipDepth > 0) {
            this.anonymoustranslator$skipDepth--;
            TranslationManager.popSkipLiterals();
        }
    }

    @Inject(method = "removed()V", at = @At("HEAD"), require = 0)
    private void anonymoustranslator$onRemoved(CallbackInfo ci) {
        this.anonymoustranslator$reqToken++;
        this.anonymoustranslator$translating = false;
        this.anonymoustranslator$hoverPopped = 0;
        while (this.anonymoustranslator$skipDepth > 0) {
            this.anonymoustranslator$skipDepth--;
            TranslationManager.popSkipLiterals();
        }
    }

    @Inject(method = "handleChatInput(Ljava/lang/String;Z)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void anonymoustranslator$handleOutgoingPrefix(String message, boolean addToRecent, CallbackInfoReturnable<Boolean> cir) {
        if (!AnonymousTranslatorConfig.get().enabled || message == null || message.isBlank() || message.startsWith("/")) {
            return;
        }
        Matcher m = ANONYMOUSTRANSLATOR_OUTGOING_PREFIX.matcher(message.trim());
        if (!m.matches()) {
            return;
        }
        String targetLang = anonymoustranslator$normalizeTargetCode(m.group(1));
        String body = m.group(2).trim();
        if (body.isEmpty()) {
            return;
        }
        anonymoustranslator$runOutgoingTranslate(body, targetLang);
        cir.setReturnValue(false);
    }

    @Unique
    private void anonymoustranslator$onClickTranslateButton() {
        if (this.input == null || this.anonymoustranslator$translating) {
            return;
        }
        if (Screen.hasShiftDown()) {
            anonymoustranslator$defaultTargetIdx = (anonymoustranslator$defaultTargetIdx + 1) % ANONYMOUSTRANSLATOR_OUTGOING_LANGS.length;
            if (this.anonymoustranslator$translateBtn != null) {
                this.anonymoustranslator$translateBtn.setMessage(TextLayout.preservedLiteral(anonymoustranslator$buttonLabel()));
            }
            this.setFocused(this.input);
            return;
        }

        String raw = this.input.getValue();
        if (raw == null || raw.isBlank() || raw.startsWith("/")) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null) {
                mc.player.displayClientMessage(TextLayout.preservedLiteral(
                        "§7[AnonymousTranslator] พิมพ์ข้อความแล้วกดปุ่ม (Shift+คลิก เพื่อสลับภาษา EN/JA/KO/ZH หรือพิมพ์ @en ข้อความ)"
                ), true);
            }
            this.setFocused(this.input);
            return;
        }

        Matcher m = ANONYMOUSTRANSLATOR_OUTGOING_PREFIX.matcher(raw.trim());
        if (m.matches()) {
            anonymoustranslator$runOutgoingTranslate(m.group(2).trim(), anonymoustranslator$normalizeTargetCode(m.group(1)));
        } else {
            anonymoustranslator$runOutgoingTranslate(raw.trim(), ANONYMOUSTRANSLATOR_OUTGOING_LANGS[anonymoustranslator$defaultTargetIdx]);
        }
    }

    @Unique
    private void anonymoustranslator$runOutgoingTranslate(String body, String targetLang) {
        if (this.anonymoustranslator$translating || body.isEmpty()) {
            return;
        }
        int token = ++this.anonymoustranslator$reqToken;
        this.anonymoustranslator$translating = true;
        if (this.anonymoustranslator$translateBtn != null) {
            this.anonymoustranslator$translateBtn.active = false;
            this.anonymoustranslator$translateBtn.setMessage(TextLayout.preservedLiteral("§e⏳ แปล..."));
        }

        CompletableFuture.supplyAsync(() -> AICascadeManager.translateOutgoingChat(body, targetLang))
                .thenAccept(translated -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc == null) return;
                    mc.execute(() -> {
                        if (token != this.anonymoustranslator$reqToken || mc.screen != (Object) this) {
                            return;
                        }
                        this.anonymoustranslator$translating = false;
                        if (this.anonymoustranslator$translateBtn != null) {
                            this.anonymoustranslator$translateBtn.active = true;
                            this.anonymoustranslator$translateBtn.setMessage(TextLayout.preservedLiteral(anonymoustranslator$buttonLabel()));
                        }
                        if (this.input != null && translated != null && !translated.isBlank()) {
                            this.input.setValue(translated);
                            this.setFocused(this.input);
                        } else if (mc.player != null) {
                            mc.player.displayClientMessage(
                                    TextLayout.preservedLiteral("§c[AnonymousTranslator] ไม่สามารถแปลข้อความนี้ได้ในขณะนี้"),
                                    true
                            );
                            this.setFocused(this.input);
                        }
                    });
                });
    }

    @Unique
    private static String anonymoustranslator$normalizeTargetCode(String rawCode) {
        String lower = rawCode.toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "jp" -> "ja";
            case "zh", "zh-cn" -> "zh-CN";
            case "zh-tw" -> "zh-TW";
            default -> lower;
        };
    }

    @Unique
    private static String anonymoustranslator$buttonLabel() {
        String code = ANONYMOUSTRANSLATOR_OUTGOING_LANGS[anonymoustranslator$defaultTargetIdx];
        String shortTag = "zh-CN".equals(code) ? "ZH" : code.toUpperCase(Locale.ROOT);
        return "§b🌐 แปล->" + shortTag;
    }
}