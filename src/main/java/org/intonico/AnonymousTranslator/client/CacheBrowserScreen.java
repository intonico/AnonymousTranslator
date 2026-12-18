package org.intonico.anonymoustranslator.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.intonico.anonymoustranslator.DynamicNumberMasker;
import org.intonico.anonymoustranslator.IconPreserver;
import org.intonico.anonymoustranslator.PlaceholderGuard;
import org.intonico.anonymoustranslator.TranslationManager;

public class CacheBrowserScreen extends Screen {
    private static final int ROW_H = 22;
    private static final String[] TIER_FILTERS = {"all", TranslationManager.SOURCE_MANUAL, TranslationManager.SOURCE_AI, TranslationManager.SOURCE_GOOGLE};

    private final Screen parent;
    private final ModWindowController window = new ModWindowController(UiLayoutManager.WIN_BROWSER, 336, 246, 286, 178);
    private final ModWindowController.ScrollbarState scrollbar = new ModWindowController.ScrollbarState();

    private List<TranslationManager.CacheBrowserEntry> allEntries = List.of();
    private List<TranslationManager.CacheBrowserEntry> filtered = List.of();

    private int tierFilterIndex = 0;
    private boolean replaceMode = false;
    private boolean includeManualInReplace = false;
    private boolean markReplaceAsOverride = true;
    private boolean replaceArmed = false;

    private int selectedIndex = -1;
    private int listScroll = 0;
    private int maxListScroll = 0;
    private int previewReplaceCount = 0;

    private boolean listDragging = false;
    private boolean listDragMoved = false;
    private int listDragStartY = 0;
    private int listDragStartScroll = 0;
    private int pendingClickIndex = -1;

    private String searchDraft = "";
    private String editDraft = "";
    private boolean hasEditDraft = false;
    private String findDraft = "";
    private String replaceDraft = "";
    private String pendingFocusId = "search";
    private String statusText = "";

    private EditBox searchBox;
    private EditBox editBox;
    private EditBox findBox;
    private EditBox replaceBox;
    private Button tierFilterBtn;
    private Button modeToggleBtn;
    private Button saveBtn;
    private Button copyOrigBtn;
    private Button deleteBtn;
    private Button includeManualBtn;
    private Button markOverrideBtn;
    private Button executeReplaceBtn;

    public CacheBrowserScreen(Screen parent) {
        super(Component.literal("AnonymousTranslator Cache Browser"));
        this.parent = parent;
        reloadSnapshot();
    }

    private void reloadSnapshot() {
        List<TranslationManager.CacheBrowserEntry> snap = TranslationManager.snapshotBrowserEntries();
        snap.sort(Comparator
                .comparingInt((TranslationManager.CacheBrowserEntry e) -> tierRank(e.sourceTier()))
                .thenComparing(e -> cleanDisplayText(e.originalDisplay()), String.CASE_INSENSITIVE_ORDER));
        this.allEntries = snap;
        applyFilter();
    }

    private static int tierRank(String tier) {
        if (TranslationManager.SOURCE_MANUAL.equals(tier)) return 0;
        if (TranslationManager.SOURCE_AI.equals(tier)) return 1;
        return 2;
    }

    private int listTop() { return this.window.y() + 43; }
    private int listBottom() { return this.window.y() + this.window.height() - 86; }
    private int listInnerX() { return this.window.x() + 8; }
    private int listInnerW() { return Math.max(200, this.window.width() - 16); }
    private int barTrackX() { return listInnerX() + listInnerW() - 7; }
    private int barTrackY() { return listTop() + 2; }
    private int barTrackW() { return 5; }
    private int barTrackH() { return Math.max(16, (listBottom() - listTop()) - 4); }
    private int totalListContentH() { return Math.max(1, this.filtered.size() * ROW_H); }

    @Override
    protected void init() {
        this.setFocused(null);
        syncDraftsFromBoxes();
        this.searchBox = null;
        this.editBox = null;
        this.findBox = null;
        this.replaceBox = null;
        this.saveBtn = null;
        this.copyOrigBtn = null;
        this.deleteBtn = null;

        this.window.resolveBounds(this.width, this.height);
        int winX = this.window.x();
        int winY = this.window.y();
        int winW = this.window.width();

        int innerX = winX + 8;
        int innerW = Math.max(200, winW - 16);
        int topBarY = winY + 22;

        int tierW = 72;
        int modeW = 84;
        int searchW = Math.max(70, innerW - tierW - modeW - 6);

        this.searchBox = new EditBox(this.font, innerX, topBarY, searchW, 17, Component.literal("Search"));
        this.searchBox.setMaxLength(256);
        this.searchBox.setHint(Component.literal("§8ค้นหา EN / TH / Key... (Ctrl+F)"));
        this.searchBox.setValue(this.searchDraft);
        this.searchBox.setResponder(val -> {
            this.searchDraft = val;
            this.selectedIndex = -1;
            this.listScroll = 0;
            applyFilter();
            refreshSelectionBox();
        });
        this.addRenderableWidget(this.searchBox);

        this.tierFilterBtn = this.addRenderableWidget(
                Button.builder(Component.literal(tierFilterLabel()), b -> cycleTierFilter())
                        .bounds(innerX + searchW + 3, topBarY, tierW, 17).build()
        );

        this.modeToggleBtn = this.addRenderableWidget(
                Button.builder(Component.literal(replaceMode ? "§b✏ โหมดแก้คำ" : "§e🔁 แทนที่ทั้งแคช"), b -> toggleMode())
                        .bounds(innerX + searchW + tierW + 6, topBarY, innerW - searchW - tierW - 6, 17).build()
        );

        int panelTop = listBottom() + 4;
        if (!replaceMode) {
            TranslationManager.CacheBrowserEntry sel = selectedEntry();
            String val = this.hasEditDraft ? this.editDraft : (sel != null ? sel.translatedText() : "");
            this.editBox = new EditBox(this.font, innerX, panelTop + 21, innerW, 17, Component.literal("Edit Value"));
            this.editBox.setMaxLength(2048);
            this.editBox.setValue(val != null ? val : "");
            this.editBox.setResponder(v -> {
                this.editDraft = v;
                this.hasEditDraft = true;
            });
            this.addRenderableWidget(this.editBox);

            int bGap = 3;
            int avail4 = innerW - bGap * 3;
            int w1 = Math.round(avail4 * 0.28f);
            int w2 = Math.round(avail4 * 0.26f);
            int w3 = Math.round(avail4 * 0.26f);
            int w4 = avail4 - w1 - w2 - w3;

            this.saveBtn = this.addRenderableWidget(
                    Button.builder(Component.literal("§a✔ บันทึก"), b -> saveSelectedEdit())
                            .bounds(innerX, panelTop + 42, w1, 18).build()
            );
            this.copyOrigBtn = this.addRenderableWidget(
                    Button.builder(Component.literal("§f📋 ต้นฉบับ"), b -> copySelectedOriginal())
                            .bounds(innerX + w1 + bGap, panelTop + 42, w2, 18).build()
            );
            this.deleteBtn = this.addRenderableWidget(
                    Button.builder(Component.literal("§e↩ ลบคำนี้"), b -> deleteSelectedEntry())
                            .bounds(innerX + w1 + w2 + bGap * 2, panelTop + 42, w3, 18).build()
            );
            this.addRenderableWidget(
                    Button.builder(Component.literal("§c✖ ปิด"), b -> onClose())
                            .bounds(innerX + w1 + w2 + w3 + bGap * 3, panelTop + 42, w4, 18).build()
            );
            updateEditButtonsState();
        } else {
            int halfW = (innerW - 6) / 2;
            this.findBox = new EditBox(this.font, innerX, panelTop + 11, halfW, 16, Component.literal("Find"));
            this.findBox.setMaxLength(256);
            this.findBox.setHint(Component.literal("§8คำเดิมในคำแปลไทย"));
            this.findBox.setValue(this.findDraft);
            this.findBox.setResponder(val -> {
                this.findDraft = val;
                this.replaceArmed = false;
                updateReplacePreview();
            });
            this.addRenderableWidget(this.findBox);

            this.replaceBox = new EditBox(this.font, innerX + halfW + 6, panelTop + 11, innerW - halfW - 6, 16, Component.literal("Replace"));
            this.replaceBox.setMaxLength(256);
            this.replaceBox.setHint(Component.literal("§8คำใหม่ที่จะแทน"));
            this.replaceBox.setValue(this.replaceDraft);
            this.replaceBox.setResponder(val -> {
                this.replaceDraft = val;
                this.replaceArmed = false;
                updateReplaceButtonLabel();
            });
            this.addRenderableWidget(this.replaceBox);

            int bGap = 4;
            int w1 = Math.round((innerW - bGap * 2) * 0.33f);
            int w2 = Math.round((innerW - bGap * 2) * 0.33f);
            int w3 = innerW - w1 - w2 - bGap * 2;
            this.includeManualBtn = this.addRenderableWidget(
                    Button.builder(Component.literal(includeManualBtnLabel()), b -> {
                        this.includeManualInReplace = !this.includeManualInReplace;
                        this.replaceArmed = false;
                        b.setMessage(Component.literal(includeManualBtnLabel()));
                        updateReplacePreview();
                    }).bounds(innerX, panelTop + 31, w1, 17).build()
            );

            this.markOverrideBtn = this.addRenderableWidget(
                    Button.builder(Component.literal(markOverrideBtnLabel()), b -> {
                        this.markReplaceAsOverride = !this.markReplaceAsOverride;
                        b.setMessage(Component.literal(markOverrideBtnLabel()));
                    }).bounds(innerX + w1 + bGap, panelTop + 31, w2, 17).build()
            );

            this.executeReplaceBtn = this.addRenderableWidget(
                    Button.builder(Component.literal("§e⚡ แทนที่ทั้งหมด"), b -> executeBatchReplace())
                            .bounds(innerX + w1 + w2 + bGap * 2, panelTop + 31, w3, 17).build()
            );

            int closeW = Math.min(82, innerW / 3);
            this.addRenderableWidget(
                    Button.builder(Component.literal("§c✖ ปิด"), b -> onClose())
                            .bounds(innerX + innerW - closeW, panelTop + 51, closeW, 17).build()
            );

            updateReplacePreview();
        }

        recomputeMaxScroll();
        restoreFocusAfterInit();
    }

    private void syncDraftsFromBoxes() {
        if (this.searchBox != null) this.searchDraft = this.searchBox.getValue();
        if (this.editBox != null) this.editDraft = this.editBox.getValue();
        if (this.findBox != null) this.findDraft = this.findBox.getValue();
        if (this.replaceBox != null) this.replaceDraft = this.replaceBox.getValue();
    }

    private String captureFocusId() {
        GuiEventListener f = this.getFocused();
        if (f == this.editBox) return "edit";
        if (f == this.findBox) return "find";
        if (f == this.replaceBox) return "replace";
        if (f == this.searchBox) return "search";
        return null;
    }

    private void restoreFocusAfterInit() {
        String id = this.pendingFocusId;
        this.pendingFocusId = null;
        EditBox target = switch (id != null ? id : "") {
            case "edit" -> this.editBox;
            case "find" -> this.findBox;
            case "replace" -> this.replaceBox;
            case "search" -> this.searchBox;
            default -> null;
        };
        if (target != null) {
            this.setInitialFocus(target);
        }
    }

    private String tierFilterLabel() {
        return switch (TIER_FILTERS[tierFilterIndex]) {
            case TranslationManager.SOURCE_MANUAL -> "§dแก้เอง";
            case TranslationManager.SOURCE_AI -> "§aเฉพาะ AI";
            case TranslationManager.SOURCE_GOOGLE -> "§7Google";
            default -> "§fทั้งหมด";
        };
    }

    private String includeManualBtnLabel() {
        return "รวมแก้เอง: " + (includeManualInReplace ? "§aON" : "§cOFF");
    }

    private String markOverrideBtnLabel() {
        return "ล็อกแก้เอง: " + (markReplaceAsOverride ? "§aON" : "§7OFF");
    }

    private void cycleTierFilter() {
        tierFilterIndex = (tierFilterIndex + 1) % TIER_FILTERS.length;
        if (this.tierFilterBtn != null) {
            this.tierFilterBtn.setMessage(Component.literal(tierFilterLabel()));
        }
        this.selectedIndex = -1;
        this.listScroll = 0;
        this.scrollbar.dragging = false;
        this.listDragging = false;
        this.listDragMoved = false;
        this.pendingClickIndex = -1;
        this.editDraft = "";
        this.hasEditDraft = false;
        applyFilter();
        refreshSelectionBox();
    }

    private void toggleMode() {
        syncDraftsFromBoxes();
        this.replaceMode = !this.replaceMode;
        this.replaceArmed = false;
        this.scrollbar.dragging = false;
        this.listDragging = false;
        this.listDragMoved = false;
        this.pendingClickIndex = -1;
        this.pendingFocusId = this.replaceMode ? "find" : "search";
        this.statusText = "";
        this.clearWidgets();
        this.setFocused(null);
        this.init();
    }

    private void applyFilter() {
        String q = (this.searchDraft == null) ? "" : this.searchDraft.trim().toLowerCase(Locale.ROOT);
        String tierFilter = TIER_FILTERS[tierFilterIndex];

        List<TranslationManager.CacheBrowserEntry> next = new ArrayList<>();
        for (TranslationManager.CacheBrowserEntry entry : this.allEntries) {
            if (!"all".equals(tierFilter) && !tierFilter.equals(entry.sourceTier())) {
                continue;
            }
            if (!q.isEmpty()) {
                String cleanOrig = cleanDisplayText(entry.originalDisplay()).toLowerCase(Locale.ROOT);
                String cleanTrans = cleanDisplayText(entry.translatedText()).toLowerCase(Locale.ROOT);
                boolean match = entry.cacheKey().toLowerCase(Locale.ROOT).contains(q)
                        || cleanOrig.contains(q)
                        || cleanTrans.contains(q);
                if (!match) continue;
            }
            next.add(entry);
        }
        this.filtered = next;
        recomputeMaxScroll();
    }

    private void recomputeMaxScroll() {
        int viewH = Math.max(20, listBottom() - listTop());
        int totalH = this.filtered.size() * ROW_H;
        this.maxListScroll = Math.max(0, totalH - viewH);
        if (this.listScroll > this.maxListScroll) {
            this.listScroll = this.maxListScroll;
        }
    }

    private void ensureRowVisible(int idx) {
        if (idx < 0 || idx >= filtered.size()) return;
        int viewH = Math.max(20, listBottom() - listTop());
        int rowTop = idx * ROW_H;
        int rowBottom = rowTop + ROW_H;
        if (rowTop < this.listScroll) {
            this.listScroll = rowTop;
        } else if (rowBottom > this.listScroll + viewH) {
            this.listScroll = Math.min(this.maxListScroll, rowBottom - viewH);
        }
    }

    private TranslationManager.CacheBrowserEntry selectedEntry() {
        if (selectedIndex < 0 || selectedIndex >= filtered.size()) {
            return null;
        }
        return filtered.get(selectedIndex);
    }

    private void selectListRow(int idx) {
        if (idx < 0 || idx >= filtered.size()) {
            return;
        }
        this.selectedIndex = idx;
        if (!replaceMode) {
            refreshSelectionBox();
        } else if (this.findBox != null && (this.findDraft == null || this.findDraft.isEmpty())) {
            this.findBox.setValue(cleanDisplayText(filtered.get(idx).translatedText()));
        }
    }

    private void refreshSelectionBox() {
        TranslationManager.CacheBrowserEntry sel = selectedEntry();
        this.editDraft = (sel != null) ? sel.translatedText() : "";
        if (this.editBox != null) {
            this.editBox.setValue(this.editDraft);
        }
        this.hasEditDraft = false;
        if (sel != null && (sel.cacheKey().contains("§x§4§1§5§4") || sel.cacheKey().contains("§x§7§C§A§F"))) {
            this.statusText = "§7รายการ Multi-span: คงแท็กสี §x§4§1§5§4§0§... ไว้ หรือแก้แบบง่ายใน Alt+T";
        } else {
            this.statusText = "";
        }
        updateEditButtonsState();
    }

    private void updateEditButtonsState() {
        boolean hasSel = selectedEntry() != null;
        if (this.saveBtn != null) this.saveBtn.active = hasSel;
        if (this.copyOrigBtn != null) this.copyOrigBtn.active = hasSel;
        if (this.deleteBtn != null) this.deleteBtn.active = hasSel;
    }

    private void copySelectedOriginal() {
        TranslationManager.CacheBrowserEntry sel = selectedEntry();
        if (sel == null) return;
        String orig = cleanDisplayText(sel.originalDisplay());
        if (Screen.hasShiftDown()) {
            if (this.minecraft != null) {
                this.minecraft.keyboardHandler.setClipboard(orig);
            }
            this.statusText = "§a✔ คัดลอกต้นฉบับลง Clipboard แล้ว!";
            return;
        }
        this.editDraft = orig;
        this.hasEditDraft = true;
        if (this.editBox != null) {
            this.editBox.setValue(orig);
            this.setFocused(this.editBox);
        }
        this.statusText = "§b📋 นำต้นฉบับใส่ช่องแก้ไขแล้ว (Shift+คลิก = Clipboard)";
    }

    private void saveSelectedEdit() {
        TranslationManager.CacheBrowserEntry sel = selectedEntry();
        if (sel == null || this.editBox == null) return;

        String rawNew = this.editBox.getValue().trim();
        if (rawNew.isBlank()) {
            this.statusText = "§cกรุณากรอกคำแปล หรือกดลบคำแปลนี้แทน";
            return;
        }
        String normalized = DynamicNumberMasker.normalizeTokens(rawNew);
        if (normalized.contains("{{AT") || normalized.contains("{{TC") || normalized.contains("⟦")) {
            this.statusText = "§c⚠ ห้ามมีโทเคน {{AT}} / {{TC}} ที่ยังไม่สมบูรณ์ในคำแปล!";
            return;
        }
        if (hasMalformedMultiSpanTag(sel.cacheKey(), normalized)) {
            this.statusText = "§c⚠ แท็กสี Multi-span §x§4§1§5§4§0§... ไม่สมบูรณ์ (ลองแก้ผ่าน Alt+T แทน)";
            return;
        }
        if (!DynamicNumberMasker.preservesAllTokens(sel.cacheKey(), normalized)) {
            this.statusText = "§c⚠ ห้ามลบโทเคน {{N0}} / {{R0}} ออกจากคำแปล!";
            return;
        }
        if (!PlaceholderGuard.preservesFormatSpecifiers(sel.originalDisplay(), normalized)) {
            this.statusText = "§c⚠ ตัวแปร %s / %d ไม่ครบตามต้นฉบับ!";
            return;
        }

        String finalValue = IconPreserver.restoreMissingPuaIcons(sel.originalDisplay(), normalized);
        TranslationManager.putManualOverride(sel.cacheKey(), finalValue);
        TranslationManager.bumpLayoutGeneration();
        LiveEditorManager.invalidateFingerprint();
        TranslationManager.saveDiskCacheAsync();
        BilingualSearchManager.requestDelayedSync(false);

        String keptKey = sel.cacheKey();
        reloadSnapshot();
        reselectKey(keptKey);
        this.statusText = "§a✔ บันทึกคำแปลแก้เองแล้ว!";
    }

    private static boolean hasMalformedMultiSpanTag(String key, String value) {
        boolean keyTagged = key.contains("§x§4§1§5§4") || key.contains("§x§7§C§A§F");
        boolean valTagged = value.contains("§x§4§1§5§4") || value.contains("§x§7§C§A§F");
        if (!valTagged) {
            return false;
        }
        if (!keyTagged) {
            return true;
        }
        String stripped = ComponentTranslator.stripSpanTags(value);
        return stripped.contains("§x§4§1§5§4") || stripped.contains("§x§7§C§A§F");
    }

    private void deleteSelectedEntry() {
        TranslationManager.CacheBrowserEntry sel = selectedEntry();
        if (sel == null) return;

        TranslationManager.removeOverrideAndCache(sel.cacheKey());
        LiveEditorManager.invalidateFingerprint();
        TranslationManager.saveDiskCacheAsync();
        BilingualSearchManager.requestDelayedSync(false);

        this.selectedIndex = -1;
        this.editDraft = "";
        this.hasEditDraft = false;
        reloadSnapshot();
        refreshSelectionBox();
        this.statusText = "§e↩ ลบคำแปลออกจากแคชแล้ว";
    }

    private void reselectKey(String key) {
        this.selectedIndex = -1;
        for (int i = 0; i < filtered.size(); i++) {
            if (filtered.get(i).cacheKey().equals(key)) {
                this.selectedIndex = i;
                break;
            }
        }
        refreshSelectionBox();
    }

    private void updateReplacePreview() {
        this.previewReplaceCount = TranslationManager.countBatchReplaceMatches(this.findDraft, this.includeManualInReplace);
        updateReplaceButtonLabel();
        if (this.findDraft == null || this.findDraft.isEmpty()) {
            this.statusText = "§7พิมพ์คำไทยที่อยากแก้ไขจำนวนมากในช่องซ้าย";
        } else if (this.previewReplaceCount == 0) {
            this.statusText = "§7ไม่พบคำว่า \"" + fitChars(this.findDraft, 20) + "\" ในแคชที่เลือก";
        } else {
            this.statusText = "§eพบ §f" + String.format("%,d", this.previewReplaceCount) + " §eรายการที่มีคำว่า \"" + fitChars(this.findDraft, 16) + "\"";
        }
    }

    private void updateReplaceButtonLabel() {
        if (this.executeReplaceBtn == null) return;
        this.executeReplaceBtn.active = (this.previewReplaceCount > 0)
                && this.findDraft != null && !this.findDraft.isEmpty()
                && this.replaceDraft != null && !this.findDraft.equals(this.replaceDraft);
        if (this.replaceArmed) {
            this.executeReplaceBtn.setMessage(Component.literal("§4§l✔ ยืนยัน (" + previewReplaceCount + ")"));
        } else {
            this.executeReplaceBtn.setMessage(Component.literal("§e⚡ แทนที่ทั้งหมด"));
        }
    }

    private void executeBatchReplace() {
        if (this.findDraft == null || this.findDraft.isEmpty() || this.replaceDraft == null || this.findDraft.equals(this.replaceDraft)) {
            return;
        }
        if (this.previewReplaceCount <= 0) {
            this.statusText = "§7ไม่พบรายการที่จะแทนที่";
            return;
        }
        if (!this.replaceArmed) {
            this.replaceArmed = true;
            updateReplaceButtonLabel();
            this.statusText = "§c⚠ กดปุ่ม ยืนยัน อีกครั้งเพื่อแทนที่ " + String.format("%,d", previewReplaceCount) + " รายการทันที";
            return;
        }

        int replaced = TranslationManager.batchReplace(
                this.findDraft,
                this.replaceDraft,
                this.includeManualInReplace,
                this.markReplaceAsOverride
        );
        this.replaceArmed = false;
        LiveEditorManager.invalidateFingerprint();
        reloadSnapshot();
        updateReplacePreview();
        this.statusText = "§a✔ แทนที่คำแปลสำเร็จทั้งหมด §e" + String.format("%,d", replaced) + " §aรายการ!";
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
        syncDraftsFromBoxes();
        this.clearWidgets();
        this.setFocused(null);
        this.init();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.window.mouseClicked(mouseX, mouseY, button, this::relayoutWindow, this::onClose)) {
            return true;
        }
        int top = listTop();
        int bottom = listBottom();
        int listH = Math.max(20, bottom - top);
        int barScroll = this.scrollbar.handleMouseClicked(
                mouseX, mouseY, button,
                barTrackX(), barTrackY(), barTrackW(), barTrackH(),
                this.listScroll, this.maxListScroll, totalListContentH(), listH
        );
        if (barScroll >= 0) {
            this.listScroll = barScroll;
            this.setFocused(null);
            return true;
        }

        if (button == 0) {
            int innerX = listInnerX();
            int rightBound = barTrackX() - 3;
            if (mouseX >= innerX && mouseX < rightBound && mouseY >= top && mouseY <= bottom) {
                int relY = (int) (mouseY - top) + this.listScroll;
                int idx = relY / ROW_H;
                this.listDragging = true;
                this.listDragMoved = false;
                this.listDragStartY = (int) Math.round(mouseY);
                this.listDragStartScroll = this.listScroll;
                this.pendingClickIndex = (idx >= 0 && idx < filtered.size()) ? idx : -1;
                this.setFocused(null);
                return true;
            }
        }
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        if (!handled) {
            this.setFocused(null);
        }
        return handled;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.window.mouseDragged(mouseX, mouseY, button, this::shiftAllWidgets, this::relayoutWindow)) {
            return true;
        }
        int listH = Math.max(20, listBottom() - listTop());
        int barScroll = this.scrollbar.handleMouseDragged(
                mouseY, button,
                barTrackY(), barTrackH(),
                this.maxListScroll, totalListContentH(), listH
        );
        if (barScroll >= 0) {
            this.listScroll = barScroll;
            return true;
        }
        if (button == 0 && this.listDragging) {
            int dy = (int) Math.round(mouseY) - this.listDragStartY;
            if (!this.listDragMoved && Math.abs(dy) > 4) {
                this.listDragMoved = true;
            }
            if (this.listDragMoved && this.maxListScroll > 0) {
                this.listScroll = Math.max(0, Math.min(this.maxListScroll, this.listDragStartScroll - dy));
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.window.mouseReleased(button)) {
            return true;
        }
        if (this.scrollbar.handleMouseReleased(button)) {
            return true;
        }
        if (button == 0 && this.listDragging) {
            boolean wasClick = !this.listDragMoved;
            int idx = this.pendingClickIndex;
            this.listDragging = false;
            this.listDragMoved = false;
            this.pendingClickIndex = -1;
            if (wasClick && idx >= 0 && idx < filtered.size()) {
                selectListRow(idx);
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int top = listTop();
        int bottom = listBottom();
        if (this.maxListScroll > 0 && mouseY >= top && mouseY <= bottom) {
            this.listScroll = Math.max(0, Math.min(this.maxListScroll, this.listScroll - (int) Math.round(delta * ROW_H * 2.0)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 70 && Screen.hasControlDown() && this.searchBox != null) {
            this.setFocused(this.searchBox);
            this.searchBox.moveCursorToEnd();
            return true;
        }
        if (keyCode == 83 && Screen.hasControlDown() && !replaceMode) {
            saveSelectedEdit();
            return true;
        }
        if ((keyCode == 257 || keyCode == 335) && !replaceMode && this.editBox != null && this.editBox.isFocused()) {
            saveSelectedEdit();
            return true;
        }
        if ((keyCode == 264 || keyCode == 265 || keyCode == 266 || keyCode == 267) && !filtered.isEmpty()) {
            int step = (keyCode == 266 || keyCode == 267) ? 6 : 1;
            boolean down = (keyCode == 264 || keyCode == 267);
            int nextIdx;
            if (this.selectedIndex < 0 || this.selectedIndex >= filtered.size()) {
                nextIdx = down ? 0 : (filtered.size() - 1);
            } else {
                int delta = down ? step : -step;
                nextIdx = Math.max(0, Math.min(filtered.size() - 1, this.selectedIndex + delta));
            }
            selectListRow(nextIdx);
            ensureRowVisible(nextIdx);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fillGradient(0, 0, this.width, this.height, -1072689136, -804253680);

        this.window.renderWindowChrome(
                graphics, this.font,
                "§6§l🔎 [AnonymousTranslator] คลังคำแปล & ค้นหา/แทนที่",
                mouseX, mouseY, 0xAA38BDF8
        );

        int winX = this.window.x();
        int winW = this.window.width();
        int innerX = listInnerX();
        int innerW = listInnerW();
        int top = listTop();
        int bottom = listBottom();
        int listH = Math.max(20, bottom - top);
        int trackX = barTrackX();
        int rowRight = (this.maxListScroll > 0) ? (trackX - 2) : (innerX + innerW - 2);

        TranslationManager.pushSkipLiterals();
        try {
            graphics.fill(innerX, top, innerX + innerW, bottom, 0x880E121C);
            graphics.renderOutline(innerX, top, innerW, listH, 0x6638BDF8);

            int textMaxW = Math.max(70, rowRight - innerX - 10);
            graphics.enableScissor(innerX + 1, top + 1, innerX + innerW - 1, bottom - 1);
            int firstVisible = Math.max(0, this.listScroll / ROW_H);
            int lastVisible = Math.min(filtered.size() - 1, (this.listScroll + listH) / ROW_H + 1);
            for (int i = firstVisible; i <= lastVisible; i++) {
                int rowY = top + i * ROW_H - this.listScroll;
                TranslationManager.CacheBrowserEntry item = filtered.get(i);
                boolean isSel = (i == selectedIndex);
                boolean hovered = !this.listDragMoved && !this.scrollbar.dragging
                        && mouseX >= innerX && mouseX < rowRight
                        && mouseY >= rowY && mouseY < rowY + ROW_H
                        && mouseY >= top && mouseY <= bottom;

                int bg = isSel ? 0xAA254068 : (hovered ? 0x661C2436 : (i % 2 == 0 ? 0x33161B26 : 0x220E121A));
                graphics.fill(innerX + 1, rowY, rowRight, rowY + ROW_H - 1, bg);

                String badge = formatBadge(item.sourceTier());
                int badgeW = this.font.width(badge + " ");
                String origFit = fitByWidth(this.font, cleanDisplayText(item.originalDisplay()), Math.max(40, textMaxW - badgeW));
                String transFit = fitByWidth(this.font, cleanDisplayText(item.translatedText()), Math.max(40, textMaxW - 14));

                graphics.drawString(this.font, badge + " §f" + origFit, innerX + 4, rowY + 2, 0xFFFFFF, false);
                graphics.drawString(this.font, "§a→ §7" + transFit, innerX + 6, rowY + 11, 0xDDDDDD, false);
            }
            graphics.disableScissor();

            this.scrollbar.render(
                    graphics,
                    trackX, barTrackY(), barTrackW(), barTrackH(),
                    this.listScroll, this.maxListScroll, totalListContentH(), listH,
                    mouseX, mouseY, 0xCC38BDF8
            );

            int panelTop = bottom + 4;
            if (!replaceMode) {
                TranslationManager.CacheBrowserEntry sel = selectedEntry();
                if (sel != null) {
                    String origStr = "§7ต้นฉบับ: §f" + fitByWidth(this.font, cleanDisplayText(sel.originalDisplay()), innerW - 44);
                    String countSuffix = " §7(" + filtered.size() + "/" + allEntries.size() + ")";
                    int countW = this.font.width(countSuffix);
                    String keyStr = "§8Key: " + fitByWidth(this.font, cleanDisplayText(sel.cacheKey()), Math.max(40, innerW - countW - 32)) + countSuffix;
                    graphics.drawString(this.font, origStr, innerX, panelTop, 0xFFFFFF, false);
                    graphics.drawString(this.font, keyStr, innerX, panelTop + 10, 0xAAAAAA, false);
                } else {
                    String info = "§7คลิกเลือก, ↑↓ หรือลากขึ้น-ลง §8(แสดง " + filtered.size() + " จาก " + allEntries.size() + " รายการ)";
                    graphics.drawString(this.font, fitByWidth(this.font, info, innerW), innerX, panelTop + 4, 0xCCCCCC, false);
                }
                if (this.statusText != null && !this.statusText.isBlank()) {
                    graphics.drawCenteredString(this.font, fitByWidth(this.font, this.statusText, innerW), winX + winW / 2, panelTop + 63, 0xFFFFFF);
                }
            } else {
                int halfW = (innerW - 6) / 2;
                graphics.drawString(this.font, "§7คำเดิมในคำแปลไทย:", innerX, panelTop, 0xCCCCCC, false);
                graphics.drawString(this.font, "§7แทนที่ด้วย:", innerX + halfW + 6, panelTop, 0xCCCCCC, false);
                if (this.statusText != null && !this.statusText.isBlank()) {
                    int closeReserve = Math.min(82, innerW / 3) + 6;
                    graphics.drawString(this.font, fitByWidth(this.font, this.statusText, Math.max(40, innerW - closeReserve)), innerX, panelTop + 55, 0xFFFFFF, false);
                }
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }

        super.render(graphics, mouseX, mouseY, delta);
    }

    private static String cleanDisplayText(String s) {
        return (s == null) ? "" : ComponentTranslator.stripSpanTags(s);
    }

    private static String formatBadge(String tier) {
        if (TranslationManager.SOURCE_MANUAL.equals(tier)) return "§d[แก้เอง]";
        if (TranslationManager.SOURCE_AI.equals(tier)) return "§a[AI]";
        return "§7[GG]";
    }

    @Override
    public void onClose() {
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

    private static String fitChars(String s, int maxLen) {
        if (s == null) return "";
        String clean = s.replace("\n", " ");
        return clean.length() > maxLen ? clean.substring(0, maxLen) + "..." : clean;
    }
}
