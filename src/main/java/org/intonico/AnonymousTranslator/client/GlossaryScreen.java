package org.intonico.anonymoustranslator.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.intonico.anonymoustranslator.GlossaryManager;
import org.intonico.anonymoustranslator.TranslationManager;

public class GlossaryScreen extends Screen {
    private static final int ROW_H = 19;

    private record TermRow(String en, String th, boolean suggestion) {}

    private final Screen parent;
    private final ModWindowController window = new ModWindowController(UiLayoutManager.WIN_GLOSSARY, 332, 244, 286, 174);
    private final ModWindowController.ScrollbarState scrollbar = new ModWindowController.ScrollbarState();

    private boolean suggestionMode = false;
    private List<TermRow> allRows = List.of();
    private List<TermRow> filtered = List.of();

    private int selectedIndex = -1;
    private String selectedOriginalEn = null;
    private int listScroll = 0;
    private int maxListScroll = 0;

    private boolean listDragging = false;
    private boolean listDragMoved = false;
    private int listDragStartY = 0;
    private int listDragStartScroll = 0;
    private int pendingClickIndex = -1;

    private String searchDraft = "";
    private String enDraft = "";
    private String thDraft = "";
    private String pendingFocusId = "search";
    private String statusText = "";

    private EditBox searchBox;
    private EditBox enBox;
    private EditBox thBox;
    private Button modeBtn;
    private Button saveBtn;
    private Button deleteBtn;

    public GlossaryScreen(Screen parent) {
        super(Component.literal("AnonymousTranslator Glossary Manager"));
        this.parent = parent;
        reloadRows();
    }

    private void reloadRows() {
        List<TermRow> rows = new ArrayList<>();
        if (!suggestionMode) {
            Map<String, String> custom = GlossaryManager.getCustomTermsSnapshot();
            for (Map.Entry<String, String> kv : custom.entrySet()) {
                rows.add(new TermRow(kv.getKey(), kv.getValue(), false));
            }
            rows.sort(Comparator.comparing(TermRow::en, String.CASE_INSENSITIVE_ORDER));
        } else {
            for (Map.Entry<String, String> kv : GlossaryManager.suggestTermsFromOverrides(100)) {
                rows.add(new TermRow(kv.getKey(), kv.getValue(), true));
            }
        }
        this.allRows = rows;
        applyFilter();
    }

    private int listTop() { return this.window.y() + 43; }
    private int listBottom() { return this.window.y() + this.window.height() - 82; }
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
        this.enBox = null;
        this.thBox = null;

        this.window.resolveBounds(this.width, this.height);
        int winX = this.window.x();
        int winY = this.window.y();
        int winW = this.window.width();

        int innerX = winX + 8;
        int innerW = Math.max(200, winW - 16);
        int topBarY = winY + 22;
        int modeW = 120;
        int searchW = Math.max(70, innerW - modeW - 4);

        this.searchBox = new EditBox(this.font, innerX, topBarY, searchW, 17, Component.literal("Search"));
        this.searchBox.setMaxLength(128);
        this.searchBox.setHint(Component.literal("§8ค้นหาศัพท์ EN / TH... (Ctrl+F)"));
        this.searchBox.setValue(this.searchDraft);
        this.searchBox.setResponder(val -> {
            this.searchDraft = val;
            this.selectedIndex = -1;
            this.listScroll = 0;
            applyFilter();
        });
        this.addRenderableWidget(this.searchBox);

        this.modeBtn = this.addRenderableWidget(
                Button.builder(Component.literal(suggestionMode ? "§b📖 ศัพท์ของคุณ" : "§e✨ แนะนำจากที่แก้"), b -> toggleMode())
                        .bounds(innerX + searchW + 4, topBarY, innerW - searchW - 4, 17).build()
        );

        int panelTop = listBottom() + 4;
        int enW = Math.round((innerW - 4) * 0.44f);
        int thW = innerW - enW - 4;

        this.enBox = new EditBox(this.font, innerX, panelTop + 11, enW, 17, Component.literal("EN"));
        this.enBox.setMaxLength(128);
        this.enBox.setHint(Component.literal("§8คำศัพท์ EN"));
        this.enBox.setValue(this.enDraft);
        this.addRenderableWidget(this.enBox);

        this.thBox = new EditBox(this.font, innerX + enW + 4, panelTop + 11, thW, 17, Component.literal("TH"));
        this.thBox.setMaxLength(128);
        this.thBox.setHint(Component.literal("§8คำแปล TH"));
        this.thBox.setValue(this.thDraft);
        this.addRenderableWidget(this.thBox);

        int bGap = 4;
        int w1 = Math.round((innerW - bGap * 2) * 0.42f);
        int w2 = Math.round((innerW - bGap * 2) * 0.30f);
        int w3 = innerW - w1 - w2 - bGap * 2;

        this.saveBtn = this.addRenderableWidget(
                Button.builder(Component.literal(suggestionMode ? "§a+ เพิ่มเข้าพจนานุกรม" : "§a✔ บันทึก / เพิ่ม"), b -> saveOrAddTerm())
                        .bounds(innerX, panelTop + 33, w1, 18).build()
        );
        this.deleteBtn = this.addRenderableWidget(
                Button.builder(Component.literal("§c🗑 ลบคำนี้"), b -> deleteSelectedTerm())
                        .bounds(innerX + w1 + bGap, panelTop + 33, w2, 18).build()
        );
        this.addRenderableWidget(
                Button.builder(Component.literal("§7✖ ปิด"), b -> onClose())
                        .bounds(innerX + w1 + w2 + bGap * 2, panelTop + 33, w3, 18).build()
        );

        updateButtonsState();
        recomputeMaxScroll();
        restoreFocusAfterInit();
    }

    private void syncDraftsFromBoxes() {
        if (this.searchBox != null) this.searchDraft = this.searchBox.getValue();
        if (this.enBox != null) this.enDraft = this.enBox.getValue();
        if (this.thBox != null) this.thDraft = this.thBox.getValue();
    }

    private String captureFocusId() {
        GuiEventListener f = this.getFocused();
        if (f == this.enBox) return "en";
        if (f == this.thBox) return "th";
        if (f == this.searchBox) return "search";
        return null;
    }

    private void restoreFocusAfterInit() {
        String id = this.pendingFocusId;
        this.pendingFocusId = null;
        EditBox target = switch (id != null ? id : "") {
            case "en" -> this.enBox;
            case "th" -> this.thBox;
            case "search" -> this.searchBox;
            default -> null;
        };
        if (target != null) {
            this.setInitialFocus(target);
        }
    }

    private void toggleMode() {
        syncDraftsFromBoxes();
        this.suggestionMode = !this.suggestionMode;
        this.selectedIndex = -1;
        this.selectedOriginalEn = null;
        this.listScroll = 0;
        this.scrollbar.dragging = false;
        this.listDragging = false;
        this.listDragMoved = false;
        this.pendingClickIndex = -1;
        this.pendingFocusId = "search";
        this.statusText = "";
        reloadRows();
        this.clearWidgets();
        this.setFocused(null);
        this.init();
    }

    private void applyFilter() {
        String q = (this.searchDraft == null) ? "" : this.searchDraft.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            this.filtered = this.allRows;
        } else {
            List<TermRow> next = new ArrayList<>();
            for (TermRow row : this.allRows) {
                if (row.en().toLowerCase(Locale.ROOT).contains(q)
                        || row.th().toLowerCase(Locale.ROOT).contains(q)) {
                    next.add(row);
                }
            }
            this.filtered = next;
        }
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

    private void selectListRow(int idx) {
        if (idx < 0 || idx >= filtered.size()) {
            return;
        }
        TermRow row = filtered.get(idx);
        this.selectedIndex = idx;
        this.selectedOriginalEn = row.suggestion() ? null : row.en();
        this.enDraft = row.en();
        this.thDraft = row.th();
        if (this.enBox != null) this.enBox.setValue(row.en());
        if (this.thBox != null) this.thBox.setValue(row.th());
        this.statusText = "";
        updateButtonsState();
    }

    private void updateButtonsState() {
        if (this.deleteBtn != null) {
            this.deleteBtn.active = !suggestionMode && selectedOriginalEn != null && !selectedOriginalEn.isBlank();
        }
    }

    private void saveOrAddTerm() {
        if (this.enBox == null || this.thBox == null) return;
        String en = this.enBox.getValue().trim();
        String th = this.thBox.getValue().trim();
        if (en.isBlank() || th.isBlank()) {
            this.statusText = "§cกรุณากรอกทั้งคำศัพท์ EN และคำแปล TH";
            return;
        }

        boolean ok;
        if (!suggestionMode && selectedOriginalEn != null) {
            ok = GlossaryManager.saveCustomTermEdit(selectedOriginalEn, en, th);
        } else {
            ok = GlossaryManager.addCustomTerm(en, th);
        }

        if (ok) {
            this.statusText = "§a✔ บันทึกคำศัพท์ '" + en + " -> " + th + "' ลง dictionary.json แล้ว!";
            this.selectedOriginalEn = suggestionMode ? null : en;
            if (suggestionMode) {
                this.enDraft = "";
                this.thDraft = "";
                this.enBox.setValue("");
                this.thBox.setValue("");
                this.selectedIndex = -1;
            }
            reloadRows();
            if (!suggestionMode) {
                reselectByEn(en);
            }
            updateButtonsState();
        } else {
            this.statusText = "§cบันทึกคำศัพท์ไม่สำเร็จ (ตรวจสอบไฟล์ dictionary.json)";
        }
    }

    private void deleteSelectedTerm() {
        if (suggestionMode || selectedOriginalEn == null || selectedOriginalEn.isBlank()) {
            return;
        }
        String target = selectedOriginalEn;
        if (GlossaryManager.removeCustomTerm(target)) {
            this.selectedIndex = -1;
            this.selectedOriginalEn = null;
            this.enDraft = "";
            this.thDraft = "";
            if (this.enBox != null) this.enBox.setValue("");
            if (this.thBox != null) this.thBox.setValue("");
            reloadRows();
            updateButtonsState();
            this.statusText = "§e🗑 ลบคำศัพท์ '" + target + "' ออกจาก dictionary.json แล้ว";
        } else {
            this.statusText = "§cไม่พบคำศัพท์ที่จะลบ";
        }
    }

    private void reselectByEn(String en) {
        this.selectedIndex = -1;
        for (int i = 0; i < filtered.size(); i++) {
            if (filtered.get(i).en().equalsIgnoreCase(en)) {
                this.selectedIndex = i;
                this.selectedOriginalEn = filtered.get(i).en();
                break;
            }
        }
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
        if (keyCode == 83 && Screen.hasControlDown()) {
            saveOrAddTerm();
            return true;
        }
        if ((keyCode == 257 || keyCode == 335)
                && ((this.enBox != null && this.enBox.isFocused()) || (this.thBox != null && this.thBox.isFocused()))) {
            saveOrAddTerm();
            return true;
        }
        if ((keyCode == 264 || keyCode == 265 || keyCode == 266 || keyCode == 267) && !filtered.isEmpty()) {
            int step = (keyCode == 266 || keyCode == 267) ? 7 : 1;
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

        String title = suggestionMode
                ? "§6§l✨ [AnonymousTranslator] ศัพท์แนะนำจากคำที่แก้เอง"
                : "§6§l📖 [AnonymousTranslator] พจนานุกรมคำศัพท์เฉพาะ (Glossary)";
        this.window.renderWindowChrome(graphics, this.font, title, mouseX, mouseY, 0xAAFBBF24);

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
            graphics.renderOutline(innerX, top, innerW, listH, 0x66FBBF24);

            graphics.enableScissor(innerX + 1, top + 1, innerX + innerW - 1, bottom - 1);
            if (filtered.isEmpty()) {
                String emptyMsg = suggestionMode
                        ? "§7ยังไม่มีคำศัพท์ใหม่ที่แนะนำได้ (ลองแก้คำด้วย Alt+T ดูก่อน!)"
                        : "§7ยังไม่มีคำศัพท์ใน dictionary.json — พิมพ์เพิ่มด้านล่างได้เลย";
                graphics.drawCenteredString(this.font, fitByWidth(this.font, emptyMsg, innerW - 12), winX + winW / 2, top + listH / 2 - 4, 0xCCCCCC);
            } else {
                int halfTextW = Math.max(40, ((rowRight - innerX) - 36) / 2);
                int firstVisible = Math.max(0, this.listScroll / ROW_H);
                int lastVisible = Math.min(filtered.size() - 1, (this.listScroll + listH) / ROW_H + 1);
                for (int i = firstVisible; i <= lastVisible; i++) {
                    int rowY = top + i * ROW_H - this.listScroll;
                    TermRow item = filtered.get(i);
                    boolean isSel = (i == selectedIndex);
                    boolean hovered = !this.listDragMoved && !this.scrollbar.dragging
                            && mouseX >= innerX && mouseX < rowRight
                            && mouseY >= rowY && mouseY < rowY + ROW_H
                            && mouseY >= top && mouseY <= bottom;

                    int bg = isSel ? 0xAA3B2F12 : (hovered ? 0x66262018 : (i % 2 == 0 ? 0x33161B26 : 0x220E121A));
                    graphics.fill(innerX + 1, rowY, rowRight, rowY + ROW_H - 1, bg);

                    String tag = item.suggestion() ? "§e[+] " : "§b• ";
                    String line = tag + "§f" + fitByWidth(this.font, item.en(), halfTextW)
                            + " §a→ §7" + fitByWidth(this.font, item.th(), halfTextW);
                    graphics.drawString(this.font, line, innerX + 5, rowY + 5, 0xFFFFFF, false);
                }
            }
            graphics.disableScissor();

            this.scrollbar.render(
                    graphics,
                    trackX, barTrackY(), barTrackW(), barTrackH(),
                    this.listScroll, this.maxListScroll, totalListContentH(), listH,
                    mouseX, mouseY, 0xCCFBBF24
            );

            int panelTop = bottom + 4;
            int enW = Math.round((innerW - 4) * 0.44f);
            graphics.drawString(this.font, "§7คำศัพท์ภาษาอังกฤษ:", innerX, panelTop, 0xCCCCCC, false);
            graphics.drawString(this.font, "§7คำแปลภาษาไทย §8(" + filtered.size() + " คำ):", innerX + enW + 4, panelTop, 0xCCCCCC, false);
            if (this.statusText != null && !this.statusText.isBlank()) {
                graphics.drawCenteredString(this.font, fitByWidth(this.font, this.statusText, innerW), winX + winW / 2, panelTop + 56, 0xFFFFFF);
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }

        super.render(graphics, mouseX, mouseY, delta);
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
}