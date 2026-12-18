package org.intonico.anonymoustranslator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FormattedCharSequence;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorKeybinds;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.intonico.anonymoustranslator.client.ComponentTranslator;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.intonico.anonymoustranslator.client.TranslationStatusHud;
import org.intonico.anonymoustranslator.client.UiLayoutManager;

public class TranslationManager {
    public static final String SOURCE_MANUAL = "manual";
    public static final String SOURCE_AI = "ai";
    public static final String SOURCE_GOOGLE = "google";

    private static final String NEW_SPAN_TAG_HEADER = "§x§4§1§5§4";
    private static final String NEW_SPAN_TAG_PREFIX = "§x§4§1§5§4§0§";
    private static final String LEGACY_SPAN_TAG_HEADER = "§x§7§C§A§F";
    private static final String LEGACY_SPAN_TAG_PREFIX = "§x§7§C§A§F§0§";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Type CACHE_TYPE = new TypeToken<Map<String, String>>() {}.getType();
    private static final Type SKIPPED_TYPE = new TypeToken<List<String>>() {}.getType();
    private static final int MAX_NORMAL_QUEUE_SIZE = 2048;
    private static final int MAX_FAILED_CACHE_SIZE = 50_000;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "AnonymousTranslator-Worker");
        thread.setDaemon(true);
        return thread;
    });

    private static final ExecutorService TRANSLATE_POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "AnonymousTranslator-Http");
        t.setDaemon(true);
        return t;
    });

    private static final ExecutorService IO_POOL = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "AnonymousTranslator-IO");
        thread.setDaemon(true);
        return thread;
    });

    private static final ConcurrentHashMap<String, String> CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, String> OVERRIDES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, String> SOURCES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, String> REVERSE_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, String> REVERSE_TEMPLATE_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Boolean> PERMANENT_SKIP_L1 = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Boolean> FRAME_MISS_L1 = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, String> RESOLVED_LITERAL_L1 = new ConcurrentHashMap<>();
    private static final Set<String> PENDING = ConcurrentHashMap.newKeySet();
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<String, Integer> FAIL_COUNTS = new ConcurrentHashMap<>();
    private static final Set<String> VANILLA_KEYS = ConcurrentHashMap.newKeySet();
    private static final Set<String> MOD_NAMES = ConcurrentHashMap.newKeySet();
    private static final Set<String> MOD_DISPLAY_NAMES = ConcurrentHashMap.newKeySet();
    private static final Set<String> MOD_IDS = ConcurrentHashMap.newKeySet();

    private static final Set<String> SKIP_PROTECT_WORDS = Set.of(
            "java", "library", "lib", "api", "core", "common", "util", "client",
            "server", "fabric", "forge", "neoforge", "quilt", "mod", "pack", "loader"
    );

    private static final Set<String> COMMON_ENGLISH_MOD_WORDS = Set.of(
            "create", "origins", "artifacts", "nature", "natures", "comforts", "comfort",
            "controlling", "control", "configured", "bountiful", "supplementaries", "torch",
            "backpack", "backpacks", "storage", "drawer", "drawers", "chest", "chests", "furniture",
            "bookshelf", "attributes", "curio", "curios", "appleskin", "waystones", "gateways",
            "farmers", "delight", "twilight", "forest", "dungeons", "magic", "botany",
            "pots", "iron", "gold", "diamond", "emerald", "jade", "carry", "on",
            "corpse", "spark", "quark", "embers", "sound", "sounds", "inventory",
            "entity", "sodium", "embeddium", "oculus", "iris", "modern", "simple",
            "better", "patchouli", "light", "clumps", "grave", "toast", "chat",
            "chunk", "world", "structure", "structures", "blood", "harvest", "explorer",
            "tool", "tools", "armor", "weapon", "weapons", "loot", "quest", "quests",
            "guide", "guidebook", "book", "books", "map", "minimap", "energy", "power", "flux",
            "fluid", "fluids", "recipe", "recipes", "craft", "crafting", "item", "items",
            "block", "blocks", "mobs", "animals", "crops", "food", "foods", "tree", "trees",
            "water", "fire", "ice", "snow", "sand", "stone", "wood", "metal",
            "metals", "ores", "gems", "tech", "catalogue",
            "aether", "cataclysm", "aquaculture", "occultism", "vampirism", "elevator",
            "trash", "cans", "combat", "serene", "seasons", "easy", "villagers",
            "immersive", "engineering", "refined", "applied", "thermal", "expansion",
            "foundation", "dynamics", "industrial", "mystical", "agriculture", "productive",
            "bees", "sophisticated", "networks", "extreme", "reactors", "building",
            "gadgets", "mining", "draconic", "evolution", "silent", "gear", "astral",
            "sorcery", "caves", "biomes", "plenty", "blue", "skies", "undergarden",
            "deeper", "darker", "beyond", "earth", "dragons", "spartan", "weaponry",
            "shield", "relics", "spells", "spellbooks", "enchantment", "enchancements",
            "alex", "cooking", "carrot", "apple", "skin", "chunks", "teams", "legacy",
            "enigmatic", "aura", "gobber", "bumblezone", "ender",
            "filter", "filters", "tweaks", "mouse", "fast", "workbench", "furnace",
            "scroll", "cloth", "config", "tab", "tabs", "tooltip", "tooltips",
            "name", "names", "bar", "hud", "key", "keys", "info"
    );

    private static final Set<String> KNOWN_KEY_ROOTS = Set.of(
            "item", "block", "entity", "biome", "effect", "enchantment", "fluid", "fluid_type",
            "itemgroup", "creativetab", "advancement", "advancements", "death", "subtitles",
            "key", "stat", "attribute", "potion", "gamerule", "gui", "screen", "menu",
            "options", "config", "tooltip", "jei", "jade", "emi", "rei", "ftbquests",
            "patchouli", "message", "msg", "chat", "command", "commands", "title", "desc",
            "lore", "tag", "sound", "sounds", "container", "curios", "trinkets", "text",
            "argument", "book", "recipe", "category", "pack", "resourcepack", "datapack"
    );

    private static final Set<String> NON_KEY_EXTENSIONS = Set.of(
            "com", "net", "org", "io", "gg", "me", "tv", "xyz", "dev", "app", "co",
            "pro", "fun", "club", "online", "site", "world", "mc", "th", "uk", "de", "fr", "jp",
            "json", "png", "jpg", "jpeg", "ogg", "wav", "nbt", "snbt", "jar", "zip",
            "txt", "md", "class", "java", "cfg", "toml", "yaml", "yml"
    );

    private static final Set<String> NON_KEY_HOST_ROOTS = Set.of(
            "play", "mc", "www", "join", "hub", "server", "api", "cdn", "auth", "login"
    );

    private static final Set<String> SHORT_UI_WORDS = Set.of("ok", "no", "on", "go", "up");
    private static final Set<String> NON_TRANSLATABLE_WORDS = Set.of("true", "false", "null", "minecraft", "forge", "neoforge", "fabric");

    private static volatile Pattern MOD_NAME_PATTERN;
    private static volatile ToIntFunction<String> WIDTH_CHECKER;

    private static final ConcurrentLinkedDeque<Job> QUEUE = new ConcurrentLinkedDeque<>();
    private static final ConcurrentLinkedDeque<Job> PRIORITY_QUEUE = new ConcurrentLinkedDeque<>();
    private static final AtomicInteger QUEUE_COUNT = new AtomicInteger(0);
    private static final AtomicInteger PRIORITY_QUEUE_COUNT = new AtomicInteger(0);

    private static final AtomicBoolean FLUSH_SCHEDULED = new AtomicBoolean(false);
    private static final AtomicBoolean ENGLISH_CAPTURED = new AtomicBoolean(false);
    private static final AtomicInteger UNSAVED = new AtomicInteger();
    private static final AtomicInteger UNSAVED_OVERRIDES = new AtomicInteger();
    private static final AtomicInteger UNSAVED_SKIPPED = new AtomicInteger();
    private static final AtomicInteger LAYOUT_GENERATION = new AtomicInteger();
    private static final AtomicInteger CACHE_EPOCH = new AtomicInteger();
    private static final AtomicInteger TICK_EPOCH = new AtomicInteger();
    private static final Object SAVE_LOCK = new Object();
    private static final ConcurrentHashMap<String, Long> RETRY_AFTER = new ConcurrentHashMap<>();
    private static final ThreadLocal<Integer> SKIP_LITERALS = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Integer> WRAPPING = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Integer> VISIBLE = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Integer> NO_ENQUEUE = ThreadLocal.withInitial(() -> 0);

    private static final long AUTO_SAVE_INTERVAL_MS = 45_000L;
    private static volatile long lastAutoSaveMs = System.currentTimeMillis();
    private static volatile long lastPruneMs = System.currentTimeMillis();
    private static volatile int l1Generation = -1;

    private static final Pattern FORMAT_HEX = Pattern.compile("[&§]x(?:[&§][0-9a-fA-F]){6}");
    private static final Pattern FORMAT_HTML_COLOR = Pattern.compile("&#[0-9a-fA-F]{6}");
    private static final Pattern FORMAT_CODE = Pattern.compile("[&§][0-9a-fk-orxKORX]");
    private static final Pattern MARKDOWN = Pattern.compile("[*_`~]+");
    private static final Pattern MASKED_TOKEN = Pattern.compile("\\{\\{[NR]\\d+\\}\\}");
    private static final Pattern LANG_PLACEHOLDERS = Pattern.compile(
            "%%|(?<![\\d}])%(?:\\d+\\$)?[-#+0,(]*\\d*(?:\\.\\d+)?[bBhHsScCdoxXeEfgGaA]|\\$\\([^)]*\\)|\\{[^{}]+\\}"
    );
    private static final Pattern NUMBERED_TITLE = Pattern.compile("^\\d{1,4}:\\s+\\S.*");
    private static final Pattern RESOURCE_ID = Pattern.compile("^[a-z0-9_.-]+:[a-z0-9_./-]+$");
    private static final Pattern LIST_PREFIX = Pattern.compile("^\\d+[.)]\\s.*");
    private static final Pattern SLASH_COMMAND = Pattern.compile("^/[A-Za-z][A-Za-z0-9_:-]*(?:\\s+[A-Za-z0-9_@.:-]+){0,3}$");
    private static final Pattern SEARCH_PREFIX_TOKEN = Pattern.compile("^[@#$^][A-Za-z0-9_.:/-]+$");
    private static final Pattern VERSION_TOKEN = Pattern.compile("^v?\\d+(?:\\.\\d+)+(?:[-+._][A-Za-z0-9]+)*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern COORD_OR_HUD_METRIC = Pattern.compile(
            "^(?:(?:XYZ|X|Y|Z|FPS|TPS|MSPT|PING|Chunk|Pos|Block|Region)\\s*:?\\s*|[-+.,/\\s\\[\\]()~|]|\\{\\{N\\d+\\}\\})+$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SERVER_LINK_OR_IP = Pattern.compile(
            "^(?:(?:https?://)?(?:discord\\.gg|dsc\\.gg|bit\\.ly|youtu\\.be)/\\S+|(?:play|mc|join|hub|eu|na|us|as)\\.[A-Za-z0-9-]+\\.[A-Za-z]{2,}(?::\\d+)?|\\d{1,3}(?:\\.\\d{1,3}){3}(?::\\d+)?)$",
            Pattern.CASE_INSENSITIVE
    );

    private static volatile Map<String, String> englishTranslations = Map.of();
    private static volatile String detectedMinecraftLang = "en_us";
    private static volatile String minecraftLang = "en_us";
    private static volatile String googleLang = "en";
    private static volatile boolean translationActive = false;
    private static volatile boolean translationPaused = false;
    private static volatile boolean languageInitialized = false;

    private record Job(String key, String text) {}

    public record TierStats(int total, int manual, int ai, int google) {}

    public record UpgradeCandidate(String cacheKey, String sourceText, String context) {}

    public record CacheBrowserEntry(String cacheKey, String originalDisplay, String translatedText, String sourceTier) {}

    public static void init() {
        AnonymousTranslatorConfig.load();
        UiLayoutManager.init();
        indexModNames();
        GlossaryManager.init();
        AICascadeManager.init();
        CacheTransferManager.ensureImportDir();
        Runtime.getRuntime().addShutdownHook(new Thread(TranslationManager::shutdown, "AnonymousTranslator-Shutdown"));
    }

    public static void setWidthChecker(ToIntFunction<String> checker) {
        WIDTH_CHECKER = checker;
    }

    static Pattern modNameGuardPattern() {
        return MOD_NAME_PATTERN;
    }

    public static boolean isLanguageInitialized() {
        return languageInitialized;
    }

    public static boolean isTranslationActive() {
        return translationActive;
    }

    public static int cacheEpoch() {
        return CACHE_EPOCH.get();
    }

    public static boolean isCacheContextValid(int expectedEpoch, String expectedGoogleLang) {
        return translationActive
                && CACHE_EPOCH.get() == expectedEpoch
                && Objects.equals(googleLang, expectedGoogleLang);
    }

    public static boolean isPaused() {
        return translationPaused;
    }

    public static void setPaused(boolean paused) {
        translationPaused = paused;
        if (paused) {
            Job j;
            while ((j = PRIORITY_QUEUE.pollFirst()) != null) {
                PRIORITY_QUEUE_COUNT.decrementAndGet();
                PENDING.remove(j.key);
            }
            while ((j = QUEUE.pollFirst()) != null) {
                QUEUE_COUNT.decrementAndGet();
                PENDING.remove(j.key);
            }
            TranslationStatusHud.setActiveQueueCount(0);
        }
        clearL1Caches(false);
        LAYOUT_GENERATION.incrementAndGet();
    }

    public static boolean togglePaused() {
        boolean next = !translationPaused;
        setPaused(next);
        return next;
    }

    public static void clearTransientFailures() {
        boolean hadFailed = !FAILED.isEmpty();
        FAILED.clear();
        FAIL_COUNTS.clear();
        RETRY_AFTER.clear();
        clearL1Caches(true);
        if (hadFailed) {
            UNSAVED_SKIPPED.incrementAndGet();
            IO_POOL.execute(TranslationManager::saveDiskCache);
        }
        LAYOUT_GENERATION.incrementAndGet();
    }

    public static boolean isTargetCjk() {
        String lang = googleLang;
        if (lang == null) return false;
        String lower = lang.toLowerCase(Locale.ROOT);
        return lower.startsWith("zh") || lower.startsWith("ja");
    }

    public static void advanceTickEpoch() {
        TICK_EPOCH.incrementAndGet();
    }

    public static int tickEpoch() {
        return TICK_EPOCH.get();
    }

    public static boolean containsIconGlyphs(String text) {
        return IconPreserver.containsIconGlyphs(text);
    }

    private static void ensureL1Fresh() {
        int gen = LAYOUT_GENERATION.get();
        if (l1Generation != gen) {
            l1Generation = gen;
            FRAME_MISS_L1.clear();
            RESOLVED_LITERAL_L1.clear();
        }
        if (PERMANENT_SKIP_L1.size() > 8192) {
            PERMANENT_SKIP_L1.clear();
        }
        if (FRAME_MISS_L1.size() > 4096) {
            FRAME_MISS_L1.clear();
        }
        if (RESOLVED_LITERAL_L1.size() > 4096) {
            RESOLVED_LITERAL_L1.clear();
        }
    }

    private static void clearL1Caches(boolean includePermanent) {
        if (includePermanent) {
            PERMANENT_SKIP_L1.clear();
        }
        FRAME_MISS_L1.clear();
        RESOLVED_LITERAL_L1.clear();
    }

    private static void indexModNames() {
        MOD_NAMES.clear();
        MOD_DISPLAY_NAMES.clear();
        MOD_IDS.clear();
        List<String> protect = new ArrayList<>();
        for (ForgePlatform.ModName mod : ForgePlatform.mods()) {
            String modIdLower = mod.id().trim().toLowerCase(Locale.ROOT);
            if (!modIdLower.isEmpty()) {
                MOD_IDS.add(modIdLower);
            }
            recordModDisplayName(mod.name());
            recordModDisplayName(mod.id().replace('_', ' ').replace('-', ' '));
            recordModDisplayName(mod.id());

            addModName(mod.name(), protect);
            addModName(mod.id().replace('_', ' ').replace('-', ' '), protect);
            addModName(mod.id(), protect);
        }
        protect.sort((a, b) -> Integer.compare(b.length(), a.length()));
        MOD_NAME_PATTERN = buildModNamePattern(protect);
    }

    private static void recordModDisplayName(String name) {
        if (name == null || name.isBlank()) return;
        String norm = name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (!norm.isEmpty()) {
            MOD_DISPLAY_NAMES.add(norm);
            String compact = norm.replaceAll("[^a-z0-9]+", "");
            if (compact.length() >= 3) {
                MOD_DISPLAY_NAMES.add(compact);
            }
        }
    }

    private static void addModName(String name, List<String> protect) {
        if (name == null || name.isBlank()) return;
        String trimmed = name.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (isCommonEnglishModTitle(lower)) {
            return;
        }
        MOD_NAMES.add(lower);
        String compact = lower.replaceAll("[^a-z0-9]+", "");
        if (compact.length() >= 3 && !COMMON_ENGLISH_MOD_WORDS.contains(compact)) {
            MOD_NAMES.add(compact);
        }
        if (shouldProtectInSentences(trimmed, lower)) {
            protect.add(trimmed);
        }
    }

    private static boolean isCommonEnglishModTitle(String lower) {
        if (COMMON_ENGLISH_MOD_WORDS.contains(lower)) {
            return true;
        }
        if (lower.indexOf(' ') >= 0) {
            String[] tokens = lower.split("\\s+");
            if (tokens.length <= 3) {
                for (String t : tokens) {
                    String clean = t.replaceAll("[^a-z]", "");
                    if (clean.isEmpty() || !COMMON_ENGLISH_MOD_WORDS.contains(clean)) {
                        return false;
                    }
                }
                return true;
            }
        }
        return false;
    }

    private static boolean shouldProtectInSentences(String original, String lower) {
        if (lower.length() < 3 || SKIP_PROTECT_WORDS.contains(lower) || isCommonEnglishModTitle(lower)) {
            return false;
        }
        if (lower.indexOf(' ') >= 0) {
            return original.length() >= 5;
        }
        return original.length() >= 5 || countCaseTransitions(original) >= 2;
    }

    private static Pattern buildModNamePattern(List<String> names) {
        if (names.isEmpty()) return null;
        StringBuilder alt = new StringBuilder();
        Set<String> seen = new HashSet<>();
        for (String name : names) {
            if (!seen.add(name.toLowerCase(Locale.ROOT))) continue;
            if (alt.length() > 0) alt.append('|');
            alt.append(Pattern.quote(name));
        }
        if (alt.length() == 0) return null;
        return Pattern.compile("(?iu)(?<!\\p{L})(?:" + alt + ")(?!\\p{L})");
    }

    public static int layoutGeneration() {
        return LAYOUT_GENERATION.get();
    }

    public static void bumpLayoutGeneration() {
        LAYOUT_GENERATION.incrementAndGet();
    }

    public static void tickAutoSave() {
        long now = System.currentTimeMillis();
        if (now - lastPruneMs >= 60_000L) {
            lastPruneMs = now;
            RETRY_AFTER.entrySet().removeIf(e -> e.getValue() < now);
            if (FAIL_COUNTS.size() > 10_000) {
                FAIL_COUNTS.clear();
            }
            if (FAILED.size() > MAX_FAILED_CACHE_SIZE) {
                FAILED.clear();
                PERMANENT_SKIP_L1.clear();
                UNSAVED_SKIPPED.incrementAndGet();
            }
        }
        if (!translationActive || (UNSAVED.get() <= 0 && UNSAVED_OVERRIDES.get() <= 0 && UNSAVED_SKIPPED.get() <= 0)) return;
        if (now - lastAutoSaveMs >= AUTO_SAVE_INTERVAL_MS) {
            lastAutoSaveMs = now;
            IO_POOL.execute(TranslationManager::saveDiskCache);
        }
    }

    public static boolean isPeekingOriginal() {
        return !BilingualSearchManager.isIndexing() && AnonymousTranslatorKeybinds.isPeekActive();
    }

    public static boolean isScreenProtectedContext() {
        return !BilingualSearchManager.isIndexing() && ModFilterManager.isCurrentScreenProtected();
    }

    public static boolean isScreenExternallyProtectedContext() {
        return !BilingualSearchManager.isIndexing() && ModFilterManager.isCurrentScreenExternallyProtected();
    }

    private static boolean shouldAllowEnqueue() {
        return !translationPaused
                && NO_ENQUEUE.get() == 0
                && (AnonymousTranslatorConfig.get().translateWhileIndexing || !BilingualSearchManager.isIndexing());
    }

    public static boolean shouldShowEnglishLanguageTip() {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        return cfg.enabled
                && "auto".equalsIgnoreCase(cfg.targetLanguage)
                && "en".equalsIgnoreCase(googleLang);
    }

    private static String resolveEffectiveMinecraftLang(String detected) {
        String override = AnonymousTranslatorConfig.get().targetLanguage;
        if (override != null && !override.isBlank() && !"auto".equalsIgnoreCase(override.trim())) {
            return override.trim().toLowerCase(Locale.ROOT);
        }
        return (detected == null || detected.isBlank()) ? "en_us" : detected.toLowerCase(Locale.ROOT);
    }

    public static String resolveTargetLangForDisk() {
        return resolveEffectiveMinecraftLang(detectedMinecraftLang);
    }

    public static void refreshRuntimeConfig() {
        String prevLang = minecraftLang;
        boolean wasActive = translationActive;

        String effectiveLang = resolveEffectiveMinecraftLang(detectedMinecraftLang);
        minecraftLang = effectiveLang;
        googleLang = toGoogleLanguage(effectiveLang);
        translationActive = (AnonymousTranslatorConfig.get().enabled && !"en".equalsIgnoreCase(googleLang));

        if (!effectiveLang.equals(prevLang)) {
            if (wasActive && (UNSAVED.get() > 0 || UNSAVED_OVERRIDES.get() > 0 || UNSAVED_SKIPPED.get() > 0)) {
                saveDiskCacheFor(prevLang);
            }
            CACHE_EPOCH.incrementAndGet();
            CACHE.clear();
            OVERRIDES.clear();
            SOURCES.clear();
            REVERSE_CACHE.clear();
            REVERSE_TEMPLATE_CACHE.clear();
            clearQueuesAndTransientStates();
            TranslationStatusHud.setActiveQueueCount(0);
        } else if (!translationActive) {
            CACHE_EPOCH.incrementAndGet();
            clearQueuesAndTransientStates();
            TranslationStatusHud.setActiveQueueCount(0);
        }
        clearL1Caches(true);
        TranslationContext.clearCache();
        TextLayout.clearWrapCache();
        ComponentTranslator.clearMultiSpanCache();
        if (translationActive && (!wasActive || !effectiveLang.equals(prevLang) || CACHE.isEmpty())) {
            loadDiskCache(effectiveLang);
        }
        LAYOUT_GENERATION.incrementAndGet();
    }

    public static void ensureVanillaKeysLoaded(ResourceManager resourceManager) {
        if (!AnonymousTranslatorConfig.get().translateVanilla && VANILLA_KEYS.isEmpty() && resourceManager != null) {
            loadVanillaKeys(resourceManager);
        }
    }

    public static void beginLanguageLoad(List<String> definitions) {
        languageInitialized = true;
        saveDiskCache();
        CACHE_EPOCH.incrementAndGet();
        ENGLISH_CAPTURED.set(false);
        VANILLA_KEYS.clear();
        englishTranslations = Map.of();

        String detected = "en_us";
        if (definitions != null && !definitions.isEmpty()) {
            detected = definitions.get(definitions.size() - 1).toLowerCase(Locale.ROOT);
        }
        detectedMinecraftLang = detected;

        String effectiveLang = resolveEffectiveMinecraftLang(detected);
        minecraftLang = effectiveLang;
        googleLang = toGoogleLanguage(effectiveLang);
        translationActive = (AnonymousTranslatorConfig.get().enabled && !"en".equalsIgnoreCase(googleLang));

        CACHE.clear();
        OVERRIDES.clear();
        SOURCES.clear();
        REVERSE_CACHE.clear();
        REVERSE_TEMPLATE_CACHE.clear();
        clearQueuesAndTransientStates();
        clearL1Caches(true);
        TranslationContext.clearCache();
        TextLayout.clearWrapCache();
        ComponentTranslator.clearMultiSpanCache();
        TranslationStatusHud.setActiveQueueCount(0);
        if (translationActive) {
            loadDiskCache(effectiveLang);
        }
        LAYOUT_GENERATION.incrementAndGet();
        AnonymousTranslator.LOGGER.info("[{}] Language set to {} (detected: {}, api: {}), auto-translate {}",
                AnonymousTranslator.DISPLAY_NAME, effectiveLang, detected, googleLang, translationActive);
    }

    private static void clearQueuesAndTransientStates() {
        PENDING.clear();
        FAILED.clear();
        FAIL_COUNTS.clear();
        RETRY_AFTER.clear();
        QUEUE.clear();
        PRIORITY_QUEUE.clear();
        QUEUE_COUNT.set(0);
        PRIORITY_QUEUE_COUNT.set(0);
    }

    public static void captureEnglishIfNeeded(String langCode, Map<String, String> currentMap) {
        if (currentMap == null || currentMap.isEmpty()) return;
        if ("en_us".equalsIgnoreCase(langCode)) return;
        if ("en_us_loaded".equalsIgnoreCase(langCode)) {
            ENGLISH_CAPTURED.set(true);
            englishTranslations = new HashMap<>(currentMap);
            rebuildReverseCache();
            return;
        }
        if (ENGLISH_CAPTURED.compareAndSet(false, true)) {
            englishTranslations = new HashMap<>(currentMap);
            rebuildReverseCache();
        }
    }

    private static void rebuildReverseCache() {
        if (CACHE.isEmpty()) {
            return;
        }
        REVERSE_CACHE.clear();
        REVERSE_TEMPLATE_CACHE.clear();
        CACHE.forEach(TranslationManager::recordReverseMapping);
    }

    public static void loadVanillaKeys(ResourceManager resourceManager) {
        if (AnonymousTranslatorConfig.get().translateVanilla) return;
        try {
            ResourceLocation id = ForgePlatform.resourceLocation("minecraft", "lang/en_us.json");
            if (id == null) return;
            for (Resource resource : resourceManager.getResourceStack(id)) {
                try (InputStream in = resource.open()) {
                    Language.loadFromJson(in, (key, value) -> VANILLA_KEYS.add(key));
                }
            }
            AnonymousTranslator.LOGGER.info("[{}] Indexed {} vanilla keys to skip", AnonymousTranslator.DISPLAY_NAME, VANILLA_KEYS.size());
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.debug("Could not index vanilla translation keys", e);
        }
    }

    public static boolean isKeyExcluded(String key) {
        if (key == null || key.isBlank()) return false;
        if (key.startsWith("enchantment.level.") || key.startsWith("potion.potency.")) {
            return true;
        }
        if (ModFilterManager.isKeyIgnored(key)) return true;
        return !AnonymousTranslatorConfig.get().translateVanilla && VANILLA_KEYS.contains(key);
    }

    public static boolean isKeyKnownTranslatable(String key) {
        if (key == null || key.isBlank()) return false;
        return englishTranslations.containsKey(key)
                || isMissingLangKey(key)
                || CACHE.containsKey(key)
                || PENDING.contains(key)
                || FAILED.contains(key)
                || RETRY_AFTER.contains(key);
    }

    public static boolean isKeyManaged(String key) {
        if (key == null || key.isBlank()) return false;
        if (isKeyExcluded(key)) return true;
        boolean realLangKey = englishTranslations.containsKey(key) || isMissingLangKey(key);
        if (!realLangKey) return false;
        return CACHE.containsKey(key)
                || PENDING.contains(key)
                || FAILED.contains(key)
                || RETRY_AFTER.contains(key);
    }

    public static String lookup(String key, String originalText) {
        if (key == null || originalText == null || originalText.isEmpty()) {
            return originalText;
        }
        if (isPeekingOriginal()) {
            String english = englishTranslations.get(key);
            return (english != null && !english.isBlank()) ? english : originalText;
        }
        if (!translationActive || isKeyExcluded(key) || isScreenExternallyProtectedContext()) {
            return originalText;
        }
        if (originalText.equals(key)) {
            String cachedRaw = CACHE.get(key);
            if (cachedRaw != null) return cachedRaw;
            if (!isMissingLangKey(key)) return originalText;
            String human = humanizeLangKey(key);
            if (shouldAllowEnqueue()) {
                enqueue(key, human, (VISIBLE.get() > 0 && WRAPPING.get() == 0));
            }
            return human;
        }

        if (key.startsWith("modmenu.nameTranslation.") || isModName(originalText)) {
            return originalText;
        }

        String cached = CACHE.get(key);
        if (cached != null) return cached;
        if (FAILED.contains(key) || !shouldAllowEnqueue()) return originalText;
        if (!needsTranslation(key, originalText)) return originalText;

        enqueue(key, originalText, (VISIBLE.get() > 0 && WRAPPING.get() == 0));
        return originalText;
    }

    public static void pushSkipLiterals() {
        SKIP_LITERALS.set(SKIP_LITERALS.get() + 1);
    }

    public static void popSkipLiterals() {
        int depth = SKIP_LITERALS.get() - 1;
        if (depth <= 0) SKIP_LITERALS.remove();
        else SKIP_LITERALS.set(depth);
    }

    public static void resetSkipLiterals() {
        SKIP_LITERALS.remove();
    }

    public static void pushWrapping() {
        WRAPPING.set(WRAPPING.get() + 1);
    }

    public static void popWrapping() {
        int depth = WRAPPING.get() - 1;
        if (depth <= 0) WRAPPING.remove();
        else WRAPPING.set(depth);
    }

    public static void resetWrapping() {
        WRAPPING.remove();
    }

    public static void resetVisible() {
        VISIBLE.remove();
    }

    public static void pushVisible() {
        VISIBLE.set(VISIBLE.get() + 1);
    }

    public static void popVisible() {
        int depth = VISIBLE.get() - 1;
        if (depth <= 0) VISIBLE.remove();
        else VISIBLE.set(depth);
    }

    public static void pushNoEnqueue() {
        NO_ENQUEUE.set(NO_ENQUEUE.get() + 1);
    }

    public static void popNoEnqueue() {
        int depth = NO_ENQUEUE.get() - 1;
        if (depth <= 0) NO_ENQUEUE.remove();
        else NO_ENQUEUE.set(depth);
    }

    public static String lookupLiteral(String text) {
        return lookupLiteral(text, false);
    }

    public static String lookupLiteral(String text, boolean enqueueIfMissing) {
        if (!translationActive || !AnonymousTranslatorConfig.get().translateLiterals || isPeekingOriginal() || isScreenProtectedContext()) {
            return text;
        }
        if (SKIP_LITERALS.get() > 0 || text == null || text.isEmpty()) return text;

        String cached = CACHE.get(text);
        if (cached != null) return cached;

        ensureL1Fresh();
        String resolvedL1 = RESOLVED_LITERAL_L1.get(text);
        if (resolvedL1 != null) return resolvedL1;
        if (PERMANENT_SKIP_L1.containsKey(text)) return text;

        boolean allowEnqueue = enqueueIfMissing && shouldAllowEnqueue();
        if (WRAPPING.get() == 0) {
            Boolean missState = FRAME_MISS_L1.get(text);
            if (missState != null && (Boolean.TRUE.equals(missState) || (!allowEnqueue && (VISIBLE.get() == 0 || translationPaused)))) {
                return text;
            }
        }

        String unwrapped = unwrapSoftBreaks(text);
        if (WRAPPING.get() > 0) {
            if (allowEnqueue) enqueueIfNeeded(unwrapped, true);
            return text;
        }
        if (!unwrapped.equals(text)) {
            String translated = lookupLiteralRaw(unwrapped, allowEnqueue, false);
            if (!translated.equals(unwrapped)) {
                RESOLVED_LITERAL_L1.put(text, translated);
                return translated;
            }
            if (PERMANENT_SKIP_L1.containsKey(unwrapped)) {
                PERMANENT_SKIP_L1.put(text, Boolean.TRUE);
            } else {
                FRAME_MISS_L1.put(text, allowEnqueue || (VISIBLE.get() > 0 && shouldAllowEnqueue()));
            }
            return text;
        }
        String result = lookupLiteralRaw(text, allowEnqueue, false);
        if (!result.equals(text)) {
            RESOLVED_LITERAL_L1.put(text, result);
        }
        return result;
    }

    private static String lookupLiteralRaw(String text, boolean enqueueIfMissing, boolean strictFragment) {
        String visible = visibleText(text);
        if (visible.isEmpty() || isModName(text) || isModName(visible)) {
            if (!strictFragment) PERMANENT_SKIP_L1.put(text, Boolean.TRUE);
            return text;
        }

        int start = 0;
        int end = text.length();
        while (start < end && Character.isWhitespace(text.charAt(start))) start++;
        while (end > start && Character.isWhitespace(text.charAt(end - 1))) end--;

        if (start > 0 || end < text.length()) {
            String core = text.substring(start, end);
            if (core.length() < 2) {
                PERMANENT_SKIP_L1.put(text, Boolean.TRUE);
                return text;
            }
            String translatedCore = lookupLiteralRaw(core, enqueueIfMissing, strictFragment);
            if (translatedCore.equals(core)) return text;
            return text.substring(0, start) + translatedCore + text.substring(end);
        }

        if (isLikelyWrapFragment(text, strictFragment)) {
            if (!strictFragment) PERMANENT_SKIP_L1.put(text, Boolean.TRUE);
            return text;
        }

        String cached = CACHE.get(text);
        if (cached != null) return cached;

        if (AnonymousTranslatorConfig.get().maskDynamicNumbers) {
            DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(text);
            if (masked.hasNumbers()) {
                String template = masked.template();
                String cachedTemplate = CACHE.get(template);
                if (cachedTemplate != null) {
                    return DynamicNumberMasker.unmask(cachedTemplate, masked);
                }
                if (FAILED.contains(template) || isModName(template)
                        || isLikelyWrapFragment(template, strictFragment)
                        || !looksLikeTranslatableLiteral(template, strictFragment)) {
                    if (!strictFragment) PERMANENT_SKIP_L1.put(text, Boolean.TRUE);
                    return text;
                }
                boolean willEnqueue = (enqueueIfMissing || VISIBLE.get() > 0) && shouldAllowEnqueue();
                if (willEnqueue) {
                    enqueue(template, template, true);
                }
                FRAME_MISS_L1.put(text, willEnqueue);
                return text;
            }
        }

        if (FAILED.contains(text) || !looksLikeTranslatableLiteral(text, strictFragment)) {
            if (!strictFragment) PERMANENT_SKIP_L1.put(text, Boolean.TRUE);
            return text;
        }

        boolean willEnqueue = (enqueueIfMissing || VISIBLE.get() > 0) && shouldAllowEnqueue();
        if (willEnqueue) {
            enqueue(text, text, true);
        }
        FRAME_MISS_L1.put(text, willEnqueue);
        return text;
    }

    private static void enqueueIfNeeded(String text, boolean strictFragment) {
        if (text == null || text.length() < 2 || !shouldAllowEnqueue()) return;
        String trimmed = text.trim();
        if (!trimmed.equals(text)) {
            if (trimmed.length() < 2) return;
            text = trimmed;
        }
        if (CACHE.get(text) != null || PERMANENT_SKIP_L1.containsKey(text)) return;
        String visible = visibleText(text);
        if (visible.isEmpty() || isModName(text) || isModName(visible) || isLikelyWrapFragment(text, strictFragment)) {
            if (!strictFragment) PERMANENT_SKIP_L1.put(text, Boolean.TRUE);
            return;
        }

        String target = text;
        if (AnonymousTranslatorConfig.get().maskDynamicNumbers) {
            DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(text);
            if (masked.hasNumbers()) {
                target = masked.template();
                if (CACHE.get(target) != null || isModName(target) || isLikelyWrapFragment(target, strictFragment)) return;
            }
        }

        if (FAILED.contains(target) || !looksLikeTranslatableLiteral(target, strictFragment)) return;
        enqueue(target, target, true);
    }

    public static String enqueueLiteralUnchanged(String text) {
        if (translationActive
                && AnonymousTranslatorConfig.get().translateLiterals
                && SKIP_LITERALS.get() == 0
                && WRAPPING.get() == 0
                && !isPeekingOriginal()
                && !isScreenProtectedContext()
                && shouldAllowEnqueue()) {
            ensureL1Fresh();
            if (CACHE.containsKey(text) || PERMANENT_SKIP_L1.containsKey(text) || Boolean.TRUE.equals(FRAME_MISS_L1.get(text))) {
                return text;
            }
            enqueueIfNeeded(text, true);
        }
        return text;
    }

    public static String lookupDrawnLiteral(String text) {
        if (!translationActive || text == null || SKIP_LITERALS.get() > 0 || WRAPPING.get() > 0 || isPeekingOriginal() || isScreenProtectedContext()) {
            return text;
        }
        String cached = CACHE.get(text);
        if (cached != null) return cached;

        ensureL1Fresh();
        String resolvedL1 = RESOLVED_LITERAL_L1.get(text);
        if (resolvedL1 != null) return resolvedL1;
        if (PERMANENT_SKIP_L1.containsKey(text)) return text;

        if (isLikelyWrapFragment(text, false) || isModName(text)) {
            PERMANENT_SKIP_L1.put(text, Boolean.TRUE);
            return text;
        }

        String translated = lookupLiteral(text, true);
        if (translated.equals(text) || !wouldOverflowLayout(text, translated)) {
            return translated;
        }
        return text;
    }

    private static boolean wouldOverflowLayout(String original, String translated) {
        ToIntFunction<String> checker = WIDTH_CHECKER;
        if (checker != null) {
            SKIP_LITERALS.set(SKIP_LITERALS.get() + 1);
            try {
                int originalWidth = checker.applyAsInt(original);
                return checker.applyAsInt(translated) > originalWidth * 3.0F + 64.0F;
            } finally {
                popSkipLiterals();
            }
        }
        return visibleText(translated).length() > visibleText(original).length() * 3.0F + 28.0F;
    }

    public static String applyCachedTranslation(String text) {
        if (!translationActive || text == null || SKIP_LITERALS.get() > 0 || isPeekingOriginal() || isScreenProtectedContext()) {
            return text;
        }
        String cached = CACHE.get(text);
        if (cached != null) return cached;

        ensureL1Fresh();
        String resolvedL1 = RESOLVED_LITERAL_L1.get(text);
        if (resolvedL1 != null) return resolvedL1;
        if (PERMANENT_SKIP_L1.containsKey(text)) return text;

        int start = 0;
        int end = text.length();
        while (start < end && Character.isWhitespace(text.charAt(start))) start++;
        while (end > start && Character.isWhitespace(text.charAt(end - 1))) end--;
        if (end <= start) return text;

        String core = (start > 0 || end < text.length()) ? text.substring(start, end) : text;
        if (isModName(core) || isLikelyWrapFragment(core, false)) {
            PERMANENT_SKIP_L1.put(text, Boolean.TRUE);
            return text;
        }

        String hit = CACHE.get(core);
        if (hit == null) hit = lookupMaskedInCache(core);
        if (hit == null) {
            String unwrapped = unwrapSoftBreaks(core);
            if (!unwrapped.equals(core)) {
                hit = CACHE.get(unwrapped);
                if (hit == null) hit = lookupMaskedInCache(unwrapped);
            }
        }
        if (hit == null) return text;
        String finalText = (start > 0 || end < text.length())
                ? text.substring(0, start) + hit + text.substring(end)
                : hit;
        RESOLVED_LITERAL_L1.put(text, finalText);
        return finalText;
    }

    private static String lookupMaskedInCache(String text) {
        if (!AnonymousTranslatorConfig.get().maskDynamicNumbers || text == null) return null;
        DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(text);
        if (!masked.hasNumbers()) return null;
        String cachedTemplate = CACHE.get(masked.template());
        return (cachedTemplate != null) ? DynamicNumberMasker.unmask(cachedTemplate, masked) : null;
    }

    public static String getManualOverrideValue(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String direct = OVERRIDES.get(text);
        if (direct != null && !direct.isBlank()) {
            return direct;
        }
        if (AnonymousTranslatorConfig.get().maskDynamicNumbers) {
            DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(text);
            if (masked.hasNumbers()) {
                String tplOv = OVERRIDES.get(masked.template());
                if (tplOv != null && !tplOv.isBlank()) {
                    return DynamicNumberMasker.unmask(tplOv, masked);
                }
            }
        }
        return null;
    }

    public static String unwrapSoftBreaks(String text) {
        if (text == null || text.indexOf('\n') < 0) return text;
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (i == 0) {
                out.append(line);
            } else {
                String prev = lines[i - 1];
                if (line.isEmpty() || prev.isEmpty()) {
                    out.append('\n').append(line);
                } else {
                    String prevVis = visibleText(prev);
                    String lineVis = visibleText(line);
                    if (prevVis.isEmpty() || lineVis.isEmpty()) {
                        out.append('\n').append(line);
                    } else if (lineVis.startsWith("- ") || lineVis.startsWith("* ") || lineVis.startsWith("• ") || LIST_PREFIX.matcher(lineVis).matches()) {
                        out.append('\n').append(line);
                    } else {
                        char prevLast = prevVis.charAt(prevVis.length() - 1);
                        int nextLetter = firstLetter(lineVis);
                        boolean sentenceEnd = (prevLast == '.' || prevLast == '!' || prevLast == '?' || prevLast == ':' || prevLast == '»'
                                || prevLast == '"' || prevLast == '”' || prevLast == '。' || prevLast == '！' || prevLast == '？');
                        boolean structuredStatLine = prevVis.length() < 38 || Character.isDigit(prevLast) || prevLast == ')' || prevLast == ']' || prevLast == '%';
                        boolean nextUpper = (nextLetter >= 0 && Character.isUpperCase(nextLetter));
                        if (sentenceEnd && (nextUpper || hasCjkOrHangul(lineVis))) {
                            out.append('\n').append(line);
                        } else if (structuredStatLine && (nextUpper || Character.isDigit(lineVis.charAt(0)))) {
                            out.append('\n').append(line);
                        } else {
                            if (!Character.isWhitespace(prev.charAt(prev.length() - 1)) && !Character.isWhitespace(line.charAt(0))) {
                                out.append(' ');
                            }
                            out.append(line);
                        }
                    }
                }
            }
        }
        return out.toString();
    }

    public static String prepareBookText(String text) {
        if (text == null || text.isEmpty()) return text;
        String prepared = text.replace("$(br2)", "\n\n")
                .replace("$(br)$(br)", "\n\n")
                .replace("$(p)", "\n\n")
                .replace("$(br)", "\n");
        prepared = unwrapSoftBreaks(prepared);
        return prepared.replace("\n\n", "$(br)$(br)");
    }

    public static String lookupFtbRawText(String text) {
        if (text == null || text.isEmpty() || isPeekingOriginal()) return text;
        String trimmed = text.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) return text;
        String prepared = text.replace("\\n", "\n").replace("\\t", "\t");
        String translated = lookupLiteral(prepared, true);
        return translated.equals(prepared) ? text : translated;
    }

    public static List<Component> translateTexts(List<Component> lines) {
        if (lines == null || lines.isEmpty() || !shouldTranslateLiterals()) return lines;
        List<Component> out = new ArrayList<>(lines.size());
        boolean changed = false;
        for (Component line : lines) {
            Component translated = translateTextLine(line);
            changed |= (translated != line);
            out.add(translated);
        }
        return changed ? out : lines;
    }

    private static Component translateTextLine(Component line) {
        if (line == null) return null;
        if (isModNameLine(line)) return line;
        return ComponentTranslator.translateComponent(line);
    }

    public static FormattedCharSequence translateFormattedCharSequence(FormattedCharSequence text) {
        if (text == null || !shouldTranslateLiterals() || WRAPPING.get() > 0 || TextLayout.isPreserved(text)) {
            return text;
        }
        return resolveFormattedCharSequence(text, false);
    }

    public static FormattedCharSequence applyCachedFormattedCharSequence(FormattedCharSequence text) {
        if (text == null || !shouldTranslateLiterals() || TextLayout.isPreserved(text)) {
            return text;
        }
        pushNoEnqueue();
        try {
            return resolveFormattedCharSequence(text, true);
        } finally {
            popNoEnqueue();
        }
    }

    private static FormattedCharSequence resolveFormattedCharSequence(FormattedCharSequence text, boolean cachedOnly) {
        StringBuilder builder = new StringBuilder();
        Style[] firstStyle = { Style.EMPTY };
        Style[] lastStyle = { null };
        int[] styleRuns = { 0 };
        boolean[] hasPuaIcon = { false };
        boolean[] hasIconFont = { false };

        text.accept((index, current, codePoint) -> {
            Style safe = (current == null) ? Style.EMPTY : current;
            if (builder.length() == 0) {
                firstStyle[0] = safe;
                lastStyle[0] = safe;
                styleRuns[0] = 1;
            } else if (!Objects.equals(lastStyle[0], safe)) {
                lastStyle[0] = safe;
                styleRuns[0]++;
            }
            if (isIconFont(safe.getFont())) {
                hasIconFont[0] = true;
            } else if (IconPreserver.isIconGlyph(codePoint)) {
                hasPuaIcon[0] = true;
            }
            builder.appendCodePoint(codePoint);
            return true;
        });

        String original = builder.toString();
        if (original.isEmpty()) {
            return text;
        }

        if (hasIconFont[0] && styleRuns[0] <= 1) {
            return text;
        }

        if (styleRuns[0] <= 1) {
            String translated = cachedOnly ? applyCachedTranslation(original) : lookupDrawnLiteral(original);
            if (!translated.equals(original) && (!cachedOnly || !wouldOverflowLayout(original, translated))) {
                return Component.literal(translated).setStyle(readableStyle(firstStyle[0], translated)).getVisualOrderText();
            }
            if (hasPuaIcon[0] && (hasCyrillic(original) || hasThai(original) || hasCjkOrHangul(original))) {
                Style readable = readableStyle(firstStyle[0], original);
                if (!Objects.equals(readable, firstStyle[0])) {
                    return Component.literal(original).setStyle(readable).getVisualOrderText();
                }
            }
            return text;
        }

        Component asComp = TextLayout.orderedToText(text, Style.EMPTY);
        Component translatedComp = ComponentTranslator.translateComponent(asComp);
        if (translatedComp != asComp) {
            String translatedStr;
            pushSkipLiterals();
            try {
                translatedStr = translatedComp.getString();
            } finally {
                popSkipLiterals();
            }
            if (!translatedStr.equals(original) && !wouldOverflowLayout(original, translatedStr)) {
                return translatedComp.getVisualOrderText();
            }
        }
        return text;
    }

    public static FormattedText translatingVisitable(FormattedText text) {
        if (text == null || !translationActive || !AnonymousTranslatorConfig.get().translateLiterals
                || SKIP_LITERALS.get() > 0 || isPeekingOriginal() || isScreenProtectedContext()) {
            return text;
        }
        if (text instanceof Component comp) {
            if (isModNameLine(comp)) return text;
            return ComponentTranslator.translateComponent(comp);
        }
        pushSkipLiterals();
        String full;
        try {
            full = text.getString();
        } finally {
            popSkipLiterals();
        }
        if (full.length() < 2 || isModName(full) || isLikelyWrapFragment(full, false)) return text;

        lookupLiteral(full, true);
        String cached = CACHE.get(full);
        if (cached == null) {
            cached = lookupMaskedInCache(full);
        }
        if (cached == null) return text;

        final String translated = cached;
        Style[] style = { Style.EMPTY };
        pushSkipLiterals();
        try {
            text.visit((currentStyle, ignored) -> {
                style[0] = currentStyle;
                return Optional.empty();
            }, Style.EMPTY);
        } finally {
            popSkipLiterals();
        }
        final Style readable = readableStyle(style[0], translated);
        return new FormattedText() {
            @Override
            public <T> Optional<T> visit(FormattedText.ContentConsumer<T> visitor) {
                return visitor.accept(translated);
            }

            @Override
            public <T> Optional<T> visit(FormattedText.StyledContentConsumer<T> visitor, Style base) {
                return visitor.accept(readable, translated);
            }
        };
    }

    public static String cachedLiteralOrOriginal(String text) {
        if (!translationActive || text == null || visibleText(text).isEmpty() || isPeekingOriginal() || isScreenProtectedContext()) {
            return text;
        }
        String cached = CACHE.get(text);
        if (cached != null) return cached;
        String maskedHit = lookupMaskedInCache(text);
        return (maskedHit != null) ? maskedHit : text;
    }

    public static Style readableStyle(Style style, String translated) {
        if (style == null || translated == null) return style;
        if (!hasCyrillic(translated) && !hasThai(translated) && !hasCjkOrHangul(translated)) return style;
        ResourceLocation font = style.getFont();
        if (font == null || Style.DEFAULT_FONT.equals(font) || isIconFont(font)) return style;
        return style.withFont(null);
    }

    public static boolean shouldUseReadableBookFont() {
        if (!translationActive || isPeekingOriginal()) return false;
        String lang = googleLang;
        if (lang == null || lang.equalsIgnoreCase("en")) return false;
        return (lang.startsWith("th") || lang.startsWith("ja") || lang.startsWith("ko") || lang.startsWith("zh")
                || lang.startsWith("ru") || lang.startsWith("uk") || lang.startsWith("be") || lang.startsWith("bg")
                || lang.startsWith("mk") || lang.startsWith("sr") || lang.equals("kk") || lang.equals("ky")
                || lang.equals("tg") || lang.equals("mn") || lang.equals("uz"));
    }

    public static Object readableBookFontStyle(Object style) {
        if (style instanceof Style current && shouldUseReadableBookFont()) {
            ResourceLocation font = current.getFont();
            if (font != null && isIconFont(font)) return style;
            return current.withFont(null);
        }
        return style;
    }

    public static boolean isIconFont(ResourceLocation font) {
        if (font == null || Style.DEFAULT_FONT.equals(font)) return false;
        String ns = font.getNamespace();
        String path = font.getPath();
        if (path.contains("icon") || path.contains("emoji") || path.contains("symbol")
                || path.contains("glyph") || path.contains("sprite") || path.contains("badge")
                || path.contains("hud") || path.contains("armor") || path.contains("durability")
                || path.contains("rank")) {
            return true;
        }
        return "obscure_api".equals(ns) || "obscure_tooltips".equals(ns) || "inline".equals(ns)
                || "oraxen".equals(ns) || "itemsadder".equals(ns);
    }

    public static boolean shouldTranslateLiterals() {
        return (translationActive && AnonymousTranslatorConfig.get().translateLiterals
                && SKIP_LITERALS.get() == 0 && !isPeekingOriginal() && !isScreenProtectedContext());
    }

    private static void enqueue(String key, String text, boolean priority) {
        if (!translationActive || translationPaused || FAILED.contains(key)) return;
        Long retryAt = RETRY_AFTER.get(key);
        if (retryAt != null && retryAt > System.currentTimeMillis()) return;

        boolean isRawLiteral = !englishTranslations.containsKey(key) && !isMissingLangKey(key);
        if (isRawLiteral && !MultiplayerGuard.allowMultiplayerEnqueue()) {
            return;
        }

        if (!priority && QUEUE_COUNT.get() >= MAX_NORMAL_QUEUE_SIZE) {
            return;
        }
        if (!PENDING.add(key)) return;

        Job job = new Job(key, text);
        if (priority) {
            int maxPri = Math.max(128, AnonymousTranslatorConfig.get().maxPriorityQueueSize);
            while (PRIORITY_QUEUE_COUNT.get() >= maxPri) {
                Job dropped = PRIORITY_QUEUE.pollFirst();
                if (dropped == null) break;
                PRIORITY_QUEUE_COUNT.decrementAndGet();
                PENDING.remove(dropped.key);
            }
            PRIORITY_QUEUE.addLast(job);
            PRIORITY_QUEUE_COUNT.incrementAndGet();
        } else {
            QUEUE.addLast(job);
            QUEUE_COUNT.incrementAndGet();
            while (QUEUE_COUNT.get() > MAX_NORMAL_QUEUE_SIZE) {
                Job dropped = QUEUE.pollFirst();
                if (dropped == null) break;
                QUEUE_COUNT.decrementAndGet();
                PENDING.remove(dropped.key);
            }
        }
        TranslationStatusHud.setActiveQueueCount(getActiveQueueSize());
        scheduleFlush(priority);
    }

    private static void scheduleFlush(boolean priority) {
        if (!FLUSH_SCHEDULED.compareAndSet(false, true)) return;
        EXECUTOR.execute(() -> {
            try {
                if (priority) Thread.sleep(15L);
                while (translationActive && !translationPaused && (!PRIORITY_QUEUE.isEmpty() || !QUEUE.isEmpty())) {
                    if (GoogleTranslator.isBackingOff() && !AICascadeManager.hasReadyNonGoogleProvider()) {
                        TranslationStatusHud.setActiveQueueCount(getActiveQueueSize());
                        Thread.sleep(500L);
                        continue;
                    }
                    flushQueue();
                    int delay = Math.max(0, AnonymousTranslatorConfig.get().requestDelayMs);
                    if (delay > 0 && !translationPaused && (!PRIORITY_QUEUE.isEmpty() || !QUEUE.isEmpty())) {
                        Thread.sleep(delay);
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                FLUSH_SCHEDULED.set(false);
                TranslationStatusHud.setActiveQueueCount(getActiveQueueSize());
                if (translationActive && !translationPaused && (!PRIORITY_QUEUE.isEmpty() || !QUEUE.isEmpty())) {
                    scheduleFlush(!PRIORITY_QUEUE.isEmpty());
                }
            }
        });
    }

    private static void flushQueue() {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        int maxBatch = AICascadeManager.effectiveBatchSize();
        int maxConcurrentBatches = AICascadeManager.isLocalPrimary()
                ? 1
                : Math.max(1, Math.min(4, cfg.maxConcurrentRequests));

        List<List<Job>> batches = new ArrayList<>();
        while (batches.size() < maxConcurrentBatches && !PRIORITY_QUEUE.isEmpty()) {
            List<Job> batch = drainBatch(PRIORITY_QUEUE, PRIORITY_QUEUE_COUNT, maxBatch);
            if (batch.isEmpty()) break;
            batches.add(batch);
        }
        while (batches.size() < maxConcurrentBatches && !QUEUE.isEmpty()) {
            List<Job> batch = drainBatch(QUEUE, QUEUE_COUNT, maxBatch);
            if (batch.isEmpty()) break;
            batches.add(batch);
        }
        if (batches.isEmpty()) return;

        TranslationStatusHud.setActiveQueueCount(getActiveQueueSize());

        boolean any;
        if (batches.size() == 1) {
            any = translateBatch(batches.get(0));
        } else {
            List<CompletableFuture<Boolean>> futures = new ArrayList<>(batches.size());
            for (List<Job> batch : batches) {
                futures.add(CompletableFuture.supplyAsync(() -> translateBatch(batch), TRANSLATE_POOL));
            }
            any = false;
            for (CompletableFuture<Boolean> future : futures) {
                any |= Boolean.TRUE.equals(future.join());
            }
        }
        TranslationStatusHud.setActiveQueueCount(getActiveQueueSize());
        if (any) {
            clearL1Caches(false);
            LAYOUT_GENERATION.incrementAndGet();
            if (UNSAVED.get() >= 32) {
                IO_POOL.execute(TranslationManager::saveDiskCache);
            }
        }
    }

    private static List<Job> drainBatch(ConcurrentLinkedDeque<Job> queue, AtomicInteger counter, int maxBatch) {
        List<Job> batch = new ArrayList<>(maxBatch);
        int chars = 0;
        Job job;
        while (batch.size() < maxBatch && (job = queue.pollFirst()) != null) {
            counter.decrementAndGet();
            batch.add(job);
            chars += job.text.length();
            if (chars >= 1500) break;
        }
        return batch;
    }

    private static boolean translateBatch(List<Job> batch) {
        int batchEpoch = CACHE_EPOCH.get();
        String lang = googleLang;
        if (!translationActive || "en".equalsIgnoreCase(lang)) {
            for (Job job : batch) PENDING.remove(job.key);
            return false;
        }

        record JobWithCtx(Job job, String ctx) {}
        List<JobWithCtx> ordered = new ArrayList<>(batch.size());
        for (Job job : batch) {
            ordered.add(new JobWithCtx(job, TranslationContext.describe(job.key, job.text)));
        }
        if (ordered.size() > 2) {
            ordered.sort(Comparator.comparing(JobWithCtx::ctx, String.CASE_INSENSITIVE_ORDER));
        }

        List<AICascadeManager.TranslationEntry> entries = new ArrayList<>(ordered.size());
        for (JobWithCtx item : ordered) {
            entries.add(new AICascadeManager.TranslationEntry(item.ctx(), item.job().text()));
        }

        AICascadeManager.BatchResult result;
        try {
            result = AICascadeManager.translateBatchDetailed(entries, lang);
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.debug("Batch translate failed", e);
            for (JobWithCtx item : ordered) {
                markTransientFailure(item.job().key, 15_000L);
                PENDING.remove(item.job().key);
            }
            return false;
        }

        if (!isCacheContextValid(batchEpoch, lang)) {
            for (JobWithCtx item : ordered) PENDING.remove(item.job().key);
            return false;
        }

        List<String> translated = (result == null) ? null : result.translations();
        boolean[] fromAi = (result == null) ? null : result.fromAi();

        if (translated == null) {
            boolean googleBackoffOnly = GoogleTranslator.isBackingOff() && !AICascadeManager.hasReadyNonGoogleProvider();
            if (googleBackoffOnly) {
                long retryAt = System.currentTimeMillis() + Math.max(15_000L, GoogleTranslator.getBackoffRemainingMs() + 2_000L);
                for (JobWithCtx item : ordered) {
                    RETRY_AFTER.put(item.job().key, retryAt);
                    PENDING.remove(item.job().key);
                }
            } else {
                for (JobWithCtx item : ordered) {
                    markTransientFailure(item.job().key, 15_000L);
                    PENDING.remove(item.job().key);
                }
            }
            return false;
        }

        int addedCount = 0;
        int count = Math.min(ordered.size(), translated.size());
        for (int i = 0; i < count; i++) {
            Job job = ordered.get(i).job();
            String value = translated.get(i);
            boolean keepPendingForRetry = false;
            if (OVERRIDES.containsKey(job.key)) {
                RETRY_AFTER.remove(job.key);
                FAIL_COUNTS.remove(job.key);
            } else if (value == null || value.isBlank()) {
                markTransientFailure(job.key, 15_000L);
            } else if (!visibleText(value).equalsIgnoreCase(visibleText(job.text))) {
                String cleaned = ThaiPostProcessor.polish(
                        job.text,
                        PlaceholderGuard.preserveEdgeSpaces(
                                job.text,
                                DynamicNumberMasker.normalizeTokens(
                                        PlaceholderGuard.cleanup(IconPreserver.restore(job.text, value))
                                )
                        ),
                        lang
                );
                String enSource = englishTranslations.get(job.key);
                String unitSource = (enSource != null && !enSource.isBlank()) ? enSource : job.text;
                if (!DynamicNumberMasker.preservesAllTokens(job.text, cleaned)
                        || !PlaceholderGuard.preservesFormatSpecifiers(job.text, cleaned)
                        || !PlaceholderGuard.preservesTechnicalUnits(unitSource, cleaned)
                        || ThaiPostProcessor.isSuspectTranslation(job.text, cleaned, lang)
                        || hasCorruptedMarker(job.key, cleaned)) {
                    markTransientFailure(job.key, 15_000L);
                } else {
                    String tier = (fromAi != null && i < fromAi.length && fromAi[i]) ? SOURCE_AI : SOURCE_GOOGLE;
                    CACHE.put(job.key, cleaned);
                    SOURCES.put(job.key, tier);
                    recordReverseMapping(job.key, cleaned);
                    RETRY_AFTER.remove(job.key);
                    FAIL_COUNTS.remove(job.key);
                    if (FAILED.remove(job.key)) {
                        UNSAVED_SKIPPED.incrementAndGet();
                    }
                    UNSAVED.incrementAndGet();
                    addedCount++;
                }
            } else if (looksLikeTitle(job.text) && FAIL_COUNTS.getOrDefault(job.key, 0) == 0) {
                FAIL_COUNTS.put(job.key, 1);
                keepPendingForRetry = true;
                CompletableFuture.runAsync(() -> retryTitleLater(job, batchEpoch, lang), TRANSLATE_POOL);
            } else {
                markPermanentIfRepeated(job.key, 30_000L);
            }
            if (!keepPendingForRetry) {
                PENDING.remove(job.key);
            }
        }
        for (int i = count; i < ordered.size(); i++) {
            Job missingJob = ordered.get(i).job();
            PENDING.remove(missingJob.key);
            markTransientFailure(missingJob.key, 15_000L);
        }
        if (addedCount > 0) {
            BilingualSearchManager.notifyNewTranslations(addedCount);
            return true;
        }
        return false;
    }

    private static void markTransientFailure(String key, long baseDelayMs) {
        int count = FAIL_COUNTS.merge(key, 1, Integer::sum);
        long delayMs = Math.min(300_000L, baseDelayMs * (1L << Math.min(4, count - 1)));
        RETRY_AFTER.put(key, System.currentTimeMillis() + delayMs);
    }

    private static void markPermanentIfRepeated(String key, long delayMs) {
        int count = FAIL_COUNTS.merge(key, 1, Integer::sum);
        if (count >= 3) {
            if (FAILED.add(key)) {
                UNSAVED_SKIPPED.incrementAndGet();
            }
            FAIL_COUNTS.remove(key);
            RETRY_AFTER.remove(key);
        } else {
            RETRY_AFTER.put(key, System.currentTimeMillis() + delayMs * count);
        }
    }

    private static void retryTitleLater(Job job, int expectedEpoch, String expectedLang) {
        try {
            if (!isCacheContextValid(expectedEpoch, expectedLang) || OVERRIDES.containsKey(job.key)) return;
            AICascadeManager.BatchResult res = retryTitleTranslation(job.text);
            if (!isCacheContextValid(expectedEpoch, expectedLang) || OVERRIDES.containsKey(job.key)) return;
            if (res != null && res.translations() != null && !res.translations().isEmpty() && res.translations().get(0) != null) {
                String cleaned = ThaiPostProcessor.polish(
                        job.text,
                        PlaceholderGuard.preserveEdgeSpaces(
                                job.text,
                                DynamicNumberMasker.normalizeTokens(
                                        PlaceholderGuard.cleanup(IconPreserver.restore(job.text, res.translations().get(0)))
                                )
                        ),
                        expectedLang
                );
                if (!DynamicNumberMasker.preservesAllTokens(job.text, cleaned)
                        || !PlaceholderGuard.preservesFormatSpecifiers(job.text, cleaned)
                        || !PlaceholderGuard.preservesTechnicalUnits(job.text, cleaned)
                        || ThaiPostProcessor.isSuspectTranslation(job.text, cleaned, expectedLang)
                        || hasCorruptedMarker(job.key, cleaned)) {
                    markPermanentIfRepeated(job.key, 30_000L);
                    return;
                }
                String tier = (res.fromAi() != null && res.fromAi().length > 0 && res.fromAi()[0]) ? SOURCE_AI : SOURCE_GOOGLE;
                CACHE.put(job.key, cleaned);
                SOURCES.put(job.key, tier);
                recordReverseMapping(job.key, cleaned);
                RETRY_AFTER.remove(job.key);
                FAIL_COUNTS.remove(job.key);
                if (FAILED.remove(job.key)) {
                    UNSAVED_SKIPPED.incrementAndGet();
                }
                UNSAVED.incrementAndGet();
                clearL1Caches(false);
                LAYOUT_GENERATION.incrementAndGet();
                BilingualSearchManager.notifyNewTranslations(1);
            } else {
                markPermanentIfRepeated(job.key, 30_000L);
            }
        } finally {
            PENDING.remove(job.key);
        }
    }

    private static AICascadeManager.BatchResult retryTitleTranslation(String original) {
        if (original == null || original.length() > 80 || !looksLikeTitle(original)) return null;
        if (GoogleTranslator.isBackingOff() && !AICascadeManager.hasReadyNonGoogleProvider()) return null;
        AICascadeManager.BatchResult res = AICascadeManager.translateBatchDetailed(
                List.of(new AICascadeManager.TranslationEntry("title/heading", original + ".")),
                googleLang
        );
        if (res == null || res.translations() == null || res.translations().isEmpty()) return null;
        String raw = res.translations().get(0);
        if (raw == null || raw.isBlank()) return null;
        String stripped = raw.replaceAll("[.。．]+\\s*$", "").trim();
        if (stripped.isEmpty() || visibleText(stripped).equalsIgnoreCase(visibleText(original))) return null;
        return new AICascadeManager.BatchResult(List.of(stripped), res.fromAi());
    }

    static boolean hasCorruptedMarker(String key, String value) {
        if (value == null) return true;
        if (value.contains("{{AT") || value.contains("{{TC") || value.contains("⟦")) return true;
        boolean keyHasNewTag = (key != null && key.contains(NEW_SPAN_TAG_HEADER));
        boolean keyHasOldTag = (key != null && key.contains(LEGACY_SPAN_TAG_HEADER));
        return (!keyHasNewTag && value.contains(NEW_SPAN_TAG_HEADER))
                || (!keyHasOldTag && value.contains(LEGACY_SPAN_TAG_HEADER));
    }

    private static boolean looksLikeTitle(String text) {
        String visible = visibleText(text);
        if (visible.length() < 3 || visible.length() > 80) return false;
        if (NUMBERED_TITLE.matcher(visible).matches()) return true;
        int letter = firstLetter(visible);
        return (letter >= 0 && Character.isUpperCase(letter) && !visible.endsWith("."));
    }

    private static boolean looksLikeTranslatableLiteral(String text, boolean strictFragment) {
        String visible = visibleText(text);
        if (visible.isEmpty() || !containsLetter(visible)) return false;
        if (isAlreadyInTargetScript(visible)) return false;
        if (isModName(visible) || looksLikePlayerName(visible)) return false;
        if (NON_TRANSLATABLE_WORDS.contains(visible.toLowerCase(Locale.ROOT))) return false;
        if (visible.startsWith("{") || visible.startsWith("http")) return false;
        if (visible.startsWith("[") && visible.indexOf(' ') < 0) return false;
        if (SLASH_COMMAND.matcher(visible).matches()
                || SEARCH_PREFIX_TOKEN.matcher(visible).matches()
                || VERSION_TOKEN.matcher(visible).matches()
                || SERVER_LINK_OR_IP.matcher(visible).matches()) {
            return false;
        }
        if (text.contains("{{N") || text.indexOf(':') >= 0) {
            String plainKeepTokens = stripLegacyFormatting(text);
            if (!plainKeepTokens.isEmpty() && COORD_OR_HUD_METRIC.matcher(plainKeepTokens).matches()) {
                return false;
            }
        }

        boolean hasCjk = hasCjkOrHangul(visible);
        if (hasCjk) {
            return AnonymousTranslatorConfig.get().autoDetectSourceLanguage && visible.length() >= 2;
        }

        if (!AnonymousTranslatorConfig.get().autoDetectSourceLanguage) {
            int letter = firstLetter(visible);
            if (letter >= 1024 && letter <= 1279) return false;
            if (!isMostlyLatin(visible)) return false;
        }

        if (visible.indexOf(' ') < 0) {
            String lower = visible.toLowerCase(Locale.ROOT);
            if (visible.length() < 3) {
                return SHORT_UI_WORDS.contains(lower);
            }
            if (RESOURCE_ID.matcher(visible).matches()) return false;
            if (visible.indexOf('.') >= 0 && isAllLower(visible)) return false;
            if (strictFragment && isAllLower(visible) && !visible.matches(".*[.!?].*")) return false;
            return countCaseTransitions(visible) < 4;
        }

        return visible.length() >= 3;
    }

    private static String stripLegacyFormatting(String text) {
        if (text == null || text.isEmpty()) return "";
        if (text.indexOf('§') < 0 && text.indexOf('&') < 0) return text.trim();
        String stripped = FORMAT_HEX.matcher(text).replaceAll("");
        stripped = FORMAT_HTML_COLOR.matcher(stripped).replaceAll("");
        return FORMAT_CODE.matcher(stripped).replaceAll("").trim();
    }

    public static boolean isTranslatableLiteralText(String text) {
        return text != null && !isModName(text) && !isLikelyWrapFragment(text, false) && looksLikeTranslatableLiteral(text, false);
    }

    public static boolean isKeyFormat(String key) {
        return key != null && isMissingLangKey(key);
    }

    private static boolean looksLikeLangKey(String key) {
        if (key == null || key.length() < 3 || key.indexOf(' ') >= 0) {
            return false;
        }
        if (isMissingLangKey(key) || englishTranslations.containsKey(key) || VANILLA_KEYS.contains(key)) {
            return true;
        }
        int dot = key.indexOf('.');
        if (dot <= 0 || dot >= key.length() - 1) {
            return false;
        }
        boolean hasLetter = false;
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                hasLetter = true;
            } else if (c != '.' && c != '_' && c != '-' && c != ':' && (c < '0' || c > '9')) {
                return false;
            }
        }
        if (!hasLetter) {
            return false;
        }
        String lastSegment = key.substring(key.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return !NON_KEY_EXTENSIONS.contains(lastSegment);
    }

    private static boolean isModName(String text) {
        if (text == null || MOD_NAMES.isEmpty()) return false;
        String normalized = visibleText(text).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        if (normalized.isEmpty()) return false;
        if (MOD_NAMES.contains(normalized)) return true;
        String compact = normalized.replaceAll("[^a-z0-9]+", "");
        if (compact.length() >= 3 && MOD_NAMES.contains(compact)) return true;
        String withoutVersion = normalized.replaceAll("\\s*v?\\d+(?:\\.\\d+)+\\s*$", "").trim();
        return !withoutVersion.equals(normalized) && !withoutVersion.isEmpty() && MOD_NAMES.contains(withoutVersion);
    }

    private static boolean isAnyModDisplayName(String text) {
        if (text == null || MOD_DISPLAY_NAMES.isEmpty()) return false;
        String normalized = visibleText(text).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        if (normalized.isEmpty()) return false;
        if (MOD_DISPLAY_NAMES.contains(normalized)) return true;
        String compact = normalized.replaceAll("[^a-z0-9]+", "");
        return compact.length() >= 3 && MOD_DISPLAY_NAMES.contains(compact);
    }

    public static boolean isModNameLine(Component line) {
        if (line == null) return false;
        String raw = line.getString();
        if (isModName(raw)) return true;
        if (isBlueItalicModLabel(line.getStyle(), raw)) return true;
        for (Component sibling : line.getSiblings()) {
            if (isModNameLine(sibling)) return true;
        }
        return false;
    }

    private static boolean isBlueItalicModLabel(Style style, String raw) {
        if (style == null || !style.isItalic()) return false;
        String visible = visibleText(raw);
        if (visible.isEmpty() || visible.length() > 48) return false;
        TextColor color = style.getColor();
        if (color == null) return isModName(visible);
        int rgb = color.getValue() & 0xFFFFFF;
        if (rgb != 5592575) return false;
        return isModName(visible) || isAnyModDisplayName(visible);
    }

    private static boolean looksLikePlayerName(String text) {
        if (MultiplayerGuard.isOnlinePlayerName(text)) {
            return true;
        }
        if (text.length() < 3 || text.length() > 16 || text.indexOf(' ') >= 0) return false;
        boolean hasDigit = false;
        boolean hasUnderscore = false;
        int upper = 0;
        int lower = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '_') hasUnderscore = true;
            else if (c >= '0' && c <= '9') hasDigit = true;
            else if (c >= 'A' && c <= 'Z') upper++;
            else if (c >= 'a' && c <= 'z') lower++;
            else return false;
        }
        if (hasUnderscore) return true;
        if (hasDigit) {
            return !(Character.isUpperCase(text.charAt(0)) && upper == 1 && lower >= 2);
        }
        return upper >= 2 && lower >= 2 && !Character.isUpperCase(text.charAt(0));
    }

    private static boolean isLikelyWrapFragment(String text, boolean strictRawFragment) {
        if (text.isEmpty()) return true;
        int start = 0;
        int end = text.length();
        while (start < end && Character.isWhitespace(text.charAt(start))) start++;
        while (end > start && Character.isWhitespace(text.charAt(end - 1))) end--;
        if (end <= start) return true;
        if (start > 0 || end < text.length()) {
            if (end - start < 2) return true;
            return isLikelyWrapFragment(text.substring(start, end), strictRawFragment);
        }
        char first = text.charAt(0);
        char last = text.charAt(text.length() - 1);
        if (last == '-' && text.length() > 1 && Character.isLetter(text.charAt(text.length() - 2))) return true;
        if (first == '-' && text.length() > 1 && Character.isLetter(text.charAt(1))) return true;

        String visible = visibleText(text).trim();
        if (visible.isEmpty()) return true;
        int letter = firstLetter(visible);
        if (letter < 0) return true;

        if (strictRawFragment) {
            if (NUMBERED_TITLE.matcher(visible).matches() || visible.length() >= 48 || hasCjkOrHangul(visible)) {
                return false;
            }
            return Character.isLowerCase(letter);
        }
        return false;
    }

    static String visibleText(String text) {
        if (text == null || text.isEmpty()) return "";
        boolean needsRegex = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' || c == '&' || c == '*' || c == '_' || c == '`' || c == '~' || c == '{') {
                needsRegex = true;
                break;
            }
        }
        if (!needsRegex) {
            return text.trim();
        }
        String stripped = FORMAT_HEX.matcher(text).replaceAll("");
        stripped = FORMAT_HTML_COLOR.matcher(stripped).replaceAll("");
        stripped = FORMAT_CODE.matcher(stripped).replaceAll("");
        stripped = MARKDOWN.matcher(stripped).replaceAll("");
        stripped = MASKED_TOKEN.matcher(stripped).replaceAll("");
        return stripped.trim();
    }

    private static int firstLetter(String text) {
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (Character.isLetter(cp) && !IconPreserver.isIconGlyph(cp)) return cp;
            i += Character.charCount(cp);
        }
        return -1;
    }

    private static String stripIconGlyphs(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (!IconPreserver.isIconGlyph(cp)) out.appendCodePoint(cp);
            i += Character.charCount(cp);
        }
        return visibleText(out.toString());
    }

    private static boolean isMostlyLatin(String text) {
        int letters = 0;
        int latin = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (IconPreserver.isIconGlyph(cp) || !Character.isLetter(cp)) continue;
            letters++;
            if (cp <= 591) latin++;
        }
        return letters > 0 && latin * 2 >= letters;
    }

    private static int countCaseTransitions(String text) {
        int transitions = 0;
        boolean wasUpper = false;
        for (int i = 0; i < text.length(); i++) {
            boolean upper = Character.isUpperCase(text.charAt(i));
            if (i > 0 && upper && !wasUpper) transitions++;
            wasUpper = upper;
        }
        return transitions;
    }

    private static boolean needsTranslation(String key, String originalText) {
        if (!AnonymousTranslatorConfig.get().translateVanilla && VANILLA_KEYS.contains(key)) return false;
        if (!containsLetter(originalText) || isAlreadyInTargetScript(originalText)) return false;
        String plainNoPlaceholders = visibleText(LANG_PLACEHOLDERS.matcher(originalText).replaceAll(" "));
        String strippedIcons = stripIconGlyphs(plainNoPlaceholders);
        if (!hasTranslatableLangWord(strippedIcons)) return false;
        if (!AnonymousTranslatorConfig.get().autoDetectSourceLanguage) {
            if (!isMostlyLatin(strippedIcons)) return false;
            int letter = firstLetter(strippedIcons);
            if (letter >= 1024 && letter <= 1279) return false;
        }
        if (detectedMinecraftLang != null
                && (detectedMinecraftLang.startsWith("en_") || !detectedMinecraftLang.equalsIgnoreCase(minecraftLang))
                && !"en".equalsIgnoreCase(googleLang)) {
            return true;
        }
        String english = englishTranslations.get(key);
        return english == null || originalText.equals(english);
    }

    private static boolean hasTranslatableLangWord(String text) {
        if (text == null || text.isBlank()) return false;
        if (hasCjkOrHangul(text)) return true;
        int run = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (Character.isLetter(cp) && !IconPreserver.isIconGlyph(cp)) {
                run++;
                if (run >= 2) return true;
            } else {
                run = 0;
            }
            i += Character.charCount(cp);
        }
        return false;
    }

    private static boolean isMissingLangKey(String key) {
        if (key == null || key.length() < 7) return false;
        int firstDot = key.indexOf('.');
        int lastDot = key.lastIndexOf('.');
        if (firstDot <= 0 || lastDot == key.length() - 1 || firstDot == lastDot) return false;
        boolean hasLetter = false;
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                hasLetter = true;
            } else if (c != '.' && c != '_' && c != '-' && (c < '0' || c > '9')) {
                return false;
            }
        }
        if (!hasLetter) return false;

        String[] parts = key.split("\\.", -1);
        if (parts.length < 3) return false;
        for (String p : parts) {
            if (p.isEmpty()) return false;
        }

        String rootLower = parts[0].toLowerCase(Locale.ROOT);
        String leafLower = parts[parts.length - 1].toLowerCase(Locale.ROOT);

        if (NON_KEY_EXTENSIONS.contains(leafLower)
                || NON_KEY_HOST_ROOTS.contains(rootLower)
                || leafLower.matches("\\d+")) {
            return false;
        }
        if (rootLower.matches("v?\\d+")) {
            return false;
        }
        if (KNOWN_KEY_ROOTS.contains(rootLower) || MOD_IDS.contains(rootLower)) {
            return true;
        }
        return (parts.length >= 2 && MOD_IDS.contains(parts[1].toLowerCase(Locale.ROOT)))
                || ((leafLower.contains("_") || leafLower.contains("-")) && !leafLower.matches(".*_\\d+$"));
    }

    private static String humanizeLangKey(String key) {
        int lastDot = key.lastIndexOf('.');
        String leaf = (lastDot >= 0) ? key.substring(lastDot + 1) : key;
        String[] parts = leaf.split("[_-]");
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) {
                if (builder.length() > 0) builder.append(' ');
                builder.append(Character.toUpperCase(part.charAt(0)));
                if (part.length() > 1) builder.append(part.substring(1));
            }
        }
        return builder.toString();
    }

    public static boolean isAlreadyInTargetScript(String text) {
        String lang = googleLang;
        if (lang == null || text == null || text.isEmpty()) return false;

        String lower = lang.toLowerCase(Locale.ROOT);
        if (lower.startsWith("th")) return hasThai(text);
        if (lower.startsWith("ko")) return hasHangul(text);
        if (lower.startsWith("ja")) return hasKana(text);
        if (lower.startsWith("zh")) return hasHan(text);
        if (lower.startsWith("vi")) return hasVietnamese(text);
        if (lower.startsWith("ru") || lower.startsWith("uk") || lower.startsWith("be")
                || lower.startsWith("bg") || lower.startsWith("mk") || lower.startsWith("sr")) {
            return hasCyrillic(text);
        }
        return false;
    }

    public static boolean isKnownTranslatedOutput(String text) {
        if (text == null || text.isBlank()) return false;
        return REVERSE_CACHE.containsKey(text) || lookupEnglishForTranslated(text) != null;
    }

    private static boolean hasVietnamese(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= '\u1EA0' && c <= '\u1EF9')
                    || c == '\u0102' || c == '\u0103'
                    || c == '\u0110' || c == '\u0111'
                    || c == '\u01A0' || c == '\u01A1'
                    || c == '\u01AF' || c == '\u01B0') {
                return true;
            }
        }
        return false;
    }

    private static boolean hasCyrillic(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u0400' && c <= '\u04FF') return true;
        }
        return false;
    }

    private static boolean hasThai(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u0E00' && c <= '\u0E7F') return true;
        }
        return false;
    }

    private static boolean hasHan(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= '\u4E00' && c <= '\u9FFF') || (c >= '\u3400' && c <= '\u4DBF')) return true;
        }
        return false;
    }

    private static boolean hasKana(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u3040' && c <= '\u30FF') return true;
        }
        return false;
    }

    private static boolean hasHangul(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= '\uAC00' && c <= '\uD7AF') || (c >= '\u1100' && c <= '\u11FF')) return true;
        }
        return false;
    }

    private static boolean hasCjkOrHangul(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= '\u4E00' && c <= '\u9FFF')
                    || (c >= '\u3400' && c <= '\u4DBF')
                    || (c >= '\u3040' && c <= '\u30FF')
                    || (c >= '\uAC00' && c <= '\uD7AF')) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAllLower(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c) && !Character.isLowerCase(c)) return false;
        }
        return true;
    }

    private static boolean containsLetter(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c)) return true;
        }
        return false;
    }

    static String toGoogleLanguage(String minecraftCode) {
        if (minecraftCode == null || minecraftCode.isBlank()) return "en";
        String lower = minecraftCode.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        return switch (lower) {
            case "zh_tw", "zh_hk" -> "zh-TW";
            case "zh_cn" -> "zh-CN";
            case "pt_br" -> "pt-BR";
            case "pt_pt" -> "pt-PT";
            default -> {
                int underscore = lower.indexOf('_');
                yield (underscore > 0) ? lower.substring(0, underscore) : lower;
            }
        };
    }

    private static Path cacheFile(String lang) {
        return ForgePlatform.modConfigDir().resolve("cache_" + lang + ".json");
    }

    private static Path overridesFile(String lang) {
        return ForgePlatform.modConfigDir().resolve("overrides_" + lang + ".json");
    }

    private static Path sourcesFile(String lang) {
        return ForgePlatform.modConfigDir().resolve("sources_" + lang + ".json");
    }

    private static Path skippedFile(String lang) {
        return ForgePlatform.modConfigDir().resolve("skipped_" + lang + ".json");
    }

    private static void loadDiskCache(String lang) {
        Path path = cacheFile(lang);
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                Map<String, String> loaded = GSON.fromJson(reader, CACHE_TYPE);
                if (loaded != null) {
                    loaded.forEach((key, value) -> {
                        if (key == null || value == null || key.isBlank() || value.isBlank()) return;
                        String original = key.startsWith("lit:") ? key.substring(4) : key;
                        boolean isLangKey = looksLikeLangKey(original);
                        if (!isLangKey && isLikelyWrapFragment(original, false)) return;

                        String cleanVal = value;
                        if (original.contains(LEGACY_SPAN_TAG_PREFIX)) {
                            original = original.replace(LEGACY_SPAN_TAG_PREFIX, NEW_SPAN_TAG_PREFIX);
                        }
                        if (cleanVal.contains(LEGACY_SPAN_TAG_PREFIX)) {
                            cleanVal = cleanVal.replace(LEGACY_SPAN_TAG_PREFIX, NEW_SPAN_TAG_PREFIX);
                        }
                        if ((!isLangKey && isModName(original)) || hasCorruptedMarker(original, cleanVal)) return;
                        if (!DynamicNumberMasker.preservesAllTokens(original, cleanVal)
                                || !PlaceholderGuard.preservesFormatSpecifiers(original, cleanVal)) {
                            return;
                        }
                        if (!isLangKey && !PlaceholderGuard.preservesTechnicalUnits(original, cleanVal)) {
                            return;
                        }
                        String restored = PlaceholderGuard.decodeHtmlEntities(IconPreserver.restore(original, cleanVal));
                        CACHE.put(original, restored);
                        recordReverseMapping(original, restored);
                    });
                }
            } catch (Exception e) {
                AnonymousTranslator.LOGGER.warn("Failed to load translation cache (backing up corrupt file)", e);
                backupCorruptFile(path);
            }
        }

        Path srcPath = sourcesFile(lang);
        if (Files.exists(srcPath)) {
            try (Reader reader = Files.newBufferedReader(srcPath, StandardCharsets.UTF_8)) {
                Map<String, String> loadedSources = GSON.fromJson(reader, CACHE_TYPE);
                if (loadedSources != null) {
                    loadedSources.forEach((key, tier) -> {
                        if (key == null || tier == null) return;
                        String normKey = key.startsWith("lit:") ? key.substring(4) : key;
                        if (normKey.contains(LEGACY_SPAN_TAG_PREFIX)) {
                            normKey = normKey.replace(LEGACY_SPAN_TAG_PREFIX, NEW_SPAN_TAG_PREFIX);
                        }
                        if (CACHE.containsKey(normKey)) {
                            SOURCES.put(normKey, normalizeSourceTier(tier));
                        }
                    });
                }
            } catch (Exception e) {
                AnonymousTranslator.LOGGER.warn("Failed to load sources metadata", e);
            }
        }

        Path ovPath = overridesFile(lang);
        if (Files.exists(ovPath)) {
            try (Reader reader = Files.newBufferedReader(ovPath, StandardCharsets.UTF_8)) {
                Map<String, String> loadedOverrides = GSON.fromJson(reader, CACHE_TYPE);
                if (loadedOverrides != null) {
                    loadedOverrides.forEach((key, value) -> {
                        if (key == null || value == null || key.isBlank() || value.isBlank()) return;
                        if (hasCorruptedMarker(key, value)
                                || !DynamicNumberMasker.preservesAllTokens(key, value)
                                || !PlaceholderGuard.preservesFormatSpecifiers(key, value)) {
                            return;
                        }
                        OVERRIDES.put(key, value);
                        CACHE.put(key, value);
                        SOURCES.put(key, SOURCE_MANUAL);
                        recordReverseMapping(key, value);
                    });
                }
            } catch (Exception e) {
                AnonymousTranslator.LOGGER.warn("Failed to load overrides file (backing up corrupt file)", e);
                backupCorruptFile(ovPath);
            }
        }

        Path skipPath = skippedFile(lang);
        if (Files.exists(skipPath)) {
            try (Reader reader = Files.newBufferedReader(skipPath, StandardCharsets.UTF_8)) {
                List<String> loadedSkipped = GSON.fromJson(reader, SKIPPED_TYPE);
                if (loadedSkipped != null) {
                    for (String k : loadedSkipped) {
                        if (k != null && !k.isBlank() && !CACHE.containsKey(k) && !OVERRIDES.containsKey(k)) {
                            FAILED.add(k);
                        }
                    }
                }
            } catch (Exception e) {
                AnonymousTranslator.LOGGER.warn("Failed to load skipped keys cache", e);
            }
        }

        AnonymousTranslator.LOGGER.info("[{}] Loaded {} cached translations ({} overrides, {} skipped) for {}",
                AnonymousTranslator.DISPLAY_NAME, CACHE.size(), OVERRIDES.size(), FAILED.size(), lang);
    }

    private static String normalizeSourceTier(String tier) {
        if (SOURCE_MANUAL.equalsIgnoreCase(tier)) return SOURCE_MANUAL;
        if (SOURCE_AI.equalsIgnoreCase(tier)) return SOURCE_AI;
        return SOURCE_GOOGLE;
    }

    private static void backupCorruptFile(Path path) {
        try {
            Path backup = path.resolveSibling(path.getFileName().toString() + ".corrupt.bak");
            Files.copy(path, backup, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {}
    }

    public static void saveDiskCache() {
        if ("en_us".equalsIgnoreCase(minecraftLang) || "en".equalsIgnoreCase(googleLang)) return;
        if (UNSAVED.get() <= 0 && UNSAVED_OVERRIDES.get() <= 0 && UNSAVED_SKIPPED.get() <= 0) return;
        saveDiskCacheFor(minecraftLang);
    }

    public static void saveDiskCacheAsync() {
        IO_POOL.execute(TranslationManager::saveDiskCache);
    }

    public static void saveDiskCacheFor(String targetLang) {
        if (targetLang == null || targetLang.isBlank() || "en_us".equalsIgnoreCase(targetLang)) return;
        String cleanLang = targetLang.toLowerCase(Locale.ROOT);
        synchronized (SAVE_LOCK) {
            writeJsonAtomic(cacheFile(cleanLang), new HashMap<>(CACHE));
            writeJsonAtomic(sourcesFile(cleanLang), new HashMap<>(SOURCES));
            if (UNSAVED_OVERRIDES.get() > 0 || Files.exists(overridesFile(cleanLang)) || !OVERRIDES.isEmpty()) {
                writeJsonAtomic(overridesFile(cleanLang), new HashMap<>(OVERRIDES));
                UNSAVED_OVERRIDES.set(0);
            }
            if (UNSAVED_SKIPPED.get() > 0 || Files.exists(skippedFile(cleanLang)) || !FAILED.isEmpty()) {
                writeJsonAtomic(skippedFile(cleanLang), new ArrayList<>(FAILED));
                UNSAVED_SKIPPED.set(0);
            }
            UNSAVED.set(0);
            lastAutoSaveMs = System.currentTimeMillis();
        }
    }

    private static void writeJsonAtomic(Path path, Object snapshot) {
        Path tmp = path.resolveSibling(path.getFileName().toString() + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(snapshot, writer);
            }
            try {
                Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            AnonymousTranslator.LOGGER.warn("Failed to save {}", path.getFileName(), e);
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {}
        }
    }

    public static void debugQueueSummary() {
        Minecraft mc = Minecraft.getInstance();
        int pri = PRIORITY_QUEUE_COUNT.get();
        int norm = QUEUE_COUNT.get();
        int pend = PENDING.size();
        int skip = FAILED.size();

        List<String> samples = new ArrayList<>();
        for (Job job : PRIORITY_QUEUE) {
            if (samples.size() >= 10) break;
            samples.add(formatSampleJob("PRI", job));
        }
        for (Job job : QUEUE) {
            if (samples.size() >= 15) break;
            samples.add(formatSampleJob("NORM", job));
        }

        AnonymousTranslator.LOGGER.info(
                "[{}] Queue Debug -> priority={}, normal={}, pending={}, skipped={}, cache={}",
                AnonymousTranslator.DISPLAY_NAME, pri, norm, pend, skip, CACHE.size()
        );
        for (String line : samples) {
            AnonymousTranslator.LOGGER.info("[{}]   {}", AnonymousTranslator.DISPLAY_NAME, line);
        }

        if (mc != null && mc.player != null) {
            mc.player.sendSystemMessage(TextLayout.preservedLiteral(
                    "§6[AnonymousTranslator] 🔍 Queue Debug: §ePriority=" + pri
                            + " §7| §bNormal=" + norm
                            + " §7| §fPending=" + pend
                            + " §7| §8Skipped=" + skip
                            + " §7| §aCache=" + CACHE.size()
            ));
            if (samples.isEmpty()) {
                mc.player.sendSystemMessage(TextLayout.preservedLiteral("§7  (ไม่มีรายการค้างอยู่ในคิวขณะนี้)"));
            } else {
                for (String s : samples) {
                    mc.player.sendSystemMessage(TextLayout.preservedLiteral("  §7• §f" + s));
                }
            }
        }
    }

    private static String formatSampleJob(String kind, Job job) {
        String key = job.key();
        String txt = job.text().replace("\n", " ");
        if (key.equals(txt)) {
            return "[" + kind + " LIT] " + (txt.length() > 56 ? txt.substring(0, 56) + "..." : txt);
        }
        String shortKey = key.length() > 36 ? key.substring(0, 36) + "..." : key;
        String shortTxt = txt.length() > 36 ? txt.substring(0, 36) + "..." : txt;
        return "[" + kind + " KEY] " + shortKey + " => \"" + shortTxt + "\"";
    }

    public static void repairCacheWithFeedback() {
        Minecraft mc = Minecraft.getInstance();
        if (PrefetchManager.isRunning() || CacheUpgradeManager.isRunning()) {
            if (mc != null && mc.player != null) {
                mc.player.sendSystemMessage(TextLayout.preservedLiteral(
                        "§e[AnonymousTranslator] กรุณารอให้ Prefetch / Upgrade AI ทำงานเสร็จ หรือสั่งยกเลิกก่อนซ่อมแซมแคชครับ"
                ));
            }
            return;
        }

        int startEpoch = CACHE_EPOCH.get();
        String startLang = minecraftLang;
        EXECUTOR.execute(() -> {
            if (PrefetchManager.isRunning() || CacheUpgradeManager.isRunning()
                    || CACHE_EPOCH.get() != startEpoch || !Objects.equals(minecraftLang, startLang)) {
                return;
            }
            int fixedEntities = 0;
            int removedBad = 0;
            String lang = googleLang;

            Iterator<Map.Entry<String, String>> it = CACHE.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, String> entry = it.next();
                String key = entry.getKey();
                String val = entry.getValue();

                if (key == null || val == null || key.isBlank() || val.isBlank()) {
                    it.remove();
                    if (key != null) SOURCES.remove(key);
                    removedBad++;
                    continue;
                }

                String en = englishTranslations.get(key);
                String specSource = (en != null && !en.isBlank()) ? en : key;
                boolean isLangKey = looksLikeLangKey(key);

                if (hasCorruptedMarker(key, val)
                        || isKeyExcluded(key)
                        || !DynamicNumberMasker.preservesAllTokens(key, val)
                        || !PlaceholderGuard.preservesFormatSpecifiers(specSource, val)
                        || (!isLangKey && isModName(key))) {
                    it.remove();
                    SOURCES.remove(key);
                    removedBad++;
                    continue;
                }

                if (OVERRIDES.containsKey(key)) {
                    SOURCES.put(key, SOURCE_MANUAL);
                    continue;
                }

                if (en != null && !en.isBlank()) {
                    String strippedEn = stripIconGlyphs(visibleText(LANG_PLACEHOLDERS.matcher(en).replaceAll(" ")));
                    if (!hasTranslatableLangWord(strippedEn)
                            || IconPreserver.countIconGlyphs(val) < IconPreserver.countIconGlyphs(en)
                            || !PlaceholderGuard.preservesTechnicalUnits(en, val)) {
                        it.remove();
                        SOURCES.remove(key);
                        removedBad++;
                        continue;
                    }
                } else if (!isLangKey && !PlaceholderGuard.preservesTechnicalUnits(key, val)) {
                    it.remove();
                    SOURCES.remove(key);
                    removedBad++;
                    continue;
                }

                String compareSource = (en != null && !en.isBlank())
                        ? en
                        : (isMissingLangKey(key) ? humanizeLangKey(key) : key);
                String cleaned = ThaiPostProcessor.polish(
                        compareSource,
                        PlaceholderGuard.preserveEdgeSpaces(compareSource, PlaceholderGuard.cleanup(val)),
                        lang
                );
                if (cleaned.isBlank()
                        || visibleText(cleaned).equalsIgnoreCase(visibleText(compareSource))
                        || ThaiPostProcessor.isSuspectTranslation(compareSource, cleaned, lang)) {
                    it.remove();
                    SOURCES.remove(key);
                    removedBad++;
                    continue;
                }
                if (!cleaned.equals(val)) {
                    entry.setValue(cleaned);
                    fixedEntities++;
                }
            }

            OVERRIDES.forEach((k, v) -> {
                if (k == null || v == null) return;
                String ovEn = englishTranslations.get(k);
                String ovSpecSource = (ovEn != null && !ovEn.isBlank()) ? ovEn : k;
                if (!isKeyExcluded(k)
                        && !hasCorruptedMarker(k, v)
                        && DynamicNumberMasker.preservesAllTokens(k, v)
                        && PlaceholderGuard.preservesFormatSpecifiers(ovSpecSource, v)) {
                    CACHE.put(k, v);
                    SOURCES.put(k, SOURCE_MANUAL);
                }
            });

            SOURCES.keySet().removeIf(k -> !CACHE.containsKey(k));
            REVERSE_CACHE.clear();
            REVERSE_TEMPLATE_CACHE.clear();
            FAILED.clear();
            FAIL_COUNTS.clear();
            RETRY_AFTER.clear();
            UNSAVED_SKIPPED.incrementAndGet();
            clearL1Caches(true);
            ComponentTranslator.clearMultiSpanCache();
            TextLayout.clearWrapCache();
            CACHE.forEach(TranslationManager::recordReverseMapping);
            saveDiskCacheFor(startLang);
            LAYOUT_GENERATION.incrementAndGet();

            int finalFixed = fixedEntities;
            int finalRemoved = removedBad;
            if (mc != null) {
                mc.execute(() -> {
                    if (mc.player != null) {
                        mc.player.sendSystemMessage(TextLayout.preservedLiteral(
                                "§a[AnonymousTranslator] 🛠 ซ่อมแซมแคชเสร็จสิ้น: แก้ไขข้อความ §e" + finalFixed
                                        + " §aรายการ, ล้างแคชเสีย/ซ้ำ §c" + finalRemoved
                                        + " §aรายการ (คงเหลือ §b" + CACHE.size() + " §aคำแปล, ป้องกันคำแก้เอง " + OVERRIDES.size() + " รายการ)"
                        ));
                    }
                });
            }
        });
    }

    public static void shutdown() {
        saveDiskCache();
        EXECUTOR.shutdown();
        TRANSLATE_POOL.shutdown();
        IO_POOL.shutdown();
        try {
            if (!EXECUTOR.awaitTermination(3L, TimeUnit.SECONDS)) EXECUTOR.shutdownNow();
            if (!TRANSLATE_POOL.awaitTermination(3L, TimeUnit.SECONDS)) TRANSLATE_POOL.shutdownNow();
            if (!IO_POOL.awaitTermination(3L, TimeUnit.SECONDS)) IO_POOL.shutdownNow();
        } catch (InterruptedException e) {
            EXECUTOR.shutdownNow();
            TRANSLATE_POOL.shutdownNow();
            IO_POOL.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private static void recordReverseMapping(String key, String translated) {
        if (key == null || translated == null || translated.isBlank()) return;
        String english = englishTranslations.get(key);
        String source;
        if (english != null && !english.isBlank()) {
            source = english;
        } else if (isMissingLangKey(key)) {
            source = humanizeLangKey(key);
        } else {
            source = looksLikeLangKey(key) ? null : key;
        }
        if (source == null) return;

        String cleanSource = ComponentTranslator.stripSpanTags(source);
        String cleanTranslated = ComponentTranslator.stripSpanTags(translated);
        if (cleanSource == null || cleanSource.isBlank()
                || cleanTranslated == null || cleanTranslated.isBlank()
                || cleanSource.equalsIgnoreCase(cleanTranslated)) {
            return;
        }

        if (key.contains("{{N") || key.contains("{{R") || cleanTranslated.contains("{{N") || cleanTranslated.contains("{{R")) {
            if (DynamicNumberMasker.preservesAllTokens(cleanSource, cleanTranslated)) {
                REVERSE_TEMPLATE_CACHE.put(cleanTranslated, cleanSource);
                String norm = visibleText(cleanTranslated).toLowerCase(Locale.ROOT);
                if (!norm.isBlank()) {
                    REVERSE_TEMPLATE_CACHE.put(norm, cleanSource);
                }
            }
            return;
        }

        REVERSE_CACHE.put(cleanTranslated, cleanSource);
        String norm = visibleText(cleanTranslated).toLowerCase(Locale.ROOT);
        if (!norm.isBlank()) {
            REVERSE_CACHE.put(norm, cleanSource);
        }
    }

    public static List<CacheBrowserEntry> snapshotBrowserEntries() {
        List<CacheBrowserEntry> entries = new ArrayList<>(CACHE.size());
        for (Map.Entry<String, String> kv : CACHE.entrySet()) {
            String key = kv.getKey();
            String val = kv.getValue();
            if (key == null || val == null) continue;
            String en = englishTranslations.get(key);
            String origDisplay = (en != null && !en.isBlank())
                    ? en
                    : (isMissingLangKey(key) ? humanizeLangKey(key) : key);
            entries.add(new CacheBrowserEntry(key, origDisplay, val, getSourceTier(key)));
        }
        return entries;
    }

    public static int countBatchReplaceMatches(String find, boolean includeManual) {
        if (find == null || find.isEmpty()) return 0;
        int count = 0;
        for (Map.Entry<String, String> kv : CACHE.entrySet()) {
            String key = kv.getKey();
            String val = kv.getValue();
            if (key == null || val == null) continue;
            if (!includeManual && OVERRIDES.containsKey(key)) continue;
            if (val.contains(find)) {
                count++;
            }
        }
        return count;
    }

    public static int batchReplace(String find, String replace, boolean includeManual, boolean markAsOverride) {
        if (find == null || find.isEmpty() || replace == null || find.equals(replace)) {
            return 0;
        }
        int changed = 0;
        for (Map.Entry<String, String> kv : new ArrayList<>(CACHE.entrySet())) {
            String key = kv.getKey();
            String val = kv.getValue();
            if (key == null || val == null) continue;
            boolean alreadyManual = OVERRIDES.containsKey(key);
            if (!includeManual && alreadyManual) continue;
            if (!val.contains(find)) continue;

            String en = englishTranslations.get(key);
            String specSource = (en != null && !en.isBlank()) ? en : key;
            String updated = val.replace(find, replace);
            if (updated.isBlank() || updated.equals(val)) continue;
            if (hasCorruptedMarker(key, updated)
                    || !DynamicNumberMasker.preservesAllTokens(key, updated)
                    || !PlaceholderGuard.preservesFormatSpecifiers(specSource, updated)) {
                continue;
            }

            if (markAsOverride || alreadyManual) {
                putManualOverride(key, updated);
            } else {
                String tier = SOURCES.getOrDefault(key, SOURCE_GOOGLE);
                putCacheWithSource(key, updated, tier);
            }
            changed++;
        }

        if (changed > 0) {
            clearL1Caches(true);
            ComponentTranslator.clearMultiSpanCache();
            TextLayout.clearWrapCache();
            LAYOUT_GENERATION.incrementAndGet();
            saveDiskCacheAsync();
            BilingualSearchManager.requestDelayedSync(false);
        }
        return changed;
    }

    public static Map<String, String> getCacheSnapshot() {
        return new HashMap<>(CACHE);
    }

    public static Map<String, String> getOverridesSnapshot() {
        return new HashMap<>(OVERRIDES);
    }

    public static Map<String, String> getSourcesSnapshot() {
        return new HashMap<>(SOURCES);
    }

    public static boolean hasCached(String key) {
        return CACHE.containsKey(key);
    }

    public static boolean isManualOverride(String key) {
        return key != null && OVERRIDES.containsKey(key);
    }

    public static String getSourceTier(String key) {
        if (key == null) return SOURCE_GOOGLE;
        if (OVERRIDES.containsKey(key)) return SOURCE_MANUAL;
        return SOURCES.getOrDefault(key, SOURCE_GOOGLE);
    }

    public static TierStats getTierStats() {
        int total = CACHE.size();
        int manual = 0;
        int ai = 0;
        int google = 0;
        for (String key : CACHE.keySet()) {
            if (OVERRIDES.containsKey(key)) {
                manual++;
            } else {
                String tier = SOURCES.getOrDefault(key, SOURCE_GOOGLE);
                if (SOURCE_AI.equals(tier)) {
                    ai++;
                } else if (SOURCE_MANUAL.equals(tier)) {
                    manual++;
                } else {
                    google++;
                }
            }
        }
        return new TierStats(total, manual, ai, google);
    }

    public static List<UpgradeCandidate> collectUpgradeCandidates() {
        List<UpgradeCandidate> list = new ArrayList<>();
        for (Map.Entry<String, String> entry : CACHE.entrySet()) {
            String key = entry.getKey();
            if (key == null || key.isBlank() || OVERRIDES.containsKey(key)) continue;
            String tier = SOURCES.getOrDefault(key, SOURCE_GOOGLE);
            if (SOURCE_AI.equals(tier) || SOURCE_MANUAL.equals(tier)) continue;
            if (isKeyExcluded(key)) continue;

            String sourceText = resolveUpgradeSourceText(key);
            if (sourceText != null && !sourceText.isBlank()) {
                list.add(new UpgradeCandidate(key, sourceText, TranslationContext.describe(key, sourceText)));
            }
        }
        return list;
    }

    private static String resolveUpgradeSourceText(String key) {
        String en = englishTranslations.get(key);
        if (en != null && !en.isBlank()) {
            return needsTranslation(key, en) ? en : null;
        }
        if (isMissingLangKey(key)) {
            String humanized = humanizeLangKey(key);
            return needsTranslation(key, humanized) ? humanized : null;
        }
        if (isKeyFormat(key)
                || key.contains("{{AT")
                || key.contains("{{TC")
                || key.contains(NEW_SPAN_TAG_HEADER)
                || key.contains(LEGACY_SPAN_TAG_HEADER)) {
            return null;
        }
        if (isModName(key) || isLikelyWrapFragment(key, false) || !looksLikeTranslatableLiteral(key, false)) {
            return null;
        }
        return key;
    }

    public static String getCachedValue(String key) {
        return (key == null) ? null : CACHE.get(key);
    }

    public static String getEnglishTranslation(String key) {
        return (key == null) ? null : englishTranslations.get(key);
    }

    public static String lookupEnglishForTranslated(String text) {
        if (text == null || text.isBlank()) return null;
        String direct = REVERSE_CACHE.get(text);
        if (direct != null) return direct;
        String norm = visibleText(text).toLowerCase(Locale.ROOT);
        if (!norm.isBlank()) {
            String hit = REVERSE_CACHE.get(norm);
            if (hit != null) return hit;
        }
        if (AnonymousTranslatorConfig.get().maskDynamicNumbers) {
            DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(text);
            if (masked.hasNumbers()) {
                String enTemplate = REVERSE_TEMPLATE_CACHE.get(masked.template());
                if (enTemplate == null) {
                    String normTpl = visibleText(masked.template()).toLowerCase(Locale.ROOT);
                    if (!normTpl.isBlank()) enTemplate = REVERSE_TEMPLATE_CACHE.get(normTpl);
                }
                if (enTemplate != null) {
                    return DynamicNumberMasker.unmask(enTemplate, masked);
                }
            }
        }
        return null;
    }

    public static void putCache(String key, String val) {
        putCacheWithSource(key, val, SOURCE_GOOGLE);
    }

    public static void putCacheWithSource(String key, String val, String sourceTier) {
        if (key == null || val == null) return;
        if (OVERRIDES.containsKey(key) && !SOURCE_MANUAL.equals(sourceTier)) {
            return;
        }
        CACHE.put(key, val);
        SOURCES.put(key, normalizeSourceTier(sourceTier));
        if (FAILED.remove(key)) {
            UNSAVED_SKIPPED.incrementAndGet();
        }
        FAIL_COUNTS.remove(key);
        RETRY_AFTER.remove(key);
        clearL1Caches(false);
        recordReverseMapping(key, val);
        UNSAVED.incrementAndGet();
    }

    public static void putManualOverride(String key, String val) {
        if (key == null || val == null) return;
        OVERRIDES.put(key, val);
        CACHE.put(key, val);
        SOURCES.put(key, SOURCE_MANUAL);
        if (FAILED.remove(key)) {
            UNSAVED_SKIPPED.incrementAndGet();
        }
        FAIL_COUNTS.remove(key);
        RETRY_AFTER.remove(key);
        clearL1Caches(true);
        recordReverseMapping(key, val);
        UNSAVED.incrementAndGet();
        UNSAVED_OVERRIDES.incrementAndGet();
        ComponentTranslator.clearMultiSpanCache();
        TextLayout.clearWrapCache();
    }

    public static void removeOverrideAndCache(String key) {
        if (key == null) return;
        if (OVERRIDES.remove(key) != null) {
            UNSAVED_OVERRIDES.incrementAndGet();
        }
        removeCache(key);
    }

    public static void removeCache(String key) {
        if (key == null) return;
        if (FAILED.remove(key)) {
            UNSAVED_SKIPPED.incrementAndGet();
        }
        FAIL_COUNTS.remove(key);
        RETRY_AFTER.remove(key);
        SOURCES.remove(key);
        String removed = CACHE.remove(key);
        if (removed != null) {
            String cleanRemoved = ComponentTranslator.stripSpanTags(removed);
            REVERSE_CACHE.remove(removed);
            REVERSE_TEMPLATE_CACHE.remove(removed);
            if (cleanRemoved != null && !cleanRemoved.equals(removed)) {
                REVERSE_CACHE.remove(cleanRemoved);
                REVERSE_TEMPLATE_CACHE.remove(cleanRemoved);
            }
            String normTarget = (cleanRemoved != null) ? cleanRemoved : removed;
            String norm = visibleText(normTarget).toLowerCase(Locale.ROOT);
            if (!norm.isBlank()) {
                REVERSE_CACHE.remove(norm);
                REVERSE_TEMPLATE_CACHE.remove(norm);
            }
            UNSAVED.incrementAndGet();
        }
        clearL1Caches(true);
        ComponentTranslator.clearMultiSpanCache();
        TextLayout.clearWrapCache();
        LAYOUT_GENERATION.incrementAndGet();
    }

    public static int getActiveQueueSize() {
        return Math.max(0, PRIORITY_QUEUE_COUNT.get() + QUEUE_COUNT.get() + PENDING.size());
    }

    public static String getGoogleLang() {
        return googleLang;
    }

    public static String getMinecraftLang() {
        return minecraftLang;
    }

    public static int getCacheSize() {
        return CACHE.size();
    }

    public static int getOverrideCount() {
        return OVERRIDES.size();
    }

    public static void clearAllCache() {
        CACHE_EPOCH.incrementAndGet();
        CACHE.clear();
        SOURCES.clear();
        REVERSE_CACHE.clear();
        REVERSE_TEMPLATE_CACHE.clear();
        clearQueuesAndTransientStates();
        UNSAVED_SKIPPED.incrementAndGet();
        clearL1Caches(true);

        OVERRIDES.forEach((k, v) -> {
            if (k != null && v != null) {
                CACHE.put(k, v);
                SOURCES.put(k, SOURCE_MANUAL);
                recordReverseMapping(k, v);
            }
        });

        TextLayout.clearWrapCache();
        ComponentTranslator.clearMultiSpanCache();
        TranslationStatusHud.setActiveQueueCount(0);
        String target = minecraftLang;
        IO_POOL.execute(() -> saveDiskCacheFor(target));
        LAYOUT_GENERATION.incrementAndGet();
    }
}