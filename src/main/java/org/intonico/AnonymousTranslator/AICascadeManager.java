package org.intonico.anonymoustranslator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Writer;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.intonico.anonymoustranslator.client.TranslationStatusHud;

public class AICascadeManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Gson COMPACT_GSON = new GsonBuilder().disableHtmlEscaping().create();

    private static final HttpClient CLOUD_CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_2)
            .connectTimeout(Duration.ofSeconds(4L))
            .build();

    private static final HttpClient LOCAL_CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(3L))
            .build();

    private static final Semaphore LOCAL_SEMAPHORE = new Semaphore(1, true);

    private static final String DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite";
    private static final String DEFAULT_OPENAI_URL = "https://api.openai.com/v1/chat/completions";
    private static final String DEFAULT_OPENAI_MODEL = "gpt-4o-mini";
    private static final String DEFAULT_LOCAL_URL = "http://localhost:11434/v1/chat/completions";
    private static final String DEFAULT_LOCAL_MODEL = "qwen2.5:7b";
    private static final Pattern THINK_BLOCK = Pattern.compile("(?is)<think>.*?</think>");

    private static final Map<String, Long> COOLDOWNS = new ConcurrentHashMap<>();
    private static volatile AIConfigFile config = new AIConfigFile();

    public record TranslationEntry(String context, String text) {}

    public record BatchResult(List<String> translations, boolean[] fromAi) {}

    public record ProviderTestResult(boolean success, String provider, String translation, String error, long elapsedMs) {}

    private record AttemptOutcome(List<String> translations, String errorReason) {}

    private record ParsedItem(int rawId, boolean explicitId, String text) {}

    private record FallbackPrep(PlaceholderGuard.EdgeFormatting edge, PlaceholderGuard.Result guarded) {}

    public static class AIConfigFile {
        public boolean enableAI = true;
        public String translationTone = "balanced"; // balanced, rpg, tech, bilingual
        public boolean preferLlmOverDeepL = true;
        public int aiTimeoutSeconds = 15;
        public int localBatchSize = 6;
        public int cloudBatchSize = 20;

        public boolean enableLocalAI = false;
        public boolean localAiFirst = true;
        public String localAiUrl = DEFAULT_LOCAL_URL;
        public String localAiModel = DEFAULT_LOCAL_MODEL;
        public String localAiApiKey = "";
        public int localAiTimeoutSeconds = 30;

        public String deeplApiKey = "";
        public boolean deeplFreeTier = true;
        public String geminiApiKey = "";
        public String geminiModel = DEFAULT_GEMINI_MODEL;
        public String openaiApiKey = "";
        public String openaiApiUrl = DEFAULT_OPENAI_URL;
        public String openaiModel = DEFAULT_OPENAI_MODEL;
        public boolean openaiRequireApiKey = true;
    }

    public static void init() {
        loadConfig();
    }

    public static AIConfigFile getConfig() {
        return config;
    }

    public static void clearCooldowns() {
        COOLDOWNS.clear();
    }

    public static String normalizeTone(String tone) {
        if (tone == null || tone.isBlank()) return "balanced";
        String lower = tone.trim().toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "rpg", "tech", "bilingual" -> lower;
            default -> "balanced";
        };
    }

    public static boolean isLocalPrimary() {
        return config.enableAI && config.localAiFirst && isLocalAvailable(config, true);
    }

    public static int effectiveBatchSize() {
        AIConfigFile cfg = config;
        if (isLocalPrimary()) {
            return Math.max(1, Math.min(20, cfg.localBatchSize));
        }
        if (hasReadyNonGoogleProvider()) {
            return Math.max(1, Math.min(40, cfg.cloudBatchSize));
        }
        return Math.max(1, Math.min(30, AnonymousTranslatorConfig.get().maxBatchSize));
    }

    public static int recommendedPrefetchConcurrency() {
        if (isLocalPrimary() || !hasReadyNonGoogleProvider()) {
            return 1;
        }
        AIConfigFile cfg = config;
        boolean hasCloud = isKeyAvailable("deepl", cfg.deeplApiKey, true)
                || isKeyAvailable("gemini", cfg.geminiApiKey, true)
                || (isOpenAIAvailable(cfg, true) && !isLocalHostUrl(cfg.openaiApiUrl));
        if (!hasCloud) {
            return 1;
        }
        return Math.max(1, Math.min(3, AnonymousTranslatorConfig.get().maxConcurrentRequests));
    }

    public static boolean hasReadyNonGoogleProvider() {
        AIConfigFile cfg = config;
        if (!cfg.enableAI) return false;
        return isLocalAvailable(cfg, true)
                || isKeyAvailable("deepl", cfg.deeplApiKey, true)
                || isKeyAvailable("gemini", cfg.geminiApiKey, true)
                || isOpenAIAvailable(cfg, true);
    }

    public static synchronized void saveConfig() {
        Path path = ForgePlatform.modConfigDir().resolve("ai_config.json");
        Path tmp = path.resolveSibling("ai_config.json.tmp");
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(config, writer);
            }
            try {
                Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] ไม่สามารถบันทึกไฟล์ ai_config.json ได้", AnonymousTranslator.DISPLAY_NAME, e);
            try {
                Files.deleteIfExists(tmp);
            } catch (Exception ignored) {}
        }
    }

    public static synchronized void loadConfig() {
        try {
            Path path = ForgePlatform.modConfigDir().resolve("ai_config.json");
            if (!Files.exists(path)) {
                config = new AIConfigFile();
                saveConfig();
                return;
            }
            String rawJson = Files.readString(path, StandardCharsets.UTF_8);
            AIConfigFile loaded = GSON.fromJson(rawJson, AIConfigFile.class);
            if (loaded == null) {
                loaded = new AIConfigFile();
            }

            boolean dirty = !rawJson.contains("localAiUrl")
                    || !rawJson.contains("aiTimeoutSeconds")
                    || !rawJson.contains("localBatchSize")
                    || !rawJson.contains("cloudBatchSize")
                    || !rawJson.contains("translationTone")
                    || !rawJson.contains("preferLlmOverDeepL")
                    || !rawJson.contains("openaiApiUrl")
                    || !rawJson.contains("openaiModel");

            loaded.translationTone = normalizeTone(loaded.translationTone);
            if (!rawJson.contains("preferLlmOverDeepL")) {
                loaded.preferLlmOverDeepL = true;
            }
            if (loaded.aiTimeoutSeconds <= 0) {
                loaded.aiTimeoutSeconds = 15;
                dirty = true;
            }
            if (loaded.localAiTimeoutSeconds <= 0) {
                loaded.localAiTimeoutSeconds = 30;
                dirty = true;
            }
            if (loaded.localBatchSize <= 0 || loaded.localBatchSize > 20) {
                loaded.localBatchSize = 6;
                dirty = true;
            }
            if (loaded.cloudBatchSize <= 0 || loaded.cloudBatchSize > 40) {
                loaded.cloudBatchSize = 20;
                dirty = true;
            }
            if (loaded.localAiUrl == null || loaded.localAiUrl.isBlank()) {
                loaded.localAiUrl = DEFAULT_LOCAL_URL;
                dirty = true;
            }
            if (loaded.localAiModel == null || loaded.localAiModel.isBlank()) {
                loaded.localAiModel = DEFAULT_LOCAL_MODEL;
                dirty = true;
            }
            if (loaded.openaiApiUrl == null || loaded.openaiApiUrl.isBlank()) {
                loaded.openaiApiUrl = DEFAULT_OPENAI_URL;
                dirty = true;
            }
            if (loaded.openaiModel == null || loaded.openaiModel.isBlank()) {
                loaded.openaiModel = DEFAULT_OPENAI_MODEL;
                dirty = true;
            }
            if (loaded.deeplApiKey != null && !loaded.deeplApiKey.isBlank()) {
                boolean expectedFree = loaded.deeplApiKey.trim().endsWith(":fx");
                if (loaded.deeplFreeTier != expectedFree) {
                    loaded.deeplFreeTier = expectedFree;
                    dirty = true;
                }
            }
            if (loaded.geminiModel != null && loaded.geminiModel.trim().toLowerCase(Locale.ROOT).startsWith("models/")) {
                loaded.geminiModel = loaded.geminiModel.trim().substring("models/".length()).trim();
                dirty = true;
            }
            if (isRetiredGeminiModel(loaded.geminiModel)) {
                AnonymousTranslator.LOGGER.info("[{}] อัปเดต Gemini model จาก '{}' -> '{}'",
                        AnonymousTranslator.DISPLAY_NAME, loaded.geminiModel, DEFAULT_GEMINI_MODEL);
                loaded.geminiModel = DEFAULT_GEMINI_MODEL;
                dirty = true;
            }

            config = loaded;
            if (dirty) {
                saveConfig();
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] ไม่สามารถโหลดไฟล์ ai_config.json ได้", AnonymousTranslator.DISPLAY_NAME, e);
        }
    }

    static boolean isRetiredGeminiModel(String model) {
        if (model == null || model.isBlank()) return true;
        String m = model.trim().toLowerCase(Locale.ROOT);
        if (m.startsWith("models/")) {
            m = m.substring("models/".length()).trim();
        }
        return m.equals("gemini-pro")
                || m.startsWith("gemini-1.0-")
                || m.startsWith("gemini-1.5-")
                || m.startsWith("gemini-2.0-")
                || m.equals("gemini-2.5-flash")
                || m.equals("gemini-2.5-pro")
                || m.startsWith("gemini-2.5-flash-preview")
                || m.startsWith("gemini-2.5-pro-preview");
    }

    public static List<String> translateBatch(List<String> texts, String targetLang) {
        if (texts == null || texts.isEmpty()) return List.of();
        List<TranslationEntry> entries = new ArrayList<>(texts.size());
        for (String text : texts) {
            entries.add(new TranslationEntry(TranslationContext.describe(null, text), text));
        }
        return translateBatchWithContext(entries, targetLang);
    }

    public static List<String> translateBatchWithContext(List<TranslationEntry> entries, String targetLang) {
        BatchResult detailed = translateBatchDetailed(entries, targetLang);
        return (detailed == null) ? null : detailed.translations();
    }

    public static BatchResult translateBatchDetailed(List<TranslationEntry> entries, String targetLang) {
        return translateBatchInternal(entries, targetLang, true, null);
    }

    public static List<String> translateBatchAiOnly(List<TranslationEntry> entries, String targetLang) {
        BatchResult res = translateBatchInternal(entries, targetLang, false, null);
        return (res == null) ? null : res.translations();
    }

    public static String translateSingleWithHint(String context, String text, String targetLang, String extraHint) {
        if (text == null || text.isBlank()) return null;
        String cleanHint = (extraHint == null) ? null : extraHint.trim();
        BatchResult res = translateBatchInternal(
                List.of(new TranslationEntry(context, text)),
                targetLang,
                true,
                (cleanHint == null || cleanHint.isEmpty()) ? null : cleanHint
        );
        if (res == null || res.translations() == null || res.translations().isEmpty()) {
            return null;
        }
        return res.translations().get(0);
    }

    public static String translateOutgoingChat(String text, String targetLang) {
        if (text == null || text.isBlank()) return null;
        String lang = (targetLang == null || targetLang.isBlank()) ? "en" : targetLang.trim().toLowerCase(Locale.ROOT);
        BatchResult res = translateBatchInternal(
                List.of(new TranslationEntry("outgoing multiplayer chat message", text)),
                lang,
                true,
                "natural, concise, polite gaming chat message ready to send to other players"
        );
        if (res == null || res.translations() == null || res.translations().isEmpty()) {
            return null;
        }
        return res.translations().get(0);
    }

    public static String translateSingleGoogleOnly(String text, String targetLang) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String ruleHit = MinecraftRuleTranslator.tryTranslate("game", text, targetLang);
        if (ruleHit != null && !ruleHit.isBlank()) {
            return ThaiPostProcessor.polish(text, PlaceholderGuard.preserveEdgeSpaces(text, ruleHit), targetLang);
        }
        if (GoogleTranslator.isBackingOff()) {
            return null;
        }
        PlaceholderGuard.EdgeFormatting edge = PlaceholderGuard.extractEdgeFormatting(text);
        PlaceholderGuard.Result g = PlaceholderGuard.protect(edge.core(), targetLang);
        if (g.text().isBlank()) {
            return null;
        }
        List<String> out = GoogleTranslator.translateBatchPreGuarded(List.of(g.text()), targetLang);
        if (!hasAnyResult(out)) {
            return null;
        }
        String restored = edge.prefix() + PlaceholderGuard.restore(out.get(0), g.tokens()) + edge.suffix();
        String edgePreserved = PlaceholderGuard.preserveEdgeSpaces(text, restored);
        return ThaiPostProcessor.polish(text, edgePreserved, targetLang);
    }

    private static BatchResult translateBatchInternal(
            List<TranslationEntry> entries, String targetLang, boolean allowGoogleFallback, String customHint
    ) {
        if (entries == null || entries.isEmpty()) {
            return new BatchResult(List.of(), new boolean[0]);
        }

        AIConfigFile cfg = config;
        int n = entries.size();
        List<String> rawTexts = new ArrayList<>(n);
        List<PlaceholderGuard.EdgeFormatting> aiEdges = new ArrayList<>(n);
        List<PlaceholderGuard.Result> aiGuarded = new ArrayList<>(n);
        List<TranslationEntry> aiEntries = new ArrayList<>(n);
        boolean anyNonBlankCore = false;

        for (TranslationEntry entry : entries) {
            String raw = (entry.text() == null) ? "" : entry.text();
            rawTexts.add(raw);
            PlaceholderGuard.EdgeFormatting edge = PlaceholderGuard.extractEdgeFormatting(raw);
            aiEdges.add(edge);
            PlaceholderGuard.Result g = PlaceholderGuard.protectForAI(edge.core());
            aiGuarded.add(g);
            if (!g.text().isBlank()) {
                anyNonBlankCore = true;
            }
            String ctx = entry.context();
            if (customHint != null && !customHint.isBlank()) {
                ctx = ((ctx == null || ctx.isBlank()) ? "game" : ctx) + " | instruction: " + customHint;
            }
            aiEntries.add(new TranslationEntry(ctx, g.text()));
        }

        if (!anyNonBlankCore) {
            return new BatchResult(Arrays.asList(new String[n]), new boolean[n]);
        }

        String glossaryHints = GlossaryManager.extractRelevantHints(rawTexts, targetLang);
        List<FallbackPrep> fallbackPreps = null;
        List<String> fallbackTexts = null;

        List<String> rawResult = null;
        boolean[] usedFallbackTokens = new boolean[n];
        boolean[] alreadyRestored = new boolean[n];
        boolean[] fromAi = new boolean[n];

        if (cfg.enableAI) {
            if (cfg.localAiFirst && isLocalAvailable(cfg, true)) {
                rawResult = callLocalAI(cfg, aiEntries, targetLang, glossaryHints, true).translations();
            }

            if (!hasAnyResult(rawResult) && !cfg.preferLlmOverDeepL && isKeyAvailable("deepl", cfg.deeplApiKey, true)) {
                fallbackPreps = buildFallbackPreps(aiEdges, targetLang);
                fallbackTexts = extractFallbackTexts(fallbackPreps);
                List<String> deeplOut = callDeepL(cfg, fallbackTexts, targetLang, true).translations();
                if (hasAnyResult(deeplOut)) {
                    rawResult = deeplOut;
                    Arrays.fill(usedFallbackTokens, true);
                }
            }

            if (!hasAnyResult(rawResult) && isKeyAvailable("gemini", cfg.geminiApiKey, true)) {
                rawResult = callGemini(cfg, aiEntries, targetLang, glossaryHints, true).translations();
            }

            if (!hasAnyResult(rawResult) && isOpenAIAvailable(cfg, true)) {
                rawResult = callOpenAI(cfg, aiEntries, targetLang, glossaryHints, true).translations();
            }

            if (!hasAnyResult(rawResult) && cfg.preferLlmOverDeepL && isKeyAvailable("deepl", cfg.deeplApiKey, true)) {
                fallbackPreps = buildFallbackPreGuardedIfNeeded(fallbackPreps, aiEdges, targetLang);
                fallbackTexts = extractFallbackTexts(fallbackPreps);
                List<String> deeplOut = callDeepL(cfg, fallbackTexts, targetLang, true).translations();
                if (hasAnyResult(deeplOut)) {
                    rawResult = deeplOut;
                    Arrays.fill(usedFallbackTokens, true);
                }
            }

            if (!hasAnyResult(rawResult) && !cfg.localAiFirst && isLocalAvailable(cfg, true)) {
                rawResult = callLocalAI(cfg, aiEntries, targetLang, glossaryHints, true).translations();
            }
        }

        if (hasAnyResult(rawResult)) {
            for (int i = 0; i < n && i < rawResult.size(); i++) {
                String val = rawResult.get(i);
                if (val != null && !val.isBlank()) {
                    fromAi[i] = true;
                }
            }
        }

        if (!hasAnyResult(rawResult)) {
            if (!allowGoogleFallback) {
                return null;
            }
            fallbackPreps = buildFallbackPreGuardedIfNeeded(fallbackPreps, aiEdges, targetLang);
            fallbackTexts = extractFallbackTexts(fallbackPreps);
            rawResult = translateWithRulesAndGoogle(entries, rawTexts, fallbackTexts, targetLang, usedFallbackTokens, alreadyRestored, fromAi);
        } else if (allowGoogleFallback && hasAnyBlank(rawResult, n)) {
            fallbackPreps = buildFallbackPreGuardedIfNeeded(fallbackPreps, aiEdges, targetLang);
            fallbackTexts = extractFallbackTexts(fallbackPreps);
            rawResult = fillMissingWithRulesAndGoogle(entries, rawTexts, rawResult, fallbackTexts, targetLang, usedFallbackTokens, alreadyRestored, fromAi);
        }

        if (rawResult == null) {
            return null;
        }

        List<String> restored = new ArrayList<>(n);
        List<Integer> suspectGoogleRetryIdx = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            String rawOut = (i < rawResult.size()) ? rawResult.get(i) : null;
            if (rawOut == null || rawOut.isBlank() || aiEdges.get(i).core().isBlank()) {
                restored.add(null);
            } else {
                String fullRestored;
                if (alreadyRestored[i]) {
                    fullRestored = rawOut;
                } else if (usedFallbackTokens[i] && fallbackPreps != null) {
                    FallbackPrep prep = fallbackPreps.get(i);
                    fullRestored = prep.edge().prefix()
                            + PlaceholderGuard.restore(rawOut, prep.guarded().tokens())
                            + prep.edge().suffix();
                } else {
                    PlaceholderGuard.EdgeFormatting edge = aiEdges.get(i);
                    fullRestored = edge.prefix()
                            + PlaceholderGuard.restore(rawOut, aiGuarded.get(i).tokens())
                            + edge.suffix();
                }

                String edgePreserved = PlaceholderGuard.preserveEdgeSpaces(rawTexts.get(i), fullRestored);
                String polished = ThaiPostProcessor.polish(rawTexts.get(i), edgePreserved, targetLang);

                if (ThaiPostProcessor.isSuspectTranslation(rawTexts.get(i), polished, targetLang)) {
                    restored.add(null);
                    if (fromAi[i] && allowGoogleFallback) {
                        suspectGoogleRetryIdx.add(i);
                    }
                } else {
                    restored.add(polished);
                }
            }
        }

        if (!suspectGoogleRetryIdx.isEmpty()) {
            fallbackPreps = buildFallbackPreGuardedIfNeeded(fallbackPreps, aiEdges, targetLang);
            List<Integer> googleRescueIndices = new ArrayList<>();
            List<String> googleRescueTexts = new ArrayList<>();

            for (int idx : suspectGoogleRetryIdx) {
                String ruleHit = MinecraftRuleTranslator.tryTranslate(entries.get(idx).context(), rawTexts.get(idx), targetLang);
                if (ruleHit != null && !ruleHit.isBlank()) {
                    String pText = ThaiPostProcessor.polish(
                            rawTexts.get(idx),
                            PlaceholderGuard.preserveEdgeSpaces(rawTexts.get(idx), ruleHit),
                            targetLang
                    );
                    if (!ThaiPostProcessor.isSuspectTranslation(rawTexts.get(idx), pText, targetLang)) {
                        restored.set(idx, pText);
                        fromAi[idx] = false;
                        continue;
                    }
                }
                if (!GoogleTranslator.isBackingOff()) {
                    String gTxt = fallbackPreps.get(idx).guarded().text();
                    if (!gTxt.isBlank()) {
                        googleRescueIndices.add(idx);
                        googleRescueTexts.add(gTxt);
                    }
                }
            }

            if (!googleRescueTexts.isEmpty() && !GoogleTranslator.isBackingOff()) {
                List<String> rescue = GoogleTranslator.translateBatchPreGuarded(googleRescueTexts, targetLang);
                if (rescue != null) {
                    for (int k = 0; k < googleRescueIndices.size() && k < rescue.size(); k++) {
                        String gVal = rescue.get(k);
                        if (gVal != null && !gVal.isBlank()) {
                            int idx = googleRescueIndices.get(k);
                            FallbackPrep prep = fallbackPreps.get(idx);
                            String rText = prep.edge().prefix()
                                    + PlaceholderGuard.restore(gVal, prep.guarded().tokens())
                                    + prep.edge().suffix();
                            String pText = ThaiPostProcessor.polish(
                                    rawTexts.get(idx),
                                    PlaceholderGuard.preserveEdgeSpaces(rawTexts.get(idx), rText),
                                    targetLang
                            );
                            if (!ThaiPostProcessor.isSuspectTranslation(rawTexts.get(idx), pText, targetLang)) {
                                restored.set(idx, pText);
                                fromAi[idx] = false;
                            }
                        }
                    }
                }
            }
        }

        return new BatchResult(restored, fromAi);
    }

    private static List<String> translateWithRulesAndGoogle(
            List<TranslationEntry> entries,
            List<String> rawTexts,
            List<String> fallbackTexts,
            String targetLang,
            boolean[] usedFallbackTokens,
            boolean[] alreadyRestored,
            boolean[] fromAi
    ) {
        int n = rawTexts.size();
        List<String> out = new ArrayList<>(n);
        List<Integer> googleIndices = new ArrayList<>();
        List<String> googleTexts = new ArrayList<>();
        boolean anyHit = false;

        for (int i = 0; i < n; i++) {
            String ruleHit = MinecraftRuleTranslator.tryTranslate(entries.get(i).context(), rawTexts.get(i), targetLang);
            if (ruleHit != null && !ruleHit.isBlank()) {
                out.add(ruleHit);
                alreadyRestored[i] = true;
                fromAi[i] = false;
                anyHit = true;
            } else {
                out.add(null);
                if (!fallbackTexts.get(i).isBlank()) {
                    googleIndices.add(i);
                    googleTexts.add(fallbackTexts.get(i));
                }
            }
        }

        if (!googleTexts.isEmpty() && !GoogleTranslator.isBackingOff()) {
            List<String> googleOut = GoogleTranslator.translateBatchPreGuarded(googleTexts, targetLang);
            if (hasAnyResult(googleOut)) {
                for (int k = 0; k < googleIndices.size() && k < googleOut.size(); k++) {
                    String gVal = googleOut.get(k);
                    if (gVal != null && !gVal.isBlank()) {
                        int idx = googleIndices.get(k);
                        out.set(idx, gVal);
                        usedFallbackTokens[idx] = true;
                        fromAi[idx] = false;
                        anyHit = true;
                    }
                }
                TranslationStatusHud.recordProviderSuccess("Google");
            }
        }
        return anyHit ? out : null;
    }

    private static List<String> fillMissingWithRulesAndGoogle(
            List<TranslationEntry> entries,
            List<String> rawTexts,
            List<String> partial,
            List<String> fallbackTexts,
            String targetLang,
            boolean[] usedFallbackTokens,
            boolean[] alreadyRestored,
            boolean[] fromAi
    ) {
        int n = fallbackTexts.size();
        List<Integer> missingIndices = new ArrayList<>();
        List<String> missingTexts = new ArrayList<>();
        List<String> filled = new ArrayList<>(n);

        for (int i = 0; i < n; i++) {
            String val = (i < partial.size()) ? partial.get(i) : null;
            if (val != null && !val.isBlank()) {
                filled.add(val);
            } else {
                String ruleHit = MinecraftRuleTranslator.tryTranslate(entries.get(i).context(), rawTexts.get(i), targetLang);
                if (ruleHit != null && !ruleHit.isBlank()) {
                    filled.add(ruleHit);
                    alreadyRestored[i] = true;
                    fromAi[i] = false;
                } else {
                    filled.add(null);
                    if (!fallbackTexts.get(i).isBlank()) {
                        missingIndices.add(i);
                        missingTexts.add(fallbackTexts.get(i));
                    }
                }
            }
        }

        if (!missingTexts.isEmpty() && !GoogleTranslator.isBackingOff()) {
            List<String> googleFallback = GoogleTranslator.translateBatchPreGuarded(missingTexts, targetLang);
            if (googleFallback != null) {
                for (int k = 0; k < missingIndices.size() && k < googleFallback.size(); k++) {
                    String gVal = googleFallback.get(k);
                    if (gVal != null && !gVal.isBlank()) {
                        int idx = missingIndices.get(k);
                        filled.set(idx, gVal);
                        usedFallbackTokens[idx] = true;
                        fromAi[idx] = false;
                    }
                }
            }
        }
        return filled;
    }

    public static List<String> fetchLocalModels(String endpointUrl, String apiKey) {
        URI base = parseHttpUri((endpointUrl == null || endpointUrl.isBlank()) ? DEFAULT_LOCAL_URL : endpointUrl);
        if (base == null) {
            return List.of();
        }
        String origin = base.getScheme() + "://" + base.getAuthority();
        String lower = base.toString().toLowerCase(Locale.ROOT).replaceAll("/+$", "");
        boolean likelyOllama = base.getPort() == 11434 || lower.endsWith("/api/chat") || lower.contains("/api/chat/");

        List<String> urls = likelyOllama
                ? List.of(origin + "/api/tags", origin + "/v1/models")
                : List.of(origin + "/v1/models", origin + "/api/tags");

        Set<String> models = new LinkedHashSet<>();
        for (String target : urls) {
            try {
                HttpRequest.Builder req = HttpRequest.newBuilder()
                        .uri(URI.create(target))
                        .timeout(Duration.ofMillis(2500L))
                        .GET();
                if (apiKey != null && !apiKey.isBlank()) {
                    req.header("Authorization", "Bearer " + apiKey.trim());
                }
                HttpResponse<String> res = LOCAL_CLIENT.send(req.build(), HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() != 200 || res.body() == null || res.body().isBlank()) {
                    continue;
                }
                JsonElement root = JsonParser.parseString(res.body());
                if (!root.isJsonObject()) continue;
                JsonObject obj = root.getAsJsonObject();

                if (obj.has("models") && obj.get("models").isJsonArray()) {
                    for (JsonElement el : obj.getAsJsonArray("models")) {
                        if (el.isJsonObject()) {
                            JsonObject m = el.getAsJsonObject();
                            if (m.has("name") && m.get("name").isJsonPrimitive()) {
                                String name = m.get("name").getAsString().trim();
                                if (!name.isEmpty()) models.add(name);
                            }
                        }
                    }
                }
                if (obj.has("data") && obj.get("data").isJsonArray()) {
                    for (JsonElement el : obj.getAsJsonArray("data")) {
                        if (el.isJsonObject()) {
                            JsonObject m = el.getAsJsonObject();
                            if (m.has("id") && m.get("id").isJsonPrimitive()) {
                                String id = m.get("id").getAsString().trim();
                                if (!id.isEmpty()) models.add(id);
                            }
                        }
                    }
                }
                if (!models.isEmpty()) {
                    break;
                }
            } catch (Exception ignored) {}
        }
        return new ArrayList<>(models);
    }

    public static ProviderTestResult testActiveAiDirect(AIConfigFile candidateConfig, String targetLang) {
        AIConfigFile cfg = (candidateConfig != null) ? candidateConfig : config;
        long totalStart = System.currentTimeMillis();

        if (!cfg.enableAI) {
            return new ProviderTestResult(false, "AI Cascade", "", "ระบบ AI Cascade ถูกปิดไว้ (enableAI = false)", 0L);
        }

        String rawSample = "Iron Sword";
        PlaceholderGuard.EdgeFormatting edge = PlaceholderGuard.extractEdgeFormatting(rawSample);
        PlaceholderGuard.Result g = PlaceholderGuard.protectForAI(edge.core());
        List<TranslationEntry> sample = List.of(new TranslationEntry("item: weapon (minecraft)", g.text()));
        String hints = GlossaryManager.extractRelevantHints(List.of(rawSample), targetLang);

        List<String> attemptedErrors = new ArrayList<>();

        if (cfg.localAiFirst && cfg.enableLocalAI) {
            AttemptOutcome out = callLocalAI(cfg, sample, targetLang, hints, false);
            if (hasAnyResult(out.translations())) {
                String restored = edge.prefix() + PlaceholderGuard.restore(out.translations().get(0), g.tokens()) + edge.suffix();
                String trans = ThaiPostProcessor.polish(rawSample, restored, targetLang);
                if (!ThaiPostProcessor.isSuspectTranslation(rawSample, trans, targetLang)) {
                    return new ProviderTestResult(true, "Local AI (" + cfg.localAiModel + ")", trans, "", System.currentTimeMillis() - totalStart);
                }
                attemptedErrors.add("Local AI: คำแปลผิดปกติ/มีภาษาอื่นปน");
            } else {
                attemptedErrors.add("Local AI: " + nonEmptyError(out.errorReason()));
            }
        }

        if (!cfg.preferLlmOverDeepL && cfg.deeplApiKey != null && !cfg.deeplApiKey.isBlank()) {
            AttemptOutcome out = callDeepL(cfg, List.of(rawSample), targetLang, false);
            if (hasAnyResult(out.translations())) {
                String label = attemptedErrors.isEmpty() ? "DeepL" : "DeepL (ตัวหลักขัดข้อง)";
                String trans = ThaiPostProcessor.polish(rawSample, PlaceholderGuard.cleanup(out.translations().get(0)), targetLang);
                return new ProviderTestResult(true, label, trans, "", System.currentTimeMillis() - totalStart);
            }
            attemptedErrors.add("DeepL: " + nonEmptyError(out.errorReason()));
        }

        if (cfg.geminiApiKey != null && !cfg.geminiApiKey.isBlank()) {
            AttemptOutcome out = callGemini(cfg, sample, targetLang, hints, false);
            if (hasAnyResult(out.translations())) {
                String restored = edge.prefix() + PlaceholderGuard.restore(out.translations().get(0), g.tokens()) + edge.suffix();
                String trans = ThaiPostProcessor.polish(rawSample, restored, targetLang);
                String label = "Gemini (" + cfg.geminiModel + ")" + (attemptedErrors.isEmpty() ? "" : " [สำรอง]");
                return new ProviderTestResult(true, label, trans, "", System.currentTimeMillis() - totalStart);
            }
            attemptedErrors.add("Gemini: " + nonEmptyError(out.errorReason()));
        }

        if (isOpenAIAvailable(cfg, false)) {
            AttemptOutcome out = callOpenAI(cfg, sample, targetLang, hints, false);
            if (hasAnyResult(out.translations())) {
                String restored = edge.prefix() + PlaceholderGuard.restore(out.translations().get(0), g.tokens()) + edge.suffix();
                String trans = ThaiPostProcessor.polish(rawSample, restored, targetLang);
                String label = "OpenAI/Compat (" + cfg.openaiModel + ")" + (attemptedErrors.isEmpty() ? "" : " [สำรอง]");
                return new ProviderTestResult(true, label, trans, "", System.currentTimeMillis() - totalStart);
            }
            attemptedErrors.add("OpenAI: " + nonEmptyError(out.errorReason()));
        }

        if (cfg.preferLlmOverDeepL && cfg.deeplApiKey != null && !cfg.deeplApiKey.isBlank()) {
            AttemptOutcome out = callDeepL(cfg, List.of(rawSample), targetLang, false);
            if (hasAnyResult(out.translations())) {
                String label = attemptedErrors.isEmpty() ? "DeepL" : "DeepL [สำรอง]";
                String trans = ThaiPostProcessor.polish(rawSample, PlaceholderGuard.cleanup(out.translations().get(0)), targetLang);
                return new ProviderTestResult(true, label, trans, "", System.currentTimeMillis() - totalStart);
            }
            attemptedErrors.add("DeepL: " + nonEmptyError(out.errorReason()));
        }

        if (!cfg.localAiFirst && cfg.enableLocalAI) {
            AttemptOutcome out = callLocalAI(cfg, sample, targetLang, hints, false);
            if (hasAnyResult(out.translations())) {
                String restored = edge.prefix() + PlaceholderGuard.restore(out.translations().get(0), g.tokens()) + edge.suffix();
                String trans = ThaiPostProcessor.polish(rawSample, restored, targetLang);
                if (!ThaiPostProcessor.isSuspectTranslation(rawSample, trans, targetLang)) {
                    String label = "Local AI (" + cfg.localAiModel + ")" + (attemptedErrors.isEmpty() ? "" : " [สำรอง]");
                    return new ProviderTestResult(true, label, trans, "", System.currentTimeMillis() - totalStart);
                }
                attemptedErrors.add("Local AI: คำแปลผิดปกติ/มีภาษาอื่นปน");
            } else {
                attemptedErrors.add("Local AI: " + nonEmptyError(out.errorReason()));
            }
        }

        if (attemptedErrors.isEmpty()) {
            return new ProviderTestResult(false, "ไม่มี AI", "", "ยังไม่ได้เปิด Local AI หรือกรอก API Key (ระบบจะใช้ Google แปลแทน)", System.currentTimeMillis() - totalStart);
        }
        return new ProviderTestResult(false, "AI", "", String.join(" | ", attemptedErrors), System.currentTimeMillis() - totalStart);
    }

    private static String nonEmptyError(String err) {
        return (err == null || err.isBlank()) ? "ไม่ได้รับคำแปล" : err;
    }

    private static List<FallbackPrep> buildFallbackPreGuardedIfNeeded(
            List<FallbackPrep> existing, List<PlaceholderGuard.EdgeFormatting> edges, String targetLang
    ) {
        return (existing != null) ? existing : buildFallbackPreps(edges, targetLang);
    }

    private static List<FallbackPrep> buildFallbackPreps(List<PlaceholderGuard.EdgeFormatting> edges, String targetLang) {
        List<FallbackPrep> list = new ArrayList<>(edges.size());
        for (PlaceholderGuard.EdgeFormatting edge : edges) {
            PlaceholderGuard.Result guarded = PlaceholderGuard.protect(edge.core(), targetLang);
            list.add(new FallbackPrep(edge, guarded));
        }
        return list;
    }

    private static List<String> extractFallbackTexts(List<FallbackPrep> preps) {
        List<String> out = new ArrayList<>(preps.size());
        for (FallbackPrep p : preps) {
            out.add(p.guarded().text());
        }
        return out;
    }

    private static boolean hasAnyBlank(List<String> list, int expectedSize) {
        if (list.size() < expectedSize) return true;
        for (int i = 0; i < expectedSize; i++) {
            String s = list.get(i);
            if (s == null || s.isBlank()) return true;
        }
        return false;
    }

    public static void testProviders() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        sendChat(client, "§e[AnonymousTranslator] 🔌 กำลังโหลด ai_config.json ใหม่และทดสอบการเชื่อมต่อ...");

        CompletableFuture.runAsync(() -> {
            COOLDOWNS.clear();
            GoogleTranslator.clearBackoff();
            loadConfig();

            AIConfigFile cfg = config;
            String detectedLang = TranslationManager.getGoogleLang();
            String targetLang = (detectedLang == null || "en".equalsIgnoreCase(detectedLang)) ? "th" : detectedLang;

            List<TranslationEntry> sample = List.of(new TranslationEntry("item: metal ingot (minecraft)", "Iron Ingot"));
            List<String> sampleRaw = List.of("Iron Ingot");
            String hints = GlossaryManager.extractRelevantHints(sampleRaw, targetLang);

            if (!cfg.enableAI) {
                sendChat(client, "§7• AI Cascade ถูกปิดอยู่ (enableAI = false)");
            } else {
                if (cfg.enableLocalAI) {
                    runSingleTest(client, "Local AI (" + cfg.localAiModel + ")",
                            () -> callLocalAI(cfg, sample, targetLang, hints, false));
                } else {
                    sendChat(client, "§7• Local AI: ปิดอยู่ (เปิดได้ที่หน้า Config หรือ enableLocalAI: true)");
                }

                if (cfg.deeplApiKey != null && !cfg.deeplApiKey.isBlank()) {
                    runSingleTest(client, "DeepL", () -> callDeepL(cfg, sampleRaw, targetLang, false));
                }

                if (cfg.geminiApiKey != null && !cfg.geminiApiKey.isBlank()) {
                    runSingleTest(client, "Gemini (" + cfg.geminiModel + ")",
                            () -> callGemini(cfg, sample, targetLang, hints, false));
                }

                if (isOpenAIAvailable(cfg, false)) {
                    runSingleTest(client, "OpenAI/Compatible (" + cfg.openaiModel + ")",
                            () -> callOpenAI(cfg, sample, targetLang, hints, false));
                }
            }

            runSingleTest(client, "Google Fallback", () -> {
                List<String> res = GoogleTranslator.translateBatchPreGuarded(sampleRaw, targetLang);
                return hasAnyResult(res)
                        ? new AttemptOutcome(res, null)
                        : new AttemptOutcome(null, GoogleTranslator.isBackingOff() ? "ติดจำกัดอัตราชั่วคราว" : "เชื่อมต่อไม่ได้");
            });
        });
    }

    private static void runSingleTest(Minecraft client, String name, Supplier<AttemptOutcome> call) {
        long start = System.currentTimeMillis();
        try {
            AttemptOutcome outcome = call.get();
            long elapsed = System.currentTimeMillis() - start;
            if (hasAnyResult(outcome.translations())) {
                sendChat(client, "§a✔ " + name + " §7(" + elapsed + " ms) -> §f\"Iron Ingot\" §7=> §e\"" + outcome.translations().get(0) + "\"");
            } else {
                String reason = (outcome.errorReason() != null && !outcome.errorReason().isBlank())
                        ? outcome.errorReason()
                        : "ไม่ได้รับคำแปล (ดูรายละเอียดใน Log)";
                sendChat(client, "§c✖ " + name + " §7(" + elapsed + " ms) -> " + reason);
            }
        } catch (Exception e) {
            sendChat(client, "§c✖ " + name + " -> ข้อผิดพลาด: " + e.getMessage());
        }
    }

    private static void sendChat(Minecraft client, String msg) {
        client.execute(() -> {
            if (client.player != null) {
                client.player.sendSystemMessage(TextLayout.preservedLiteral(msg));
            }
        });
    }

    private static boolean hasAnyResult(List<String> list) {
        if (list == null || list.isEmpty()) return false;
        for (String item : list) {
            if (item != null && !item.isBlank()) return true;
        }
        return false;
    }

    private static boolean isKeyAvailable(String provider, String key, boolean checkCooldown) {
        if (key == null || key.isBlank()) return false;
        return !checkCooldown || !isOnCooldown(provider);
    }

    private static boolean isLocalAvailable(AIConfigFile cfg, boolean checkCooldown) {
        if (!cfg.enableLocalAI) return false;
        if (cfg.localAiUrl == null || cfg.localAiUrl.isBlank()) return false;
        if (cfg.localAiModel == null || cfg.localAiModel.isBlank()) return false;
        return !checkCooldown || !isOnCooldown("local");
    }

    private static boolean isOpenAIAvailable(AIConfigFile cfg, boolean checkCooldown) {
        if (cfg.openaiApiUrl == null || cfg.openaiApiUrl.isBlank()) return false;
        if (cfg.openaiModel == null || cfg.openaiModel.isBlank()) return false;
        boolean needKey = cfg.openaiRequireApiKey && !isLocalHostUrl(cfg.openaiApiUrl);
        if (needKey && (cfg.openaiApiKey == null || cfg.openaiApiKey.isBlank())) {
            return false;
        }
        return !checkCooldown || !isOnCooldown("openai");
    }

    private static boolean isOnCooldown(String provider) {
        Long cooldown = COOLDOWNS.get(provider);
        if (cooldown != null) {
            if (System.currentTimeMillis() < cooldown) return true;
            COOLDOWNS.remove(provider);
        }
        return false;
    }

    private static boolean isLocalHostUrl(String url) {
        if (url == null) return false;
        try {
            String host = URI.create(url.trim()).getHost();
            if (host == null) return false;
            String lower = host.toLowerCase(Locale.ROOT);
            return lower.equals("localhost")
                    || lower.equals("127.0.0.1")
                    || lower.equals("::1")
                    || lower.equals("0.0.0.0")
                    || lower.startsWith("192.168.")
                    || lower.startsWith("10.");
        } catch (Exception ignored) {
            return false;
        }
    }

    private static URI parseHttpUri(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) return null;
        try {
            String normalized = rawUrl.trim().replaceAll("(?<=[^:/])/+$", "");
            URI uri = URI.create(normalized);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || host.isBlank()) return null;
            String lower = scheme.toLowerCase(Locale.ROOT);
            if (!"http".equals(lower) && !"https".equals(lower)) return null;
            return uri;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void setCooldown(String provider, int minutes, String reason) {
        COOLDOWNS.put(provider, System.currentTimeMillis() + (minutes * 60 * 1000L));
        String shortReason = reason.length() > 36 ? reason.substring(0, 36) + "..." : reason;
        TranslationStatusHud.reportWarning(provider + " พัก " + minutes + "น. (" + shortReason + ")");
        AnonymousTranslator.LOGGER.warn("[{}] Provider '{}' พักการใช้งาน {} นาที ({}) -> สลับไปใช้ตัวสำรอง",
                AnonymousTranslator.DISPLAY_NAME, provider, minutes, reason);
    }

    private static int cloudTimeoutSec(AIConfigFile cfg) {
        return Math.max(5, cfg.aiTimeoutSeconds);
    }

    private static int localTimeoutSec(AIConfigFile cfg) {
        return Math.max(5, cfg.localAiTimeoutSeconds);
    }

    private static AttemptOutcome callLocalAI(
            AIConfigFile cfg, List<TranslationEntry> entries, String targetLang, String glossaryHints, boolean applyCooldown
    ) {
        try {
            LOCAL_SEMAPHORE.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new AttemptOutcome(null, "ถูกขัดจังหวะ");
        }

        try {
            if (!isLocalAvailable(cfg, applyCooldown)) {
                return new AttemptOutcome(null, "Local AI ปิดอยู่หรือติดพักใช้งาน");
            }

            URI uri = parseHttpUri(cfg.localAiUrl);
            if (uri == null) {
                if (applyCooldown) setCooldown("local", 10, "URL ไม่ถูกต้อง");
                return new AttemptOutcome(null, "URL ไม่ถูกต้อง");
            }

            String url = uri.toString();
            String model = cfg.localAiModel.trim();
            String apiKey = (cfg.localAiApiKey == null) ? "" : cfg.localAiApiKey.trim();
            int timeout = localTimeoutSec(cfg);
            boolean isOllamaNative = url.toLowerCase(Locale.ROOT).endsWith("/api/chat");

            HttpResponse<String> res = isOllamaNative
                    ? sendOllamaNativeRequest(uri, cfg, model, apiKey, entries, targetLang, glossaryHints, timeout, true)
                    : sendChatCompletionsRequest(LOCAL_CLIENT, uri, cfg, model, apiKey, entries, targetLang, glossaryHints, timeout, true, true);

            if (res.statusCode() == 400 || res.statusCode() == 422) {
                res = isOllamaNative
                        ? sendOllamaNativeRequest(uri, cfg, model, apiKey, entries, targetLang, glossaryHints, timeout, false)
                        : sendChatCompletionsRequest(LOCAL_CLIENT, uri, cfg, model, apiKey, entries, targetLang, glossaryHints, timeout, false, false);
            }

            if (res.statusCode() == 200) {
                String rawText = isOllamaNative
                        ? extractOllamaNativeContent(res.body())
                        : extractOpenAIContent(res.body());
                List<String> parsed = parseJsonBatchResponse(rawText, entries.size());
                if (hasAnyResult(parsed)) {
                    TranslationStatusHud.recordProviderSuccess("Local AI");
                    AnonymousTranslator.LOGGER.info("[{}] แปลผ่าน Local AI ({}) สำเร็จ ({} ข้อความ)",
                            AnonymousTranslator.DISPLAY_NAME, model, countNonBlank(parsed));
                    return new AttemptOutcome(parsed, null);
                }
                AnonymousTranslator.LOGGER.warn("[{}] Local AI ส่ง JSON ไม่ตรงโครงสร้าง -> สลับไปใช้ตัวสำรอง", AnonymousTranslator.DISPLAY_NAME);
                return new AttemptOutcome(null, "โมเดลส่ง JSON ไม่ตรงโครงสร้าง");
            } else if (res.statusCode() == 404) {
                String err = "HTTP 404 (ไม่พบ URL หรือโมเดล '" + model + "')";
                if (applyCooldown) setCooldown("local", 5, err);
                return new AttemptOutcome(null, err);
            } else {
                String err = "HTTP " + res.statusCode() + ": " + previewBody(res.body());
                if (applyCooldown) setCooldown("local", 3, err);
                return new AttemptOutcome(null, err);
            }
        } catch (ConnectException | HttpConnectTimeoutException e) {
            if (applyCooldown) setCooldown("local", 2, "เชื่อมต่อ Local AI ไม่ได้");
            return new AttemptOutcome(null, "เชื่อมต่อไม่ได้ (โปรดเช็กว่า Ollama/LM Studio เปิดอยู่)");
        } catch (HttpTimeoutException e) {
            if (applyCooldown) setCooldown("local", 2, "Local AI ตอบกลับช้าเกิน Timeout");
            return new AttemptOutcome(null, "Timeout หลัง " + localTimeoutSec(cfg) + " วินาที");
        } catch (IOException e) {
            if (applyCooldown) setCooldown("local", 2, "I/O Error: " + e.getMessage());
            return new AttemptOutcome(null, "ข้อผิดพลาดเครือข่าย: " + e.getMessage());
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] Local AI เกิดข้อผิดพลาด: {}", AnonymousTranslator.DISPLAY_NAME, e.getMessage());
            return new AttemptOutcome(null, e.getMessage());
        } finally {
            LOCAL_SEMAPHORE.release();
        }
    }

    private static AttemptOutcome callDeepL(AIConfigFile cfg, List<String> texts, String targetLang, boolean applyCooldown) {
        try {
            String key = (cfg.deeplApiKey == null) ? "" : cfg.deeplApiKey.trim();
            if (key.isEmpty()) return new AttemptOutcome(null, "ยังไม่ได้ใส่ API Key");

            boolean freeTier = key.endsWith(":fx") || cfg.deeplFreeTier;
            String domain = freeTier ? "api-free.deepl.com" : "api.deepl.com";
            StringBuilder body = new StringBuilder("target_lang=")
                    .append(URLEncoder.encode(deeplTargetLang(targetLang), StandardCharsets.UTF_8));
            for (String t : texts) {
                body.append("&text=").append(URLEncoder.encode(t, StandardCharsets.UTF_8));
            }

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://" + domain + "/v2/translate"))
                    .timeout(Duration.ofSeconds(cloudTimeoutSec(cfg)))
                    .header("Authorization", "DeepL-Auth-Key " + key)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();

            HttpResponse<String> res = CLOUD_CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) {
                JsonElement root = JsonParser.parseString(res.body());
                if (!root.isJsonObject()) return new AttemptOutcome(null, "คำตอบไม่ใช่ JSON Object");
                JsonObject json = root.getAsJsonObject();
                if (!json.has("translations") || !json.get("translations").isJsonArray()) {
                    return new AttemptOutcome(null, "ไม่มีฟิลด์ translations");
                }
                JsonArray translations = json.getAsJsonArray("translations");
                List<String> result = new ArrayList<>();
                for (JsonElement el : translations) {
                    if (el.isJsonObject()) {
                        JsonObject item = el.getAsJsonObject();
                        if (item.has("text") && item.get("text").isJsonPrimitive()) {
                            result.add(item.get("text").getAsString());
                            continue;
                        }
                    }
                    result.add(null);
                }
                if (hasAnyResult(result)) {
                    TranslationStatusHud.recordProviderSuccess("DeepL");
                    AnonymousTranslator.LOGGER.info("[{}] แปลผ่าน DeepL สำเร็จ ({} ข้อความ)",
                            AnonymousTranslator.DISPLAY_NAME, countNonBlank(result));
                    return new AttemptOutcome(result, null);
                }
                return new AttemptOutcome(null, "DeepL ส่งค่าว่างกลับมา");
            } else if (res.statusCode() == 401 || res.statusCode() == 403) {
                String err = "HTTP " + res.statusCode() + " (API Key ไม่ถูกต้อง)";
                if (applyCooldown) setCooldown("deepl", 30, err);
                return new AttemptOutcome(null, err);
            } else if (res.statusCode() == 429 || res.statusCode() == 456) {
                String err = "HTTP " + res.statusCode() + " (โควต้า/อัตราเต็ม)";
                if (applyCooldown) setCooldown("deepl", 15, err);
                return new AttemptOutcome(null, err);
            } else {
                String err = "HTTP " + res.statusCode() + ": " + previewBody(res.body());
                if (applyCooldown) setCooldown("deepl", 5, err);
                return new AttemptOutcome(null, err);
            }
        } catch (HttpTimeoutException e) {
            if (applyCooldown) setCooldown("deepl", 2, "DeepL Timeout");
            return new AttemptOutcome(null, "Timeout หลัง " + cloudTimeoutSec(cfg) + " วินาที");
        } catch (IOException e) {
            if (applyCooldown) setCooldown("deepl", 2, "DeepL I/O Error");
            return new AttemptOutcome(null, "เชื่อมต่อ DeepL ไม่ได้: " + e.getMessage());
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] DeepL เกิดข้อผิดพลาด: {}", AnonymousTranslator.DISPLAY_NAME, e.getMessage());
            return new AttemptOutcome(null, e.getMessage());
        }
    }

    private static AttemptOutcome callGemini(
            AIConfigFile cfg, List<TranslationEntry> entries, String targetLang, String glossaryHints, boolean applyCooldown
    ) {
        try {
            String model = (cfg.geminiModel == null || cfg.geminiModel.isBlank()) ? DEFAULT_GEMINI_MODEL : cfg.geminiModel.trim();
            if (model.toLowerCase(Locale.ROOT).startsWith("models/")) {
                model = model.substring("models/".length()).trim();
                if (model.isEmpty()) model = DEFAULT_GEMINI_MODEL;
            }
            if (model.indexOf('/') >= 0 || model.indexOf('?') >= 0 || model.indexOf('#') >= 0 || model.contains("..")) {
                if (applyCooldown) setCooldown("gemini", 15, "ชื่อโมเดลมีอักขระผิดรูป");
                return new AttemptOutcome(null, "ชื่อโมเดลมีรูปแบบไม่ถูกต้อง");
            }
            String key = (cfg.geminiApiKey == null) ? "" : cfg.geminiApiKey.trim();
            if (key.isEmpty()) return new AttemptOutcome(null, "ยังไม่ได้ใส่ API Key");

            String encodedModel = URLEncoder.encode(model, StandardCharsets.UTF_8).replace("+", "%20");
            String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + encodedModel
                    + ":generateContent";

            URI uri = parseHttpUri(url);
            if (uri == null) {
                if (applyCooldown) setCooldown("gemini", 15, "ชื่อโมเดลมีอักขระผิดรูป");
                return new AttemptOutcome(null, "ชื่อโมเดลมีรูปแบบไม่ถูกต้อง");
            }

            String recommendedThinking = resolveGeminiThinkingLevel(model);
            JsonObject payload = buildGeminiPayload(cfg, entries, targetLang, glossaryHints, recommendedThinking);
            HttpResponse<String> res = sendGeminiPost(uri, key, payload, cloudTimeoutSec(cfg));
            if (res.statusCode() == 400 && recommendedThinking != null) {
                JsonObject fallbackPayload = buildGeminiPayload(cfg, entries, targetLang, glossaryHints, null);
                res = sendGeminiPost(uri, key, fallbackPayload, cloudTimeoutSec(cfg));
            }

            if (res.statusCode() == 200) {
                String rawText = extractGeminiText(res.body());
                List<String> parsed = parseJsonBatchResponse(rawText, entries.size());
                if (hasAnyResult(parsed)) {
                    TranslationStatusHud.recordProviderSuccess("Gemini");
                    AnonymousTranslator.LOGGER.info("[{}] แปลผ่าน Gemini (JSON) สำเร็จ ({} ข้อความ)",
                            AnonymousTranslator.DISPLAY_NAME, countNonBlank(parsed));
                    return new AttemptOutcome(parsed, null);
                }
                AnonymousTranslator.LOGGER.warn("[{}] Gemini ไม่ได้ส่งคำแปลกลับมา (อาจติด Safety Filter หรือ JSON ผิดรูป) -> สลับไปใช้ตัวสำรอง",
                        AnonymousTranslator.DISPLAY_NAME);
                return new AttemptOutcome(null, "ไม่ได้รับคำแปล (ติด Safety Filter หรือ JSON ผิดรูป)");
            } else if (res.statusCode() == 401 || res.statusCode() == 403) {
                String err = "HTTP " + res.statusCode() + " (API Key/สิทธิ์ไม่ถูกต้อง)";
                if (applyCooldown) setCooldown("gemini", 30, err);
                return new AttemptOutcome(null, err);
            } else if (res.statusCode() == 404) {
                String err = "HTTP 404 (ไม่พบโมเดล " + model + ")";
                if (applyCooldown) setCooldown("gemini", 15, err);
                return new AttemptOutcome(null, err);
            } else if (res.statusCode() == 429 || res.statusCode() == 503) {
                String err = "HTTP " + res.statusCode() + " (โควต้า/อัตราเต็ม)";
                if (applyCooldown) setCooldown("gemini", 5, err);
                return new AttemptOutcome(null, err);
            } else if (res.statusCode() == 400) {
                String preview = previewBody(res.body());
                if (preview.toLowerCase(Locale.ROOT).contains("api key")) {
                    if (applyCooldown) setCooldown("gemini", 30, "API Key ไม่ถูกต้อง");
                    return new AttemptOutcome(null, "API Key ไม่ถูกต้อง");
                }
                AnonymousTranslator.LOGGER.warn("[{}] Gemini HTTP 400 (ข้ามชุดนี้): {}", AnonymousTranslator.DISPLAY_NAME, preview);
                return new AttemptOutcome(null, "HTTP 400: " + preview);
            } else {
                String err = "HTTP " + res.statusCode() + ": " + previewBody(res.body());
                if (applyCooldown) setCooldown("gemini", 5, err);
                return new AttemptOutcome(null, err);
            }
        } catch (HttpTimeoutException e) {
            if (applyCooldown) setCooldown("gemini", 2, "Gemini Timeout");
            return new AttemptOutcome(null, "Timeout หลัง " + cloudTimeoutSec(cfg) + " วินาที");
        } catch (IOException e) {
            if (applyCooldown) setCooldown("gemini", 2, "Gemini เชื่อมต่อไม่ได้");
            return new AttemptOutcome(null, "เชื่อมต่อ Gemini ไม่ได้: " + e.getMessage());
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] Gemini เกิดข้อผิดพลาด: {}", AnonymousTranslator.DISPLAY_NAME, e.getMessage());
            return new AttemptOutcome(null, e.getMessage());
        }
    }

    private static HttpResponse<String> sendGeminiPost(URI uri, String key, JsonObject payload, int timeoutSec) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(timeoutSec))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", key)
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                .build();
        return CLOUD_CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static String resolveGeminiThinkingLevel(String model) {
        if (model == null) return null;
        String lower = model.trim().toLowerCase(Locale.ROOT);
        if (lower.startsWith("gemini-3.") && (lower.contains("flash-lite") || lower.contains("flash"))) {
            return "MINIMAL";
        }
        if (lower.startsWith("gemini-3.") || lower.startsWith("gemini-4")) {
            return "LOW";
        }
        return null;
    }

    private static JsonObject buildGeminiPayload(
            AIConfigFile cfg, List<TranslationEntry> entries, String targetLang, String glossaryHints, String thinkingLevel
    ) {
        JsonObject sysPart = new JsonObject();
        sysPart.addProperty("text", buildSystemPrompt(cfg, targetLang, glossaryHints));
        JsonArray sysParts = new JsonArray();
        sysParts.add(sysPart);
        JsonObject systemInstruction = new JsonObject();
        systemInstruction.add("parts", sysParts);

        JsonObject userPart = new JsonObject();
        userPart.addProperty("text", buildUserJsonPayload(entries, targetLang));
        JsonArray userParts = new JsonArray();
        userParts.add(userPart);
        JsonObject userContent = new JsonObject();
        userContent.add("parts", userParts);

        JsonArray contents = new JsonArray();
        contents.add(userContent);

        JsonObject idProp = new JsonObject();
        idProp.addProperty("type", "INTEGER");
        JsonObject textProp = new JsonObject();
        textProp.addProperty("type", "STRING");

        JsonObject itemProps = new JsonObject();
        itemProps.add("id", idProp);
        itemProps.add("text", textProp);

        JsonArray itemReq = new JsonArray();
        itemReq.add("id");
        itemReq.add("text");

        JsonObject itemSchema = new JsonObject();
        itemSchema.addProperty("type", "OBJECT");
        itemSchema.add("properties", itemProps);
        itemSchema.add("required", itemReq);

        JsonObject translationsProp = new JsonObject();
        translationsProp.addProperty("type", "ARRAY");
        translationsProp.add("items", itemSchema);

        JsonObject rootProps = new JsonObject();
        rootProps.add("translations", translationsProp);

        JsonArray rootReq = new JsonArray();
        rootReq.add("translations");

        JsonObject responseSchema = new JsonObject();
        responseSchema.addProperty("type", "OBJECT");
        responseSchema.add("properties", rootProps);
        responseSchema.add("required", rootReq);

        JsonObject generationConfig = new JsonObject();
        generationConfig.addProperty("temperature", 0.2);
        generationConfig.addProperty("responseMimeType", "application/json");
        generationConfig.add("responseSchema", responseSchema);
        if (thinkingLevel != null) {
            JsonObject thinkingConfig = new JsonObject();
            thinkingConfig.addProperty("thinkingLevel", thinkingLevel);
            generationConfig.add("thinkingConfig", thinkingConfig);
        }

        JsonObject payload = new JsonObject();
        payload.add("systemInstruction", systemInstruction);
        payload.add("contents", contents);
        payload.add("generationConfig", generationConfig);
        return payload;
    }

    private static String extractGeminiText(String body) {
        if (body == null || body.isBlank()) return null;
        JsonElement root = JsonParser.parseString(body);
        if (!root.isJsonObject()) return null;
        JsonObject json = root.getAsJsonObject();
        if (!json.has("candidates") || !json.get("candidates").isJsonArray()) return null;
        JsonArray candidates = json.getAsJsonArray("candidates");
        if (candidates.isEmpty() || !candidates.get(0).isJsonObject()) return null;

        JsonObject firstCand = candidates.get(0).getAsJsonObject();
        if (!firstCand.has("content") || !firstCand.get("content").isJsonObject()) return null;
        JsonObject content = firstCand.getAsJsonObject("content");
        if (!content.has("parts") || !content.get("parts").isJsonArray()) return null;

        JsonArray parts = content.getAsJsonArray("parts");
        if (parts.isEmpty()) return null;

        StringBuilder out = new StringBuilder();
        for (JsonElement el : parts) {
            if (!el.isJsonObject()) continue;
            JsonObject partObj = el.getAsJsonObject();
            if (partObj.has("thought") && partObj.get("thought").isJsonPrimitive() && partObj.get("thought").getAsBoolean()) {
                continue;
            }
            if (partObj.has("text") && partObj.get("text").isJsonPrimitive()) {
                out.append(partObj.get("text").getAsString());
            }
        }
        return out.length() > 0 ? out.toString() : null;
    }

    private static AttemptOutcome callOpenAI(
            AIConfigFile cfg, List<TranslationEntry> entries, String targetLang, String glossaryHints, boolean applyCooldown
    ) {
        try {
            URI uri = parseHttpUri(cfg.openaiApiUrl);
            if (uri == null) {
                if (applyCooldown) setCooldown("openai", 10, "Endpoint URL ไม่ถูกต้อง");
                return new AttemptOutcome(null, "Endpoint URL ไม่ถูกต้อง");
            }

            String url = uri.toString();
            String model = cfg.openaiModel.trim();
            String key = (cfg.openaiApiKey == null) ? "" : cfg.openaiApiKey.trim();
            boolean isLocal = isLocalHostUrl(url);
            int timeout = isLocal ? localTimeoutSec(cfg) : cloudTimeoutSec(cfg);
            HttpClient client = isLocal ? LOCAL_CLIENT : CLOUD_CLIENT;
            boolean includeTemp = !isReasoningModel(model);

            HttpResponse<String> res = sendChatCompletionsRequest(client, uri, cfg, model, key, entries, targetLang, glossaryHints, timeout, true, includeTemp);
            if (res.statusCode() == 400 || res.statusCode() == 422) {
                res = sendChatCompletionsRequest(client, uri, cfg, model, key, entries, targetLang, glossaryHints, timeout, false, false);
            }

            if (res.statusCode() == 200) {
                String rawText = extractOpenAIContent(res.body());
                List<String> parsed = parseJsonBatchResponse(rawText, entries.size());
                if (hasAnyResult(parsed)) {
                    TranslationStatusHud.recordProviderSuccess(isLocal ? "Local OpenAI" : "OpenAI/Compat");
                    AnonymousTranslator.LOGGER.info("[{}] แปลผ่าน OpenAI/Compatible (JSON) สำเร็จ ({} ข้อความ)",
                            AnonymousTranslator.DISPLAY_NAME, countNonBlank(parsed));
                    return new AttemptOutcome(parsed, null);
                }
                AnonymousTranslator.LOGGER.warn("[{}] OpenAI ส่ง JSON ไม่ตรงโครงสร้าง -> สลับไปใช้ตัวสำรอง", AnonymousTranslator.DISPLAY_NAME);
                return new AttemptOutcome(null, "โมเดลส่ง JSON ไม่ตรงโครงสร้าง");
            } else if (res.statusCode() == 401 || res.statusCode() == 403) {
                String err = "HTTP " + res.statusCode() + " (API Key ไม่ถูกต้อง)";
                if (applyCooldown) setCooldown("openai", 30, err);
                return new AttemptOutcome(null, err);
            } else if (res.statusCode() == 404) {
                String err = "HTTP 404 (ไม่พบ Endpoint/โมเดล)";
                if (applyCooldown) setCooldown("openai", 15, err);
                return new AttemptOutcome(null, err);
            } else if (res.statusCode() == 429 || res.statusCode() == 503) {
                String err = "HTTP " + res.statusCode() + " (โควต้า/อัตราเต็ม)";
                if (applyCooldown) setCooldown("openai", 5, err);
                return new AttemptOutcome(null, err);
            } else {
                String err = "HTTP " + res.statusCode() + ": " + previewBody(res.body());
                if (applyCooldown) setCooldown("openai", 3, err);
                return new AttemptOutcome(null, err);
            }
        } catch (ConnectException | HttpConnectTimeoutException e) {
            if (applyCooldown) setCooldown("openai", 2, "เชื่อมต่อ Endpoint ไม่ได้");
            return new AttemptOutcome(null, "เชื่อมต่อ Endpoint ไม่ได้");
        } catch (HttpTimeoutException e) {
            if (applyCooldown) setCooldown("openai", 2, "OpenAI Timeout");
            return new AttemptOutcome(null, "Timeout");
        } catch (IOException e) {
            if (applyCooldown) setCooldown("openai", 2, "OpenAI I/O Error");
            return new AttemptOutcome(null, "ข้อผิดพลาดเครือข่าย: " + e.getMessage());
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] OpenAI เกิดข้อผิดพลาด: {}", AnonymousTranslator.DISPLAY_NAME, e.getMessage());
            return new AttemptOutcome(null, e.getMessage());
        }
    }

    private static boolean isReasoningModel(String model) {
        if (model == null) return false;
        String lower = model.trim().toLowerCase(Locale.ROOT);
        return lower.startsWith("o1") || lower.startsWith("o3") || lower.startsWith("o4") || lower.startsWith("o5")
                || lower.startsWith("gpt-5") || lower.startsWith("gpt-6");
    }

    private static HttpResponse<String> sendChatCompletionsRequest(
            HttpClient client, URI uri, AIConfigFile cfg, String model, String apiKey,
            List<TranslationEntry> entries, String targetLang, String glossaryHints,
            int timeoutSeconds, boolean useJsonMode, boolean includeTemperature
    ) throws Exception {
        JsonObject payload = new JsonObject();
        payload.addProperty("model", model);
        if (includeTemperature) {
            payload.addProperty("temperature", 0.2);
        }

        if (useJsonMode) {
            JsonObject responseFormat = new JsonObject();
            responseFormat.addProperty("type", "json_object");
            payload.add("response_format", responseFormat);
        }

        payload.add("messages", buildMessagesArray(cfg, entries, targetLang, glossaryHints));

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()));

        if (apiKey != null && !apiKey.isBlank()) {
            reqBuilder.header("Authorization", "Bearer " + apiKey);
        }

        return client.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> sendOllamaNativeRequest(
            URI uri, AIConfigFile cfg, String model, String apiKey,
            List<TranslationEntry> entries, String targetLang, String glossaryHints, int timeoutSeconds, boolean useJsonFormat
    ) throws Exception {
        JsonObject payload = new JsonObject();
        payload.addProperty("model", model);
        payload.addProperty("stream", false);

        if (useJsonFormat) {
            payload.addProperty("format", "json");
        }

        JsonObject options = new JsonObject();
        options.addProperty("temperature", 0.2);
        payload.add("options", options);
        payload.add("messages", buildMessagesArray(cfg, entries, targetLang, glossaryHints));

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()));

        if (apiKey != null && !apiKey.isBlank()) {
            reqBuilder.header("Authorization", "Bearer " + apiKey);
        }

        return LOCAL_CLIENT.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonArray buildMessagesArray(
            AIConfigFile cfg, List<TranslationEntry> entries, String targetLang, String glossaryHints
    ) {
        JsonArray messages = new JsonArray();

        JsonObject sysMsg = new JsonObject();
        sysMsg.addProperty("role", "system");
        sysMsg.addProperty("content", buildSystemPrompt(cfg, targetLang, glossaryHints));
        messages.add(sysMsg);

        JsonObject userMsg = new JsonObject();
        userMsg.addProperty("role", "user");
        userMsg.addProperty("content", buildUserJsonPayload(entries, targetLang));
        messages.add(userMsg);

        return messages;
    }

    private static String extractOpenAIContent(String body) {
        if (body == null || body.isBlank()) return null;
        JsonElement root = JsonParser.parseString(body);
        if (!root.isJsonObject()) return null;
        JsonObject json = root.getAsJsonObject();
        if (!json.has("choices") || !json.get("choices").isJsonArray()) return null;
        JsonArray choices = json.getAsJsonArray("choices");
        if (choices.isEmpty() || !candidatesObjectPresent(choices)) return null;
        JsonObject first = choices.get(0).getAsJsonObject();
        if (!first.has("message") || !first.get("message").isJsonObject()) return null;
        JsonObject msg = first.getAsJsonObject("message");
        if (msg.has("content") && msg.get("content").isJsonPrimitive()) {
            return msg.get("content").getAsString();
        }
        return null;
    }

    private static boolean candidatesObjectPresent(JsonArray arr) {
        return arr.get(0).isJsonObject();
    }

    private static String extractOllamaNativeContent(String body) {
        if (body == null || body.isBlank()) return null;
        JsonElement root = JsonParser.parseString(body);
        if (!root.isJsonObject()) return null;
        JsonObject json = root.getAsJsonObject();
        if (json.has("message") && json.get("message").isJsonObject()) {
            JsonObject msg = json.getAsJsonObject("message");
            if (msg.has("content") && msg.get("content").isJsonPrimitive()) {
                return msg.get("content").getAsString();
            }
        }
        return null;
    }

    private static String buildSystemPrompt(AIConfigFile cfg, String targetLang, String glossaryHints) {
        String langName = languageName(targetLang);
        String tone = normalizeTone(cfg != null ? cfg.translationTone : config.translationTone);
        StringBuilder sb = new StringBuilder();
        sb.append("You are a professional Minecraft & modded Minecraft translator. ");
        sb.append("Translate each entry's 'text' (from English, Thai, Chinese, Japanese, Korean, Russian, etc.) into natural, idiomatic ").append(langName);
        sb.append(" using its 'ctx' (context) for accuracy and terminology consistency across the batch (e.g. metal ingot vs leash, food vs block, concise nouns for items/blocks, short labels for UI). ");

        if (!"English".equals(langName)) {
            switch (tone) {
                case "rpg" -> sb.append("Style: Epic RPG & fantasy — use evocative, immersive wording suited for adventure, magic, and quests. ");
                case "tech" -> sb.append("Style: Technical & industrial — keep engineering/automation terms crisp and preserve common mod acronyms (ME, AE, RF, FE, EU) naturally. ");
                case "bilingual" -> sb.append("Style: Bilingual learner — for concise item/block/skill names (not long sentences), append the short English term in parentheses when helpful, e.g. 'แท่งเหล็ก (Iron Ingot)'. ");
                default -> {}
            }
        }

        if ("Thai".equals(langName)) {
            sb.append("Use natural Thai noun-first compound order (e.g. 'Iron Ingot' -> 'แท่งเหล็ก', 'Copper Ore' -> 'แร่ทองแดง'), avoid literal 'การ...' or 'ของ...' unless natural, and NEVER mix Chinese/Japanese/Korean characters into Thai output. ");
        }
        if (glossaryHints != null && !glossaryHints.isBlank()) {
            sb.append("Preferred terminology: ").append(glossaryHints).append(". ");
        }
        sb.append("CRITICAL: Keep all placeholders like {{AT0}}, {{AT1}}, {{N0}}, {{N1}}, {{R0}}, {{R1}} completely intact without translating, altering, or removing them. ");
        sb.append("Preserve each item's exact 0-based 'id'. Return ONLY valid JSON matching: {\"translations\":[{\"id\":0,\"text\":\"...\"}]}.");
        return sb.toString();
    }

    private static String buildUserJsonPayload(List<TranslationEntry> entries, String targetLang) {
        JsonObject root = new JsonObject();
        root.addProperty("target_language", languageName(targetLang));

        JsonArray items = new JsonArray();
        for (int idx = 0; idx < entries.size(); idx++) {
            TranslationEntry entry = entries.get(idx);
            JsonObject item = new JsonObject();
            item.addProperty("id", idx);
            item.addProperty("ctx", (entry.context() == null || entry.context().isBlank()) ? "game" : entry.context());
            item.addProperty("text", entry.text());
            items.add(item);
        }
        root.add("items", items);
        return COMPACT_GSON.toJson(root);
    }

    static List<String> parseJsonBatchResponse(String rawText, int expectedSize) {
        if (rawText == null || rawText.isBlank() || expectedSize <= 0) return null;

        String jsonSlice = extractJsonSlice(rawText);
        if (jsonSlice == null) return null;

        try {
            JsonElement root = JsonParser.parseString(jsonSlice);
            JsonArray arr = null;
            JsonObject mapFallback = null;

            if (root.isJsonObject()) {
                JsonObject obj = root.getAsJsonObject();
                if (obj.has("translations")) {
                    JsonElement transEl = obj.get("translations");
                    if (transEl.isJsonArray()) {
                        arr = transEl.getAsJsonArray();
                    } else if (transEl.isJsonObject()) {
                        mapFallback = transEl.getAsJsonObject();
                    }
                } else {
                    for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                        if (entry.getValue().isJsonArray()) {
                            arr = entry.getValue().getAsJsonArray();
                            break;
                        }
                    }
                    if (arr == null) {
                        mapFallback = obj;
                    }
                }
            } else if (root.isJsonArray()) {
                arr = root.getAsJsonArray();
            }

            List<ParsedItem> items = new ArrayList<>();
            boolean hasZeroId = false;
            int minExplicitId = Integer.MAX_VALUE;
            int maxExplicitId = Integer.MIN_VALUE;
            int explicitCount = 0;

            if (arr != null && !arr.isEmpty()) {
                for (int idx = 0; idx < arr.size(); idx++) {
                    JsonElement el = arr.get(idx);
                    if (el.isJsonObject()) {
                        JsonObject item = el.getAsJsonObject();
                        int id = idx;
                        boolean hasExplicit = false;
                        if (item.has("id") && item.get("id").isJsonPrimitive()) {
                            try {
                                id = item.get("id").getAsInt();
                                hasExplicit = true;
                                explicitCount++;
                                if (id == 0) hasZeroId = true;
                                if (id < minExplicitId) minExplicitId = id;
                                if (id > maxExplicitId) maxExplicitId = id;
                            } catch (Exception ignored) {}
                        }
                        String text = null;
                        if (item.has("text") && item.get("text").isJsonPrimitive()) {
                            text = item.get("text").getAsString();
                        } else if (item.has("translation") && item.get("translation").isJsonPrimitive()) {
                            text = item.get("translation").getAsString();
                        }
                        if (text != null && !text.isBlank()) {
                            items.add(new ParsedItem(id, hasExplicit, text));
                        }
                    } else if (el.isJsonPrimitive() && idx < expectedSize) {
                        String text = el.getAsString();
                        if (text != null && !text.isBlank()) {
                            items.add(new ParsedItem(idx, false, text));
                        }
                    }
                }
            } else if (mapFallback != null && mapFallback.size() > 0) {
                for (Map.Entry<String, JsonElement> entry : mapFallback.entrySet()) {
                    if (!entry.getValue().isJsonPrimitive()) continue;
                    String text = entry.getValue().getAsString();
                    if (text == null || text.isBlank()) continue;
                    try {
                        int id = Integer.parseInt(entry.getKey().trim());
                        explicitCount++;
                        if (id == 0) hasZeroId = true;
                        if (id < minExplicitId) minExplicitId = id;
                        if (id > maxExplicitId) maxExplicitId = id;
                        items.add(new ParsedItem(id, true, text));
                    } catch (NumberFormatException ignored) {}
                }
            }

            if (items.isEmpty()) return null;

            boolean oneBasedShift = explicitCount > 0
                    && !hasZeroId
                    && minExplicitId == 1
                    && (maxExplicitId == expectedSize
                    || (explicitCount >= 2 && maxExplicitId <= expectedSize && maxExplicitId == explicitCount));

            String[] mapped = new String[expectedSize];
            int hitCount = 0;
            for (ParsedItem parsed : items) {
                int targetId = (oneBasedShift && parsed.explicitId()) ? (parsed.rawId() - 1) : parsed.rawId();
                if (targetId >= 0 && targetId < expectedSize) {
                    mapped[targetId] = parsed.text();
                    hitCount++;
                }
            }

            return (hitCount > 0) ? Arrays.asList(mapped) : null;
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.debug("[{}] แกะ JSON คำตอบไม่สำเร็จ: {}", AnonymousTranslator.DISPLAY_NAME, e.getMessage());
            return null;
        }
    }

    static String extractJsonSlice(String rawText) {
        String cleaned = THINK_BLOCK.matcher(rawText).replaceAll("").trim();

        int closeThink = cleaned.toLowerCase(Locale.ROOT).lastIndexOf("</think>");
        if (closeThink >= 0) {
            String afterThink = cleaned.substring(closeThink + "</think>".length()).trim();
            if (!afterThink.isEmpty()) {
                cleaned = afterThink;
            }
        }

        int unclosedThink = cleaned.toLowerCase(Locale.ROOT).indexOf("<think>");
        if (unclosedThink >= 0) {
            int transIdx = cleaned.indexOf("\"translations\"");
            if (transIdx > unclosedThink) {
                int brace = cleaned.lastIndexOf('{', transIdx);
                if (brace > unclosedThink) {
                    cleaned = cleaned.substring(brace).trim();
                }
            } else {
                return null;
            }
        }

        if (cleaned.startsWith("```")) {
            int firstNewline = cleaned.indexOf('\n');
            if (firstNewline >= 0) {
                cleaned = cleaned.substring(firstNewline + 1);
            }
            if (cleaned.endsWith("```")) {
                cleaned = cleaned.substring(0, cleaned.length() - 3);
            }
            cleaned = cleaned.trim();
        }

        int transPos = cleaned.indexOf("\"translations\"");
        if (transPos >= 0) {
            int start = cleaned.lastIndexOf('{', transPos);
            while (start >= 0) {
                if (!isDoubleBrace(cleaned, start, '{')) {
                    int end = findMatchingClose(cleaned, start, '{', '}');
                    if (end > transPos) {
                        String candidate = cleaned.substring(start, end + 1);
                        if (isValidJson(candidate)) {
                            return candidate;
                        }
                    }
                }
                start = (start > 0) ? cleaned.lastIndexOf('{', start - 1) : -1;
            }
        }

        for (int i = 0; i < cleaned.length(); i++) {
            char c = cleaned.charAt(i);
            if (c == '{' && !isDoubleBrace(cleaned, i, '{')) {
                int end = findMatchingClose(cleaned, i, '{', '}');
                if (end > i) {
                    String candidate = cleaned.substring(i, end + 1);
                    if (isValidJson(candidate)) {
                        return candidate;
                    }
                }
            } else if (c == '[' && !isDoubleBrace(cleaned, i, '[')) {
                int end = findMatchingClose(cleaned, i, '[', ']');
                if (end > i) {
                    String candidate = cleaned.substring(i, end + 1);
                    if (isValidJson(candidate)) {
                        return candidate;
                    }
                }
            }
        }
        return null;
    }

    private static boolean isDoubleBrace(String s, int index, char brace) {
        return (index + 1 < s.length() && s.charAt(index + 1) == brace)
                || (index > 0 && s.charAt(index - 1) == brace);
    }

    private static int findMatchingClose(String s, int openIdx, char openChar, char closeChar) {
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = openIdx; i < s.length(); i++) {
            char c = s.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (inString) {
                if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == openChar) {
                depth++;
            } else if (c == closeChar) {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static boolean isValidJson(String candidate) {
        try {
            JsonElement el = JsonParser.parseString(candidate);
            return el != null && (el.isJsonObject() || el.isJsonArray());
        } catch (Exception ignored) {
            return false;
        }
    }

    private static int countNonBlank(List<String> list) {
        int count = 0;
        for (String s : list) {
            if (s != null && !s.isBlank()) count++;
        }
        return count;
    }

    private static String languageName(String targetLang) {
        if (targetLang == null || targetLang.isBlank()) return "Thai";
        String lower = targetLang.toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "en", "en_us", "en-us" -> "English";
            case "th" -> "Thai";
            case "ja" -> "Japanese";
            case "ko" -> "Korean";
            case "zh", "zh-cn", "zh_cn" -> "Simplified Chinese";
            case "zh-tw", "zh_tw" -> "Traditional Chinese";
            case "vi" -> "Vietnamese";
            case "id" -> "Indonesian";
            case "ru" -> "Russian";
            case "uk" -> "Ukrainian";
            case "fr" -> "French";
            case "de" -> "German";
            case "es" -> "Spanish";
            case "pt", "pt-pt", "pt_pt" -> "Portuguese";
            case "pt-br", "pt_br" -> "Brazilian Portuguese";
            default -> "the language code '" + targetLang + "'";
        };
    }

    private static String deeplTargetLang(String targetLang) {
        if (targetLang == null || targetLang.isBlank()) return "TH";
        String lower = targetLang.toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "en", "en_us", "en-us" -> "EN";
            case "zh-cn", "zh_cn" -> "ZH-HANS";
            case "zh-tw", "zh_tw" -> "ZH-HANT";
            case "pt-br", "pt_br" -> "PT-BR";
            case "pt-pt", "pt_pt" -> "PT-PT";
            default -> targetLang.toUpperCase(Locale.ROOT);
        };
    }

    private static String previewBody(String body) {
        if (body == null || body.isBlank()) return "";
        String clean = body.replaceAll("\\s+", " ").trim();
        return clean.length() > 160 ? clean.substring(0, 160) + "..." : clean;
    }
}