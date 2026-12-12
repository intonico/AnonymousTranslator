// --- START OF FILE main/java/org/intonico/anonymoustranslator/CacheTransferManager.java ---

package org.intonico.anonymoustranslator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.client.Minecraft;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.intonico.anonymoustranslator.client.SoundNotificationHelper;
import org.intonico.anonymoustranslator.client.TextLayout;

public final class CacheTransferManager {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {}.getType();
    private static final Pattern CACHE_LANG_FILE = Pattern.compile("cache_([a-z]{2}(?:_[a-z]{2})?)\\.json$");
    private static final Pattern OVERRIDES_LANG_FILE = Pattern.compile("overrides_([a-z]{2}(?:_[a-z]{2})?)\\.json$");
    private static final Pattern SOURCES_LANG_FILE = Pattern.compile("sources_([a-z]{2}(?:_[a-z]{2})?)\\.json$");
    private static final Pattern LOCALE_JSON_FILE = Pattern.compile("^(?:.*\\.)?([a-z]{2}_[a-z]{2})\\.json$");

    public record ImportReport(int filesProcessed, int addedTranslations, int addedGlossaryTerms) {}

    private CacheTransferManager() {}

    public static Path importDir() {
        return ForgePlatform.modConfigDir().resolve("import");
    }

    public static void ensureImportDir() {
        try {
            Files.createDirectories(importDir());
            Path readme = ForgePlatform.modConfigDir().resolve("HOW_TO_USE.txt");
            if (!Files.exists(readme)) {
                String text = """
                        === AnonymousTranslator (v1.0 by intonico) คู่มือการใช้งานฉบับสมบูรณ์ ===

                        1. คำสั่งในเกม (ใช้ได้ทั้ง /anonymoustranslator, /at หรือ /AT):
                           /at stats               -> เปิดแผงควบคุม สถิติแคช และปุ่มคลิกลัดทั้งหมด
                           /at guide               -> เปิดคู่มือการใช้งานแบบละเอียดในเกม
                           /at config              -> เปิดหน้าจอตั้งค่า (ลากหัวหน้าต่างย้ายตำแหน่ง / ลากมุมปรับขนาดได้)
                           /at hud                 -> เปิดตัวจัดวาง HUD แบบลากวางด้วยเมาส์ + ปรับขนาด Scale
                           /at browser             -> เปิดคลังคำแปล ค้นหา แก้ไขรายคำ หรือแทนที่คำทั้งแคช
                           /at glossary            -> จัดการพจนานุกรมคำศัพท์เฉพาะ + ดูศัพท์แนะนำจากคำแก้เอง
                           /at inspect             -> เปิด/ปิดโหมด Inspector ส่อง Mod ID, Key และชื่อหน้าจอ GUI
                           /at pause               -> พัก/เปิดการส่งแปลใหม่อัตโนมัติ (คำแปลในแคชยังแสดงตามปกติ)
                           /at chatmode <auto|ondemand|off> -> ตั้งค่าโหมดแปลแช็ตบน Multiplayer
                           /at ignore <mod|screen> <ชื่อ>   -> เพิ่มม็อดหรือหน้าจอ GUI เข้ารายการยกเว้นไม่แปล
                           /at unignore <mod|screen> <ชื่อ> -> นำออกจากรายการยกเว้น
                           /at test                -> โหลด ai_config.json ใหม่และทดสอบการเชื่อมต่อ AI
                           /at sync                -> ซิงก์ดัชนีค้นหา 2 ภาษา (Creative / JEI / EMI / REI)
                           /at prefetch [all|lang|items|quests|books|advancements|missing|ai|estimate|cancel]
                           /at prefetch mod <modid> [all|lang|items|quests|books|advancements|ai|estimate]
                           /at upgrade [cancel]    -> ใช้ AI อัปเกรดคำแปลเก่าที่มาจาก Google
                           /at export [pack|quests|bundle] -> ส่งออก Resource Pack, เควสต์ FTB หรือ Bundle (.zip)
                           /at import [merge|overwrite]    -> นำเข้าไฟล์คำแปล/Bundle จากโฟลเดอร์ import/
                           /at repair / save / clear -> ซ่อมแซมแคช, บันทึกลงดิสก์ทันที, หรือล้างแคชอัตโนมัติ

                        2. ปุ่มลัดในเกม (ปรับแต่งได้ใน Options -> Controls -> Key Binds -> AnonymousTranslator):
                           - กดค้าง Left Alt : แอบดูต้นฉบับภาษาอังกฤษชั่วคราว
                           - กด Alt + T      : แก้คำแปลสด (บันทึกลง overrides_<lang>.json) + ใส่ Hint ให้ AI + เพิ่มศัพท์
                           - ปุ่มลัดเปิด/ปิดม็อด & เปิด HUD Editor : กำหนดปุ่มเองได้ในหน้า Key Binds

                        3. ระบบปรับแต่งขนาดและตำแหน่ง GUI / HUD:
                           - หน้าต่างของม็อดทุกบาน (Config, Guide, Browser, Glossary, LiveEdit)
                             สามารถลากแถบด้านบนเพื่อย้ายตำแหน่ง และลากมุมขวาล่างเพื่อยืด/หดขนาดได้
                           - Status HUD และ Inspector HUD ปรับจุดยึด (6 มุม), ระยะห่าง, และขนาด Scale ได้ที่ /at hud

                        4. ไฟล์ตั้งค่าและข้อมูลในโฟลเดอร์ config/anonymoustranslator/:
                           - config.json           : ตั้งค่าทั่วไป, ความกว้าง Tooltip, Server Safe, HUD
                           - ai_config.json        : ตั้งค่า API Key (Gemini / OpenAI / Groq / OpenRouter / DeepL) & Local AI
                           - ui_layout.json        : บันทึกขนาดและตำแหน่งของหน้าต่างม็อดและ Inspector HUD
                           - overrides_<lang>.json : คำแปลที่ผู้เล่นแก้เอง (ปลอดภัย ไม่ถูกล้างเมื่อลบแคชทั่วไป)
                           - cache_<lang>.json     : แคชคำแปลอัตโนมัติ
                           - sources_<lang>.json   : แหล่งที่มาคำแปล (manual / ai / google)
                           - dictionary.json       : พจนานุกรมคำศัพท์เฉพาะทาง (EN -> TH)
                           - import/               : วางไฟล์ .json หรือ .zip ที่ต้องการนำเข้ามารวมกับแคช
                        """;
                Files.writeString(readme, text, StandardCharsets.UTF_8);
            }
        } catch (Exception ignored) {}
    }

    public static void importWithFeedback(boolean overwriteExisting) {
        Minecraft mc = Minecraft.getInstance();
        ensureImportDir();

        sendChat(mc, "§e[AnonymousTranslator] 📥 กำลังสแกนและนำเข้าไฟล์คำแปลจากโฟลเดอร์ config/anonymoustranslator/import/ ...");

        CompletableFuture.runAsync(() -> {
            ImportReport report = importFromFolder(overwriteExisting);
            if (report.filesProcessed() == 0) {
                sendChat(mc, "§7[AnonymousTranslator] ไม่พบไฟล์ .json หรือ .zip ที่ตรงภาษาใน config/anonymoustranslator/import/ (นำไฟล์ cache_th_th.json, overrides_th_th.json, dictionary.json หรือไฟล์ Bundle .zip มาวางไว้ได้เลย)");
                return;
            }
            sendChat(mc, "§a[AnonymousTranslator] ✔ นำเข้าสำเร็จ! ("
                    + report.filesProcessed() + " ไฟล์: เพิ่มคำแปล §e" + report.addedTranslations()
                    + " §aรายการ, คำศัพท์ Glossary §b" + report.addedGlossaryTerms() + " §aคำ)");
            SoundNotificationHelper.notifySuccess(
                    "นำเข้าข้อมูลสำเร็จ",
                    "คำแปล +" + report.addedTranslations() + ", ศัพท์ +" + report.addedGlossaryTerms()
            );
        });
    }

    public static ImportReport importFromFolder(boolean overwriteExisting) {
        ensureImportDir();
        Path dir = importDir();

        int files = 0;
        Map<String, String> collectedCacheTranslations = new LinkedHashMap<>();
        Map<String, String> collectedPackTranslations = new LinkedHashMap<>();
        Map<String, String> collectedOverrides = new LinkedHashMap<>();
        Map<String, String> collectedSources = new LinkedHashMap<>();
        Map<String, String> newGlossary = new LinkedHashMap<>();

        String activeMcLang = TranslationManager.getMinecraftLang();
        boolean memoryActive = TranslationManager.isTranslationActive()
                && activeMcLang != null && !"en_us".equalsIgnoreCase(activeMcLang);

        String resolvedLang = TranslationManager.resolveTargetLangForDisk();
        String targetLang = (!memoryActive)
                ? ("en_us".equalsIgnoreCase(resolvedLang) ? "th_th" : resolvedLang)
                : activeMcLang;
        String targetLower = targetLang.toLowerCase(Locale.ROOT);
        String saveLang = targetLower;

        try (Stream<Path> stream = Files.list(dir)) {
            for (Path file : stream.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                if (!name.endsWith(".json") && !name.endsWith(".zip")) {
                    continue;
                }
                if (name.endsWith(".json")) {
                    if ("config.json".equals(name) || "ai_config.json".equals(name) || "ui_layout.json".equals(name)) {
                        continue;
                    }
                    if (name.contains("dictionary") || name.contains("glossary")) {
                        files++;
                        readJsonEntries(file, newGlossary, true);
                        continue;
                    }
                    Matcher sourcesMatcher = SOURCES_LANG_FILE.matcher(name);
                    if (sourcesMatcher.matches()) {
                        if (!sourcesMatcher.group(1).equalsIgnoreCase(targetLower)) {
                            continue;
                        }
                        files++;
                        readJsonEntries(file, collectedSources, true);
                        continue;
                    }
                    Matcher overrideMatcher = OVERRIDES_LANG_FILE.matcher(name);
                    if (overrideMatcher.matches()) {
                        if (!overrideMatcher.group(1).equalsIgnoreCase(targetLower)) {
                            continue;
                        }
                        files++;
                        readJsonEntries(file, collectedOverrides, false);
                        continue;
                    }
                    Matcher cacheMatcher = CACHE_LANG_FILE.matcher(name);
                    if (cacheMatcher.matches()) {
                        String inferred = cacheMatcher.group(1);
                        if (!inferred.equalsIgnoreCase(targetLower)) {
                            continue;
                        }
                        saveLang = inferred;
                        files++;
                        readJsonEntries(file, collectedCacheTranslations, false);
                        continue;
                    }
                    Matcher localeMatcher = LOCALE_JSON_FILE.matcher(name);
                    if (localeMatcher.matches() && !localeMatcher.group(1).equalsIgnoreCase(targetLower)) {
                        continue;
                    }
                    files++;
                    readJsonEntries(file, collectedPackTranslations, false);
                } else {
                    files++;
                    importFromZip(file, targetLower, collectedCacheTranslations, collectedPackTranslations, collectedOverrides, collectedSources, newGlossary);
                }
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] นำเข้าไฟล์จากโฟลเดอร์ import ไม่สำเร็จ", AnonymousTranslator.DISPLAY_NAME, e);
        }

        int addedTrans = 0;
        if (!collectedCacheTranslations.isEmpty() || !collectedPackTranslations.isEmpty() || !collectedOverrides.isEmpty()) {
            if (memoryActive) {
                addedTrans += applyTranslationsToMemory(collectedCacheTranslations, collectedSources, TranslationManager.SOURCE_GOOGLE, overwriteExisting, false);
                addedTrans += applyTranslationsToMemory(collectedPackTranslations, collectedSources, TranslationManager.SOURCE_AI, overwriteExisting, false);
                addedTrans += applyTranslationsToMemory(collectedOverrides, collectedSources, TranslationManager.SOURCE_MANUAL, true, true);
                if (addedTrans > 0) {
                    TranslationManager.bumpLayoutGeneration();
                    TranslationManager.saveDiskCacheFor(saveLang);
                    BilingualSearchManager.requestDelayedSync(true);
                }
            } else {
                Path configDir = ForgePlatform.modConfigDir();
                Map<String, String> mergedSources = new LinkedHashMap<>();

                addedTrans += mergeTranslationsDirectlyToDisk(
                        configDir.resolve("cache_" + saveLang + ".json"),
                        collectedCacheTranslations,
                        collectedSources,
                        TranslationManager.SOURCE_GOOGLE,
                        overwriteExisting,
                        mergedSources
                );
                addedTrans += mergeTranslationsDirectlyToDisk(
                        configDir.resolve("cache_" + saveLang + ".json"),
                        collectedPackTranslations,
                        collectedSources,
                        TranslationManager.SOURCE_AI,
                        overwriteExisting,
                        mergedSources
                );
                if (!mergedSources.isEmpty()) {
                    mergeMapDirectlyToDisk(configDir.resolve("sources_" + saveLang + ".json"), mergedSources, true);
                }
                addedTrans += mergeTranslationsDirectlyToDisk(
                        configDir.resolve("overrides_" + saveLang + ".json"),
                        collectedOverrides,
                        null,
                        TranslationManager.SOURCE_MANUAL,
                        true,
                        null
                );
            }
        }

        int addedGloss = Math.max(0, GlossaryManager.mergeCustomTerms(newGlossary, overwriteExisting));
        return new ImportReport(files, addedTrans, addedGloss);
    }

    private static void importFromZip(
            Path zipPath,
            String targetLang,
            Map<String, String> cacheOut,
            Map<String, String> packOut,
            Map<String, String> overridesOut,
            Map<String, String> sourcesOut,
            Map<String, String> glossaryOut
    ) {
        String langFileSuffix = "/lang/" + targetLang + ".json";
        String exactRootLangFile = "lang/" + targetLang + ".json";
        String targetCacheSuffix = "/cache_" + targetLang + ".json";
        String exactCacheFile = "cache_" + targetLang + ".json";
        String targetOvSuffix = "/overrides_" + targetLang + ".json";
        String exactOvFile = "overrides_" + targetLang + ".json";
        String targetSrcSuffix = "/sources_" + targetLang + ".json";
        String exactSrcFile = "sources_" + targetLang + ".json";

        try (ZipFile zip = new ZipFile(zipPath.toFile(), StandardCharsets.UTF_8)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName().replace('\\', '/').toLowerCase(Locale.ROOT);
                if (!name.endsWith(".json")) continue;

                if (name.endsWith("dictionary.json") || name.endsWith("glossary.json")) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        readJsonStream(in, glossaryOut, true);
                    }
                } else if (name.endsWith(targetOvSuffix) || name.equals(exactOvFile)) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        readJsonStream(in, overridesOut, false);
                    }
                } else if (name.endsWith(targetSrcSuffix) || name.equals(exactSrcFile)) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        readJsonStream(in, sourcesOut, true);
                    }
                } else if (name.endsWith(targetCacheSuffix) || name.equals(exactCacheFile)) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        readJsonStream(in, cacheOut, false);
                    }
                } else if (name.endsWith(langFileSuffix) || name.equals(exactRootLangFile)) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        readJsonStream(in, packOut, false);
                    }
                }
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] อ่านไฟล์ ZIP {} ไม่สำเร็จ: {}",
                    AnonymousTranslator.DISPLAY_NAME, zipPath.getFileName(), e.getMessage());
        }
    }

    private static int applyTranslationsToMemory(
            Map<String, String> entries,
            Map<String, String> sourcesMap,
            String defaultTier,
            boolean overwrite,
            boolean asOverride
    ) {
        int added = 0;
        for (Map.Entry<String, String> kv : entries.entrySet()) {
            String key = kv.getKey();
            String val = kv.getValue();
            if (key == null || val == null || key.isBlank() || val.isBlank()) continue;
            String rawLookupKey = key;
            if (key.startsWith("lit:")) key = key.substring(4);
            if (key.contains("§x§7§C§A§F§0§")) {
                key = key.replace("§x§7§C§A§F§0§", "§x§4§1§5§4§0§");
            }
            if (val.contains("§x§7§C§A§F§0§")) {
                val = val.replace("§x§7§C§A§F§0§", "§x§4§1§5§4§0§");
            }
            if (TranslationManager.isKeyExcluded(key)) continue;
            if (!asOverride && TranslationManager.isManualOverride(key)) continue;
            if (!overwrite && TranslationManager.hasCached(key)) continue;

            String sanitized = sanitizeImportedEntry(key, val);
            if (sanitized != null) {
                if (asOverride) {
                    TranslationManager.putManualOverride(key, sanitized);
                } else {
                    String tier = resolveImportedTier(key, rawLookupKey, sourcesMap, defaultTier);
                    TranslationManager.putCacheWithSource(key, sanitized, tier);
                }
                added++;
            }
        }
        return added;
    }

    private static String resolveImportedTier(String key, String rawKey, Map<String, String> sourcesMap, String defaultTier) {
        if (sourcesMap != null) {
            String rawTier = sourcesMap.get(key);
            if (rawTier == null && !rawKey.equals(key)) {
                rawTier = sourcesMap.get(rawKey);
            }
            if (rawTier == null && key.contains("§x§4§1§5§4§0§")) {
                rawTier = sourcesMap.get(key.replace("§x§4§1§5§4§0§", "§x§7§C§A§F§0§"));
            }
            if (rawTier != null) {
                if (TranslationManager.SOURCE_AI.equalsIgnoreCase(rawTier)
                        || TranslationManager.SOURCE_MANUAL.equalsIgnoreCase(rawTier)) {
                    return TranslationManager.SOURCE_AI;
                }
                if (TranslationManager.SOURCE_GOOGLE.equalsIgnoreCase(rawTier)) {
                    return TranslationManager.SOURCE_GOOGLE;
                }
            }
        }
        return defaultTier;
    }

    private static int mergeTranslationsDirectlyToDisk(
            Path diskPath,
            Map<String, String> entries,
            Map<String, String> sourcesMap,
            String defaultTier,
            boolean overwrite,
            Map<String, String> writtenSourcesOut
    ) {
        if (entries.isEmpty()) return 0;
        Map<String, String> diskMap = new LinkedHashMap<>();
        if (Files.exists(diskPath)) {
            try (Reader reader = Files.newBufferedReader(diskPath, StandardCharsets.UTF_8)) {
                Map<String, String> existing = GSON.fromJson(reader, MAP_TYPE);
                if (existing != null) {
                    diskMap.putAll(existing);
                }
            } catch (Exception e) {
                AnonymousTranslator.LOGGER.warn("[{}] อ่าน {} เดิมไม่สำเร็จ จึงข้ามการเขียนทับ",
                        AnonymousTranslator.DISPLAY_NAME, diskPath.getFileName(), e);
                return 0;
            }
        }

        int added = 0;
        for (Map.Entry<String, String> kv : entries.entrySet()) {
            String key = kv.getKey();
            String val = kv.getValue();
            if (key == null || val == null || key.isBlank() || val.isBlank()) continue;
            String rawLookupKey = key;
            if (key.startsWith("lit:")) key = key.substring(4);
            if (key.contains("§x§7§C§A§F§0§")) {
                key = key.replace("§x§7§C§A§F§0§", "§x§4§1§5§4§0§");
            }
            if (val.contains("§x§7§C§A§F§0§")) {
                val = val.replace("§x§7§C§A§F§0§", "§x§4§1§5§4§0§");
            }
            if (TranslationManager.isKeyExcluded(key)) continue;
            if (!overwrite && diskMap.containsKey(key)) continue;

            String sanitized = sanitizeImportedEntry(key, val);
            if (sanitized != null && !sanitized.equals(diskMap.get(key))) {
                diskMap.put(key, sanitized);
                if (writtenSourcesOut != null) {
                    writtenSourcesOut.put(key, resolveImportedTier(key, rawLookupKey, sourcesMap, defaultTier));
                }
                added++;
            }
        }

        if (added > 0) {
            writeMapAtomic(diskPath, diskMap);
        }
        return added;
    }

    private static void mergeMapDirectlyToDisk(Path diskPath, Map<String, String> entries, boolean overwrite) {
        if (entries.isEmpty()) return;
        Map<String, String> diskMap = new LinkedHashMap<>();
        if (Files.exists(diskPath)) {
            try (Reader reader = Files.newBufferedReader(diskPath, StandardCharsets.UTF_8)) {
                Map<String, String> existing = GSON.fromJson(reader, MAP_TYPE);
                if (existing != null) {
                    diskMap.putAll(existing);
                }
            } catch (Exception ignored) {
                return;
            }
        }
        boolean changed = false;
        for (Map.Entry<String, String> kv : entries.entrySet()) {
            if (overwrite || !diskMap.containsKey(kv.getKey())) {
                if (!kv.getValue().equals(diskMap.get(kv.getKey()))) {
                    diskMap.put(kv.getKey(), kv.getValue());
                    changed = true;
                }
            }
        }
        if (changed) {
            writeMapAtomic(diskPath, diskMap);
        }
    }

    private static void writeMapAtomic(Path diskPath, Map<String, String> map) {
        Path tmp = diskPath.resolveSibling(diskPath.getFileName().toString() + ".tmp");
        try {
            Files.createDirectories(diskPath.getParent());
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(map, writer);
            }
            try {
                Files.move(tmp, diskPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, diskPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] บันทึก {} หลังนำเข้าไม่สำเร็จ",
                    AnonymousTranslator.DISPLAY_NAME, diskPath.getFileName(), e);
            try {
                Files.deleteIfExists(tmp);
            } catch (Exception ignored) {}
        }
    }

    private static String sanitizeImportedEntry(String key, String val) {
        String sourceForSpaces = TranslationManager.getEnglishTranslation(key);
        if (sourceForSpaces == null || sourceForSpaces.isBlank()) {
            sourceForSpaces = key;
        }
        String cleaned = PlaceholderGuard.preserveEdgeSpaces(
                sourceForSpaces,
                DynamicNumberMasker.normalizeTokens(
                        PlaceholderGuard.cleanup(IconPreserver.restore(sourceForSpaces, val))
                )
        );
        if (cleaned == null || cleaned.isBlank() || TranslationManager.hasCorruptedMarker(key, cleaned)) {
            return null;
        }
        if (!DynamicNumberMasker.preservesAllTokens(key, cleaned)
                || !PlaceholderGuard.preservesFormatSpecifiers(sourceForSpaces, cleaned)
                || !PlaceholderGuard.preservesTechnicalUnits(sourceForSpaces, cleaned)) {
            return null;
        }
        return cleaned;
    }

    private static void readJsonEntries(Path file, Map<String, String> out, boolean trimValues) {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            extractStringMap(root, out, trimValues);
        } catch (Exception ignored) {}
    }

    private static void readJsonStream(InputStream in, Map<String, String> out, boolean trimValues) {
        try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            extractStringMap(root, out, trimValues);
        } catch (Exception ignored) {}
    }

    private static void extractStringMap(JsonElement root, Map<String, String> out, boolean trimValues) {
        if (root == null || !root.isJsonObject()) return;
        JsonObject obj = root.getAsJsonObject();
        for (Map.Entry<String, JsonElement> prop : obj.entrySet()) {
            if (prop.getValue().isJsonPrimitive()) {
                String k = prop.getKey();
                String v = prop.getValue().getAsString();
                if (k != null && v != null && !k.isBlank() && !v.isBlank()) {
                    out.put(trimValues ? k.trim() : k, trimValues ? v.trim() : v);
                }
            }
        }
    }

    private static void sendChat(Minecraft mc, String msg) {
        if (mc == null) return;
        mc.execute(() -> {
            if (mc.player != null) {
                mc.player.sendSystemMessage(TextLayout.preservedLiteral(msg));
            }
        });
    }
}