package org.intonico.anonymoustranslator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public class AnonymousTranslatorConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int CURRENT_CONFIG_VERSION = 6;
    private static volatile AnonymousTranslatorConfig instance = new AnonymousTranslatorConfig();

    public int configVersion = CURRENT_CONFIG_VERSION;
    public boolean enabled = true;
    public String targetLanguage = "auto";
    public boolean autoDetectSourceLanguage = true;
    public boolean bilingualTooltip = true;
    public boolean bilingualSearch = true;
    public boolean translateLiterals = true;
    public boolean translateVanilla = false;
    public boolean maskDynamicNumbers = true;
    public boolean mergeTooltipSentences = true;
    public boolean showStatusHud = true;
    public boolean safeScreenProtection = true;
    public int tooltipMaxWidth = 200;

    // Status HUD Customization
    public String hudAnchor = "TOP_RIGHT"; // TOP_RIGHT, TOP_LEFT, BOTTOM_RIGHT, BOTTOM_LEFT, TOP_CENTER, BOTTOM_CENTER
    public int hudOffsetX = 6;
    public int hudOffsetY = 6;
    public float hudScale = 1.0f; // 0.5 to 1.8
    public boolean hudAvoidEffects = true;

    // Feedback & Notifications
    public boolean playNotificationSound = true;
    public boolean showNotificationToast = true;

    // Public Server & Multiplayer
    public boolean serverSafeMode = true;
    public String multiplayerChatMode = "ondemand"; // auto, ondemand, off
    public boolean translateScoreboard = false;
    public boolean translateTabList = false;
    public boolean translateBossBar = true;
    public boolean translateActionBar = true;
    public boolean translateSigns = false;
    public boolean translateCustomItemNames = true;

    // Performance & Filtering
    public int requestDelayMs = 250;
    public int maxBatchSize = 15;
    public int maxConcurrentRequests = 2;
    public int maxPriorityQueueSize = 1024;
    public boolean translateWhileIndexing = false;
    public List<String> ignoredMods = new ArrayList<>(List.of("computercraft", "advancedperipherals"));
    public List<String> ignoredScreens = new ArrayList<>();

    public static AnonymousTranslatorConfig get() {
        return instance;
    }

    public static String normalizeChatMode(String mode) {
        if (mode == null || mode.isBlank()) return "ondemand";
        String lower = mode.trim().toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "auto", "off" -> lower;
            default -> "ondemand";
        };
    }

    public static String normalizeHudAnchor(String anchor) {
        if (anchor == null || anchor.isBlank()) return "TOP_RIGHT";
        String upper = anchor.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "TOP_LEFT", "BOTTOM_LEFT", "BOTTOM_RIGHT", "TOP_CENTER", "BOTTOM_CENTER" -> upper;
            default -> "TOP_RIGHT";
        };
    }

    public static float clampHudScale(float scale) {
        if (Float.isNaN(scale) || Float.isInfinite(scale)) return 1.0f;
        return Math.max(0.5f, Math.min(1.8f, Math.round(scale * 20.0f) / 20.0f));
    }

    public static int clampTooltipMaxWidth(int width) {
        if (width <= 0) return 200;
        return Math.max(120, Math.min(420, width));
    }

    public static void load() {
        migrateLegacyDataIfNeeded();

        Path path = configPath();
        Path legacyFlatPath = legacyFlatConfigPath();

        if (!Files.exists(path) && Files.exists(legacyFlatPath)) {
            readFrom(legacyFlatPath);
            save();
            return;
        }

        if (!Files.exists(path)) {
            save();
            return;
        }

        readFrom(path);
    }

    private static void migrateLegacyDataIfNeeded() {
        Path newDir = ForgePlatform.modConfigDir();
        Path oldDir = ForgePlatform.legacyTranslateCraftDir();
        if (Files.exists(newDir) || !Files.isDirectory(oldDir)) {
            return;
        }
        try {
            Files.createDirectories(newDir);
            int copied = 0;
            try (Stream<Path> walk = Files.walk(oldDir)) {
                for (Path src : walk.toList()) {
                    Path rel = oldDir.relativize(src);
                    if (rel.toString().isEmpty()) continue;
                    String fileName = src.getFileName().toString().toLowerCase(Locale.ROOT);
                    if ("how_to_use.txt".equals(fileName) || fileName.endsWith(".tmp") || fileName.endsWith(".corrupt.bak")) {
                        continue;
                    }
                    Path dst = newDir.resolve(rel);
                    if (Files.isDirectory(src)) {
                        Files.createDirectories(dst);
                    } else if (!Files.exists(dst)) {
                        Files.createDirectories(dst.getParent());
                        Files.copy(src, dst, StandardCopyOption.COPY_ATTRIBUTES);
                        copied++;
                    }
                }
            }
            if (copied > 0) {
                AnonymousTranslator.LOGGER.info(
                        "[{}] Migrated {} legacy config/cache files from config/translatecraft/ -> config/{}/",
                        AnonymousTranslator.DISPLAY_NAME, copied, AnonymousTranslator.MOD_ID
                );
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] Legacy migration from config/translatecraft/ failed", AnonymousTranslator.DISPLAY_NAME, e);
        }
    }

    private static void readFrom(Path path) {
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            AnonymousTranslatorConfig loaded = GSON.fromJson(raw, AnonymousTranslatorConfig.class);
            if (loaded != null) {
                boolean legacyV1 = !raw.contains("configVersion") || loaded.configVersion < 2;
                boolean legacyV3 = !raw.contains("configVersion") || loaded.configVersion < 4;
                boolean legacyV4 = !raw.contains("configVersion") || loaded.configVersion < 5;
                boolean legacyV5 = !raw.contains("configVersion") || loaded.configVersion < 6;
                boolean dirty = !raw.contains("configVersion")
                        || loaded.configVersion < CURRENT_CONFIG_VERSION
                        || !raw.contains("showStatusHud")
                        || !raw.contains("ignoredMods")
                        || !raw.contains("ignoredScreens")
                        || !raw.contains("serverSafeMode")
                        || !raw.contains("multiplayerChatMode")
                        || !raw.contains("translateScoreboard")
                        || !raw.contains("translateTabList")
                        || !raw.contains("translateBossBar")
                        || !raw.contains("translateActionBar")
                        || !raw.contains("translateSigns")
                        || !raw.contains("translateCustomItemNames")
                        || !raw.contains("hudAnchor")
                        || !raw.contains("hudScale")
                        || !raw.contains("hudAvoidEffects")
                        || !raw.contains("tooltipMaxWidth")
                        || !raw.contains("playNotificationSound")
                        || !raw.contains("showNotificationToast");

                if (legacyV1 && loaded.requestDelayMs <= 0) {
                    loaded.requestDelayMs = 250;
                }
                if (!raw.contains("mergeTooltipSentences")) {
                    loaded.mergeTooltipSentences = true;
                }
                if (legacyV3) {
                    if (!raw.contains("serverSafeMode")) loaded.serverSafeMode = true;
                    if (!raw.contains("multiplayerChatMode")) loaded.multiplayerChatMode = "ondemand";
                    if (!raw.contains("translateBossBar")) loaded.translateBossBar = true;
                    if (!raw.contains("translateActionBar")) loaded.translateActionBar = true;
                    if (!raw.contains("translateCustomItemNames")) loaded.translateCustomItemNames = true;
                }
                if (legacyV4) {
                    if (!raw.contains("hudAnchor")) loaded.hudAnchor = "TOP_RIGHT";
                    if (!raw.contains("hudScale")) loaded.hudScale = 1.0f;
                    if (!raw.contains("playNotificationSound")) loaded.playNotificationSound = true;
                    if (!raw.contains("showNotificationToast")) loaded.showNotificationToast = true;
                }
                if (legacyV5) {
                    if (!raw.contains("hudAvoidEffects")) loaded.hudAvoidEffects = true;
                    if (!raw.contains("tooltipMaxWidth")) loaded.tooltipMaxWidth = 200;
                }

                loaded.configVersion = CURRENT_CONFIG_VERSION;
                loaded.multiplayerChatMode = normalizeChatMode(loaded.multiplayerChatMode);
                loaded.hudAnchor = normalizeHudAnchor(loaded.hudAnchor);
                float clampedScale = clampHudScale(loaded.hudScale);
                if (Float.compare(clampedScale, loaded.hudScale) != 0) {
                    loaded.hudScale = clampedScale;
                    dirty = true;
                }
                int clampedTooltipW = clampTooltipMaxWidth(loaded.tooltipMaxWidth);
                if (clampedTooltipW != loaded.tooltipMaxWidth) {
                    loaded.tooltipMaxWidth = clampedTooltipW;
                    dirty = true;
                }

                if (loaded.requestDelayMs < 0) {
                    loaded.requestDelayMs = 250;
                    dirty = true;
                }
                if (loaded.maxBatchSize <= 0 || loaded.maxBatchSize > 30) {
                    loaded.maxBatchSize = 15;
                    dirty = true;
                }
                if (loaded.maxConcurrentRequests <= 0 || loaded.maxConcurrentRequests > 4) {
                    loaded.maxConcurrentRequests = 2;
                    dirty = true;
                }
                if (loaded.maxPriorityQueueSize < 128 || loaded.maxPriorityQueueSize > 8192) {
                    loaded.maxPriorityQueueSize = 1024;
                    dirty = true;
                }
                if (loaded.targetLanguage == null || loaded.targetLanguage.isBlank()) {
                    loaded.targetLanguage = "auto";
                    dirty = true;
                }
                if (loaded.ignoredMods == null) {
                    loaded.ignoredMods = new ArrayList<>(List.of("computercraft", "advancedperipherals"));
                    dirty = true;
                }
                if (loaded.ignoredScreens == null) {
                    loaded.ignoredScreens = new ArrayList<>();
                    dirty = true;
                }

                instance = loaded;
                ModFilterManager.reload();
                if (dirty) {
                    save();
                }
                return;
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("Failed to read config, using defaults", e);
        }
        instance = new AnonymousTranslatorConfig();
        ModFilterManager.reload();
    }

    public static synchronized void save() {
        ModFilterManager.reload();
        Path path = configPath();
        Path tmp = path.resolveSibling("config.json.tmp");
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(instance, writer);
            }
            try {
                Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            AnonymousTranslator.LOGGER.warn("Failed to save config", e);
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {}
        }
    }

    private static Path configPath() {
        return ForgePlatform.modConfigDir().resolve("config.json");
    }

    private static Path legacyFlatConfigPath() {
        return ForgePlatform.configDir().resolve("translatecraft.json");
    }
}