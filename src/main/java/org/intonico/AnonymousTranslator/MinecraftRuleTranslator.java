// --- START OF FILE main/java/org/intonico/anonymoustranslator/MinecraftRuleTranslator.java ---

package org.intonico.anonymoustranslator;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MinecraftRuleTranslator {

    private static final Map<String, String> MATERIALS = new LinkedHashMap<>();
    private static final Map<String, String> WOODS = new LinkedHashMap<>();
    private static final Map<String, String> STONES = new LinkedHashMap<>();
    private static final Map<String, String> MOBS = new LinkedHashMap<>();
    private static final Map<String, String> EXACT_PHRASES = new LinkedHashMap<>();

    private static final Pattern STAT_NUMBER_PHRASE = Pattern.compile(
            "^([+-]?(?:\\{\\{N\\d+\\}\\}|\\d+(?:\\.\\d+)?))\\s+(attack damage|attack speed|armor toughness|armor|knockback resistance|max health|movement speed)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TIER_ROMAN_OR_NUM = Pattern.compile(
            "^(tier|level|lvl?|mk)\\s+(\\{\\{[NR]\\d+\\}\\}|[IVX]+|\\d+)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern MAX_STACK = Pattern.compile(
            "^max stack size:\\s*(\\{\\{N\\d+\\}\\}|\\d+)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern DURABILITY_PAIR = Pattern.compile(
            "^durability:\\s*(\\{\\{N\\d+\\}\\}|\\d+)\\s*/\\s*(\\{\\{N\\d+\\}\\}|\\d+)$",
            Pattern.CASE_INSENSITIVE
    );

    static {
        // Metals, alloys, gems, and vanilla/modded materials
        MATERIALS.put("iron", "เหล็ก");
        MATERIALS.put("gold", "ทองคำ");
        MATERIALS.put("golden", "ทองคำ");
        MATERIALS.put("copper", "ทองแดง");
        MATERIALS.put("tin", "ดีบุก");
        MATERIALS.put("lead", "ตะกั่ว");
        MATERIALS.put("silver", "เงิน");
        MATERIALS.put("nickel", "นิกเกิล");
        MATERIALS.put("zinc", "สังกะสี");
        MATERIALS.put("aluminum", "อะลูมิเนียม");
        MATERIALS.put("aluminium", "อะลูมิเนียม");
        MATERIALS.put("bronze", "ทองสัมฤทธิ์");
        MATERIALS.put("brass", "ทองเหลือง");
        MATERIALS.put("steel", "เหล็กกล้า");
        MATERIALS.put("invar", "อินวาร์");
        MATERIALS.put("electrum", "อิเล็กตรัม");
        MATERIALS.put("constantan", "คอนสแตนแทน");
        MATERIALS.put("signalum", "ซิกนาลัม");
        MATERIALS.put("lumium", "ลูเมียม");
        MATERIALS.put("enderium", "เอนเดอเรียม");
        MATERIALS.put("osmium", "ออสเมียม");
        MATERIALS.put("uranium", "ยูเรเนียม");
        MATERIALS.put("titanium", "ไทเทเนียม");
        MATERIALS.put("platinum", "แพลตตินัม");
        MATERIALS.put("iridium", "อิริเดียม");
        MATERIALS.put("tungsten", "ทังสเตน");
        MATERIALS.put("cobalt", "โคบอลต์");
        MATERIALS.put("ardite", "อาร์ไดต์");
        MATERIALS.put("manyullyn", "แมนยูลิน");
        MATERIALS.put("mithril", "มิธริล");
        MATERIALS.put("orichalcum", "โอริคัลคุม");
        MATERIALS.put("adamantite", "อดาแมนไทต์");
        MATERIALS.put("chrome", "โครเมียม");
        MATERIALS.put("chromium", "โครเมียม");
        MATERIALS.put("manganese", "แมงกานีส");
        MATERIALS.put("magnesium", "แมกนีเซียม");
        MATERIALS.put("lithium", "ลิเทียม");
        MATERIALS.put("silicon", "ซิลิคอน");
        MATERIALS.put("sulfur", "กำมะถัน");
        MATERIALS.put("saltpeter", "ดินประสิว");
        MATERIALS.put("netherite", "เนเธอไรต์");
        MATERIALS.put("manasteel", "มานาสตีล");
        MATERIALS.put("terrasteel", "เทอร์ราสตีล");
        MATERIALS.put("elementium", "เอเลเมนเทียม");
        MATERIALS.put("allthemodium", "ออลเดอะโมเดียม");
        MATERIALS.put("vibranium", "ไวเบรเนียม");
        MATERIALS.put("unobtainium", "อันออบเทเนียม");
        MATERIALS.put("refined obsidian", "ออบซิเดียนขัดเกลา");
        MATERIALS.put("refined glowstone", "โกลว์สโตนขัดเกลา");
        MATERIALS.put("andesite alloy", "โลหะผสมแอนดีไซต์");
        MATERIALS.put("rose gold", "โรสโกลด์");
        MATERIALS.put("redstone", "เรดสโตน");
        MATERIALS.put("glowstone", "โกลว์สโตน");
        MATERIALS.put("fluix", "ฟลูอิกซ์");
        MATERIALS.put("certus quartz", "ควอตซ์เซอร์ทัส");
        MATERIALS.put("charged certus quartz", "ควอตซ์เซอร์ทัสอัดประจุ");
        MATERIALS.put("quartz", "ควอตซ์");
        MATERIALS.put("nether quartz", "ควอตซ์เนเธอร์");
        MATERIALS.put("diamond", "เพชร");
        MATERIALS.put("emerald", "มรกต");
        MATERIALS.put("ruby", "ทับทิม");
        MATERIALS.put("sapphire", "ไพลิน");
        MATERIALS.put("peridot", "เพอริดอต");
        MATERIALS.put("amethyst", "แอเมทิสต์");
        MATERIALS.put("lapis", "ลาพิส");
        MATERIALS.put("lapis lazuli", "ลาพิสลาซูลี");
        MATERIALS.put("coal", "ถ่านหิน");
        MATERIALS.put("charcoal", "ถ่านไม้");
        MATERIALS.put("obsidian", "ออบซิเดียน");
        MATERIALS.put("wood", "ไม้");
        MATERIALS.put("wooden", "ไม้");
        MATERIALS.put("stone", "หิน");
        MATERIALS.put("leather", "หนัง");
        MATERIALS.put("chainmail", "โซ่ถัก");
        MATERIALS.put("netherite scrap", "เศษเนเธอไรต์");
        MATERIALS.put("ancient debris", "เศษซากโบราณ");

        // Wood types
        WOODS.put("oak", "ไม้โอ๊ก");
        WOODS.put("spruce", "ไม้สปรูซ");
        WOODS.put("birch", "ไม้เบิร์ช");
        WOODS.put("jungle", "ไม้จังเกิล");
        WOODS.put("acacia", "ไม้อะคาเซีย");
        WOODS.put("dark oak", "ไม้โอ๊กเข้ม");
        WOODS.put("mangrove", "ไม้โกงกาง");
        WOODS.put("cherry", "ไม้ซากุระ");
        WOODS.put("bamboo", "ไม้ไผ่");
        WOODS.put("crimson", "ไม้คริมสัน");
        WOODS.put("warped", "ไม้วาร์ป");
        WOODS.put("pale oak", "ไม้โอ๊กซีด");
        WOODS.put("rubberwood", "ไม้ยางพารา");
        WOODS.put("mahogany", "ไม้มะฮอกกานี");
        WOODS.put("redwood", "ไม้เรดวูด");
        WOODS.put("walnut", "ไม้วอลนัท");
        WOODS.put("willow", "ไม้หลิว");

        // Building stones & masonry
        STONES.put("stone", "หิน");
        STONES.put("cobblestone", "หินหยาบ");
        STONES.put("mossy cobblestone", "หินหยาบมีมอสส์");
        STONES.put("smooth stone", "หินเรียบ");
        STONES.put("stone brick", "อิฐหิน");
        STONES.put("stone bricks", "อิฐหิน");
        STONES.put("mossy stone brick", "อิฐหินมีมอสส์");
        STONES.put("mossy stone bricks", "อิฐหินมีมอสส์");
        STONES.put("deepslate", "หินชนวนลึก");
        STONES.put("cobbled deepslate", "หินชนวนลึกหยาบ");
        STONES.put("polished deepslate", "หินชนวนลึกขัดเงา");
        STONES.put("deepslate brick", "อิฐหินชนวนลึก");
        STONES.put("deepslate bricks", "อิฐหินชนวนลึก");
        STONES.put("deepslate tile", "กระเบื้องหินชนวนลึก");
        STONES.put("deepslate tiles", "กระเบื้องหินชนวนลึก");
        STONES.put("blackstone", "หินดำ");
        STONES.put("polished blackstone", "หินดำขัดเงา");
        STONES.put("polished blackstone brick", "อิฐหินดำขัดเงา");
        STONES.put("polished blackstone bricks", "อิฐหินดำขัดเงา");
        STONES.put("sandstone", "หินทราย");
        STONES.put("smooth sandstone", "หินทรายเรียบ");
        STONES.put("cut sandstone", "หินทรายตัด");
        STONES.put("red sandstone", "หินทรายแดง");
        STONES.put("smooth red sandstone", "หินทรายแดงเรียบ");
        STONES.put("cut red sandstone", "หินทรายแดงตัด");
        STONES.put("prismarine", "พรีสมารีน");
        STONES.put("prismarine brick", "อิฐพรีสมารีน");
        STONES.put("prismarine bricks", "อิฐพรีสมารีน");
        STONES.put("dark prismarine", "พรีสมารีนเข้ม");
        STONES.put("end stone", "หินดิเอนด์");
        STONES.put("end stone brick", "อิฐหินดิเอนด์");
        STONES.put("end stone bricks", "อิฐหินดิเอนด์");
        STONES.put("nether brick", "อิฐเนเธอร์");
        STONES.put("nether bricks", "อิฐเนเธอร์");
        STONES.put("red nether brick", "อิฐเนเธอร์แดง");
        STONES.put("red nether bricks", "อิฐเนเธอร์แดง");
        STONES.put("mud brick", "อิฐโคลน");
        STONES.put("mud bricks", "อิฐโคลน");
        STONES.put("purpur", "เพอร์เพอร์");
        STONES.put("basalt", "หินบะซอลต์");
        STONES.put("smooth basalt", "หินบะซอลต์เรียบ");
        STONES.put("polished basalt", "หินบะซอลต์ขัดเงา");
        STONES.put("tuff", "หินทัฟฟ์");
        STONES.put("polished tuff", "หินทัฟฟ์ขัดเงา");
        STONES.put("tuff brick", "อิฐหินทัฟฟ์");
        STONES.put("tuff bricks", "อิฐหินทัฟฟ์");
        STONES.put("andesite", "หินแอนดีไซต์");
        STONES.put("polished andesite", "หินแอนดีไซต์ขัดเงา");
        STONES.put("diorite", "หินไดออไรต์");
        STONES.put("polished diorite", "หินไดออไรต์ขัดเงา");
        STONES.put("granite", "หินแกรนิต");
        STONES.put("polished granite", "หินแกรนิตขัดเงา");
        STONES.put("quartz", "ควอตซ์");
        STONES.put("smooth quartz", "ควอตซ์เรียบ");
        STONES.put("obsidian", "ออบซิเดียน");
        STONES.put("brick", "อิฐ");
        STONES.put("bricks", "อิฐ");
        STONES.put("calcite", "แคลไซต์");
        STONES.put("dripstone", "หินงอกหินย้อย");
        STONES.put("terracotta", "ดินเผา");
        STONES.put("cut copper", "ทองแดงตัด");

        // Mobs
        MOBS.put("creeper", "ครีปเปอร์");
        MOBS.put("creepers", "ครีปเปอร์");
        MOBS.put("enderman", "เอนเดอร์แมน");
        MOBS.put("endermen", "เอนเดอร์แมน");
        MOBS.put("zombie", "ซอมบี้");
        MOBS.put("skeleton", "โครงกระดูก");
        MOBS.put("wither skeleton", "วิเธอร์สเกเลตัน");
        MOBS.put("stray", "สเตรย์");
        MOBS.put("husk", "ฮัสก์");
        MOBS.put("drowned", "ซอมบี้จมน้ำ");
        MOBS.put("spider", "แมงมุม");
        MOBS.put("cave spider", "แมงมุมถ้ำ");
        MOBS.put("blaze", "เบลซ");
        MOBS.put("blazes", "เบลซ");
        MOBS.put("ghast", "แกสต์");
        MOBS.put("ghasts", "แกสต์");
        MOBS.put("magma cube", "แมกมาคิวบ์");
        MOBS.put("slime", "สไลม์");
        MOBS.put("slimes", "สไลม์");
        MOBS.put("silverfish", "ซิลเวอร์ฟิช");
        MOBS.put("endermite", "เอนเดอร์ไมต์");
        MOBS.put("shulker", "ชัลเกอร์");
        MOBS.put("shulkers", "ชัลเกอร์");
        MOBS.put("phantom", "แฟนทอม");
        MOBS.put("phantoms", "แฟนทอม");
        MOBS.put("warden", "วอร์เดน");
        MOBS.put("wardens", "วอร์เดน");
        MOBS.put("piglin", "พิกลิน");
        MOBS.put("piglins", "พิกลิน");
        MOBS.put("piglin brute", "พิกลินบรูต");
        MOBS.put("zombified piglin", "ซอมบี้พิกลิน");
        MOBS.put("hoglin", "ฮอกลิน");
        MOBS.put("zoglin", "ซอกลิน");
        MOBS.put("strider", "สไตรเดอร์");
        MOBS.put("pillager", "พิลลาเจอร์");
        MOBS.put("pillagers", "พิลลาเจอร์");
        MOBS.put("vindicator", "วินดิเคเตอร์");
        MOBS.put("evoker", "อีโวเกอร์");
        MOBS.put("ravager", "ราเวเจอร์");
        MOBS.put("vex", "เวกซ์");
        MOBS.put("allay", "อัลเลย์");
        MOBS.put("allays", "อัลเลย์");
        MOBS.put("axolotl", "แอกโซลอเติล");
        MOBS.put("guardian", "การ์เดียน");
        MOBS.put("guardians", "การ์เดียน");
        MOBS.put("elder guardian", "เอลเดอร์การ์เดียน");
        MOBS.put("ender dragon", "มังกรเอนเดอร์");
        MOBS.put("wither", "วิเธอร์");
        MOBS.put("iron golem", "โกเลมเหล็ก");
        MOBS.put("snow golem", "โกเลมหิมะ");
        MOBS.put("villager", "ชาวบ้าน");
        MOBS.put("villagers", "ชาวบ้าน");
        MOBS.put("wandering trader", "พ่อค้าพเนจร");
        MOBS.put("mooshroom", "มูชรูม");
        MOBS.put("sniffer", "สนิฟเฟอร์");
        MOBS.put("breeze", "บรีซ");
        MOBS.put("bogged", "บ็อกด์");
        MOBS.put("armadillo", "ตัวนิ่ม");
        MOBS.put("creaking", "ครีกกิ้ง");

        // Common tooltips & UI labels
        EXACT_PHRASES.put("hold shift for more info", "กด Shift ค้างเพื่อดูข้อมูลเพิ่มเติม");
        EXACT_PHRASES.put("hold [shift] for more info", "กด [Shift] ค้างเพื่อดูข้อมูลเพิ่มเติม");
        EXACT_PHRASES.put("hold shift for details", "กด Shift ค้างเพื่อดูรายละเอียด");
        EXACT_PHRASES.put("hold [shift] for details", "กด [Shift] ค้างเพื่อดูรายละเอียด");
        EXACT_PHRASES.put("hold shift for more information", "กด Shift ค้างเพื่อดูข้อมูลเพิ่มเติม");
        EXACT_PHRASES.put("hold [shift] for more information", "กด [Shift] ค้างเพื่อดูข้อมูลเพิ่มเติม");
        EXACT_PHRASES.put("press shift for more info", "กด Shift เพื่อดูข้อมูลเพิ่มเติม");
        EXACT_PHRASES.put("hold shift for summary", "กด Shift ค้างเพื่อดูสรุป");
        EXACT_PHRASES.put("hold [shift] for summary", "กด [Shift] ค้างเพื่อดูสรุป");
        EXACT_PHRASES.put("hold ctrl for more info", "กด Ctrl ค้างเพื่อดูข้อมูลเพิ่มเติม");
        EXACT_PHRASES.put("hold [ctrl] for more info", "กด [Ctrl] ค้างเพื่อดูข้อมูลเพิ่มเติม");
        EXACT_PHRASES.put("sneak + right-click", "ย่อง + คลิกขวา");
        EXACT_PHRASES.put("shift + right-click", "กด Shift + คลิกขวา");
        EXACT_PHRASES.put("shift-right-click", "กด Shift + คลิกขวา");
        EXACT_PHRASES.put("sneak + left-click", "ย่อง + คลิกซ้าย");
        EXACT_PHRASES.put("shift + left-click", "กด Shift + คลิกซ้าย");
        EXACT_PHRASES.put("when in main hand:", "เมื่อถือในมือหลัก:");
        EXACT_PHRASES.put("when in off hand:", "เมื่อถือในมือรอง:");
        EXACT_PHRASES.put("when on head:", "เมื่อสวมบนศีรษะ:");
        EXACT_PHRASES.put("when on body:", "เมื่อสวมบนลำตัว:");
        EXACT_PHRASES.put("when on legs:", "เมื่อสวมที่ขา:");
        EXACT_PHRASES.put("when on feet:", "เมื่อสวมที่เท้า:");
        EXACT_PHRASES.put("redstone flux", "เรดสโตนฟลักซ์");
        EXACT_PHRASES.put("forge energy", "พลังงานฟอร์จ");
        EXACT_PHRASES.put("ender pearl", "ไข่มุกเอนเดอร์");
        EXACT_PHRASES.put("nether star", "ดาวเนเธอร์");
        EXACT_PHRASES.put("blaze rod", "แท่งเบลซ");
        EXACT_PHRASES.put("blaze powder", "ผงเบลซ");
        EXACT_PHRASES.put("silk touch", "สัมผัสนุ่มนวล");
        EXACT_PHRASES.put("attack damage", "พลังโจมตี");
        EXACT_PHRASES.put("attack speed", "ความเร็วโจมตี");
        EXACT_PHRASES.put("armor toughness", "ความแกร่งเกราะ");
        EXACT_PHRASES.put("knockback resistance", "ต้านทานการกระเด็น");
        EXACT_PHRASES.put("overworld", "โอเวอร์เวิลด์");
        EXACT_PHRASES.put("the nether", "เนเธอร์");
        EXACT_PHRASES.put("the end", "ดิเอนด์");
        EXACT_PHRASES.put("energy stored", "พลังงานที่เก็บไว้");
        EXACT_PHRASES.put("fluid stored", "ของเหลวที่เก็บไว้");
        EXACT_PHRASES.put("no fluid", "ไม่มีของเหลว");
        EXACT_PHRASES.put("empty", "ว่างเปล่า");
        EXACT_PHRASES.put("enabled", "เปิดใช้งาน");
        EXACT_PHRASES.put("disabled", "ปิดใช้งาน");
        EXACT_PHRASES.put("active", "กำลังทำงาน");
        EXACT_PHRASES.put("inactive", "ไม่ทำงาน");
        EXACT_PHRASES.put("always active", "ทำงานตลอดเวลา");
        EXACT_PHRASES.put("redstone control", "ควบคุมด้วยเรดสโตน");
        EXACT_PHRASES.put("side config", "ตั้งค่าด้าน");
        EXACT_PHRASES.put("side configuration", "ตั้งค่าด้าน");
        EXACT_PHRASES.put("auto-output", "ส่งออกอัตโนมัติ");
        EXACT_PHRASES.put("auto-input", "นำเข้าอัตโนมัติ");
        EXACT_PHRASES.put("iron bars", "ลูกกรงเหล็ก");
        EXACT_PHRASES.put("copper bars", "ลูกกรงทองแดง");
        EXACT_PHRASES.put("iron door", "ประตูเหล็ก");
        EXACT_PHRASES.put("iron trapdoor", "ประตูกลเหล็ก");
        EXACT_PHRASES.put("copper door", "ประตูทองแดง");
        EXACT_PHRASES.put("copper trapdoor", "ประตูกลทองแดง");
    }

    private MinecraftRuleTranslator() {}

    public static String tryTranslate(String context, String rawText, String targetLang) {
        if (rawText == null || rawText.isBlank() || !isThaiTarget(targetLang)) {
            return null;
        }
        if (rawText.contains("§x§4§1§5§4") || rawText.contains("§x§7§C§A§F")) {
            return null;
        }

        PlaceholderGuard.EdgeFormatting edge = PlaceholderGuard.extractEdgeFormatting(rawText);
        String core = edge.core();
        if (core.isEmpty() || core.length() > 96) {
            return null;
        }

        String lower = core.toLowerCase(Locale.ROOT);
        String ctxLower = (context == null) ? "" : context.toLowerCase(Locale.ROOT);

        String hit = EXACT_PHRASES.get(lower);
        if (hit == null) {
            hit = tryAmbiguousWithContext(lower, ctxLower);
        }
        if (hit == null) {
            hit = MOBS.get(lower);
        }
        if (hit == null) {
            hit = tryStatOrUiPattern(core);
        }
        if (hit == null) {
            hit = tryCompoundItemOrBlock(lower);
        }
        if (hit == null) {
            hit = tryBuildingBlock(lower);
        }
        if (hit == null) {
            return null;
        }

        return edge.prefix() + hit + edge.suffix();
    }

    private static String tryAmbiguousWithContext(String lower, String ctxLower) {
        return switch (lower) {
            case "lead" -> {
                if (ctxLower.contains("leash") || ctxLower.contains("tool")) yield "เชือกจูง";
                if (ctxLower.contains("metal") || ctxLower.contains("ingot") || ctxLower.contains("ore")
                        || ctxLower.contains("nugget") || ctxLower.contains("dust") || ctxLower.contains("plate")) {
                    yield "ตะกั่ว";
                }
                yield null;
            }
            case "chest" -> (ctxLower.contains("block") || ctxLower.contains("storage") || ctxLower.contains("container") || ctxLower.contains("item"))
                    ? "หีบ" : null;
            case "mine" -> (ctxLower.contains("weapon") || (ctxLower.contains("item") && !ctxLower.contains("ui")))
                    ? "กับระเบิด" : null;
            case "press" -> (ctxLower.contains("block") || ctxLower.contains("item"))
                    ? "เครื่องอัด" : null;
            case "spring" -> {
                if (ctxLower.contains("biome")) yield "น้ำพุ";
                if (ctxLower.contains("item") || ctxLower.contains("mechanical")) yield "สปริง";
                yield null;
            }
            case "rod" -> (ctxLower.contains("item") || ctxLower.contains("rod")) ? "แท่งแกน" : null;
            case "slag" -> "กากถลุงแร่";
            case "casing" -> (ctxLower.contains("block") || ctxLower.contains("item")) ? "ปลอกหุ้มโครง" : null;
            case "fluid" -> "ของเหลว";
            case "storage" -> "ที่เก็บของ";
            default -> null;
        };
    }

    private static String tryStatOrUiPattern(String core) {
        Matcher statM = STAT_NUMBER_PHRASE.matcher(core);
        if (statM.matches()) {
            String numPart = statM.group(1);
            String statKey = statM.group(2).toLowerCase(Locale.ROOT);
            String thStat = switch (statKey) {
                case "attack damage" -> "พลังโจมตี";
                case "attack speed" -> "ความเร็วโจมตี";
                case "armor toughness" -> "ความแกร่งเกราะ";
                case "armor" -> "ค่าเกราะ";
                case "knockback resistance" -> "ต้านทานการกระเด็น";
                case "max health" -> "พลังชีวิตสูงสุด";
                case "movement speed" -> "ความเร็วเคลื่อนที่";
                default -> null;
            };
            if (thStat != null) {
                return numPart + " " + thStat;
            }
        }

        Matcher tierM = TIER_ROMAN_OR_NUM.matcher(core);
        if (tierM.matches()) {
            String kind = tierM.group(1).toLowerCase(Locale.ROOT);
            String val = tierM.group(2);
            String prefix = ("tier".equals(kind) || "mk".equals(kind)) ? "ระดับ " : "เลเวล ";
            return prefix + val;
        }

        Matcher stackM = MAX_STACK.matcher(core);
        if (stackM.matches()) {
            return "ซ้อนได้สูงสุด: " + stackM.group(1);
        }

        Matcher durM = DURABILITY_PAIR.matcher(core);
        if (durM.matches()) {
            return "ความทนทาน: " + durM.group(1) + " / " + durM.group(2);
        }
        return null;
    }

    private static String tryCompoundItemOrBlock(String lower) {
        if (lower.startsWith("block of raw ")) {
            String mat = MATERIALS.get(lower.substring("block of raw ".length()));
            if (mat != null) return "บล็อก" + mat + "ดิบ";
        }
        if (lower.startsWith("block of ")) {
            String mat = MATERIALS.get(lower.substring("block of ".length()));
            if (mat != null) return "บล็อก" + mat;
        }
        if (lower.startsWith("bucket of ")) {
            String mat = MATERIALS.get(lower.substring("bucket of ".length()));
            if (mat != null) return "ถัง" + mat;
        }
        if (lower.startsWith("molten ")) {
            String mat = MATERIALS.get(lower.substring("molten ".length()));
            if (mat != null) return mat + "หลอมเหลว";
        }
        if (lower.startsWith("crushed raw ")) {
            String mat = MATERIALS.get(lower.substring("crushed raw ".length()));
            if (mat != null) return mat + "ดิบบดละเอียด";
        }
        if (lower.startsWith("raw ") && lower.endsWith(" block")) {
            String mid = lower.substring(4, lower.length() - " block".length());
            String mat = MATERIALS.get(mid);
            if (mat != null) return "บล็อก" + mat + "ดิบ";
        }
        if (lower.startsWith("raw ")) {
            String mat = MATERIALS.get(lower.substring(4));
            if (mat != null) return mat + "ดิบ";
        }
        if (lower.startsWith("deepslate ") && lower.endsWith(" ore")) {
            String mid = lower.substring("deepslate ".length(), lower.length() - " ore".length());
            String mat = MATERIALS.get(mid);
            if (mat != null) return "แร่" + mat + "หินชนวนลึก";
        }
        if (lower.startsWith("nether ") && lower.endsWith(" ore")) {
            String mid = lower.substring("nether ".length(), lower.length() - " ore".length());
            String mat = MATERIALS.get(mid);
            if (mat != null) return "แร่" + mat + "เนเธอร์";
        }
        if (lower.startsWith("end ") && lower.endsWith(" ore")) {
            String mid = lower.substring("end ".length(), lower.length() - " ore".length());
            String mat = MATERIALS.get(mid);
            if (mat != null) return "แร่" + mat + "ดิเอนด์";
        }
        if (lower.startsWith("dirty ") && lower.endsWith(" dust")) {
            String mid = lower.substring("dirty ".length(), lower.length() - " dust".length());
            String mat = MATERIALS.get(mid);
            if (mat != null) return "ผง" + mat + "ไม่บริสุทธิ์";
        }
        if (lower.startsWith("dense ") && lower.endsWith(" plate")) {
            String mid = lower.substring("dense ".length(), lower.length() - " plate".length());
            String mat = MATERIALS.get(mid);
            if (mat != null) return "แผ่น" + mat + "ความหนาแน่นสูง";
        }
        if (lower.startsWith("crushed ") && lower.endsWith(" ore")) {
            String mid = lower.substring("crushed ".length(), lower.length() - " ore".length());
            String mat = MATERIALS.get(mid);
            if (mat != null) return "แร่" + mat + "บดละเอียด";
        }

        if (lower.endsWith(" spawn egg")) {
            String mob = MOBS.get(lower.substring(0, lower.length() - " spawn egg".length()));
            if (mob != null) return "ไข่เกิด" + mob;
        }
        if (lower.endsWith(" head")) {
            String mob = MOBS.get(lower.substring(0, lower.length() - " head".length()));
            if (mob != null) return "หัว" + mob;
        }

        String res;
        if ((res = matchSuffix(lower, " ingot", "แท่ง")) != null) return res;
        if ((res = matchSuffix(lower, " nugget", "ก้อนย่อย")) != null) return res;
        if ((res = matchSuffix(lower, " dust", "ผง")) != null) return res;
        if ((res = matchSuffix(lower, " crystal", "ผลึก")) != null) return res;
        if ((res = matchSuffix(lower, " shard", "เศษผลึก")) != null) return res;
        if ((res = matchSuffix(lower, " clump", "ก้อน")) != null) return res;
        if ((res = matchSuffix(lower, " plate", "แผ่น")) != null) return res;
        if ((res = matchSuffix(lower, " gear", "เฟือง")) != null) return res;
        if ((res = matchSuffix(lower, " rod", "แกน")) != null) return res;
        if ((res = matchSuffix(lower, " wire", "ลวด")) != null) return res;
        if ((res = matchSuffix(lower, " sheet", "แผ่นบาง")) != null) return res;
        if ((res = matchSuffix(lower, " foil", "ฟอยล์")) != null) return res;
        if ((res = matchSuffix(lower, " ring", "แหวน")) != null) return res;
        if ((res = matchSuffix(lower, " screw", "สกรู")) != null) return res;
        if ((res = matchSuffix(lower, " bolt", "สลักเกลียว")) != null) return res;
        if ((res = matchSuffix(lower, " spring", "สปริง")) != null) return res;
        if ((res = matchSuffix(lower, " ore", "แร่")) != null) return res;
        if ((res = matchSuffix(lower, " block", "บล็อก")) != null) return res;
        if ((res = matchSuffix(lower, " bucket", "ถัง")) != null) return res;
        if ((res = matchSuffix(lower, " sword", "ดาบ")) != null) return res;
        if ((res = matchSuffix(lower, " pickaxe", "อีเต้อ")) != null) return res;
        if ((res = matchSuffix(lower, " axe", "ขวาน")) != null) return res;
        if ((res = matchSuffix(lower, " shovel", "พลั่ว")) != null) return res;
        if ((res = matchSuffix(lower, " hoe", "จอบ")) != null) return res;
        if ((res = matchSuffix(lower, " hammer", "ค้อน")) != null) return res;
        if ((res = matchSuffix(lower, " wrench", "ประแจ")) != null) return res;
        if ((res = matchSuffix(lower, " helmet", "หมวกเกราะ")) != null) return res;
        if ((res = matchSuffix(lower, " chestplate", "เสื้อเกราะ")) != null) return res;
        if ((res = matchSuffix(lower, " leggings", "กางเกงเกราะ")) != null) return res;
        if ((res = matchSuffix(lower, " boots", "รองเท้าเกราะ")) != null) return res;

        return null;
    }

    private static String tryBuildingBlock(String lower) {
        if (lower.startsWith("stripped ")) {
            String rest = lower.substring("stripped ".length());
            if (rest.endsWith(" log")) {
                String w = WOODS.get(rest.substring(0, rest.length() - " log".length()));
                if (w != null) return "ท่อน" + w + "ปอกเปลือก";
            }
            if (rest.endsWith(" wood")) {
                String w = WOODS.get(rest.substring(0, rest.length() - " wood".length()));
                if (w != null) return w + "ปอกเปลือก";
            }
        }

        String res;
        if ((res = matchMapSuffix(lower, WOODS, " planks", "แผ่น")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " log", "ท่อน")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " leaves", "ใบ")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " sapling", "ต้นกล้า")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " chest boat", "เรือติดหีบ")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " boat", "เรือ")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " hanging sign", "ป้ายแขวน")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " sign", "ป้าย")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " trapdoor", "ประตูกล")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " door", "ประตู")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " fence gate", "ประตูรั้ว")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " fence", "รั้ว")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " stairs", "บันได")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " slab", "แผ่นพื้น")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " pressure plate", "แป้นเหยียบ")) != null) return res;
        if ((res = matchMapSuffix(lower, WOODS, " button", "ปุ่ม")) != null) return res;

        if ((res = matchMapSuffix(lower, STONES, " stairs", "บันได")) != null) return res;
        if ((res = matchMapSuffix(lower, STONES, " slab", "แผ่นพื้น")) != null) return res;
        if ((res = matchMapSuffix(lower, STONES, " wall", "กำแพง")) != null) return res;
        if ((res = matchMapSuffix(lower, STONES, " pillar", "เสา")) != null) return res;

        if ("stone button".equals(lower)) return "ปุ่มหิน";
        if ("stone pressure plate".equals(lower)) return "แป้นเหยียบหิน";
        if ("polished blackstone button".equals(lower)) return "ปุ่มหินดำขัดเงา";
        if ("polished blackstone pressure plate".equals(lower)) return "แป้นเหยียบหินดำขัดเงา";

        return null;
    }

    private static String matchSuffix(String lower, String suffix, String thaiPrefix) {
        if (!lower.endsWith(suffix)) return null;
        String mat = MATERIALS.get(lower.substring(0, lower.length() - suffix.length()));
        return (mat == null) ? null : (thaiPrefix + mat);
    }

    private static String matchMapSuffix(String lower, Map<String, String> map, String suffix, String thaiPrefix) {
        if (!lower.endsWith(suffix)) return null;
        String val = map.get(lower.substring(0, lower.length() - suffix.length()));
        return (val == null) ? null : (thaiPrefix + val);
    }

    private static boolean isThaiTarget(String targetLang) {
        return targetLang == null || targetLang.isBlank() || targetLang.toLowerCase(Locale.ROOT).startsWith("th");
    }
}