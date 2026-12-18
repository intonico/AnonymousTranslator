package org.intonico.anonymoustranslator.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.intonico.anonymoustranslator.AICascadeManager;
import org.intonico.anonymoustranslator.DynamicNumberMasker;
import org.intonico.anonymoustranslator.GlossaryManager;
import org.intonico.anonymoustranslator.IconPreserver;
import org.intonico.anonymoustranslator.PlaceholderGuard;
import org.intonico.anonymoustranslator.TranslationManager;

public class LiveEditScreen extends Screen {
    private final Screen parent;
    private final ModWindowController window = new ModWindowController(UiLayoutManager.WIN_LIVE_EDIT, 296, 214, 272, 204);
    private final List<LiveEditorManager.EditableLine> lines;
    private final Map<Integer, String> unsavedEdits = new HashMap<>();
    private final Map<Integer, String> unsavedHints = new HashMap<>();
    private final long openedAtNanos = System.nanoTime();
    private boolean sawKeyDown = false;
    private boolean consumedOpeningChar = false;
    private int selectedIndex = 0;

    private EditBox editBox;
    private EditBox aiHintBox;
    private EditBox glossaryEnBox;
    private EditBox glossaryThBox;
    private Button prevBtn;
    private Button nextBtn;
    private Button aiBtn;
    private Button googleBtn;
    private Button glossaryToggleBtn;
    private Button glossaryAddBtn;

    private boolean glossaryMode = false;
    private boolean translating = false;
    private int aiRequestToken = 0;
    private String savedGlossaryEn = "";
    private String savedGlossaryTh = "";
    private String pendingFocusId = "edit";
    private String statusText = "";

    public LiveEditScreen(Screen parent) {
        super(Component.literal("AnonymousTranslator Live Editor"));
        this.parent = parent;
        List<LiveEditorManager.EditableLine> captured = LiveEditorManager.getLines();
        if (captured != null && !captured.isEmpty()) {
            this.lines = new ArrayList<>(captured);
        } else {
            String orig = LiveEditorManager.getLastOriginal();
            String trans = LiveEditorManager.getLastTranslated();
            this.lines = new ArrayList<>(List.of(
                    new LiveEditorManager.EditableLine("ข้อความ", orig, "ui label", orig, trans)
            ));
        }
    }

    public LiveEditScreen(Screen parent, String originalText, String currentTranslation) {
        super(Component.literal("AnonymousTranslator Live Editor"));
        this.parent = parent;
        this.lines = new ArrayList<>(List.of(new LiveEditorManager.EditableLine(
                "ข้อความ", originalText, "ui label", originalText, currentTranslation
        )));
    }

    private LiveEditorManager.EditableLine currentLine() {
        return lines.get(Math.max(0, Math.min(selectedIndex, lines.size() - 1)));
    }

    @Override
    protected void init() {
        syncDrafts();
        this.window.resolveBounds(this.width, this.height);

        int winX = this.window.x();
        int winY = this.window.y();
        int winW = this.window.width();
        int winH = this.window.height();

        int innerX = winX + 8;
        int innerW = Math.max(180, winW - 16);
        LiveEditorManager.EditableLine line = currentLine();

        this.prevBtn = this.addRenderableWidget(Button.builder(Component.literal("◀"), b -> switchLine(-1))
                .bounds(innerX, winY + 21, 24, 16).build());
        this.nextBtn = this.addRenderableWidget(Button.builder(Component.literal("▶"), b -> switchLine(1))
                .bounds(innerX + innerW - 24, winY + 21, 24, 16).build());
        this.prevBtn.active = lines.size() > 1;
        this.nextBtn.active = lines.size() > 1;

        String preservedValue = this.unsavedEdits.containsKey(this.selectedIndex)
                ? this.unsavedEdits.get(this.selectedIndex)
                : line.currentTranslation();
        this.editBox = new EditBox(this.font, innerX, winY + 62, innerW, 17, Component.literal("Edit Translation"));
        this.editBox.setMaxLength(2048);
        this.editBox.setValue(preservedValue != null ? preservedValue : "");
        this.addRenderableWidget(this.editBox);

        String preservedHint = this.unsavedHints.getOrDefault(this.selectedIndex, "");
        this.aiHintBox = new EditBox(this.font, innerX, winY + 82, innerW, 16, Component.literal("AI Hint"));
        this.aiHintBox.setMaxLength(160);
        this.aiHintBox.setHint(Component.literal("§8คำสั่งเสริมให้ AI เช่น: ให้สั้นลง, นี่คือชื่อบอส (ไม่บังคับ)"));
        this.aiHintBox.setValue(preservedHint);
        this.addRenderableWidget(this.aiHintBox);

        int gap4 = 3;
        int avail4 = innerW - gap4 * 3;
        int b1W = Math.round(avail4 * 0.25f);
        int b2W = Math.round(avail4 * 0.26f);
        int b3W = Math.round(avail4 * 0.25f);
        int b4W = avail4 - b1W - b2W - b3W;

        this.aiBtn = this.addRenderableWidget(Button.builder(Component.literal("§b✨ แปล AI"), b -> retranslateWithAi())
                .bounds(innerX, winY + 101, b1W, 17).build());
        this.aiBtn.active = !translating;

        this.googleBtn = this.addRenderableWidget(Button.builder(Component.literal("§e🌐 Google"), b -> retranslateWithGoogle())
                .bounds(innerX + b1W + gap4, winY + 101, b2W, 17).build());
        this.googleBtn.active = !translating;

        this.addRenderableWidget(Button.builder(Component.literal("§f📋 ต้นฉบับ"), b -> copyOriginalAction())
                .bounds(innerX + b1W + b2W + gap4 * 2, winY + 101, b3W, 17).build());

        this.addRenderableWidget(Button.builder(Component.literal("§6↩ คืนค่า"), b -> resetTranslation())
                .bounds(innerX + b1W + b2W + b3W + gap4 * 3, winY + 101, b4W, 17).build());

        this.glossaryToggleBtn = this.addRenderableWidget(
                Button.builder(Component.literal(glossaryMode ? "§6▲ ซ่อน Glossary" : "§6📖 เพิ่มคำศัพท์เข้า Glossary"), b -> toggleGlossaryPanel())
                        .bounds(innerX, winY + 121, innerW, 17).build()
        );

        int addW = 54;
        int termSpace = Math.max(60, innerW - addW - 8);
        int enW = termSpace / 2;
        int thW = termSpace - enW;

        this.glossaryEnBox = new EditBox(this.font, innerX, winY + 141, enW, 17, Component.literal("EN Term"));
        this.glossaryEnBox.setMaxLength(128);
        this.glossaryEnBox.setHint(Component.literal("§8ศัพท์ EN"));
        this.glossaryEnBox.setValue(this.savedGlossaryEn);
        this.glossaryEnBox.visible = glossaryMode;
        this.addRenderableWidget(this.glossaryEnBox);

        this.glossaryThBox = new EditBox(this.font, innerX + enW + 4, winY + 141, thW, 17, Component.literal("TH Term"));
        this.glossaryThBox.setMaxLength(128);
        this.glossaryThBox.setHint(Component.literal("§8คำแปล TH"));
        this.glossaryThBox.setValue(this.savedGlossaryTh);
        this.glossaryThBox.visible = glossaryMode;
        this.addRenderableWidget(this.glossaryThBox);

        this.glossaryAddBtn = this.addRenderableWidget(
                Button.builder(Component.literal("§a+ เพิ่ม"), b -> addGlossaryTerm())
                        .bounds(innerX + enW + thW + 8, winY + 141, addW, 17).build()
        );
        this.glossaryAddBtn.visible = glossaryMode;

        int footerY = winY + winH - 25;
        int fGap = 4;
        if (this.lines.size() > 1) {
            int w1 = Math.round((innerW - fGap * 2) * 0.35f);
            int w2 = Math.round((innerW - fGap * 2) * 0.39f);
            int w3 = innerW - w1 - w2 - fGap * 2;
            this.addRenderableWidget(Button.builder(Component.literal("§a✔ บันทึก & ปิด"), b -> saveLine(true))
                    .bounds(innerX, footerY, w1, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("§b✔ บันทึก -> ถัดไป"), b -> saveLine(false))
                    .bounds(innerX + w1 + fGap, footerY, w2, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("§c✖ ปิด"), b -> onClose())
                    .bounds(innerX + w1 + w2 + fGap * 2, footerY, w3, 18).build());
        } else {
            int halfFooter = (innerW - fGap) / 2;
            this.addRenderableWidget(Button.builder(Component.literal("§a✔ บันทึก (Save)"), b -> saveLine(true))
                    .bounds(innerX, footerY, halfFooter, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("§c✖ ยกเลิก"), b -> onClose())
                    .bounds(innerX + halfFooter + fGap, footerY, innerW - halfFooter - fGap, 18).build());
        }

        restoreFocusAfterInit();
    }

    private void syncDrafts() {
        if (this.editBox != null) {
            this.unsavedEdits.put(this.selectedIndex, this.editBox.getValue());
        }
        if (this.aiHintBox != null) {
            this.unsavedHints.put(this.selectedIndex, this.aiHintBox.getValue());
        }
        if (this.glossaryEnBox != null) {
            this.savedGlossaryEn = this.glossaryEnBox.getValue();
        }
        if (this.glossaryThBox != null) {
            this.savedGlossaryTh = this.glossaryThBox.getValue();
        }
    }

    private String captureFocusId() {
        GuiEventListener f = this.getFocused();
        if (f == this.aiHintBox) return "hint";
        if (f == this.glossaryEnBox) return "glossEn";
        if (f == this.glossaryThBox) return "glossTh";
        if (f == this.editBox) return "edit";
        return null;
    }

    private void restoreFocusAfterInit() {
        String id = this.pendingFocusId;
        this.pendingFocusId = null;
        EditBox target = switch (id != null ? id : "edit") {
            case "hint" -> this.aiHintBox;
            case "glossEn" -> (this.glossaryMode ? this.glossaryEnBox : this.editBox);
            case "glossTh" -> (this.glossaryMode ? this.glossaryThBox : this.editBox);
            default -> this.editBox;
        };
        if (target != null && target.visible) {
            this.setInitialFocus(target);
        }
    }

    private void copyOriginalAction() {
        LiveEditorManager.EditableLine line = currentLine();
        String orig = (line.originalText() == null) ? "" : line.originalText();
        if (Screen.hasShiftDown()) {
            if (this.minecraft != null) {
                this.minecraft.keyboardHandler.setClipboard(orig);
            }
            this.statusText = "§a✔ คัดลอกต้นฉบับลง Clipboard แล้ว!";
            return;
        }
        this.unsavedEdits.put(this.selectedIndex, orig);
        if (this.editBox != null) {
            this.editBox.setValue(orig);
            this.setFocused(this.editBox);
        }
        this.statusText = "§b📋 นำต้นฉบับใส่ช่องแก้ไขแล้ว (Shift+คลิก = คัดลอกลง Clipboard)";
    }

    private void switchLine(int delta) {
        if (lines.size() <= 1) return;
        syncDrafts();
        selectedIndex = (selectedIndex + delta + lines.size()) % lines.size();
        this.aiRequestToken++;
        this.translating = false;
        this.editBox = null;
        this.aiHintBox = null;
        this.pendingFocusId = "edit";
        this.statusText = "";
        this.clearWidgets();
        this.setFocused(null);
        this.init();
    }

    private void toggleGlossaryPanel() {
        syncDrafts();
        this.glossaryMode = !this.glossaryMode;
        this.pendingFocusId = this.glossaryMode ? "glossEn" : "edit";
        this.clearWidgets();
        this.setFocused(null);
        this.init();
    }

    private void addGlossaryTerm() {
        String en = glossaryEnBox.getValue().trim();
        String th = glossaryThBox.getValue().trim();
        if (en.isBlank() || th.isBlank()) {
            this.statusText = "§cกรุณากรอกทั้งคำศัพท์ EN และคำแปล TH";
            return;
        }
        if (GlossaryManager.addCustomTerm(en, th)) {
            this.statusText = "§a✔ เพิ่มคำศัพท์ '" + en + " -> " + th + "' ลง dictionary.json แล้ว!";
            this.savedGlossaryEn = "";
            this.savedGlossaryTh = "";
            glossaryEnBox.setValue("");
            glossaryThBox.setValue("");
        } else {
            this.statusText = "§cบันทึกคำศัพท์ไม่สำเร็จ";
        }
    }

    private void retranslateWithAi() {
        if (translating) return;
        LiveEditorManager.EditableLine target = currentLine();
        int targetIdx = selectedIndex;
        int token = ++this.aiRequestToken;
        String hint = (this.aiHintBox != null) ? this.aiHintBox.getValue().trim() : "";

        translating = true;
        if (aiBtn != null) aiBtn.active = false;
        if (googleBtn != null) googleBtn.active = false;
        statusText = hint.isEmpty() ? "§e⏳ กำลังส่งให้ AI แปลใหม่..." : "§e⏳ กำลังแปลใหม่ด้วย AI ตามคำสั่งเสริม...";

        String lang = TranslationManager.getGoogleLang();
        if (lang == null || "en".equalsIgnoreCase(lang)) lang = "th";
        String finalLang = lang;

        CompletableFuture.supplyAsync(() -> AICascadeManager.translateSingleWithHint(
                target.context(), target.originalText(), finalLang, hint
        )).thenAccept(res -> {
            if (this.minecraft != null) {
                this.minecraft.execute(() -> {
                    if (token != this.aiRequestToken) {
                        return;
                    }
                    translating = false;
                    if (aiBtn != null) aiBtn.active = true;
                    if (googleBtn != null) googleBtn.active = true;
                    if (selectedIndex == targetIdx && res != null && !res.isBlank()) {
                        this.unsavedEdits.put(targetIdx, res);
                        if (editBox != null) {
                            editBox.setValue(res);
                        }
                        statusText = "§a✔ ได้คำแปลจาก AI แล้ว (กด บันทึก เพื่อเซฟ)";
                    } else {
                        statusText = "§cไม่สามารถดึงคำแปลใหม่จาก AI ได้";
                    }
                });
            }
        });
    }

    private void retranslateWithGoogle() {
        if (translating) return;
        LiveEditorManager.EditableLine target = currentLine();
        int targetIdx = selectedIndex;
        int token = ++this.aiRequestToken;

        translating = true;
        if (aiBtn != null) aiBtn.active = false;
        if (googleBtn != null) googleBtn.active = false;
        statusText = "§e⏳ กำลังเทียบคำแปลจาก Google Translate...";

        String lang = TranslationManager.getGoogleLang();
        if (lang == null || "en".equalsIgnoreCase(lang)) lang = "th";
        String finalLang = lang;

        CompletableFuture.supplyAsync(() -> AICascadeManager.translateSingleGoogleOnly(
                target.originalText(), finalLang
        )).thenAccept(res -> {
            if (this.minecraft != null) {
                this.minecraft.execute(() -> {
                    if (token != this.aiRequestToken) {
                        return;
                    }
                    translating = false;
                    if (aiBtn != null) aiBtn.active = true;
                    if (googleBtn != null) googleBtn.active = true;
                    if (selectedIndex == targetIdx && res != null && !res.isBlank()) {
                        this.unsavedEdits.put(targetIdx, res);
                        if (editBox != null) {
                            editBox.setValue(res);
                        }
                        statusText = "§a✔ ได้คำแปลจาก Google แล้ว (กด บันทึก เพื่อเซฟ)";
                    } else {
                        statusText = "§cไม่สามารถดึงคำแปลจาก Google ได้ (อาจพักโควต้า)";
                    }
                });
            }
        });
    }

    private void resetTranslation() {
        LiveEditorManager.EditableLine line = currentLine();
        this.unsavedEdits.remove(this.selectedIndex);
        this.unsavedHints.remove(this.selectedIndex);
        TranslationManager.removeOverrideAndCache(line.cacheKey());
        if (line.altCacheKey() != null && !line.altCacheKey().isBlank()) {
            TranslationManager.removeCache(line.altCacheKey());
        }
        LiveEditorManager.invalidateFingerprint();
        TranslationManager.saveDiskCacheAsync();
        BilingualSearchManager.requestDelayedSync(false);

        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.sendSystemMessage(TextLayout.preservedLiteral(
                    "§e[AnonymousTranslator] ↩ ลบคำแปลเดิมของ '" + fitByWidth(this.font, line.originalText(), 160) + "' แล้ว"
            ));
        }
        onClose();
    }

    private void saveLine(boolean closeAfter) {
        LiveEditorManager.EditableLine line = currentLine();
        String newText = this.editBox.getValue().trim();
        if (newText.isBlank()) {
            this.statusText = "§cกรุณาใส่คำแปล หรือกด คืนค่า แทน";
            return;
        }

        String normalized = DynamicNumberMasker.normalizeTokens(newText);
        if (normalized.contains("{{AT") || normalized.contains("{{TC") || normalized.contains("⟦")) {
            this.statusText = "§c⚠ ห้ามมีโทเคน {{AT}} / {{TC}} ที่ยังไม่สมบูรณ์ในคำแปล!";
            return;
        }
        if (!DynamicNumberMasker.preservesAllTokens(line.cacheKey(), normalized)) {
            this.statusText = "§c⚠ ห้ามลบโทเคน {{N0}} / {{R0}} ออกจากคำแปล!";
            return;
        }
        if (!PlaceholderGuard.preservesFormatSpecifiers(line.originalText(), normalized)) {
            this.statusText = "§c⚠ ตัวแปร %s / %d ไม่ครบตามต้นฉบับ!";
            return;
        }

        String finalValue = IconPreserver.restoreMissingPuaIcons(line.originalText(), normalized);
        if (!finalValue.equals(line.currentTranslation()) || !TranslationManager.isManualOverride(line.cacheKey())) {
            TranslationManager.putManualOverride(line.cacheKey(), finalValue);
            if (line.altCacheKey() != null
                    && !line.altCacheKey().isBlank()
                    && !line.altCacheKey().equals(line.cacheKey())
                    && !TranslationManager.isManualOverride(line.altCacheKey())) {
                TranslationManager.removeCache(line.altCacheKey());
            }
            TranslationManager.bumpLayoutGeneration();
            LiveEditorManager.invalidateFingerprint();
            TranslationManager.saveDiskCacheAsync();
            BilingualSearchManager.requestDelayedSync(false);

            this.lines.set(this.selectedIndex, new LiveEditorManager.EditableLine(
                    line.label(), line.cacheKey(), line.altCacheKey(), line.context(), line.originalText(), finalValue
            ));
            this.unsavedEdits.put(this.selectedIndex, finalValue);

            if (this.minecraft != null && this.minecraft.player != null) {
                if (TranslationManager.isKeyExcluded(line.cacheKey())) {
                    this.minecraft.player.sendSystemMessage(TextLayout.preservedLiteral(
                            "§e[AnonymousTranslator] ✔ บันทึกลง overrides แล้ว แต่คีย์นี้ถูกยกเว้นอยู่ (เช่น ปิด 'แปล Vanilla' หรือม็อดอยู่ใน Blacklist)"
                    ));
                } else {
                    this.minecraft.player.sendSystemMessage(TextLayout.preservedLiteral(
                            "§a[AnonymousTranslator] ✔ บันทึกคำแปลแก้เอง (overrides): §f\"" + finalValue + "\""
                    ));
                }
            }
        }

        if (closeAfter) {
            onClose();
            return;
        }

        int prevNum = this.selectedIndex + 1;
        syncDrafts();
        this.selectedIndex = (this.selectedIndex + 1) % this.lines.size();
        this.aiRequestToken++;
        this.translating = false;
        this.editBox = null;
        this.aiHintBox = null;
        this.pendingFocusId = "edit";
        this.clearWidgets();
        this.setFocused(null);
        this.init();
        this.statusText = "§a✔ บันทึกรายการที่ " + prevNum + " แล้ว! (กำลังแก้รายการที่ " + (this.selectedIndex + 1) + ")";
    }

    private void shiftAllWidgets(int dx, int dy) {
        if (dx == 0 && dy == 0) return;
        for (GuiEventListener child : this.children()) {
            if (child instanceof AbstractWidget w) {
                w.setX(w.getX() + dx);
                w.setY(w.getY() + dy);
            }
        }
    }

    private void relayoutWindow() {
        this.pendingFocusId = captureFocusId();
        syncDrafts();
        this.clearWidgets();
        this.setFocused(null);
        this.init();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.window.mouseClicked(mouseX, mouseY, button, this::relayoutWindow, this::onClose)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.window.mouseDragged(mouseX, mouseY, button, this::shiftAllWidgets, this::relayoutWindow)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.window.mouseReleased(button)) {
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (!this.sawKeyDown && !this.consumedOpeningChar
                && (System.nanoTime() - this.openedAtNanos) < 120_000_000L) {
            this.consumedOpeningChar = true;
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        this.sawKeyDown = true;
        if (keyCode == 83 && Screen.hasControlDown()) {
            saveLine(true);
            return true;
        }
        if (keyCode == 257 || keyCode == 335) {
            if (this.editBox != null && this.editBox.isFocused()) {
                saveLine(true);
                return true;
            }
            if (this.aiHintBox != null && this.aiHintBox.isFocused()) {
                retranslateWithAi();
                return true;
            }
            if (this.glossaryMode && ((this.glossaryEnBox != null && this.glossaryEnBox.isFocused())
                    || (this.glossaryThBox != null && this.glossaryThBox.isFocused()))) {
                addGlossaryTerm();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fillGradient(0, 0, this.width, this.height, -1072689136, -804253680);

        this.window.renderWindowChrome(
                graphics, this.font,
                "§e§l✏ [AnonymousTranslator] แก้ไขคำแปลสด",
                mouseX, mouseY, 0xAAFBBF24
        );

        int winX = this.window.x();
        int winY = this.window.y();
        int winW = this.window.width();
        int winH = this.window.height();
        int innerX = winX + 8;
        int innerW = Math.max(180, winW - 16);

        LiveEditorManager.EditableLine line = currentLine();
        String tierBadge = formatTierBadge(line);
        boolean hasDirtyDraft = this.editBox != null
                && !Objects.equals(this.editBox.getValue().trim(), (line.currentTranslation() == null ? "" : line.currentTranslation().trim()));

        TranslationManager.pushSkipLiterals();
        try {
            graphics.drawCenteredString(
                    this.font,
                    "§b" + line.label() + " " + tierBadge + " §7(" + (selectedIndex + 1) + "/" + lines.size() + ")"
                            + (hasDirtyDraft ? " §e*" : ""),
                    winX + winW / 2,
                    winY + 25,
                    0xFFFFFF
            );

            String origLine = "§7ต้นฉบับ: §f" + fitByWidth(this.font, line.originalText(), Math.max(40, innerW - 42));
            String ctxSuffix = " §7[" + line.context() + "]";
            int ctxW = this.font.width(ctxSuffix);
            String keyLine = "§8Key: " + fitByWidth(this.font, line.cacheKey(), Math.max(36, innerW - ctxW - 28)) + ctxSuffix;

            graphics.drawString(this.font, origLine, innerX, winY + 40, 0xFFFFFF);
            graphics.drawString(this.font, keyLine, innerX, winY + 51, 0xAAAAAA);

            if (statusText != null && !statusText.isBlank()) {
                int statusY = glossaryMode ? (winY + winH - 36) : (winY + 144);
                graphics.drawCenteredString(this.font, fitByWidth(this.font, statusText, innerW), winX + winW / 2, statusY, 0xFFFFFF);
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }

        super.render(graphics, mouseX, mouseY, delta);
    }

    private static String formatTierBadge(LiveEditorManager.EditableLine line) {
        String key = null;
        if (TranslationManager.hasCached(line.cacheKey())) {
            key = line.cacheKey();
        } else if (line.altCacheKey() != null && TranslationManager.hasCached(line.altCacheKey())) {
            key = line.altCacheKey();
        }
        if (key == null) {
            return "§8[ยังไม่แปล]";
        }
        String tier = TranslationManager.getSourceTier(key);
        if (TranslationManager.SOURCE_MANUAL.equals(tier)) {
            return "§d[แก้เอง]";
        }
        if (TranslationManager.SOURCE_AI.equals(tier)) {
            return "§a[AI]";
        }
        return "§7[Google]";
    }

    @Override
    public void onClose() {
        this.aiRequestToken++;
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    private static String fitByWidth(Font font, String s, int maxPx) {
        if (s == null) return "";
        String clean = s.replace("\n", " ");
        if (maxPx <= 12 || font.width(clean) <= maxPx) {
            return clean;
        }
        int ellW = font.width("...");
        String sub = font.plainSubstrByWidth(clean, Math.max(8, maxPx - ellW));
        return sub.length() < clean.length() ? (sub + "...") : sub;
    }
}