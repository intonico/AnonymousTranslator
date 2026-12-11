package org.intonico.anonymoustranslator.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.intonico.anonymoustranslator.AnonymousTranslator;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.ForgePlatform;

public final class UiLayoutManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile UiLayoutFile layoutData = new UiLayoutFile();

    public static final String WIN_CONFIG = "config";
    public static final String WIN_GUIDE = "guide";
    public static final String WIN_BROWSER = "browser";
    public static final String WIN_GLOSSARY = "glossary";
    public static final String WIN_LIVE_EDIT = "live_edit";

    public static class HudBoxLayout {
        public String anchor = "TOP_LEFT";
        public int offsetX = 4;
        public int offsetY = 4;
        public float scale = 1.0f;

        public HudBoxLayout() {}

        public HudBoxLayout(String anchor, int offsetX, int offsetY, float scale) {
            this.anchor = AnonymousTranslatorConfig.normalizeHudAnchor(anchor);
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.scale = AnonymousTranslatorConfig.clampHudScale(scale);
        }
    }

    public static class WindowLayoutData {
        public int width = 0;
        public int height = 0;
        public int offsetX = 0;
        public int offsetY = 0;
        public boolean customPlaced = false;
    }

    public static class UiLayoutFile {
        public HudBoxLayout inspectorHud = new HudBoxLayout("TOP_LEFT", 4, 4, 1.0f);
        public Map<String, WindowLayoutData> windows = new LinkedHashMap<>();
    }

    public record HudRect(int x, int y, int width, int height, float scale, String anchor) {}

    private UiLayoutManager() {}

    public static synchronized void init() {
        Path path = layoutFilePath();
        if (!Files.exists(path)) {
            layoutData = new UiLayoutFile();
            saveSync();
            return;
        }
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            UiLayoutFile loaded = GSON.fromJson(raw, UiLayoutFile.class);
            if (loaded != null) {
                if (loaded.inspectorHud == null) {
                    loaded.inspectorHud = new HudBoxLayout("TOP_LEFT", 4, 4, 1.0f);
                } else {
                    loaded.inspectorHud.anchor = AnonymousTranslatorConfig.normalizeHudAnchor(loaded.inspectorHud.anchor);
                    loaded.inspectorHud.scale = AnonymousTranslatorConfig.clampHudScale(loaded.inspectorHud.scale);
                }
                if (loaded.windows == null) {
                    loaded.windows = new LinkedHashMap<>();
                }
                layoutData = loaded;
                return;
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] Failed to read ui_layout.json, using defaults", AnonymousTranslator.DISPLAY_NAME, e);
        }
        layoutData = new UiLayoutFile();
    }

    public static HudBoxLayout getStatusHudLayout() {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        return new HudBoxLayout(cfg.hudAnchor, cfg.hudOffsetX, cfg.hudOffsetY, cfg.hudScale);
    }

    public static void applyStatusHudLayout(HudBoxLayout next, boolean saveNow) {
        if (next == null) return;
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        cfg.hudAnchor = AnonymousTranslatorConfig.normalizeHudAnchor(next.anchor);
        cfg.hudOffsetX = next.offsetX;
        cfg.hudOffsetY = next.offsetY;
        cfg.hudScale = AnonymousTranslatorConfig.clampHudScale(next.scale);
        if (saveNow) {
            AnonymousTranslatorConfig.save();
        }
    }

    public static void resetStatusHud(boolean saveNow) {
        applyStatusHudLayout(new HudBoxLayout("TOP_RIGHT", 6, 6, 1.0f), saveNow);
    }

    public static HudBoxLayout getInspectorHudLayout() {
        HudBoxLayout cur = layoutData.inspectorHud;
        if (cur == null) {
            return new HudBoxLayout("TOP_LEFT", 4, 4, 1.0f);
        }
        return new HudBoxLayout(cur.anchor, cur.offsetX, cur.offsetY, cur.scale);
    }

    public static synchronized void applyInspectorHudLayout(HudBoxLayout next, boolean saveNow) {
        if (next == null) return;
        layoutData.inspectorHud = new HudBoxLayout(next.anchor, next.offsetX, next.offsetY, next.scale);
        if (saveNow) {
            saveAsync();
        }
    }

    public static void resetInspectorHud(boolean saveNow) {
        applyInspectorHudLayout(new HudBoxLayout("TOP_LEFT", 4, 4, 1.0f), saveNow);
    }

    public static synchronized WindowLayoutData getOrCreateWindowLayout(String windowId) {
        if (layoutData.windows == null) {
            layoutData.windows = new LinkedHashMap<>();
        }
        return layoutData.windows.computeIfAbsent(windowId, k -> new WindowLayoutData());
    }

    public static synchronized void resetWindowLayout(String windowId) {
        if (layoutData.windows != null) {
            layoutData.windows.remove(windowId);
        }
        saveAsync();
    }

    public static HudRect computeHudBounds(
            HudBoxLayout layout,
            int screenW,
            int screenH,
            int rawBoxW,
            int rawBoxH,
            int topRightEffectOffsetY
    ) {
        String anchor = AnonymousTranslatorConfig.normalizeHudAnchor(layout.anchor);
        float scale = AnonymousTranslatorConfig.clampHudScale(layout.scale);
        int scaledW = Math.max(12, Math.round(rawBoxW * scale));
        int scaledH = Math.max(10, Math.round(rawBoxH * scale));

        int x;
        int y;
        switch (anchor) {
            case "TOP_LEFT" -> {
                x = layout.offsetX;
                y = layout.offsetY;
            }
            case "TOP_CENTER" -> {
                x = (screenW - scaledW) / 2 + layout.offsetX;
                y = layout.offsetY;
            }
            case "BOTTOM_LEFT" -> {
                x = layout.offsetX;
                y = screenH - scaledH - layout.offsetY;
            }
            case "BOTTOM_CENTER" -> {
                x = (screenW - scaledW) / 2 + layout.offsetX;
                y = screenH - scaledH - layout.offsetY;
            }
            case "BOTTOM_RIGHT" -> {
                x = screenW - scaledW - layout.offsetX;
                y = screenH - scaledH - layout.offsetY;
            }
            default -> { // TOP_RIGHT
                x = screenW - scaledW - layout.offsetX;
                y = layout.offsetY + Math.max(0, topRightEffectOffsetY);
            }
        }

        int maxX = Math.max(2, screenW - scaledW - 2);
        int maxY = Math.max(2, screenH - scaledH - 2);
        x = Math.max(2, Math.min(maxX, x));
        y = Math.max(2, Math.min(maxY, y));
        return new HudRect(x, y, scaledW, scaledH, scale, anchor);
    }

    public static HudBoxLayout snapFromScreenPosition(
            int screenW,
            int screenH,
            int boxX,
            int boxY,
            int scaledW,
            int scaledH,
            float scale
    ) {
        int clampedX = Math.max(2, Math.min(Math.max(2, screenW - scaledW - 2), boxX));
        int clampedY = Math.max(2, Math.min(Math.max(2, screenH - scaledH - 2), boxY));

        double cx = clampedX + scaledW / 2.0;
        double cy = clampedY + scaledH / 2.0;

        boolean isBottom = cy > (screenH * 0.5);
        String horiz;
        if (cx < screenW * 0.34) {
            horiz = "LEFT";
        } else if (cx > screenW * 0.66) {
            horiz = "RIGHT";
        } else {
            horiz = "CENTER";
        }

        String anchor = (isBottom ? "BOTTOM_" : "TOP_") + horiz;
        int offsetX = switch (horiz) {
            case "LEFT" -> clampedX;
            case "RIGHT" -> screenW - scaledW - clampedX;
            default -> clampedX - (screenW - scaledW) / 2;
        };
        int offsetY = isBottom ? (screenH - scaledH - clampedY) : clampedY;

        return new HudBoxLayout(anchor, offsetX, offsetY, scale);
    }

    public static void saveAsync() {
        CompletableFuture.runAsync(UiLayoutManager::saveSync);
    }

    public static synchronized void saveSync() {
        Path path = layoutFilePath();
        Path tmp = path.resolveSibling("ui_layout.json.tmp");
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(layoutData, writer);
            }
            try {
                Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] Failed to save ui_layout.json", AnonymousTranslator.DISPLAY_NAME, e);
            try {
                Files.deleteIfExists(tmp);
            } catch (Exception ignored) {}
        }
    }

    private static Path layoutFilePath() {
        return ForgePlatform.modConfigDir().resolve("ui_layout.json");
    }
}