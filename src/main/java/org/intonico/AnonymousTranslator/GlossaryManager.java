// --- START OF FILE main/java/org/intonico/anonymoustranslator/GlossaryManager.java ---

package org.intonico.anonymoustranslator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.intonico.anonymoustranslator.client.TextLayout;

public final class GlossaryManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Type DICT_TYPE = new TypeToken<Map<String, String>>() {}.getType();

    private static final List<String> EXTRA_THAI_ATOMIC_WORDS = List.of(
            "ออลเดอะโมเดียม", "อันออบเทเนียม", "ไวเบรเนียม", "เนเธอไรต์", "เรดสโตนฟลักซ์",
            "เรดสโตน", "โกลว์สโตน", "ลาพิสลาซูลี", "แอเมทิสต์", "ออบซิเดียน", "เบดร็อก",
            "อิเล็กตรัม", "คอนสแตนแทน", "ซิกนาลัม", "เอนเดอเรียม", "อินวาร์",
            "มานาสตีล", "เทอร์ราสตีล", "เอเลเมนเทียม", "แอนดีไซต์", "โอเวอร์เวิลด์",
            "ดิเอนด์", "เนเธอร์", "ไทเทเนียม", "ยูเรเนียม", "แพลตตินัม", "อะลูมิเนียม",
            "แมกนีเซียม", "ซิลิคอน", "ไดมอนด์", "เอเมอรัลด์", "ควอตซ์", "ลาพิส",
            "คอมพิวเตอร์", "คอนโทรลเลอร์", "เจเนอเรเตอร์", "คาปาซิเตอร์", "แบตเตอรี่",
            "เทอร์ไบน์", "รีแอคเตอร์", "โปรเซสเซอร์", "อินเตอร์เฟซ", "อินเวนทอรี",
            "มอนสเตอร์", "ครีปเปอร์", "สเกเลตัน", "ซอมบี้", "เอนเดอร์แมน", "สปอว์นเนอร์",
            "วอร์เดน", "พิกลิน", "ชัลเกอร์", "แฟนทอม", "ซิลเวอร์ฟิช", "การ์เดียน",
            "เทเลพอร์ต", "พอร์ทัล", "ซิลค์ทัช", "เอนแชนต์", "ร่ายมนตร์", "อัปเกรด",
            "คูลดาวน์", "คราฟติ้ง", "คราฟต์", "ทูลทิป", "เอฟเฟกต์", "สเตตัส", "สตอเรจ",
            "อาร์เมอร์", "ดาเมจ", "ฟลักซ์", "มานา", "ไอเทม", "บล็อก", "ม็อด", "เควสต์",
            "ไบโอม", "เลเวล", "เทียร์", "ชาร์จ", "ออโต้", "ดิจิทัล", "อินพุต", "เอาต์พุต",
            "รีเซ็ต", "คอนฟิก", "เซิร์ฟเวอร์", "ไคลเอนต์", "เรนเดอร์", "เท็กซ์เจอร์",
            "พาร์ติเคิล", "แอนิเมชัน", "พรีเซ็ต", "สกิล", "ดีบัฟ", "ดรอป", "ฟาร์ม", "บอส",
            "แท่งเหล็ก", "ไข่มุกเอนเดอร์", "ดาวเนเธอร์", "แท่งเบลซ"
    );

    private record Term(String key, String value) {}

    private static final Map<String, String> ALL_GLOSSARY = new LinkedHashMap<>();
    private static final Map<String, String> SELECTIVE_GUARD = new LinkedHashMap<>();
    private static final Map<String, Term> ALL_GLOSSARY_LOWER = new HashMap<>();
    private static final Map<String, Term> SELECTIVE_GUARD_LOWER = new HashMap<>();

    private static volatile Pattern ALL_PATTERN;
    private static volatile Pattern SELECTIVE_PATTERN;
    private static volatile Pattern THAI_ATOMIC_PATTERN;

    private GlossaryManager() {}

    public static synchronized void init() {
        ALL_GLOSSARY.clear();
        SELECTIVE_GUARD.clear();
        ALL_GLOSSARY_LOWER.clear();
        SELECTIVE_GUARD_LOWER.clear();
        loadBuiltInTerms();
        loadCustomDictionary();
        ALL_PATTERN = compilePattern(ALL_GLOSSARY);
        SELECTIVE_PATTERN = compilePattern(SELECTIVE_GUARD);
        THAI_ATOMIC_PATTERN = compileThaiAtomicPattern();
        TextLayout.clearWrapCache();
    }

    private static Path dictionaryPath() {
        return ForgePlatform.modConfigDir().resolve("dictionary.json");
    }

    public static synchronized Map<String, String> getCustomTermsSnapshot() {
        Map<String, String> result = new LinkedHashMap<>();
        Path path = dictionaryPath();
        if (!Files.exists(path)) {
            return result;
        }
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            Map<String, String> custom = GSON.fromJson(reader, DICT_TYPE);
            if (custom != null) {
                custom.forEach((k, v) -> {
                    if (k != null && v != null && !k.isBlank() && !v.isBlank() && !"ExampleEnglishTerm".equals(k.trim())) {
                        result.put(k.trim(), v.trim());
                    }
                });
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] ไม่สามารถอ่านไฟล์ dictionary.json ได้", AnonymousTranslator.DISPLAY_NAME, e);
        }
        return result;
    }

    public static synchronized boolean addCustomTerm(String english, String thai) {
        if (english == null || thai == null || english.isBlank() || thai.isBlank()) {
            return false;
        }
        Map<String, String> single = new LinkedHashMap<>();
        single.put(english.trim(), thai.trim());
        return mergeCustomTerms(single, true) >= 0;
    }

    public static synchronized boolean saveCustomTermEdit(String oldEnglish, String newEnglish, String newThai) {
        if (newEnglish == null || newThai == null || newEnglish.isBlank() || newThai.isBlank()) {
            return false;
        }
        Map<String, String> custom = readDictionaryRawForEdit();
        if (custom == null) {
            return false;
        }
        if (oldEnglish != null && !oldEnglish.isBlank() && !oldEnglish.trim().equals(newEnglish.trim())) {
            custom.remove(oldEnglish.trim());
        }
        custom.remove("ExampleEnglishTerm");
        custom.put(newEnglish.trim(), newThai.trim());
        return writeDictionaryAndReload(custom);
    }

    public static synchronized boolean removeCustomTerm(String english) {
        if (english == null || english.isBlank()) {
            return false;
        }
        Map<String, String> custom = readDictionaryRawForEdit();
        if (custom == null) {
            return false;
        }
        if (custom.remove(english.trim()) == null) {
            return false;
        }
        return writeDictionaryAndReload(custom);
    }

    public static synchronized int mergeCustomTerms(Map<String, String> terms, boolean overwriteExisting) {
        if (terms == null || terms.isEmpty()) {
            return 0;
        }
        Map<String, String> custom = readDictionaryRawForEdit();
        if (custom == null) {
            return -1;
        }

        int addedOrUpdated = 0;
        for (Map.Entry<String, String> entry : terms.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) continue;
            String en = entry.getKey().trim();
            String th = entry.getValue().trim();
            if (en.isBlank() || th.isBlank() || "ExampleEnglishTerm".equals(en)) continue;
            if (!overwriteExisting && custom.containsKey(en)) continue;
            if (!th.equals(custom.get(en))) {
                custom.put(en, th);
                addedOrUpdated++;
            }
        }

        if (addedOrUpdated > 0 && !writeDictionaryAndReload(custom)) {
            return -1;
        }
        return addedOrUpdated;
    }

    public static List<Map.Entry<String, String>> suggestTermsFromOverrides(int limit) {
        Map<String, String> overrides = TranslationManager.getOverridesSnapshot();
        if (overrides.isEmpty() || limit <= 0) {
            return List.of();
        }
        Map<String, String> existingCustom = getCustomTermsSnapshot();
        Map<String, String> candidates = new LinkedHashMap<>();

        for (Map.Entry<String, String> kv : overrides.entrySet()) {
            String key = kv.getKey();
            String th = kv.getValue();
            if (key == null || th == null || th.isBlank()) continue;

            String en = TranslationManager.getEnglishTranslation(key);
            if (en == null || en.isBlank()) {
                if (TranslationManager.isKeyFormat(key)) continue;
                en = key;
            }
            en = en.trim();
            th = th.trim();

            if (en.length() < 3 || en.length() > 32 || th.length() > 40) continue;
            if (en.equalsIgnoreCase(th) || en.contains("\n") || th.contains("\n")) continue;
            if (en.contains("{{") || en.contains("%") || en.contains("§") || th.contains("{{")) continue;
            if (en.split("\\s+").length > 3) continue;

            String enLower = en.toLowerCase(Locale.ROOT);
            if (ALL_GLOSSARY_LOWER.containsKey(enLower) || existingCustom.containsKey(en)) {
                continue;
            }
            if (!containsAsciiLetter(en)) continue;

            candidates.putIfAbsent(en, th);
        }

        List<Map.Entry<String, String>> out = new ArrayList<>();
        for (Map.Entry<String, String> e : candidates.entrySet()) {
            out.add(new AbstractMap.SimpleImmutableEntry<>(e.getKey(), e.getValue()));
        }
        out.sort(Comparator.comparingInt((Map.Entry<String, String> e) -> e.getKey().split("\\s+").length)
                .thenComparing(Map.Entry::getKey, String.CASE_INSENSITIVE_ORDER));
        return out.size() > limit ? out.subList(0, limit) : out;
    }

    private static boolean containsAsciiLetter(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                return true;
            }
        }
        return false;
    }

    private static Map<String, String> readDictionaryRawForEdit() {
        Path configPath = dictionaryPath();
        try {
            Files.createDirectories(configPath.getParent());
            Map<String, String> custom = new LinkedHashMap<>();
            if (Files.exists(configPath)) {
                try (Reader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
                    Map<String, String> existing = GSON.fromJson(reader, DICT_TYPE);
                    if (existing != null) {
                        custom.putAll(existing);
                    }
                } catch (Exception parseErr) {
                    AnonymousTranslator.LOGGER.warn(
                            "[{}] ไฟล์ dictionary.json รูปแบบผิดพลาด จึงยกเลิกการเขียนทับเพื่อกันข้อมูลหาย",
                            AnonymousTranslator.DISPLAY_NAME, parseErr
                    );
                    return null;
                }
            }
            return custom;
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] ไม่สามารถเปิดไฟล์ dictionary.json ได้", AnonymousTranslator.DISPLAY_NAME, e);
            return null;
        }
    }

    private static boolean writeDictionaryAndReload(Map<String, String> custom) {
        Path configPath = dictionaryPath();
        Path tmp = configPath.resolveSibling("dictionary.json.tmp");
        try {
            Files.createDirectories(configPath.getParent());
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(custom, writer);
            }
            try {
                Files.move(tmp, configPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, configPath, StandardCopyOption.REPLACE_EXISTING);
            }
            init();
            return true;
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] ไม่สามารถบันทึก dictionary.json ได้", AnonymousTranslator.DISPLAY_NAME, e);
            try {
                Files.deleteIfExists(tmp);
            } catch (Exception ignored) {}
            return false;
        }
    }

    private static void loadBuiltInTerms() {
        // Keys & proper nouns protected for BOTH AI and Google
        addSelective("Spacebar", "Spacebar");
        addSelective("Allthemodium", "ออลเดอะโมเดียม");
        addSelective("Unobtainium", "อันออบเทเนียม");
        addSelective("Vibranium", "ไวเบรเนียม");
        addSelective("Netherite", "เนเธอไรต์");
        addSelective("Redstone Flux", "เรดสโตนฟลักซ์");
        addSelective("Forge Energy", "พลังงานฟอร์จ");
        addSelective("Redstone", "เรดสโตน");
        addSelective("Glowstone", "โกลว์สโตน");
        addSelective("Lapis Lazuli", "ลาพิสลาซูลี");
        addSelective("Obsidian", "ออบซิเดียน");
        addSelective("Bedrock", "เบดร็อก");
        addSelective("End Stone", "หินดิเอนด์");
        addSelective("Electrum", "อิเล็กตรัม");
        addSelective("Constantan", "คอนสแตนแทน");
        addSelective("Signalum", "ซิกนาลัม");
        addSelective("Enderium", "เอนเดอเรียม");
        addSelective("Manasteel", "มานาสตีล");
        addSelective("Terrasteel", "เทอร์ราสตีล");
        addSelective("Elementium", "เอเลเมนเทียม");
        addSelective("Andesite Alloy", "โลหะผสมแอนดีไซต์");
        addSelective("Ender Pearl", "ไข่มุกเอนเดอร์");
        addSelective("Nether Star", "ดาวเนเธอร์");
        addSelective("Blaze Rod", "แท่งเบลซ");
        addSelective("Blaze Powder", "ผงเบลซ");
        addSelective("Overworld", "โอเวอร์เวิลด์");
        addSelective("The Nether", "เนเธอร์");
        addSelective("The End", "ดิเอนด์");

        // Minecraft Mobs (prevents Google literal errors like Creeper -> ลดา)
        addSelective("Wither Skeleton", "วิเธอร์สเกเลตัน");
        addSelective("Elder Guardian", "เอลเดอร์การ์เดียน");
        addSelective("Zombified Piglin", "ซอมบี้พิกลิน");
        addSelective("Piglin Brute", "พิกลินบรูต");
        addSelective("Ender Dragon", "มังกรเอนเดอร์");
        addSelective("Magma Cube", "แมกมาคิวบ์");
        addSelective("Iron Golem", "โกเลมเหล็ก");
        addSelective("Snow Golem", "โกเลมหิมะ");
        addSelective("Wandering Trader", "พ่อค้าพเนจร");
        addSelective("Cave Spider", "แมงมุมถ้ำ");
        addSelective("Creepers", "ครีปเปอร์");
        addSelective("Creeper", "ครีปเปอร์");
        addSelective("Endermen", "เอนเดอร์แมน");
        addSelective("Enderman", "เอนเดอร์แมน");
        addSelective("Endermite", "เอนเดอร์ไมต์");
        addSelective("Silverfish", "ซิลเวอร์ฟิช");
        addSelective("Shulkers", "ชัลเกอร์");
        addSelective("Shulker", "ชัลเกอร์");
        addSelective("Phantoms", "แฟนทอม");
        addSelective("Phantom", "แฟนทอม");
        addSelective("Wardens", "วอร์เดน");
        addSelective("Warden", "วอร์เดน");
        addSelective("Piglins", "พิกลิน");
        addSelective("Piglin", "พิกลิน");
        addSelective("Hoglin", "ฮอกลิน");
        addSelective("Zoglin", "ซอกลิน");
        addSelective("Strider", "สไตรเดอร์");
        addSelective("Blazes", "เบลซ");
        addSelective("Blaze", "เบลซ");
        addSelective("Ghasts", "แกสต์");
        addSelective("Ghast", "แกสต์");
        addSelective("Slimes", "สไลม์");
        addSelective("Slime", "สไลม์");
        addSelective("Pillagers", "พิลลาเจอร์");
        addSelective("Pillager", "พิลลาเจอร์");
        addSelective("Vindicator", "วินดิเคเตอร์");
        addSelective("Evoker", "อีโวเกอร์");
        addSelective("Ravager", "ราเวเจอร์");
        addSelective("Allays", "อัลเลย์");
        addSelective("Allay", "อัลเลย์");
        addSelective("Axolotl", "แอกโซลอเติล");
        addSelective("Guardians", "การ์เดียน");
        addSelective("Guardian", "การ์เดียน");
        addSelective("Mooshroom", "มูชรูม");
        addSelective("Sniffer", "สนิฟเฟอร์");
        addSelective("Creaking", "ครีกกิ้ง");

        // Fixed game stats & action phrases safe for {{ATn}} replacement
        addSelective("Attack Damage", "พลังโจมตี");
        addSelective("Attack Speed", "ความเร็วโจมตี");
        addSelective("Armor Toughness", "ความแกร่งเกราะ");
        addSelective("Knockback Resistance", "ต้านทานการกระเด็น");
        addSelective("Silk Touch", "สัมผัสนุ่มนวล");
        addSelective("Right-click", "คลิกขวา");
        addSelective("Left-click", "คลิกซ้าย");
        addSelective("Cooldown", "คูลดาวน์");

        // AI-only hints (words that participate in Thai noun-first reordering or common English)
        addHintOnly("Space", "Space");
        addHintOnly("Shift", "Shift");
        addHintOnly("Ctrl", "Ctrl");
        addHintOnly("Alt", "Alt");
        addHintOnly("Amethyst", "แอเมทิสต์");
        addHintOnly("Invar", "อินวาร์");
        addHintOnly("Ingot", "แท่ง");
        addHintOnly("Nugget", "ก้อนย่อย");
        addHintOnly("Dust", "ผง");
        addHintOnly("Plate", "แผ่น");
        addHintOnly("Gear", "เฟือง");
        addHintOnly("Rod", "แท่งแกน");
        addHintOnly("Wire", "เส้นลวด");
        addHintOnly("Cable", "สายเคเบิล");
        addHintOnly("Pipe", "ท่อ");
        addHintOnly("Conduit", "ท่อส่งพลังงาน");
        addHintOnly("Wrench", "ประแจ");
        addHintOnly("Alloy", "โลหะผสม");
        addHintOnly("Circuit", "แผงวงจร");
        addHintOnly("Capacitor", "ตัวเก็บประจุ");
        addHintOnly("Coil", "ขดลวด");
        addHintOnly("Casing", "ปลอกหุ้มโครง");
        addHintOnly("Chassis", "โครงตัวถัง");
        addHintOnly("Shard", "เศษชิ้นส่วน");
        addHintOnly("Bucket", "ถัง");
        addHintOnly("Fluid", "ของเหลว");
        addHintOnly("Spawner", "กรงเกิดม็อบ");
        addHintOnly("Goo", "เมือกกู");
        addHintOnly("Enchantment", "ร่ายมนตร์/เอนแชนต์");
        addHintOnly("Durability", "ความทนทาน");
        addHintOnly("Fortune", "โชคลาภ");
        addHintOnly("Sneak", "ย่อง");
        addHintOnly("Crafting", "การคราฟต์");
        addHintOnly("Smelting", "การหลอม");
        addHintOnly("Storage", "ที่เก็บของ");
        addHintOnly("Wireless", "ไร้สาย");
        addHintOnly("Upgrade", "อัปเกรด");
        addHintOnly("Biome", "ไบโอม");
        addHintOnly("Dimension", "มิติ");
    }

    private static void addSelective(String english, String thai) {
        String en = english.trim();
        String th = thai.trim();
        Term term = new Term(en, th);
        ALL_GLOSSARY.put(en, th);
        SELECTIVE_GUARD.put(en, th);
        ALL_GLOSSARY_LOWER.put(en.toLowerCase(Locale.ROOT), term);
        SELECTIVE_GUARD_LOWER.put(en.toLowerCase(Locale.ROOT), term);
    }

    private static void addHintOnly(String english, String thai) {
        String en = english.trim();
        String th = thai.trim();
        ALL_GLOSSARY.put(en, th);
        ALL_GLOSSARY_LOWER.put(en.toLowerCase(Locale.ROOT), new Term(en, th));
    }

    private static void loadCustomDictionary() {
        try {
            Path configPath = dictionaryPath();
            if (!Files.exists(configPath)) {
                Files.createDirectories(configPath.getParent());
                Map<String, String> example = new LinkedHashMap<>();
                example.put("ExampleEnglishTerm", "ตัวอย่างคำแปลภาษาไทย");
                try (Writer writer = Files.newBufferedWriter(configPath, StandardCharsets.UTF_8)) {
                    GSON.toJson(example, writer);
                }
                return;
            }

            try (Reader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
                Map<String, String> custom = GSON.fromJson(reader, DICT_TYPE);
                if (custom != null) {
                    custom.forEach((k, v) -> {
                        if (k != null && v != null && !k.isBlank() && !v.isBlank()) {
                            String en = k.trim();
                            String th = v.trim();
                            if (!"ExampleEnglishTerm".equals(en)) {
                                addSelective(en, th);
                            }
                        }
                    });
                }
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.warn("[{}] ไม่สามารถโหลดไฟล์ dictionary.json ได้", AnonymousTranslator.DISPLAY_NAME, e);
        }
    }

    private static Pattern compilePattern(Map<String, String> dict) {
        if (dict.isEmpty()) return null;
        List<String> sortedKeys = new ArrayList<>(dict.keySet());
        sortedKeys.sort((a, b) -> Integer.compare(b.length(), a.length()));

        StringBuilder sb = new StringBuilder();
        for (String key : sortedKeys) {
            if (key.isEmpty()) continue;
            if (sb.length() > 0) sb.append('|');

            int firstCp = key.codePointAt(0);
            int lastCp = key.codePointBefore(key.length());
            boolean startsWord = Character.isLetterOrDigit(firstCp) || firstCp == '_';
            boolean endsWord = Character.isLetterOrDigit(lastCp) || lastCp == '_';

            sb.append(startsWord ? "(?<![\\p{L}\\p{N}_])" : "(?<!\\S)");
            sb.append(Pattern.quote(key));
            sb.append(endsWord ? "(?![\\p{L}\\p{N}_])" : "(?!\\S)");
        }
        return (sb.length() == 0) ? null : Pattern.compile(sb.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private static Pattern compileThaiAtomicPattern() {
        Set<String> words = new LinkedHashSet<>();
        for (String val : ALL_GLOSSARY.values()) {
            collectThaiAtomicParts(val, words);
        }
        for (String extra : EXTRA_THAI_ATOMIC_WORDS) {
            collectThaiAtomicParts(extra, words);
        }
        if (words.isEmpty()) {
            return null;
        }
        List<String> sorted = new ArrayList<>(words);
        sorted.sort((a, b) -> Integer.compare(b.length(), a.length()));

        StringBuilder sb = new StringBuilder();
        for (String w : sorted) {
            if (sb.length() > 0) sb.append('|');
            sb.append(Pattern.quote(w));
        }
        return Pattern.compile(sb.toString());
    }

    private static void collectThaiAtomicParts(String raw, Set<String> out) {
        if (raw == null || raw.isBlank()) return;
        for (String part : raw.split("[/\\s]+")) {
            String clean = part.trim();
            if (clean.length() >= 3 && clean.length() <= 24 && containsThaiChar(clean)) {
                out.add(clean);
            }
        }
    }

    private static boolean containsThaiChar(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u0E00' && c <= '\u0E7F') {
                return true;
            }
        }
        return false;
    }

    public static List<int[]> findThaiAtomicRanges(String text) {
        Pattern pat = THAI_ATOMIC_PATTERN;
        if (pat == null || text == null || text.length() < 3) {
            return List.of();
        }
        List<int[]> ranges = new ArrayList<>();
        Matcher m = pat.matcher(text);
        while (m.find()) {
            ranges.add(new int[]{m.start(), m.end()});
        }
        return ranges;
    }

    public static String extractRelevantHints(List<String> texts, String targetLang) {
        Pattern pat = ALL_PATTERN;
        if (pat == null || texts == null || texts.isEmpty() || !isThaiTarget(targetLang)) {
            return "";
        }

        Map<String, String> matched = new LinkedHashMap<>();
        for (String text : texts) {
            if (text == null || text.isBlank()) continue;
            Matcher m = pat.matcher(text);
            while (m.find()) {
                Term term = ALL_GLOSSARY_LOWER.get(m.group().toLowerCase(Locale.ROOT));
                if (term != null) {
                    matched.putIfAbsent(term.key(), term.value());
                    if (matched.size() >= 25) break;
                }
            }
            if (matched.size() >= 25) break;
        }

        if (matched.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : matched.entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getKey()).append(" = ").append(e.getValue());
        }
        return sb.toString();
    }

    public static String protectSelectiveTerms(String text, List<String> tokens, String targetLang) {
        Pattern pat = SELECTIVE_PATTERN;
        if (pat == null || text == null || text.isBlank() || !isThaiTarget(targetLang)) {
            return text;
        }

        Matcher matcher = pat.matcher(text);
        StringBuilder sb = new StringBuilder();

        while (matcher.find()) {
            if (isInsidePlaceholderBraces(text, matcher.start(), matcher.end())) {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(matcher.group()));
                continue;
            }
            Term term = SELECTIVE_GUARD_LOWER.get(matcher.group().toLowerCase(Locale.ROOT));
            if (term != null) {
                tokens.add(term.value());
                String tokenPlaceholder = "{{AT" + (tokens.size() - 1) + "}}";
                matcher.appendReplacement(sb, Matcher.quoteReplacement(tokenPlaceholder));
            }
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static boolean isInsidePlaceholderBraces(String text, int start, int end) {
        return start >= 2 && end + 2 <= text.length()
                && text.charAt(start - 1) == '{' && text.charAt(start - 2) == '{'
                && text.charAt(end) == '}' && text.charAt(end + 1) == '}';
    }

    public static String protectGlossaryTerms(String text, List<String> tokens) {
        return protectSelectiveTerms(text, tokens, TranslationManager.getGoogleLang());
    }

    private static boolean isThaiTarget(String targetLang) {
        return targetLang == null || targetLang.isBlank() || targetLang.toLowerCase(Locale.ROOT).startsWith("th");
    }
}