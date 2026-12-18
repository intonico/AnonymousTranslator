package org.intonico.anonymoustranslator;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

public final class PrefetchScanner {

    public record PrefetchItem(String cacheKey, String sourceText, String context) {}

    public record Snapshot(
            String targetMcLang,
            Path gameDir,
            Map<ResourceLocation, Resource> enLangFiles,
            Map<ResourceLocation, Resource> targetLangFiles,
            Map<ResourceLocation, Resource> patchouliClientFiles,
            Map<ResourceLocation, Resource> patchouliServerFiles,
            Map<ResourceLocation, Resource> guideMdFiles,
            Map<ResourceLocation, Resource> mantleBookFiles,
            Map<ResourceLocation, Resource> txtBookFiles,
            Map<ResourceLocation, Resource> modonomiconFiles,
            Map<ResourceLocation, Resource> advancementJsonFiles,
            List<String> clientAdvancementLiterals,
            List<String> clientQuestLiterals
    ) {}

    public record ScanResult(
            List<PrefetchItem> items,
            int langCount,
            int questCount,
            int bookCount,
            int advancementCount,
            int skippedExistingTarget
    ) {}

    private static final Set<String> OTHER_BOOK_LOCALES = Set.of(
            "zh_cn", "zh_tw", "zh_hk", "ja_jp", "ko_kr", "ru_ru", "uk_ua", "be_by", "bg_bg",
            "de_de", "de_at", "de_ch", "fr_fr", "fr_ca", "es_es", "es_mx", "es_ar",
            "pt_br", "pt_pt", "it_it", "pl_pl", "tr_tr", "vi_vn", "id_id", "th_th",
            "nl_nl", "sv_se", "cs_cz", "hu_hu", "da_dk", "fi_fi", "no_no", "nb_no",
            "el_gr", "ar_sa", "he_il", "ro_ro", "sk_sk", "hr_hr", "sl_si", "sr_sp",
            "et_ee", "lv_lv", "lt_lt", "hi_in", "en_pt"
    );

    private static final Pattern LANG_PLACEHOLDERS = Pattern.compile(
            "%%|(?<![\\d}])%(?:\\d+\\$)?[-#+0,(]*\\d*(?:\\.\\d+)?[bBhHsScCdoxXeEfgGaA]|\\$\\([^)]*\\)|\\{[^{}]+\\}|§x(?:§[0-9a-fA-F]){6}|§[0-9a-fk-orxKORX]"
    );
    private static final Pattern MDX_INLINE_TAG = Pattern.compile("</?[A-Z][A-Za-z0-9]*(?:\\s[^>]*)?/?>");
    private static final Pattern ANY_MARKUP_TAG = Pattern.compile("<!--.*?-->|</?[A-Za-z][A-Za-z0-9_-]*(?:\\s[^>]*)?/?>");
    private static final Pattern CITADEL_INLINE_TAG = Pattern.compile("<(?:entity|item|recipe|image|NEWLINE)[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern I18N_DOTTED_KEY = Pattern.compile("^[a-z0-9_.-]+\\.[a-z0-9_.-]+$");

    private PrefetchScanner() {}

    private static Map<ResourceLocation, Resource> safeListResources(
            ResourceManager rm,
            String directory,
            Predicate<ResourceLocation> filter
    ) {
        if (rm == null) return Map.of();
        try {
            return rm.listResources(directory, filter);
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.debug("[{}] ข้ามโฟลเดอร์ '{}' ขณะสแกน: {}", AnonymousTranslator.DISPLAY_NAME, directory, e.getMessage());
            return Map.of();
        }
    }

    public static Snapshot captureSnapshot(Minecraft client, PrefetchManager.Scope scope) {
        return captureSnapshot(client, scope, null);
    }

    public static Snapshot captureSnapshot(Minecraft client, PrefetchManager.Scope scope, String modFilter) {
        String mod = normalizeModFilter(modFilter);
        String mcLang = TranslationManager.getMinecraftLang();
        if (mcLang == null || mcLang.isBlank()) mcLang = "en_us";
        String targetFile = mcLang.toLowerCase(Locale.ROOT) + ".json";

        ResourceManager clientRm = client.getResourceManager();
        MinecraftServer server = client.getSingleplayerServer();

        Map<ResourceLocation, Resource> enLang = Map.of();
        Map<ResourceLocation, Resource> targetLang = Map.of();
        Map<ResourceLocation, Resource> patchouliClient = Map.of();
        Map<ResourceLocation, Resource> patchouliServer = Map.of();
        Map<ResourceLocation, Resource> guideMd = Map.of();
        Map<ResourceLocation, Resource> mantleBooks = Map.of();
        Map<ResourceLocation, Resource> txtBooks = Map.of();
        Map<ResourceLocation, Resource> modonomicons = Map.of();
        Map<ResourceLocation, Resource> advJsons = Map.of();
        List<String> clientAdvLiterals = new ArrayList<>();
        List<String> clientQuestLiterals = new ArrayList<>();

        if (scope == PrefetchManager.Scope.ALL
                || scope == PrefetchManager.Scope.LANG
                || scope == PrefetchManager.Scope.ITEMS) {
            enLang = safeListResources(clientRm, "lang",
                    loc -> (loc.getPath().endsWith("/en_us.json") || loc.getPath().equals("lang/en_us.json"))
                            && (mod == null || loc.getNamespace().equalsIgnoreCase(mod)));
            if (!"en_us".equalsIgnoreCase(mcLang)) {
                targetLang = safeListResources(clientRm, "lang",
                        loc -> loc.getPath().endsWith("/" + targetFile) || loc.getPath().equals("lang/" + targetFile));
            }
        }

        if ((scope == PrefetchManager.Scope.ALL || scope == PrefetchManager.Scope.QUESTS)
                && (mod == null || "ftbquests".equals(mod))) {
            if (!ModFilterManager.isNamespaceIgnored("ftbquests")) {
                captureClientFtbQuests(clientQuestLiterals);
            }
        }

        if (scope == PrefetchManager.Scope.ALL || scope == PrefetchManager.Scope.BOOKS) {
            patchouliClient = safeListResources(clientRm, "patchouli_books",
                    loc -> loc.getPath().endsWith(".json") && matchesModFilter(loc, mod));
            if (server != null) {
                patchouliServer = safeListResources(server.getResourceManager(), "patchouli_books",
                        loc -> loc.getPath().endsWith(".json") && matchesModFilter(loc, mod));
                modonomicons = safeListResources(server.getResourceManager(), "modonomicons",
                        loc -> loc.getPath().endsWith(".json") && matchesModFilter(loc, mod));
            }
            Map<ResourceLocation, Resource> collectedGuides = new LinkedHashMap<>();
            for (String guideDir : new String[]{"ae2guide", "guides", "guideme", "guidebook", "guide"}) {
                collectedGuides.putAll(safeListResources(clientRm, guideDir,
                        loc -> loc.getPath().endsWith(".md") && matchesModFilter(loc, mod)));
            }
            guideMd = collectedGuides;

            mantleBooks = safeListResources(clientRm, "book",
                    loc -> loc.getPath().endsWith(".json") && matchesModFilter(loc, mod));

            Map<ResourceLocation, Resource> collectedTxt = new LinkedHashMap<>();
            for (String txtDir : new String[]{"book", "books", "manual"}) {
                collectedTxt.putAll(safeListResources(clientRm, txtDir,
                        loc -> loc.getPath().endsWith(".txt") && matchesModFilter(loc, mod)));
            }
            txtBooks = collectedTxt;
        }

        if (scope == PrefetchManager.Scope.ALL || scope == PrefetchManager.Scope.ADVANCEMENTS) {
            if (server != null) {
                advJsons = safeListResources(server.getResourceManager(), "advancements",
                        loc -> loc.getPath().endsWith(".json") && (mod == null || loc.getNamespace().equalsIgnoreCase(mod)));
            }
            if (client.player != null && client.player.connection != null) {
                TranslationManager.pushSkipLiterals();
                try {
                    Collection<Advancement> all = client.player.connection.getAdvancements().getAdvancements().getAllAdvancements();
                    for (Advancement adv : all) {
                        if (adv.getId() != null) {
                            String advNs = adv.getId().getNamespace();
                            if (ModFilterManager.isNamespaceIgnored(advNs)) continue;
                            if (mod != null && !advNs.equalsIgnoreCase(mod)) continue;
                        } else if (mod != null) {
                            continue;
                        }
                        DisplayInfo info = adv.getDisplay();
                        if (info == null) continue;
                        collectLiteralComponentText(info.getTitle(), clientAdvLiterals);
                        collectLiteralComponentText(info.getDescription(), clientAdvLiterals);
                    }
                } catch (Exception ignored) {
                } finally {
                    TranslationManager.popSkipLiterals();
                }
            }
        }

        return new Snapshot(
                mcLang.toLowerCase(Locale.ROOT),
                client.gameDirectory.toPath(),
                enLang,
                targetLang,
                patchouliClient,
                patchouliServer,
                guideMd,
                mantleBooks,
                txtBooks,
                modonomicons,
                advJsons,
                clientAdvLiterals,
                clientQuestLiterals
        );
    }

    private static String normalizeModFilter(String modFilter) {
        if (modFilter == null || modFilter.isBlank()) return null;
        return modFilter.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean matchesModFilter(ResourceLocation loc, String mod) {
        if (mod == null) return true;
        if (loc.getNamespace().equalsIgnoreCase(mod)) return true;
        String lowerPath = loc.getPath().toLowerCase(Locale.ROOT);
        return lowerPath.contains("/" + mod + "/") || lowerPath.startsWith(mod + "/");
    }

    private static void captureClientFtbQuests(List<String> out) {
        try {
            Class<?> clientFileCls = Class.forName("dev.ftb.mods.ftbquests.client.ClientQuestFile");
            Field instField = clientFileCls.getField("INSTANCE");
            Object questFile = instField.get(null);
            if (questFile == null) {
                return;
            }

            invokeForAll(questFile, "forAllChapterGroups", group -> collectQuestObjectStrings(group, out));
            invokeForAll(questFile, "forAllChapters", chapter -> {
                collectQuestObjectStrings(chapter, out);
                collectStringOrListMember(chapter, out, "getRawSubtitle", "subtitle", "rawSubtitle");
            });
            invokeForAll(questFile, "forAllQuests", quest -> {
                collectQuestObjectStrings(quest, out);
                collectStringOrListMember(quest, out, "getRawSubtitle", "subtitle", "rawSubtitle");
                collectStringOrListMember(quest, out, "getRawDescription", "rawDescription", "description");

                collectSubObjects(quest, out, "getTasks", "tasks");
                collectSubObjects(quest, out, "getRewards", "rewards");
            });
        } catch (ClassNotFoundException ignored) {
        } catch (Throwable t) {
            AnonymousTranslator.LOGGER.debug("[{}] อ่าน FTB Quests จาก ClientQuestFile ไม่สำเร็จ: {}",
                    AnonymousTranslator.DISPLAY_NAME, t.getMessage());
        }
    }

    private static void invokeForAll(Object questFile, String methodName, Consumer<Object> consumer) {
        try {
            Method m = questFile.getClass().getMethod(methodName, Consumer.class);
            m.invoke(questFile, consumer);
        } catch (Throwable ignored) {}
    }

    private static void collectSubObjects(Object quest, List<String> out, String methodName, String fieldName) {
        Object col = invokeNoArg(quest, methodName);
        if (col == null) {
            col = readField(quest, fieldName);
        }
        if (col instanceof Iterable<?> iter) {
            for (Object item : iter) {
                collectQuestObjectStrings(item, out);
            }
        }
    }

    private static void collectQuestObjectStrings(Object obj, List<String> out) {
        if (obj == null) return;
        collectStringOrListMember(obj, out, "getRawTitle", "rawTitle", "title");
    }

    private static void collectStringOrListMember(Object obj, List<String> out, String methodName, String... fieldNames) {
        Object val = invokeNoArg(obj, methodName);
        if (val == null) {
            for (String f : fieldNames) {
                val = readField(obj, f);
                if (val != null) break;
            }
        }
        if (val instanceof String s) {
            if (!s.isBlank()) out.add(s);
        } else if (val instanceof Iterable<?> list) {
            for (Object item : list) {
                if (item instanceof String s && !s.isBlank()) {
                    out.add(s);
                }
            }
        }
    }

    private static Object invokeNoArg(Object target, String name) {
        try {
            Method m = target.getClass().getMethod(name);
            m.setAccessible(true);
            return m.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object readField(Object target, String name) {
        for (Class<?> cur = target.getClass(); cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            try {
                Field f = cur.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException ignored) {
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static void collectLiteralComponentText(Component comp, List<String> out) {
        if (comp == null) return;
        if (comp.getContents() instanceof TranslatableContents) {
            return;
        }
        if (comp.getContents() instanceof LiteralContents) {
            if (comp.getSiblings().isEmpty() || !containsTranslatableDescendant(comp)) {
                String s = comp.getString();
                if (s != null && !s.isBlank()) {
                    out.add(s);
                }
                return;
            }
        } else if (!comp.getSiblings().isEmpty() && !containsTranslatableDescendant(comp)) {
            String s = comp.getString();
            if (s != null && !s.isBlank()) {
                out.add(s);
            }
            return;
        }
        for (Component sib : comp.getSiblings()) {
            collectLiteralComponentText(sib, out);
        }
    }

    private static boolean containsTranslatableDescendant(Component comp) {
        for (Component sib : comp.getSiblings()) {
            if (sib.getContents() instanceof TranslatableContents || containsTranslatableDescendant(sib)) {
                return true;
            }
        }
        return false;
    }

    public static ScanResult scan(Snapshot snap, PrefetchManager.Scope scope) {
        return scan(snap, scope, null);
    }

    public static ScanResult scan(Snapshot snap, PrefetchManager.Scope scope, String modFilter) {
        String mod = normalizeModFilter(modFilter);
        Map<String, PrefetchItem> unique = new LinkedHashMap<>();
        int[] skippedExisting = {0};

        int langCount = 0;
        int questCount = 0;
        int bookCount = 0;
        int advCount = 0;

        if (scope == PrefetchManager.Scope.ALL
                || scope == PrefetchManager.Scope.LANG
                || scope == PrefetchManager.Scope.ITEMS) {
            langCount = scanLangFiles(snap, scope, mod, unique, skippedExisting);
        }
        if (scope == PrefetchManager.Scope.ALL || scope == PrefetchManager.Scope.QUESTS) {
            if (mod == null || "ftbquests".equals(mod)) {
                questCount += scanFtbQuests(snap, unique, skippedExisting);
            }
            if (mod == null || "heracles".equals(mod)) {
                questCount += scanHeraclesQuests(snap, unique);
            }
        }
        if (scope == PrefetchManager.Scope.ALL || scope == PrefetchManager.Scope.BOOKS) {
            bookCount = scanBooks(snap, mod, unique, skippedExisting);
        }
        if (scope == PrefetchManager.Scope.ALL || scope == PrefetchManager.Scope.ADVANCEMENTS) {
            advCount = scanAdvancements(snap, mod, unique);
        }

        return new ScanResult(
                new ArrayList<>(unique.values()),
                langCount,
                questCount,
                bookCount,
                advCount,
                skippedExisting[0]
        );
    }

    private static int scanLangFiles(
            Snapshot snap,
            PrefetchManager.Scope scope,
            String mod,
            Map<String, PrefetchItem> unique,
            int[] skippedExisting
    ) {
        Map<String, String> existingTarget = new HashMap<>();
        for (Resource res : snap.targetLangFiles().values()) {
            readJsonLang(res, existingTarget);
        }

        boolean explicitMinecraft = "minecraft".equals(mod);
        boolean itemsOnly = (scope == PrefetchManager.Scope.ITEMS);
        int added = 0;

        for (Map.Entry<ResourceLocation, Resource> entry : snap.enLangFiles().entrySet()) {
            ResourceLocation id = entry.getKey();
            if (mod != null && !id.getNamespace().equalsIgnoreCase(mod)) {
                continue;
            }
            if (!explicitMinecraft && !AnonymousTranslatorConfig.get().translateVanilla && "minecraft".equals(id.getNamespace())) {
                continue;
            }
            if (ModFilterManager.isNamespaceIgnored(id.getNamespace())) {
                continue;
            }

            Map<String, String> enMap = new LinkedHashMap<>();
            readJsonLang(entry.getValue(), enMap);

            for (Map.Entry<String, String> kv : enMap.entrySet()) {
                String key = kv.getKey();
                String val = kv.getValue();
                if (itemsOnly && !key.startsWith("item.") && !key.startsWith("block.")) {
                    continue;
                }
                if (val == null || val.isBlank() || TranslationManager.hasCached(key)) {
                    continue;
                }
                boolean excluded = explicitMinecraft
                        ? (key.startsWith("enchantment.level.") || key.startsWith("potion.potency.") || ModFilterManager.isKeyIgnored(key))
                        : TranslationManager.isKeyExcluded(key);
                if (excluded || TranslationManager.isAlreadyInTargetScript(val)) {
                    continue;
                }
                if (!hasTranslatableLangWords(val)) {
                    continue;
                }

                String existing = existingTarget.get(key);
                if (existing != null && !existing.isBlank() && !existing.equals(val)) {
                    skippedExisting[0]++;
                    continue;
                }

                if (!unique.containsKey(key)) {
                    unique.put(key, new PrefetchItem(key, val, TranslationContext.describe(key, val)));
                    added++;
                }
            }
        }
        return added;
    }

    private static boolean hasTranslatableLangWords(String val) {
        String stripped = LANG_PLACEHOLDERS.matcher(val).replaceAll(" ");
        int run = 0;
        for (int i = 0; i < stripped.length(); ) {
            int cp = stripped.codePointAt(i);
            if (!IconPreserver.isIconGlyph(cp) && Character.isLetter(cp)) {
                run++;
                if (run >= 2) return true;
                if (cp >= 0x4E00 && cp <= 0x9FFF) return true;
            } else {
                run = 0;
            }
            i += Character.charCount(cp);
        }
        return false;
    }

    private static void readJsonLang(Resource resource, Map<String, String> out) {
        try (InputStream in = resource.open();
             InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (root != null && root.isJsonObject()) {
                for (Map.Entry<String, JsonElement> prop : root.getAsJsonObject().entrySet()) {
                    if (prop.getValue().isJsonPrimitive()) {
                        out.put(prop.getKey(), prop.getValue().getAsString());
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    private static int scanFtbQuests(Snapshot snap, Map<String, PrefetchItem> unique, int[] skippedExisting) {
        if (ModFilterManager.isNamespaceIgnored("ftbquests")) {
            return 0;
        }
        int added = 0;

        for (String syncedText : snap.clientQuestLiterals()) {
            if (addFtbLiteral(syncedText, unique)) {
                added++;
            }
        }

        Path questsRoot = snap.gameDir().resolve("config").resolve("ftbquests").resolve("quests");
        if (!Files.isDirectory(questsRoot)) {
            return added;
        }

        Map<String, String> targetLangSnbt = new HashMap<>();
        Path langDir = questsRoot.resolve("lang");
        if (Files.isDirectory(langDir)) {
            Path targetLangFile = langDir.resolve(snap.targetMcLang() + ".snbt");
            if (Files.isRegularFile(targetLangFile)) {
                readSnbtLangFile(targetLangFile, targetLangSnbt);
            }
            Path targetLangSubDir = langDir.resolve(snap.targetMcLang());
            if (Files.isDirectory(targetLangSubDir)) {
                try (Stream<Path> walk = Files.walk(targetLangSubDir)) {
                    walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".snbt"))
                            .forEach(p -> readSnbtLangFile(p, targetLangSnbt));
                } catch (Exception ignored) {}
            }
        }

        try (Stream<Path> walk = Files.walk(questsRoot)) {
            List<Path> snbtFiles = walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".snbt")).toList();
            for (Path file : snbtFiles) {
                String normalized = file.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
                boolean isLangFolder = normalized.contains("/lang/");
                if (isLangFolder) {
                    boolean isEnUsLang = normalized.endsWith("/lang/en_us.snbt") || normalized.contains("/lang/en_us/");
                    if (!isEnUsLang) {
                        continue;
                    }
                    Map<String, String> enSnbt = new LinkedHashMap<>();
                    readSnbtLangFile(file, enSnbt);
                    for (Map.Entry<String, String> kv : enSnbt.entrySet()) {
                        String existing = targetLangSnbt.get(kv.getKey());
                        if (existing != null && !existing.isBlank() && !existing.equals(kv.getValue())) {
                            skippedExisting[0]++;
                            continue;
                        }
                        if (addFtbLiteral(kv.getValue(), unique)) {
                            added++;
                        }
                    }
                } else {
                    try {
                        String content = Files.readString(file, StandardCharsets.UTF_8);
                        for (String rawText : extractSnbtQuestStrings(content)) {
                            if (addFtbLiteral(rawText, unique)) {
                                added++;
                            }
                        }
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.debug("[{}] สแกน FTB Quests ไม่สำเร็จ: {}", AnonymousTranslator.DISPLAY_NAME, e.getMessage());
        }
        return added;
    }

    private static int scanHeraclesQuests(Snapshot snap, Map<String, PrefetchItem> unique) {
        if (ModFilterManager.isNamespaceIgnored("heracles")) {
            return 0;
        }
        Path heraclesRoot = snap.gameDir().resolve("config").resolve("heracles").resolve("quests");
        if (!Files.isDirectory(heraclesRoot)) {
            return 0;
        }

        int added = 0;
        try (Stream<Path> walk = Files.walk(heraclesRoot)) {
            List<Path> files = walk.filter(p -> Files.isRegularFile(p) && p.toString().toLowerCase(Locale.ROOT).endsWith(".json")).toList();
            for (Path file : files) {
                try {
                    String jsonStr = Files.readString(file, StandardCharsets.UTF_8);
                    JsonElement root = JsonParser.parseString(jsonStr);
                    if (root == null || !root.isJsonObject()) continue;
                    JsonObject obj = root.getAsJsonObject();

                    if (obj.has("display") && obj.get("display").isJsonObject()) {
                        JsonObject display = obj.getAsJsonObject("display");
                        added += extractHeraclesTextElement(display.get("title"), unique);
                        added += extractHeraclesTextElement(display.get("subtitle"), unique);
                        added += extractHeraclesTextElement(display.get("description"), unique);
                    }
                    if (obj.has("tasks") && obj.get("tasks").isJsonObject()) {
                        for (Map.Entry<String, JsonElement> entry : obj.getAsJsonObject("tasks").entrySet()) {
                            if (entry.getValue().isJsonObject()) {
                                added += extractHeraclesTextElement(entry.getValue().getAsJsonObject().get("title"), unique);
                            }
                        }
                    }
                    if (obj.has("rewards") && obj.get("rewards").isJsonObject()) {
                        for (Map.Entry<String, JsonElement> entry : obj.getAsJsonObject("rewards").entrySet()) {
                            if (entry.getValue().isJsonObject()) {
                                added += extractHeraclesTextElement(entry.getValue().getAsJsonObject().get("title"), unique);
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.debug("[{}] สแกน Heracles Quests ไม่สำเร็จ: {}", AnonymousTranslator.DISPLAY_NAME, e.getMessage());
        }
        return added;
    }

    private static int extractHeraclesTextElement(JsonElement el, Map<String, PrefetchItem> unique) {
        if (el == null || el.isJsonNull()) return 0;
        if (el.isJsonPrimitive()) {
            String raw = el.getAsString();
            if (raw != null && !looksLikeBookI18nKey(raw)) {
                return addLiteralCandidate(TranslationManager.unwrapSoftBreaks(raw), "quest", unique) ? 1 : 0;
            }
            return 0;
        }
        int added = 0;
        if (el.isJsonArray()) {
            for (JsonElement item : el.getAsJsonArray()) {
                added += extractHeraclesTextElement(item, unique);
            }
            return added;
        }
        if (el.isJsonObject()) {
            JsonObject obj = el.getAsJsonObject();
            if (obj.has("translate")) return 0;
            if (obj.has("text") && obj.get("text").isJsonPrimitive()) {
                added += extractHeraclesTextElement(obj.get("text"), unique);
            }
            if (obj.has("extra") && obj.get("extra").isJsonArray()) {
                for (JsonElement ex : obj.getAsJsonArray("extra")) {
                    added += extractHeraclesTextElement(ex, unique);
                }
            }
        }
        return added;
    }

    private static boolean addFtbLiteral(String raw, Map<String, PrefetchItem> unique) {
        if (raw == null || raw.isBlank()) return false;
        String trimmed = raw.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) return false;

        String prepared = raw.replace("\\n", "\n").replace("\\t", "\t");
        String unwrapped = TranslationManager.unwrapSoftBreaks(prepared);
        return addLiteralCandidate(unwrapped, "quest", unique);
    }

    private static void readSnbtLangFile(Path path, Map<String, String> out) {
        try {
            String content = Files.readString(path, StandardCharsets.UTF_8);
            SnbtCursor cur = new SnbtCursor(content);
            String pendingKey = null;
            Deque<String> keyStack = new ArrayDeque<>();
            Deque<Integer> arrayIdxStack = new ArrayDeque<>();

            while (cur.hasNext()) {
                cur.skipWhitespaceAndComments();
                if (!cur.hasNext()) break;

                char ch = cur.peek();
                if (ch == '{' || ch == '[') {
                    String parentKey = pendingKey != null ? pendingKey : (!keyStack.isEmpty() ? keyStack.peek() : "");
                    keyStack.push(parentKey);
                    arrayIdxStack.push(ch == '[' ? 0 : -1);
                    pendingKey = null;
                    cur.pos++;
                } else if (ch == '}' || ch == ']') {
                    if (!keyStack.isEmpty()) keyStack.pop();
                    if (!arrayIdxStack.isEmpty()) arrayIdxStack.pop();
                    pendingKey = null;
                    cur.pos++;
                } else if (ch == ',' || ch == ':') {
                    cur.pos++;
                } else if (ch == '"' || ch == '\'') {
                    String str = cur.readQuoted(ch);
                    cur.skipWhitespaceAndComments();
                    if (cur.hasNext() && cur.peek() == ':') {
                        pendingKey = str;
                    } else if (pendingKey != null) {
                        out.put(pendingKey, str);
                        pendingKey = null;
                    } else if (!keyStack.isEmpty() && !keyStack.peek().isEmpty() && !arrayIdxStack.isEmpty() && arrayIdxStack.peek() >= 0) {
                        int idx = arrayIdxStack.pop();
                        arrayIdxStack.push(idx + 1);
                        out.put(keyStack.peek() + "#" + idx, str);
                    }
                } else {
                    String bare = cur.readBareToken();
                    cur.skipWhitespaceAndComments();
                    if (cur.hasNext() && cur.peek() == ':') {
                        pendingKey = bare;
                    } else {
                        pendingKey = null;
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    private static List<String> extractSnbtQuestStrings(String content) {
        List<String> results = new ArrayList<>();
        SnbtCursor cur = new SnbtCursor(content);
        String pendingKey = null;
        Deque<String> stack = new ArrayDeque<>();

        while (cur.hasNext()) {
            cur.skipWhitespaceAndComments();
            if (!cur.hasNext()) break;

            char ch = cur.peek();
            if (ch == '{' || ch == '[') {
                stack.push(pendingKey != null ? pendingKey : "");
                pendingKey = null;
                cur.pos++;
            } else if (ch == '}' || ch == ']') {
                if (!stack.isEmpty()) stack.pop();
                pendingKey = null;
                cur.pos++;
            } else if (ch == ',' || ch == ':') {
                cur.pos++;
            } else if (ch == '"' || ch == '\'') {
                String str = cur.readQuoted(ch);
                cur.skipWhitespaceAndComments();
                if (cur.hasNext() && cur.peek() == ':') {
                    pendingKey = str;
                } else {
                    String activeKey = (pendingKey != null) ? pendingKey : (!stack.isEmpty() ? stack.peek() : "");
                    if ("title".equals(activeKey) || "subtitle".equals(activeKey) || "description".equals(activeKey)) {
                        results.add(str);
                    }
                    pendingKey = null;
                }
            } else {
                String bare = cur.readBareToken();
                cur.skipWhitespaceAndComments();
                if (cur.hasNext() && cur.peek() == ':') {
                    pendingKey = bare;
                } else {
                    pendingKey = null;
                }
            }
        }
        return results;
    }

    private static final class SnbtCursor {
        final String src;
        int pos = 0;

        SnbtCursor(String src) {
            this.src = src;
        }

        boolean hasNext() {
            return pos < src.length();
        }

        char peek() {
            return src.charAt(pos);
        }

        void skipWhitespaceAndComments() {
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (Character.isWhitespace(c)) {
                    pos++;
                } else if (c == '#' || (c == '/' && pos + 1 < src.length() && src.charAt(pos + 1) == '/')) {
                    while (pos < src.length() && src.charAt(pos) != '\n') pos++;
                } else {
                    break;
                }
            }
        }

        String readQuoted(char quote) {
            pos++;
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '\\' && pos < src.length()) {
                    char next = src.charAt(pos++);
                    switch (next) {
                        case 'n' -> sb.append('\n');
                        case 't' -> sb.append('\t');
                        case 'r' -> sb.append('\r');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'u' -> {
                            if (pos + 4 <= src.length()) {
                                String hex = src.substring(pos, pos + 4);
                                try {
                                    sb.append((char) Integer.parseInt(hex, 16));
                                    pos += 4;
                                } catch (NumberFormatException ignored) {
                                    sb.append("\\u");
                                }
                            } else {
                                sb.append("\\u");
                            }
                        }
                        case '\\', '"', '\'' -> sb.append(next);
                        default -> sb.append(next);
                    }
                } else if (c == quote) {
                    break;
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }

        String readBareToken() {
            int start = pos;
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (Character.isWhitespace(c) || c == ':' || c == ',' || c == '{' || c == '}' || c == '[' || c == ']' || c == '#') {
                    break;
                }
                pos++;
            }
            return src.substring(start, pos);
        }
    }

    private static int scanBooks(Snapshot snap, String mod, Map<String, PrefetchItem> unique, int[] skippedExisting) {
        int added = 0;

        Map<String, Resource> allPatchouli = new LinkedHashMap<>();
        snap.patchouliClientFiles().forEach((loc, res) -> {
            if (!ModFilterManager.isNamespaceIgnored(loc.getNamespace()) && matchesModFilter(loc, mod)) {
                allPatchouli.put(loc.toString(), res);
            }
        });
        snap.patchouliServerFiles().forEach((loc, res) -> {
            if (!ModFilterManager.isNamespaceIgnored(loc.getNamespace()) && matchesModFilter(loc, mod)) {
                allPatchouli.putIfAbsent(loc.toString(), res);
            }
        });

        Set<String> existingTargetBookFiles = new HashSet<>();
        String targetSegment = "/" + snap.targetMcLang() + "/";
        for (String key : allPatchouli.keySet()) {
            String lower = key.toLowerCase(Locale.ROOT);
            if (lower.contains(targetSegment)) {
                existingTargetBookFiles.add(lower.replace(targetSegment, "/en_us/"));
            }
        }

        for (Map.Entry<String, Resource> entry : allPatchouli.entrySet()) {
            String pathKey = entry.getKey().toLowerCase(Locale.ROOT);
            if (isNonEnglishBookPath(pathKey, snap.targetMcLang())) continue;
            if (existingTargetBookFiles.contains(pathKey)) {
                skippedExisting[0]++;
                continue;
            }
            try (InputStream in = entry.getValue().open()) {
                String jsonStr = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                added += extractPatchouliJson(jsonStr, unique);
            } catch (Exception ignored) {}
        }

        Path externalPatchouli = snap.gameDir().resolve("patchouli_books");
        if (Files.isDirectory(externalPatchouli)) {
            try (Stream<Path> walk = Files.walk(externalPatchouli)) {
                List<Path> files = walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".json")).toList();
                Set<String> extTarget = new HashSet<>();
                for (Path p : files) {
                    String s = p.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
                    if (s.contains(targetSegment)) {
                        extTarget.add(s.replace(targetSegment, "/en_us/"));
                    }
                }
                for (Path p : files) {
                    String s = p.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
                    if (mod != null && !s.contains("/" + mod + "/")) continue;
                    if (isNonEnglishBookPath(s, snap.targetMcLang())) continue;
                    if (extTarget.contains(s)) {
                        skippedExisting[0]++;
                        continue;
                    }
                    try {
                        added += extractPatchouliJson(Files.readString(p, StandardCharsets.UTF_8), unique);
                    } catch (Exception ignored) {}
                }
            } catch (Exception ignored) {}
        }

        Set<String> existingTargetMd = new HashSet<>();
        for (ResourceLocation loc : snap.guideMdFiles().keySet()) {
            String lower = loc.toString().toLowerCase(Locale.ROOT);
            if (lower.contains(targetSegment)) {
                existingTargetMd.add(lower.replace(targetSegment, "/"));
            }
        }
        for (Map.Entry<ResourceLocation, Resource> entry : snap.guideMdFiles().entrySet()) {
            if (ModFilterManager.isNamespaceIgnored(entry.getKey().getNamespace())) {
                continue;
            }
            if (!matchesModFilter(entry.getKey(), mod)) {
                continue;
            }
            String lower = entry.getKey().toString().toLowerCase(Locale.ROOT);
            if (isNonEnglishBookPath(lower, snap.targetMcLang())) continue;
            if (existingTargetMd.contains(lower.replace("/en_us/", "/"))) {
                skippedExisting[0]++;
                continue;
            }
            try (InputStream in = entry.getValue().open()) {
                String md = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                added += extractGuideMarkdown(md, unique);
            } catch (Exception ignored) {}
        }

        added += scanMantleBooks(snap, mod, targetSegment, unique, skippedExisting);
        added += scanModonomicons(snap, mod, unique);
        added += scanTxtBooks(snap, mod, targetSegment, unique, skippedExisting);

        return added;
    }

    private static int scanMantleBooks(
            Snapshot snap, String mod, String targetSegment, Map<String, PrefetchItem> unique, int[] skippedExisting
    ) {
        int added = 0;
        Set<String> existingTarget = new HashSet<>();
        for (ResourceLocation loc : snap.mantleBookFiles().keySet()) {
            String lower = loc.toString().toLowerCase(Locale.ROOT);
            if (lower.contains(targetSegment)) {
                existingTarget.add(lower.replace(targetSegment, "/en_us/"));
            }
        }
        for (Map.Entry<ResourceLocation, Resource> entry : snap.mantleBookFiles().entrySet()) {
            if (ModFilterManager.isNamespaceIgnored(entry.getKey().getNamespace()) || !matchesModFilter(entry.getKey(), mod)) {
                continue;
            }
            String lower = entry.getKey().toString().toLowerCase(Locale.ROOT);
            if (isNonEnglishBookPath(lower, snap.targetMcLang())) continue;
            if (existingTarget.contains(lower)) {
                skippedExisting[0]++;
                continue;
            }
            try (InputStream in = entry.getValue().open()) {
                String jsonStr = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                added += extractMantleBookJson(jsonStr, unique);
            } catch (Exception ignored) {}
        }
        return added;
    }

    private static int extractMantleBookJson(String jsonStr, Map<String, PrefetchItem> unique) {
        int added = 0;
        try {
            JsonElement root = JsonParser.parseString(jsonStr);
            if (root == null || !root.isJsonObject()) return 0;
            JsonObject obj = root.getAsJsonObject();

            if (addBookField(obj, "title", false, unique)) added++;
            if (addBookField(obj, "subtitle", false, unique)) added++;
            if (addBookField(obj, "description", true, unique)) added++;

            if (obj.has("text")) {
                JsonElement textEl = obj.get("text");
                if (textEl.isJsonPrimitive()) {
                    if (addBookField(obj, "text", true, unique)) added++;
                } else if (textEl.isJsonArray()) {
                    StringBuilder para = new StringBuilder();
                    for (JsonElement partEl : textEl.getAsJsonArray()) {
                        if (partEl.isJsonPrimitive()) {
                            String s = partEl.getAsString();
                            if (s != null && !s.isBlank() && !looksLikeBookI18nKey(s)) {
                                if (para.length() > 0) para.append(' ');
                                para.append(s.trim());
                            }
                        } else if (partEl.isJsonObject()) {
                            JsonObject partObj = partEl.getAsJsonObject();
                            boolean newPara = partObj.has("paragraph") && partObj.get("paragraph").isJsonPrimitive()
                                    && partObj.get("paragraph").getAsBoolean();
                            if (newPara && para.length() > 0) {
                                if (addLiteralCandidate(para.toString(), "book/lore", unique)) added++;
                                para.setLength(0);
                            }
                            if (partObj.has("text") && partObj.get("text").isJsonPrimitive()) {
                                String s = partObj.get("text").getAsString();
                                if (s != null && !s.isBlank() && !looksLikeBookI18nKey(s)) {
                                    if (para.length() > 0) para.append(' ');
                                    para.append(s.trim());
                                }
                            }
                        }
                    }
                    if (para.length() > 0) {
                        if (addLiteralCandidate(para.toString(), "book/lore", unique)) added++;
                    }
                }
            }
        } catch (Exception ignored) {}
        return added;
    }

    private static int scanModonomicons(Snapshot snap, String mod, Map<String, PrefetchItem> unique) {
        int added = 0;
        for (Map.Entry<ResourceLocation, Resource> entry : snap.modonomiconFiles().entrySet()) {
            if (ModFilterManager.isNamespaceIgnored(entry.getKey().getNamespace()) || !matchesModFilter(entry.getKey(), mod)) {
                continue;
            }
            try (InputStream in = entry.getValue().open()) {
                String jsonStr = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                JsonElement root = JsonParser.parseString(jsonStr);
                if (root != null && root.isJsonObject()) {
                    added += extractModonomiconObject(root.getAsJsonObject(), unique);
                }
            } catch (Exception ignored) {}
        }
        return added;
    }

    private static int extractModonomiconObject(JsonObject obj, Map<String, PrefetchItem> unique) {
        int added = 0;
        if (addBookField(obj, "name", false, unique)) added++;
        if (addBookField(obj, "title", false, unique)) added++;
        if (addBookField(obj, "subtitle", true, unique)) added++;
        if (addBookField(obj, "description", true, unique)) added++;
        if (addBookField(obj, "text", true, unique)) added++;

        if (obj.has("pages") && obj.get("pages").isJsonArray()) {
            for (JsonElement pEl : obj.getAsJsonArray("pages")) {
                if (pEl.isJsonObject()) {
                    added += extractModonomiconObject(pEl.getAsJsonObject(), unique);
                }
            }
        }
        return added;
    }

    private static int scanTxtBooks(
            Snapshot snap, String mod, String targetSegment, Map<String, PrefetchItem> unique, int[] skippedExisting
    ) {
        int added = 0;
        Set<String> existingTarget = new HashSet<>();
        for (ResourceLocation loc : snap.txtBookFiles().keySet()) {
            String lower = loc.toString().toLowerCase(Locale.ROOT);
            if (lower.contains(targetSegment)) {
                existingTarget.add(lower.replace(targetSegment, "/en_us/"));
            }
        }
        for (Map.Entry<ResourceLocation, Resource> entry : snap.txtBookFiles().entrySet()) {
            if (ModFilterManager.isNamespaceIgnored(entry.getKey().getNamespace()) || !matchesModFilter(entry.getKey(), mod)) {
                continue;
            }
            String lower = entry.getKey().toString().toLowerCase(Locale.ROOT);
            if (isNonEnglishBookPath(lower, snap.targetMcLang())) continue;
            if (existingTarget.contains(lower)) {
                skippedExisting[0]++;
                continue;
            }
            try (InputStream in = entry.getValue().open()) {
                String txt = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                added += extractTxtBookParagraphs(txt, unique);
            } catch (Exception ignored) {}
        }
        return added;
    }

    private static int extractTxtBookParagraphs(String txt, Map<String, PrefetchItem> unique) {
        int added = 0;
        String[] lines = txt.replace("\r\n", "\n").split("\n", -1);
        StringBuilder para = new StringBuilder();
        for (String rawLine : lines) {
            String trimmed = rawLine.trim();
            if (trimmed.isEmpty()) {
                if (para.length() > 0) {
                    String prepared = TranslationManager.prepareBookText(para.toString());
                    if (addLiteralCandidate(prepared, "book/lore", unique)) added++;
                    para.setLength(0);
                }
                continue;
            }
            String clean = CITADEL_INLINE_TAG.matcher(trimmed).replaceAll(" ").trim();
            if (clean.isEmpty()) {
                continue;
            }
            if (para.length() > 0) para.append(' ');
            para.append(clean);
        }
        if (para.length() > 0) {
            String prepared = TranslationManager.prepareBookText(para.toString());
            if (addLiteralCandidate(prepared, "book/lore", unique)) added++;
        }
        return added;
    }

    private static int extractPatchouliJson(String jsonStr, Map<String, PrefetchItem> unique) {
        int added = 0;
        try {
            JsonElement root = JsonParser.parseString(jsonStr);
            if (root == null || !root.isJsonObject()) return 0;
            JsonObject obj = root.getAsJsonObject();

            if (addBookField(obj, "name", false, unique)) added++;
            if (addBookField(obj, "title", false, unique)) added++;
            if (addBookField(obj, "subtitle", true, unique)) added++;
            if (addBookField(obj, "landing_text", true, unique)) added++;
            if (addBookField(obj, "description", true, unique)) added++;

            if (obj.has("pages") && obj.get("pages").isJsonArray()) {
                JsonArray pages = obj.getAsJsonArray("pages");
                for (JsonElement pEl : pages) {
                    if (!pEl.isJsonObject()) continue;
                    JsonObject page = pEl.getAsJsonObject();
                    if (addBookField(page, "title", false, unique)) added++;
                    if (addBookField(page, "name", false, unique)) added++;
                    if (addBookField(page, "text", true, unique)) added++;
                    if (addBookField(page, "header", false, unique)) added++;
                }
            }
        } catch (Exception ignored) {}
        return added;
    }

    private static boolean addBookField(JsonObject obj, String field, boolean prepareBook, Map<String, PrefetchItem> unique) {
        if (!obj.has(field) || !obj.get(field).isJsonPrimitive()) return false;
        String raw = obj.get(field).getAsString();
        if (raw == null || raw.isBlank() || looksLikeBookI18nKey(raw)) return false;

        String prepared = prepareBook ? TranslationManager.prepareBookText(raw) : raw.trim();
        return addLiteralCandidate(prepared, "book/lore", unique);
    }

    private static boolean looksLikeBookI18nKey(String raw) {
        if (TranslationManager.isKeyFormat(raw)) return true;
        String trimmed = raw.trim();
        return trimmed.indexOf(' ') < 0 && I18N_DOTTED_KEY.matcher(trimmed).matches();
    }

    private static int extractGuideMarkdown(String md, Map<String, PrefetchItem> unique) {
        int added = 0;
        String[] lines = md.replace("\r\n", "\n").split("\n", -1);
        int i = 0;

        if (lines.length > 0 && lines[0].trim().equals("---")) {
            i = 1;
            while (i < lines.length && !lines[i].trim().equals("---")) {
                String trimmed = lines[i].trim();
                if (trimmed.startsWith("title:")) {
                    String title = trimmed.substring(6).trim().replaceAll("^[\"']|[\"']$", "");
                    if (addLiteralCandidate(title, "book/guide", unique)) added++;
                }
                i++;
            }
            i++;
        }

        boolean inCodeBlock = false;
        boolean inMultilineTag = false;
        StringBuilder paragraph = new StringBuilder();

        for (; i < lines.length; i++) {
            String rawLine = lines[i];
            String trimmed = rawLine.trim();

            if (trimmed.startsWith("```")) {
                if (paragraph.length() > 0) {
                    added += addGuideParagraph(paragraph.toString(), unique);
                    paragraph.setLength(0);
                }
                inCodeBlock = !inCodeBlock;
                continue;
            }
            if (inCodeBlock) continue;

            if (inMultilineTag) {
                if (trimmed.contains(">")) {
                    inMultilineTag = false;
                }
                continue;
            }

            if (trimmed.isEmpty() || trimmed.equals("---") || trimmed.equals("***") || trimmed.startsWith("![")) {
                if (paragraph.length() > 0) {
                    added += addGuideParagraph(paragraph.toString(), unique);
                    paragraph.setLength(0);
                }
                continue;
            }

            if (trimmed.startsWith("<")) {
                if (!trimmed.contains(">")) {
                    inMultilineTag = true;
                    if (paragraph.length() > 0) {
                        added += addGuideParagraph(paragraph.toString(), unique);
                        paragraph.setLength(0);
                    }
                    continue;
                }
                String visibleAfterTags = ANY_MARKUP_TAG.matcher(trimmed).replaceAll(" ").trim();
                if (visibleAfterTags.isEmpty()) {
                    if (paragraph.length() > 0) {
                        added += addGuideParagraph(paragraph.toString(), unique);
                        paragraph.setLength(0);
                    }
                    continue;
                }
            }

            if (trimmed.startsWith("#")) {
                if (paragraph.length() > 0) {
                    added += addGuideParagraph(paragraph.toString(), unique);
                    paragraph.setLength(0);
                }
                String heading = trimmed.replaceFirst("^#+\\s*", "").trim();
                if (addLiteralCandidate(heading, "book/guide", unique)) added++;
                continue;
            }

            if (paragraph.length() > 0) paragraph.append(' ');
            paragraph.append(trimmed);
        }

        if (paragraph.length() > 0) {
            added += addGuideParagraph(paragraph.toString(), unique);
        }
        return added;
    }

    private static int addGuideParagraph(String text, Map<String, PrefetchItem> unique) {
        String unwrapped = TranslationManager.unwrapSoftBreaks(text);
        if (MDX_INLINE_TAG.matcher(unwrapped).find()) {
            int added = 0;
            for (String segment : MDX_INLINE_TAG.split(unwrapped)) {
                String clean = segment.trim();
                if (clean.length() >= 3 && addLiteralCandidate(clean, "book/guide", unique)) {
                    added++;
                }
            }
            return added;
        }
        return addLiteralCandidate(unwrapped, "book/guide", unique) ? 1 : 0;
    }

    private static boolean isNonEnglishBookPath(String lowerPath, String targetMcLang) {
        if (lowerPath.contains("/" + targetMcLang + "/")) return true;
        for (String loc : OTHER_BOOK_LOCALES) {
            if (lowerPath.contains("/" + loc + "/")) return true;
        }
        return false;
    }

    private static int scanAdvancements(Snapshot snap, String mod, Map<String, PrefetchItem> unique) {
        int added = 0;

        for (String lit : snap.clientAdvancementLiterals()) {
            if (addLiteralCandidate(lit, "advancement", unique)) {
                added++;
            }
        }

        for (Map.Entry<ResourceLocation, Resource> entry : snap.advancementJsonFiles().entrySet()) {
            String ns = entry.getKey().getNamespace();
            if (ModFilterManager.isNamespaceIgnored(ns)) continue;
            if (mod != null && !ns.equalsIgnoreCase(mod)) continue;
            try (InputStream in = entry.getValue().open();
                 InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                JsonElement root = JsonParser.parseReader(reader);
                if (root == null || !root.isJsonObject()) continue;
                JsonObject obj = root.getAsJsonObject();
                if (!obj.has("display") || !obj.get("display").isJsonObject()) continue;
                JsonObject display = obj.getAsJsonObject("display");

                added += extractAdvancementTextField(display.get("title"), unique);
                added += extractAdvancementTextField(display.get("description"), unique);
            } catch (Exception ignored) {}
        }

        return added;
    }

    private static int extractAdvancementTextField(JsonElement el, Map<String, PrefetchItem> unique) {
        if (el == null || el.isJsonNull()) return 0;
        if (el.isJsonPrimitive()) {
            return addLiteralCandidate(el.getAsString(), "advancement", unique) ? 1 : 0;
        }
        int added = 0;
        if (el.isJsonArray()) {
            for (JsonElement item : el.getAsJsonArray()) {
                added += extractAdvancementTextField(item, unique);
            }
            return added;
        }
        if (el.isJsonObject()) {
            JsonObject obj = el.getAsJsonObject();
            if (obj.has("translate")) {
                return 0;
            }
            if (obj.has("text") && obj.get("text").isJsonPrimitive()) {
                if (addLiteralCandidate(obj.get("text").getAsString(), "advancement", unique)) {
                    added++;
                }
            }
            if (obj.has("extra") && obj.get("extra").isJsonArray()) {
                for (JsonElement extraEl : obj.getAsJsonArray("extra")) {
                    added += extractAdvancementTextField(extraEl, unique);
                }
            }
        }
        return added;
    }

    private static boolean addLiteralCandidate(String text, String context, Map<String, PrefetchItem> unique) {
        if (text == null || text.isBlank()) return false;
        String candidate = text.trim();
        if (AnonymousTranslatorConfig.get().maskDynamicNumbers) {
            DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(candidate);
            if (masked.hasNumbers()) {
                candidate = masked.template();
            }
        }
        if (TranslationManager.hasCached(candidate) || TranslationManager.isAlreadyInTargetScript(candidate)) return false;
        if (!TranslationManager.isTranslatableLiteralText(candidate)) return false;
        if (unique.containsKey(candidate)) return false;

        unique.put(candidate, new PrefetchItem(candidate, candidate, context));
        return true;
    }
}