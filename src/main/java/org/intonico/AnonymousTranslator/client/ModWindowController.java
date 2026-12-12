// --- START OF FILE main/java/org/intonico/anonymoustranslator/client/ModWindowController.java ---

package org.intonico.anonymoustranslator.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.intonico.anonymoustranslator.TranslationManager;

public final class ModWindowController {
    public static final int TITLE_BAR_HEIGHT = 18;
    public static final int OUTER_PAD = 6;

    private static final int CHROME_BTN_W = 13;
    private static final int CHROME_BTN_H = 12;
    private static final int EDGE_GRAB = 4;
    private static final int CORNER_GRAB = 7;

    private static final int RESIZE_NONE = 0;
    private static final int RESIZE_RIGHT = 1;
    private static final int RESIZE_BOTTOM = 2;
    private static final int RESIZE_CORNER = 3;

    @FunctionalInterface
    public interface ShiftCallback {
        void shift(int dx, int dy);
    }

    public static final class ScrollbarState {
        public boolean dragging = false;
        private int grabOffset = 0;

        public boolean hitTest(double mouseX, double mouseY, int trackX, int trackY, int trackW, int trackH) {
            return mouseX >= trackX - 3 && mouseX <= trackX + trackW + 2
                    && mouseY >= trackY && mouseY <= trackY + trackH;
        }

        public int handleMouseClicked(
                double mouseX, double mouseY, int button,
                int trackX, int trackY, int trackW, int trackH,
                int scrollOffset, int maxScroll, int totalContentH, int viewH
        ) {
            if (button != 0 || maxScroll <= 0 || trackH <= 0) {
                return -1;
            }
            if (!hitTest(mouseX, mouseY, trackX, trackY, trackW, trackH)) {
                return -1;
            }
            int thumbH = computeThumbHeight(trackH, totalContentH, viewH);
            int thumbY = computeThumbY(trackY, trackH, thumbH, scrollOffset, maxScroll);
            int my = (int) Math.round(mouseY);
            this.dragging = true;
            if (my >= thumbY && my <= thumbY + thumbH) {
                this.grabOffset = my - thumbY;
                return scrollOffset;
            }
            this.grabOffset = thumbH / 2;
            return computeScrollFromMouse(my, trackY, trackH, thumbH, maxScroll);
        }

        public int handleMouseDragged(
                double mouseY, int button,
                int trackY, int trackH,
                int maxScroll, int totalContentH, int viewH
        ) {
            if (button != 0 || !this.dragging || maxScroll <= 0 || trackH <= 0) {
                return -1;
            }
            int thumbH = computeThumbHeight(trackH, totalContentH, viewH);
            int my = (int) Math.round(mouseY);
            return computeScrollFromMouse(my, trackY, trackH, thumbH, maxScroll);
        }

        public boolean handleMouseReleased(int button) {
            if (button == 0 && this.dragging) {
                this.dragging = false;
                return true;
            }
            return false;
        }

        public void render(
                GuiGraphics graphics,
                int trackX, int trackY, int trackW, int trackH,
                int scrollOffset, int maxScroll, int totalContentH, int viewH,
                int mouseX, int mouseY, int accentColor
        ) {
            if (maxScroll <= 0 || trackH <= 0) {
                return;
            }
            int thumbH = computeThumbHeight(trackH, totalContentH, viewH);
            int thumbY = computeThumbY(trackY, trackH, thumbH, scrollOffset, maxScroll);
            boolean hovered = hitTest(mouseX, mouseY, trackX, trackY, trackW, trackH);
            int trackBg = (hovered || this.dragging) ? 0x55FFFFFF : 0x33FFFFFF;
            int thumbColor = this.dragging ? 0xFFFFFFFF : (hovered ? 0xEE7DD3FC : accentColor);

            graphics.fill(trackX, trackY, trackX + trackW, trackY + trackH, trackBg);
            graphics.fill(trackX, thumbY, trackX + trackW, thumbY + thumbH, thumbColor);
        }

        private int computeThumbHeight(int trackH, int totalContentH, int viewH) {
            int safeTotal = Math.max(1, totalContentH);
            int safeView = Math.max(1, viewH);
            int raw = (trackH * safeView) / safeTotal;
            return Math.max(14, Math.min(trackH, raw));
        }

        private int computeThumbY(int trackY, int trackH, int thumbH, int scrollOffset, int maxScroll) {
            if (maxScroll <= 0) return trackY;
            int travel = Math.max(0, trackH - thumbH);
            return trackY + (travel * Math.max(0, Math.min(maxScroll, scrollOffset))) / maxScroll;
        }

        private int computeScrollFromMouse(int mouseY, int trackY, int trackH, int thumbH, int maxScroll) {
            int travel = Math.max(1, trackH - thumbH);
            int desiredThumbY = mouseY - this.grabOffset;
            double ratio = Math.max(0.0, Math.min(1.0, (double) (desiredThumbY - trackY) / (double) travel));
            return (int) Math.round(ratio * maxScroll);
        }
    }

    private final String windowId;
    private final int defaultW;
    private final int defaultH;
    private final int minW;
    private final int minH;

    private int x;
    private int y;
    private int width;
    private int height;
    private int screenW = 480;
    private int screenH = 270;

    private boolean dragging = false;
    private int dragAnchorX = 0;
    private int dragAnchorY = 0;
    private int resizeMode = RESIZE_NONE;
    private int resizeStartW = 0;
    private int resizeStartH = 0;
    private int resizeStartMouseX = 0;
    private int resizeStartMouseY = 0;

    public ModWindowController(String windowId, int defaultW, int defaultH, int minW, int minH) {
        this.windowId = windowId;
        this.defaultW = defaultW;
        this.defaultH = defaultH;
        this.minW = minW;
        this.minH = minH;
    }

    public int x() { return x; }
    public int y() { return y; }
    public int width() { return width; }
    public int height() { return height; }
    public int contentTop() { return y + TITLE_BAR_HEIGHT + 2; }
    public int contentBottom() { return y + height - 6; }
    public int contentLeft() { return x + 8; }
    public int contentWidth() { return Math.max(40, width - 16); }

    public void resolveBounds(int screenWidth, int screenHeight) {
        this.screenW = Math.max(200, screenWidth);
        this.screenH = Math.max(150, screenHeight);

        UiLayoutManager.WindowLayoutData data = UiLayoutManager.getOrCreateWindowLayout(this.windowId);
        int maxAllowedW = Math.max(this.minW, this.screenW - 8);
        int maxAllowedH = Math.max(this.minH, this.screenH - 8);

        int targetW = (data.width > 0) ? data.width : this.defaultW;
        int targetH = (data.height > 0) ? data.height : this.defaultH;
        this.width = Math.max(Math.min(this.minW, maxAllowedW), Math.min(maxAllowedW, targetW));
        this.height = Math.max(Math.min(this.minH, maxAllowedH), Math.min(maxAllowedH, targetH));

        int rawX = (this.screenW - this.width) / 2 + (data.customPlaced ? data.offsetX : 0);
        int rawY = (this.screenH - this.height) / 2 + (data.customPlaced ? data.offsetY : 0);

        int maxX = Math.max(4, this.screenW - this.width - 4);
        int maxY = Math.max(4, this.screenH - this.height - 4);
        this.x = Math.max(4, Math.min(maxX, rawX));
        this.y = Math.max(4, Math.min(maxY, rawY));
    }

    public void renderWindowChrome(GuiGraphics graphics, Font font, String title, int mouseX, int mouseY, int accentColor) {
        graphics.fill(this.x, this.y, this.x + this.width, this.y + this.height, 0xDF0E121B);
        graphics.fill(this.x, this.y, this.x + this.width, this.y + TITLE_BAR_HEIGHT, 0xEE182133);
        graphics.fill(this.x, this.y + TITLE_BAR_HEIGHT - 1, this.x + this.width, this.y + TITLE_BAR_HEIGHT, accentColor);
        graphics.renderOutline(this.x, this.y, this.width, this.height, (this.dragging || this.resizeMode != RESIZE_NONE) ? 0xFFFFFFFF : accentColor);

        int closeX = closeBtnX();
        int resetX = resetBtnX();
        int presetX = presetBtnX();
        int btnY = chromeBtnY();

        TranslationManager.pushSkipLiterals();
        try {
            int maxTitleW = Math.max(24, presetX - (this.x + 8));
            String safeTitle = font.plainSubstrByWidth(title, maxTitleW);
            graphics.drawString(font, safeTitle, this.x + 7, this.y + 5, 0xFFFFFF, true);

            drawChromeButton(graphics, font, presetX, btnY, "⤢", isInside(mouseX, mouseY, presetX, btnY, CHROME_BTN_W, CHROME_BTN_H), 0xFF38BDF8);
            drawChromeButton(graphics, font, resetX, btnY, "⌖", isInside(mouseX, mouseY, resetX, btnY, CHROME_BTN_W, CHROME_BTN_H), 0xFFFBBF24);
            drawChromeButton(graphics, font, closeX, btnY, "✕", isInside(mouseX, mouseY, closeX, btnY, CHROME_BTN_W, CHROME_BTN_H), 0xFFF87171);

            int gripHover = detectResizeZone(mouseX, mouseY);
            int gripColor = (gripHover != RESIZE_NONE || this.resizeMode != RESIZE_NONE) ? 0xFF38BDF8 : 0x8894A3B8;
            int rx = this.x + this.width - 2;
            int by = this.y + this.height - 2;
            graphics.fill(rx - 7, by - 1, rx, by, gripColor);
            graphics.fill(rx - 5, by - 4, rx, by - 3, gripColor);
            graphics.fill(rx - 2, by - 7, rx, by - 6, gripColor);

            String hoverTip = null;
            if (isInside(mouseX, mouseY, presetX, btnY, CHROME_BTN_W, CHROME_BTN_H)) {
                hoverTip = "สลับขนาดหน้าต่าง (ปกติ / กว้าง / เต็มจอ / เล็ก)";
            } else if (isInside(mouseX, mouseY, resetX, btnY, CHROME_BTN_W, CHROME_BTN_H)) {
                hoverTip = "รีเซ็ตตำแหน่งกึ่งกลางและขนาดเริ่มต้น";
            } else if (isInside(mouseX, mouseY, closeX, btnY, CHROME_BTN_W, CHROME_BTN_H)) {
                hoverTip = "ปิดหน้าต่าง";
            }
            if (hoverTip != null) {
                int tw = font.width(hoverTip) + 8;
                int tx = Math.max(4, Math.min(this.screenW - tw - 4, mouseX - tw + 6));
                int ty = Math.max(4, this.y - 14);
                graphics.fill(tx, ty, tx + tw, ty + 12, 0xEE0B0E14);
                graphics.renderOutline(tx, ty, tw, 12, accentColor);
                graphics.drawString(font, hoverTip, tx + 4, ty + 2, 0xE2E8F0, false);
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    private void drawChromeButton(GuiGraphics g, Font font, int bx, int by, String glyph, boolean hovered, int hoverColor) {
        g.fill(bx, by, bx + CHROME_BTN_W, by + CHROME_BTN_H, hovered ? 0xCC2A3852 : 0x88131A29);
        g.renderOutline(bx, by, CHROME_BTN_W, CHROME_BTN_H, hovered ? hoverColor : 0x6664748B);
        int gw = font.width(glyph);
        g.drawString(font, glyph, bx + (CHROME_BTN_W - gw) / 2, by + 2, hovered ? hoverColor : 0xCBD5E1, false);
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, Runnable onRelayout, Runnable onClose) {
        if (button != 0) return false;
        int mx = (int) Math.round(mouseX);
        int my = (int) Math.round(mouseY);
        int btnY = chromeBtnY();

        if (isInside(mx, my, closeBtnX(), btnY, CHROME_BTN_W, CHROME_BTN_H)) {
            SoundNotificationHelper.playClickSound();
            onClose.run();
            return true;
        }
        if (isInside(mx, my, resetBtnX(), btnY, CHROME_BTN_W, CHROME_BTN_H)) {
            SoundNotificationHelper.playClickSound();
            UiLayoutManager.resetWindowLayout(this.windowId);
            resolveBounds(this.screenW, this.screenH);
            onRelayout.run();
            return true;
        }
        if (isInside(mx, my, presetBtnX(), btnY, CHROME_BTN_W, CHROME_BTN_H)) {
            SoundNotificationHelper.playClickSound();
            cycleWindowPreset();
            resolveBounds(this.screenW, this.screenH);
            onRelayout.run();
            return true;
        }

        int zone = detectResizeZone(mx, my);
        if (zone != RESIZE_NONE) {
            this.resizeMode = zone;
            this.resizeStartW = this.width;
            this.resizeStartH = this.height;
            this.resizeStartMouseX = mx;
            this.resizeStartMouseY = my;
            return true;
        }

        if (isInside(mx, my, this.x, this.y, this.width, TITLE_BAR_HEIGHT)) {
            this.dragging = true;
            this.dragAnchorX = mx - this.x;
            this.dragAnchorY = my - this.y;
            return true;
        }
        return false;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, ShiftCallback onShiftWidgets, Runnable onRelayout) {
        if (button != 0) return false;
        int mx = (int) Math.round(mouseX);
        int my = (int) Math.round(mouseY);

        if (this.dragging) {
            int maxX = Math.max(4, this.screenW - this.width - 4);
            int maxY = Math.max(4, this.screenH - this.height - 4);
            int newX = Math.max(4, Math.min(maxX, mx - this.dragAnchorX));
            int newY = Math.max(4, Math.min(maxY, my - this.dragAnchorY));

            int dx = newX - this.x;
            int dy = newY - this.y;
            if (dx != 0 || dy != 0) {
                this.x = newX;
                this.y = newY;
                UiLayoutManager.WindowLayoutData data = UiLayoutManager.getOrCreateWindowLayout(this.windowId);
                data.customPlaced = true;
                data.width = this.width;
                data.height = this.height;
                data.offsetX = this.x - (this.screenW - this.width) / 2;
                data.offsetY = this.y - (this.screenH - this.height) / 2;
                onShiftWidgets.shift(dx, dy);
            }
            return true;
        }

        if (this.resizeMode != RESIZE_NONE) {
            int maxW = Math.max(this.minW, this.screenW - this.x - 4);
            int maxH = Math.max(this.minH, this.screenH - this.y - 4);
            int nextW = this.width;
            int nextH = this.height;

            if (this.resizeMode == RESIZE_RIGHT || this.resizeMode == RESIZE_CORNER) {
                nextW = Math.max(Math.min(this.minW, maxW), Math.min(maxW, this.resizeStartW + (mx - this.resizeStartMouseX)));
            }
            if (this.resizeMode == RESIZE_BOTTOM || this.resizeMode == RESIZE_CORNER) {
                nextH = Math.max(Math.min(this.minH, maxH), Math.min(maxH, this.resizeStartH + (my - this.resizeStartMouseY)));
            }

            if (nextW != this.width || nextH != this.height) {
                this.width = nextW;
                this.height = nextH;
                UiLayoutManager.WindowLayoutData data = UiLayoutManager.getOrCreateWindowLayout(this.windowId);
                data.width = this.width;
                data.height = this.height;
                data.customPlaced = true;
                data.offsetX = this.x - (this.screenW - this.width) / 2;
                data.offsetY = this.y - (this.screenH - this.height) / 2;
                onRelayout.run();
            }
            return true;
        }
        return false;
    }

    public boolean mouseReleased(int button) {
        if (button == 0 && (this.dragging || this.resizeMode != RESIZE_NONE)) {
            this.dragging = false;
            this.resizeMode = RESIZE_NONE;
            UiLayoutManager.saveAsync();
            return true;
        }
        return false;
    }

    public boolean isInteracting() {
        return this.dragging || this.resizeMode != RESIZE_NONE;
    }

    private void cycleWindowPreset() {
        int largeW = Math.min(this.screenW - 24, Math.max(this.defaultW + 80, Math.round(this.screenW * 0.78f)));
        int largeH = Math.min(this.screenH - 24, Math.max(this.defaultH + 60, Math.round(this.screenH * 0.82f)));
        int maxW = Math.max(this.minW, this.screenW - 12);
        int maxH = Math.max(this.minH, this.screenH - 12);

        int nextW;
        int nextH;
        boolean centerIt = false;
        if (Math.abs(this.width - this.defaultW) <= 18 && Math.abs(this.height - this.defaultH) <= 18) {
            nextW = largeW;
            nextH = largeH;
            centerIt = true;
        } else if (this.width < maxW - 16 || this.height < maxH - 16) {
            nextW = maxW;
            nextH = maxH;
            centerIt = true;
        } else {
            nextW = this.defaultW;
            nextH = this.defaultH;
            centerIt = true;
        }

        UiLayoutManager.WindowLayoutData data = UiLayoutManager.getOrCreateWindowLayout(this.windowId);
        data.width = nextW;
        data.height = nextH;
        if (centerIt) {
            data.customPlaced = false;
            data.offsetX = 0;
            data.offsetY = 0;
        }
        UiLayoutManager.saveAsync();
    }

    private int detectResizeZone(int mx, int my) {
        boolean nearRight = mx >= this.x + this.width - EDGE_GRAB && mx <= this.x + this.width + 2
                && my >= this.y + TITLE_BAR_HEIGHT && my <= this.y + this.height + 2;
        boolean nearBottom = my >= this.y + this.height - EDGE_GRAB && my <= this.y + this.height + 2
                && mx >= this.x && mx <= this.x + this.width + 2;
        boolean inCorner = mx >= this.x + this.width - CORNER_GRAB && mx <= this.x + this.width + 2
                && my >= this.y + this.height - CORNER_GRAB && my <= this.y + this.height + 2;

        if (inCorner) return RESIZE_CORNER;
        if (nearRight && nearBottom) return RESIZE_CORNER;
        if (nearRight) return RESIZE_RIGHT;
        if (nearBottom) return RESIZE_BOTTOM;
        return RESIZE_NONE;
    }

    private int closeBtnX() { return this.x + this.width - 16; }
    private int resetBtnX() { return this.x + this.width - 31; }
    private int presetBtnX() { return this.x + this.width - 46; }
    private int chromeBtnY() { return this.y + 3; }

    private static boolean isInside(int mx, int my, int rx, int ry, int rw, int rh) {
        return mx >= rx && mx < rx + rw && my >= ry && my < ry + rh;
    }
}