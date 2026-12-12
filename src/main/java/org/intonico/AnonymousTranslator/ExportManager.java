// --- START OF FILE main/java/org/intonico/anonymoustranslator/ExportManager.java ---

package org.intonico.anonymoustranslator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.intonico.anonymoustranslator.client.SoundNotificationHelper;
import org.intonico.anonymoustranslator.client.TextLayout;

public final class ExportManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final int PACK_FORMAT_1_20_1 = 15;
    private static final AtomicBoolean EXPORTING = new AtomicBoolean(false);

    private ExportManager() {}

    public static void exportResourcePack() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        if (!EXPORTING.compareAndSet(false, true)) {
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§e[AnonymousTranslator] กำลังส่งออกอยู่แล้ว กรุณารอสักครู่..."));
            return;
        }

        String targetLang = TranslationManager.getMinecraftLang();
        String googleLang = TranslationManager.getGoogleLang();
        if (targetLang == null || targetLang.isBlank() || "en".equalsIgnoreCase(googleLang)) {
            EXPORTING.set(false);
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§c[AnonymousTranslator] กรุณาเปลี่ยนภาษาในเกมเป็นภาษาเป้าหมาย (เช่น ภาษาไทย) ก่อนส่งออกแพ็ก"));
            return;
        }

        Map<String, String> cacheSnapshot = TranslationManager.getCacheSnapshot();
        if (cacheSnapshot.isEmpty()) {
            EXPORTING.set(false);
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§c[AnonymousTranslator] ยังไม่มีคำแปลในแคช กรุณาเล่นเกมหรือเปิดดูไอเทมก่อนส่งออก"));
            return;
        }

        Map<ResourceLocation, Resource> enLangResources = client.getResourceManager()
                .listResources("lang", loc -> loc.getPath().endsWith("/en_us.json") || loc.getPath().equals("lang/en_us.json"));
        Map<ResourceLocation, Resource> allLangResources = client.getResourceManager()
                .listResources("lang", loc -> loc.getPath().endsWith(".json"));

        Set<String> knownNamespaces = collectKnownNamespaces();

        Path gameDir = client.gameDirectory.toPath();
        Path resourcePacksDir = gameDir.resolve("resourcepacks");
        String cleanLangCode = targetLang.replaceAll("[^A-Za-z0-9_-]", "_").toLowerCase(Locale.ROOT);
        String fileSuffix = "th_th".equalsIgnoreCase(cleanLangCode) ? "TH" : cleanLangCode.toUpperCase(Locale.ROOT);
        String zipFileName = "AnonymousTranslator_Exported_" + fileSuffix + ".zip";
        Path exportZipPath = resourcePacksDir.resolve(zipFileName);
        Path tempZipPath = resourcePacksDir.resolve(zipFileName + ".tmp");

        client.player.sendSystemMessage(TextLayout.preservedLiteral("§e[AnonymousTranslator] กำลังรวบรวมคำแปลและสร้าง Resource Pack..."));

        CompletableFuture.runAsync(() -> {
            try {
                if (!Files.exists(resourcePacksDir)) {
                    Files.createDirectories(resourcePacksDir);
                }

                Map<String, String> keyToNamespace = new HashMap<>();
                indexLangResources(enLangResources, keyToNamespace);
                indexLangResources(allLangResources, keyToNamespace);

                Map<String, Map<String, String>> modLangMaps = new HashMap<>();
                int[] counts = buildModLangMaps(cacheSnapshot, keyToNamespace, knownNamespaces, modLangMaps);
                int totalKeys = counts[0];
                int skippedLiterals = counts[1];

                if (totalKeys == 0) {
                    sendClientMessage(client, "§c[AnonymousTranslator] ไม่พบ Language Key ที่ส่งออกได้ (หากต้องการส่งออกเควสต์ ใช้ §e/at export quests§c)");
                    return;
                }

                try (OutputStream fos = Files.newOutputStream(tempZipPath, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                     ZipOutputStream zos = new ZipOutputStream(fos, StandardCharsets.UTF_8)) {

                    writePackMcmeta(zos, "AnonymousTranslator Auto-Exported Language Pack (" + cleanLangCode + ")");
                    writeModLangEntries(zos, modLangMaps, cleanLangCode);
                }

                moveAtomicOrReplace(tempZipPath, exportZipPath);

                int finalTotalKeys = totalKeys;
                int finalModCount = modLangMaps.size();
                int finalSkipped = skippedLiterals;
                client.execute(() -> {
                    if (client.player != null) {
                        client.player.sendSystemMessage(TextLayout.preservedLiteral("§a[AnonymousTranslator] ✔ ส่งออกสำเร็จเรียบร้อย! (1.20.1 pack_format " + PACK_FORMAT_1_20_1 + ")"));
                        client.player.sendSystemMessage(TextLayout.preservedLiteral("§f- รวบรวมได้ทั้งหมด: §e" + finalTotalKeys + " §fคำแปล (จาก §b" + finalModCount + " §fม็อด)"));
                        if (finalSkipped > 0) {
                            client.player.sendSystemMessage(TextLayout.preservedLiteral("§7- ข้ามข้อความอิสระ " + finalSkipped + " รายการ (ส่งออกเควสต์ได้ที่ §e/at export quests§7 หรือทั้งหมดที่ §e/at export bundle§7)"));
                        }
                        client.player.sendSystemMessage(TextLayout.preservedLiteral("§7- บันทึกไว้ที่: §nresourcepacks/" + zipFileName));
                    }
                });
                SoundNotificationHelper.notifySuccess("ส่งออก Resource Pack สำเร็จ", finalTotalKeys + " คำแปล (" + finalModCount + " ม็อด)");
            } catch (Exception e) {
                try {
                    Files.deleteIfExists(tempZipPath);
                } catch (Exception ignored) {}
                sendClientMessage(client, "§c[AnonymousTranslator] เกิดข้อผิดพลาดในการส่งออก: " + e.getMessage());
                SoundNotificationHelper.notifyWarning("ส่งออกแพ็กไม่สำเร็จ", String.valueOf(e.getMessage()));
                AnonymousTranslator.LOGGER.error("Failed to export resource pack", e);
            } finally {
                EXPORTING.set(false);
            }
        });
    }

    public static void exportBundle() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        if (!EXPORTING.compareAndSet(false, true)) {
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§e[AnonymousTranslator] กำลังส่งออกอยู่แล้ว กรุณารอสักครู่..."));
            return;
        }

        String targetLang = TranslationManager.getMinecraftLang();
        String googleLang = TranslationManager.getGoogleLang();
        if (targetLang == null || targetLang.isBlank() || "en".equalsIgnoreCase(googleLang)) {
            EXPORTING.set(false);
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§c[AnonymousTranslator] กรุณาเปลี่ยนภาษาในเกมเป็นภาษาเป้าหมาย (เช่น ภาษาไทย) ก่อนส่งออก Bundle"));
            return;
        }

        Map<String, String> cacheSnapshot = TranslationManager.getCacheSnapshot();
        Map<String, String> overridesSnapshot = TranslationManager.getOverridesSnapshot();
        Map<String, String> sourcesSnapshot = TranslationManager.getSourcesSnapshot();
        Map<String, String> glossarySnapshot = GlossaryManager.getCustomTermsSnapshot();

        if (cacheSnapshot.isEmpty() && overridesSnapshot.isEmpty() && glossarySnapshot.isEmpty()) {
            EXPORTING.set(false);
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§c[AnonymousTranslator] ยังไม่มีคำแปลหรือพจนานุกรมให้ส่งออก"));
            return;
        }

        Map<ResourceLocation, Resource> enLangResources = client.getResourceManager()
                .listResources("lang", loc -> loc.getPath().endsWith("/en_us.json") || loc.getPath().equals("lang/en_us.json"));
        Map<ResourceLocation, Resource> allLangResources = client.getResourceManager()
                .listResources("lang", loc -> loc.getPath().endsWith(".json"));
        Set<String> knownNamespaces = collectKnownNamespaces();

        Path gameDir = client.gameDirectory.toPath();
        Path questsRoot = gameDir.resolve("config").resolve("ftbquests").resolve("quests");
        String cleanLangCode = targetLang.replaceAll("[^A-Za-z0-9_-]", "_").toLowerCase(Locale.ROOT);
        String fileSuffix = "th_th".equalsIgnoreCase(cleanLangCode) ? "TH" : cleanLangCode.toUpperCase(Locale.ROOT);
        Path bundleDir = ForgePlatform.modConfigDir();
        String zipFileName = "AnonymousTranslator_Bundle_" + fileSuffix + ".zip";
        Path bundleZipPath = bundleDir.resolve(zipFileName);
        Path tempZipPath = bundleDir.resolve(zipFileName + ".tmp");

        client.player.sendSystemMessage(TextLayout.preservedLiteral("§e[AnonymousTranslator] 📦 กำลังสร้างไฟล์ Modpack Bundle (.zip) แบบครบชุด..."));

        CompletableFuture.runAsync(() -> {
            try {
                Files.createDirectories(bundleDir);

                Map<String, String> keyToNamespace = new HashMap<>();
                indexLangResources(enLangResources, keyToNamespace);
                indexLangResources(allLangResources, keyToNamespace);

                Map<String, Map<String, String>> modLangMaps = new HashMap<>();
                int[] counts = buildModLangMaps(cacheSnapshot, keyToNamespace, knownNamespaces, modLangMaps);
                int totalLangKeys = counts[0];
                int questFiles = 0;

                try (OutputStream fos = Files.newOutputStream(tempZipPath, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                     ZipOutputStream zos = new ZipOutputStream(fos, StandardCharsets.UTF_8)) {

                    writePackMcmeta(zos, "AnonymousTranslator Modpack Bundle (" + cleanLangCode + ")");
                    if (totalLangKeys > 0) {
                        writeModLangEntries(zos, modLangMaps, cleanLangCode);
                    }

                    if (!cacheSnapshot.isEmpty()) {
                        writeJsonZipEntry(zos, "anonymoustranslator/cache_" + cleanLangCode + ".json", new TreeMap<>(cacheSnapshot));
                    }
                    if (!sourcesSnapshot.isEmpty()) {
                        writeJsonZipEntry(zos, "anonymoustranslator/sources_" + cleanLangCode + ".json", new TreeMap<>(sourcesSnapshot));
                    }
                    if (!overridesSnapshot.isEmpty()) {
                        writeJsonZipEntry(zos, "anonymoustranslator/overrides_" + cleanLangCode + ".json", new TreeMap<>(overridesSnapshot));
                    }
                    if (!glossarySnapshot.isEmpty()) {
                        writeJsonZipEntry(zos, "anonymoustranslator/dictionary.json", new TreeMap<>(glossarySnapshot));
                    }

                    if (Files.isDirectory(questsRoot)) {
                        List<Path> snbtFiles;
                        try (Stream<Path> walk = Files.walk(questsRoot)) {
                            snbtFiles = walk.filter(p -> Files.isRegularFile(p) && p.toString().toLowerCase(Locale.ROOT).endsWith(".snbt")).toList();
                        }
                        for (Path file : snbtFiles) {
                            Path rel = questsRoot.relativize(file);
                            String relNorm = rel.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
                            boolean isLangDir = relNorm.startsWith("lang/");
                            String zipRel;
                            if (isLangDir) {
                                if (relNorm.equals("lang/en_us.snbt")) {
                                    zipRel = "ftbquests/quests/lang/" + cleanLangCode + ".snbt";
                                } else if (relNorm.startsWith("lang/en_us/")) {
                                    String sub = rel.toString().replace('\\', '/').substring("lang/en_us/".length());
                                    zipRel = "ftbquests/quests/lang/" + cleanLangCode + "/" + sub;
                                } else {
                                    continue;
                                }
                            } else {
                                zipRel = "ftbquests/quests/" + rel.toString().replace('\\', '/');
                            }
                            String content = Files.readString(file, StandardCharsets.UTF_8);
                            SnbtExportResult res = rewriteSnbtWithCache(content, isLangDir, cacheSnapshot);
                            ZipEntry entry = new ZipEntry(zipRel);
                            zos.putNextEntry(entry);
                            zos.write(res.content().getBytes(StandardCharsets.UTF_8));
                            zos.closeEntry();
                            questFiles++;
                        }
                    }
                }

                moveAtomicOrReplace(tempZipPath, bundleZipPath);

                int finalLang = totalLangKeys;
                int finalCache = cacheSnapshot.size();
                int finalOv = overridesSnapshot.size();
                int finalGloss = glossarySnapshot.size();
                int finalQuests = questFiles;
                client.execute(() -> {
                    if (client.player != null) {
                        client.player.sendSystemMessage(TextLayout.preservedLiteral("§a[AnonymousTranslator] 📦 ส่งออก Modpack Bundle สำเร็จ!"));
                        client.player.sendSystemMessage(TextLayout.preservedLiteral(
                                "§f- แคชทั้งหมด: §e" + String.format("%,d", finalCache)
                                        + " §7(แก้เอง §d" + finalOv + "§7, ศัพท์ §b" + finalGloss
                                        + "§7, Lang Pack §a" + finalLang + "§7"
                                        + (finalQuests > 0 ? ", เควสต์ §6" + finalQuests + " ไฟล์§7" : "") + ")"
                        ));
                        client.player.sendSystemMessage(TextLayout.preservedLiteral("§7- บันทึกไว้ที่: §nconfig/anonymoustranslator/" + zipFileName));
                        client.player.sendSystemMessage(TextLayout.preservedLiteral("§7(แชร์ไฟล์นี้ให้เพื่อนวางใน §fconfig/anonymoustranslator/import/ §7แล้วพิมพ์ §e/at import§7 ได้เลย!)"));
                    }
                });
                SoundNotificationHelper.notifySuccess("ส่งออก Bundle สำเร็จ", zipFileName);
            } catch (Exception e) {
                try {
                    Files.deleteIfExists(tempZipPath);
                } catch (Exception ignored) {}
                sendClientMessage(client, "§c[AnonymousTranslator] ส่งออก Bundle ไม่สำเร็จ: " + e.getMessage());
                SoundNotificationHelper.notifyWarning("ส่งออก Bundle ไม่สำเร็จ", String.valueOf(e.getMessage()));
                AnonymousTranslator.LOGGER.error("Failed to export bundle", e);
            } finally {
                EXPORTING.set(false);
            }
        });
    }

    public static void exportFtbQuests() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        if (!EXPORTING.compareAndSet(false, true)) {
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§e[AnonymousTranslator] กำลังส่งออกอยู่แล้ว กรุณารอสักครู่..."));
            return;
        }

        String targetLang = TranslationManager.getMinecraftLang();
        String googleLang = TranslationManager.getGoogleLang();
        if (targetLang == null || targetLang.isBlank() || "en".equalsIgnoreCase(googleLang)) {
            EXPORTING.set(false);
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§c[AnonymousTranslator] กรุณาเปลี่ยนภาษาในเกมเป็นภาษาเป้าหมาย (เช่น ภาษาไทย) ก่อนส่งออกเควสต์"));
            return;
        }

        Map<String, String> cacheSnapshot = TranslationManager.getCacheSnapshot();
        if (cacheSnapshot.isEmpty()) {
            EXPORTING.set(false);
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§c[AnonymousTranslator] ยังไม่มีคำแปลในแคช กรุณารัน §e/at prefetch quests §cก่อนส่งออก"));
            return;
        }

        Path gameDir = client.gameDirectory.toPath();
        Path questsRoot = gameDir.resolve("config").resolve("ftbquests").resolve("quests");
        if (!Files.isDirectory(questsRoot)) {
            EXPORTING.set(false);
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§c[AnonymousTranslator] ไม่พบโฟลเดอร์ config/ftbquests/quests/ บนเครื่องนี้"));
            return;
        }

        String cleanLangCode = targetLang.replaceAll("[^A-Za-z0-9_-]", "_").toLowerCase(Locale.ROOT);
        Path exportRoot = ForgePlatform.modConfigDir().resolve("exported_ftbquests");

        client.player.sendSystemMessage(TextLayout.preservedLiteral("§e[AnonymousTranslator] 📜 กำลังสร้างไฟล์ FTB Quests ฉบับแปล (.snbt)..."));

        CompletableFuture.runAsync(() -> {
            try {
                Files.createDirectories(exportRoot);

                List<Path> snbtFiles;
                try (Stream<Path> walk = Files.walk(questsRoot)) {
                    snbtFiles = walk.filter(p -> Files.isRegularFile(p) && p.toString().toLowerCase(Locale.ROOT).endsWith(".snbt")).toList();
                }

                if (snbtFiles.isEmpty()) {
                    sendClientMessage(client, "§c[AnonymousTranslator] ไม่พบไฟล์ .snbt ใน config/ftbquests/quests/");
                    return;
                }

                int filesWritten = 0;
                int translatedCount = 0;
                int untranslatedCount = 0;

                for (Path file : snbtFiles) {
                    Path rel = questsRoot.relativize(file);
                    String relNorm = rel.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
                    boolean isLangDir = relNorm.startsWith("lang/");

                    Path outPath;
                    if (isLangDir) {
                        if (relNorm.equals("lang/en_us.snbt")) {
                            outPath = exportRoot.resolve("lang").resolve(cleanLangCode + ".snbt");
                        } else if (relNorm.startsWith("lang/en_us/")) {
                            String sub = rel.toString().replace('\\', '/').substring("lang/en_us/".length());
                            outPath = exportRoot.resolve("lang").resolve(cleanLangCode).resolve(sub);
                        } else {
                            continue;
                        }
                    } else {
                        outPath = exportRoot.resolve(rel);
                    }

                    String content = Files.readString(file, StandardCharsets.UTF_8);
                    SnbtExportResult res = rewriteSnbtWithCache(content, isLangDir, cacheSnapshot);
                    translatedCount += res.translated();
                    untranslatedCount += res.untranslated();

                    Files.createDirectories(outPath.getParent());
                    Files.writeString(outPath, res.content(), StandardCharsets.UTF_8);
                    filesWritten++;
                }

                int finalFiles = filesWritten;
                int finalTrans = translatedCount;
                int finalMissing = untranslatedCount;
                client.execute(() -> {
                    if (client.player != null) {
                        client.player.sendSystemMessage(TextLayout.preservedLiteral("§a[AnonymousTranslator] ✔ ส่งออก FTB Quests เสร็จสิ้น!"));
                        client.player.sendSystemMessage(TextLayout.preservedLiteral(
                                "§f- เขียนไฟล์ .snbt: §e" + finalFiles + " §fไฟล์ (แปลแล้ว §a" + finalTrans
                                        + " §fข้อความ" + (finalMissing > 0 ? "§7, ยังไม่มีในแคช " + finalMissing : "") + "§f)"
                        ));
                        client.player.sendSystemMessage(TextLayout.preservedLiteral("§7- บันทึกไว้ที่: §nconfig/anonymoustranslator/exported_ftbquests/"));
                        if (finalMissing > 0) {
                            client.player.sendSystemMessage(TextLayout.preservedLiteral("§7(รัน §e/at prefetch quests §7ก่อนแล้ว export ใหม่เพื่อความครบ 100%)"));
                        }
                    }
                });
                SoundNotificationHelper.notifySuccess("ส่งออก FTB Quests สำเร็จ", finalFiles + " ไฟล์ (" + finalTrans + " ข้อความ)");
            } catch (Exception e) {
                sendClientMessage(client, "§c[AnonymousTranslator] ส่งออก FTB Quests ไม่สำเร็จ: " + e.getMessage());
                SoundNotificationHelper.notifyWarning("ส่งออกเควสต์ไม่สำเร็จ", String.valueOf(e.getMessage()));
                AnonymousTranslator.LOGGER.error("Failed to export FTB Quests", e);
            } finally {
                EXPORTING.set(false);
            }
        });
    }

    private static Set<String> collectKnownNamespaces() {
        Set<String> knownNamespaces = new HashSet<>();
        knownNamespaces.add("minecraft");
        knownNamespaces.add("forge");
        knownNamespaces.add("c");
        for (ForgePlatform.ModName mod : ForgePlatform.mods()) {
            knownNamespaces.add(mod.id().toLowerCase(Locale.ROOT));
        }
        return knownNamespaces;
    }

    private static int[] buildModLangMaps(
            Map<String, String> cacheSnapshot,
            Map<String, String> keyToNamespace,
            Set<String> knownNamespaces,
            Map<String, Map<String, String>> modLangMaps
    ) {
        int totalKeys = 0;
        int skippedLiterals = 0;

        for (Map.Entry<String, String> entry : cacheSnapshot.entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue();

            if (key == null || val == null || val.isBlank() || key.startsWith("lit:")) {
                continue;
            }
            if (key.contains("{{N") || val.contains("{{N")
                    || key.contains("{{R") || val.contains("{{R")
                    || TranslationManager.hasCorruptedMarker(key, val)) {
                continue;
            }
            if (TranslationManager.isKeyExcluded(key)) {
                continue;
            }

            String namespace = keyToNamespace.get(key);
            if (namespace == null) {
                if (isValidModKey(key, knownNamespaces)) {
                    namespace = guessNamespace(key, knownNamespaces);
                } else {
                    skippedLiterals++;
                    continue;
                }
            }

            if (ModFilterManager.isNamespaceIgnored(namespace)) {
                continue;
            }

            modLangMaps.computeIfAbsent(namespace, k -> new TreeMap<>()).put(key, val);
            totalKeys++;
        }
        return new int[]{totalKeys, skippedLiterals};
    }

    private static void writePackMcmeta(ZipOutputStream zos, String description) throws Exception {
        JsonObject pack = new JsonObject();
        pack.addProperty("pack_format", PACK_FORMAT_1_20_1);
        pack.addProperty("description", description);
        JsonObject mcmeta = new JsonObject();
        mcmeta.add("pack", pack);

        ZipEntry metaEntry = new ZipEntry("pack.mcmeta");
        zos.putNextEntry(metaEntry);
        zos.write(GSON.toJson(mcmeta).getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static void writeModLangEntries(
            ZipOutputStream zos, Map<String, Map<String, String>> modLangMaps, String cleanLangCode
    ) throws Exception {
        for (Map.Entry<String, Map<String, String>> modEntry : modLangMaps.entrySet()) {
            String namespace = modEntry.getKey();
            Map<String, String> langData = modEntry.getValue();

            String jsonContent = GSON.toJson(langData);
            ZipEntry langEntry = new ZipEntry("assets/" + namespace + "/lang/" + cleanLangCode + ".json");
            zos.putNextEntry(langEntry);
            zos.write(jsonContent.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
    }

    private static void writeJsonZipEntry(ZipOutputStream zos, String path, Object data) throws Exception {
        ZipEntry entry = new ZipEntry(path);
        zos.putNextEntry(entry);
        zos.write(GSON.toJson(data).getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static void moveAtomicOrReplace(Path tempZipPath, Path targetZipPath) throws Exception {
        try {
            Files.move(tempZipPath, targetZipPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tempZipPath, targetZipPath, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private record SnbtExportResult(String content, int translated, int untranslated) {}

    private static SnbtExportResult rewriteSnbtWithCache(String src, boolean isLangFile, Map<String, String> cacheSnapshot) {
        StringBuilder out = new StringBuilder(src.length() + 256);
        int pos = 0;
        int lastCopied = 0;
        int translated = 0;
        int untranslated = 0;

        String pendingKey = null;
        Deque<String> stack = new ArrayDeque<>();

        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (Character.isWhitespace(c)) {
                pos++;
                continue;
            }
            if (c == '#' || (c == '/' && pos + 1 < src.length() && src.charAt(pos + 1) == '/')) {
                while (pos < src.length() && src.charAt(pos) != '\n') pos++;
                continue;
            }
            if (c == '{' || c == '[') {
                stack.push(pendingKey != null ? pendingKey : (!stack.isEmpty() ? stack.peek() : ""));
                pendingKey = null;
                pos++;
                continue;
            }
            if (c == '}' || c == ']') {
                if (!stack.isEmpty()) stack.pop();
                pendingKey = null;
                pos++;
                continue;
            }
            if (c == ',' || c == ':') {
                pos++;
                continue;
            }

            if (c == '"' || c == '\'') {
                int tokenStart = pos;
                char quote = c;
                pos++;
                StringBuilder decoded = new StringBuilder();
                while (pos < src.length()) {
                    char ch = src.charAt(pos++);
                    if (ch == '\\' && pos < src.length()) {
                        char next = src.charAt(pos++);
                        switch (next) {
                            case 'n' -> decoded.append('\n');
                            case 't' -> decoded.append('\t');
                            case 'r' -> decoded.append('\r');
                            case 'b' -> decoded.append('\b');
                            case 'f' -> decoded.append('\f');
                            case 'u' -> {
                                if (pos + 4 <= src.length()) {
                                    String hex = src.substring(pos, pos + 4);
                                    try {
                                        decoded.append((char) Integer.parseInt(hex, 16));
                                        pos += 4;
                                    } catch (NumberFormatException ignored) {
                                        decoded.append("\\u");
                                    }
                                } else {
                                    decoded.append("\\u");
                                }
                            }
                            case '\\', '"', '\'' -> decoded.append(next);
                            default -> decoded.append(next);
                        }
                    } else if (ch == quote) {
                        break;
                    } else {
                        decoded.append(ch);
                    }
                }
                int tokenEnd = pos;
                String str = decoded.toString();

                int look = skipWhitespaceAndCommentsLookahead(src, pos);
                if (look < src.length() && src.charAt(look) == ':') {
                    pendingKey = str;
                } else {
                    String activeKey = (pendingKey != null) ? pendingKey : (!stack.isEmpty() ? stack.peek() : "");
                    boolean isTargetValue = isLangFile
                            || "title".equals(activeKey)
                            || "subtitle".equals(activeKey)
                            || "description".equals(activeKey);
                    pendingKey = null;

                    if (isTargetValue && !str.isBlank()) {
                        String trimmed = str.trim();
                        if (!(trimmed.startsWith("{") && trimmed.endsWith("}"))) {
                            String trans = lookupQuestTranslation(str, cacheSnapshot);
                            if (trans != null && !trans.equals(str)) {
                                String preserved = PlaceholderGuard.preserveEdgeSpaces(str, trans);
                                if (!preserved.equals(str)) {
                                    out.append(src, lastCopied, tokenStart);
                                    out.append(quote).append(escapeSnbtString(preserved, quote)).append(quote);
                                    lastCopied = tokenEnd;
                                    translated++;
                                }
                            } else if (TranslationManager.isTranslatableLiteralText(trimmed)) {
                                untranslated++;
                            }
                        }
                    }
                }
                continue;
            }

            int start = pos;
            while (pos < src.length()) {
                char bc = src.charAt(pos);
                if (Character.isWhitespace(bc) || bc == ':' || bc == ',' || bc == '{' || bc == '}' || bc == '[' || bc == ']' || bc == '#') {
                    break;
                }
                pos++;
            }
            String bare = src.substring(start, pos);
            int look = skipWhitespaceAndCommentsLookahead(src, pos);
            if (look < src.length() && src.charAt(look) == ':') {
                pendingKey = bare;
            } else {
                pendingKey = null;
            }
        }

        if (lastCopied < src.length()) {
            out.append(src, lastCopied, src.length());
        }
        return new SnbtExportResult(out.toString(), translated, untranslated);
    }

    private static int skipWhitespaceAndCommentsLookahead(String src, int pos) {
        int look = pos;
        while (look < src.length()) {
            char lc = src.charAt(look);
            if (Character.isWhitespace(lc)) {
                look++;
            } else if (lc == '#' || (lc == '/' && look + 1 < src.length() && src.charAt(look + 1) == '/')) {
                while (look < src.length() && src.charAt(look) != '\n') look++;
            } else {
                break;
            }
        }
        return look;
    }

    private static String lookupQuestTranslation(String raw, Map<String, String> cacheSnapshot) {
        String direct = cacheSnapshot.get(raw);
        if (direct != null) return direct;

        String prepared = raw.replace("\\n", "\n").replace("\\t", "\t");
        String unwrapped = TranslationManager.unwrapSoftBreaks(prepared).trim();
        if (unwrapped.isEmpty()) return null;

        String hit = cacheSnapshot.get(unwrapped);
        if (hit != null) return hit;

        if (AnonymousTranslatorConfig.get().maskDynamicNumbers) {
            DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(unwrapped);
            if (masked.hasNumbers()) {
                String tplHit = cacheSnapshot.get(masked.template());
                if (tplHit != null) {
                    return DynamicNumberMasker.unmask(tplHit, masked);
                }
            }
        }
        return null;
    }

    private static String escapeSnbtString(String text, char quote) {
        StringBuilder sb = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                sb.append("\\\\");
            } else if (c == quote) {
                sb.append('\\').append(quote);
            } else if (c == '\n') {
                sb.append("\\n");
            } else if (c == '\r') {
                // ignore CR
            } else if (c == '\t') {
                sb.append("\\t");
            } else if (c == '\b') {
                sb.append("\\b");
            } else if (c == '\f') {
                sb.append("\\f");
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static void indexLangResources(Map<ResourceLocation, Resource> langResources, Map<String, String> keyToNamespace) {
        for (Map.Entry<ResourceLocation, Resource> resEntry : langResources.entrySet()) {
            String ns = resEntry.getKey().getNamespace();
            try (InputStream in = resEntry.getValue().open();
                 InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                JsonElement root = JsonParser.parseReader(reader);
                if (root != null && root.isJsonObject()) {
                    for (Map.Entry<String, JsonElement> prop : root.getAsJsonObject().entrySet()) {
                        keyToNamespace.putIfAbsent(prop.getKey(), ns);
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    private static void sendClientMessage(Minecraft client, String msg) {
        client.execute(() -> {
            if (client.player != null) {
                client.player.sendSystemMessage(TextLayout.preservedLiteral(msg));
            }
        });
    }

    private static boolean isValidModKey(String key, Set<String> knownNamespaces) {
        if (key.length() < 5 || key.indexOf('.') <= 0 || key.startsWith(".") || key.endsWith(".")) {
            return false;
        }
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (Character.isWhitespace(c) || c == '§' || c == '=') {
                return false;
            }
            boolean allowed = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '.' || c == '_' || c == '-' || c == ':' || c == '/';
            if (!allowed) {
                return false;
            }
        }
        String[] parts = key.split("\\.");
        if (parts.length < 2) {
            return false;
        }
        for (String p : parts) {
            if (p.isEmpty()) return false;
        }
        if (knownNamespaces.contains(extractNsPart(parts[0]))) return true;
        if (knownNamespaces.contains(extractNsPart(parts[1]))) return true;
        return parts.length >= 3 && knownNamespaces.contains(extractNsPart(parts[2]));
    }

    private static String extractNsPart(String segment) {
        String lower = segment.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':');
        return (colon > 0) ? lower.substring(0, colon) : lower;
    }

    private static String guessNamespace(String key, Set<String> knownNamespaces) {
        String[] parts = key.split("\\.");
        if (parts.length >= 2) {
            String ns1 = extractNsPart(parts[1]);
            if (knownNamespaces.contains(ns1)) {
                return ns1;
            }
        }
        if (parts.length >= 3) {
            String ns2 = extractNsPart(parts[2]);
            if (knownNamespaces.contains(ns2)) {
                return ns2;
            }
        }
        if (parts.length >= 1) {
            String ns0 = extractNsPart(parts[0]);
            if (knownNamespaces.contains(ns0)) {
                return ns0;
            }
        }
        return "minecraft";
    }
}