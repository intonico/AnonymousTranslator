package org.intonico.anonymoustranslator;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MaskingAndGuardTest {

    @Test
    void dynamicNumberMaskerMasksAndUnmasksNumbersSafely() {
        DynamicNumberMasker.Result res = DynamicNumberMasker.mask("Deals 1,250.5 damage to 3 targets");
        assertTrue(res.hasNumbers());
        assertEquals("Deals {{N0}} damage to {{N1}} targets", res.template());
        assertEquals(List.of("1,250.5", "3"), res.numbers());

        String restored = DynamicNumberMasker.unmask("สร้างความเสียหาย {{N0}} หน่วยแก่ {{N1}} เป้าหมาย", res);
        assertEquals("สร้างความเสียหาย 1,250.5 หน่วยแก่ 3 เป้าหมาย", restored);
    }

    @Test
    void dynamicNumberMaskerMasksGridDimensionsAndSkipsHexLiterals() {
        DynamicNumberMasker.Result grid = DynamicNumberMasker.mask("Crafting Grid 3x3 and Texture 16x16");
        assertTrue(grid.hasNumbers());
        assertEquals("Crafting Grid {{N0}}x{{N1}} and Texture {{N2}}x{{N3}}", grid.template());
        assertEquals(List.of("3", "3", "16", "16"), grid.numbers());
        assertEquals("ตารางคราฟต์ 3x3 และเท็กซ์เจอร์ 16x16",
                DynamicNumberMasker.unmask("ตารางคราฟต์ {{N0}}x{{N1}} และเท็กซ์เจอร์ {{N2}}x{{N3}}", grid));

        DynamicNumberMasker.Result hex = DynamicNumberMasker.mask("Color 0xFF00AA at slot 4");
        assertTrue(hex.hasNumbers());
        assertEquals("Color 0xFF00AA at slot {{N0}}", hex.template());
        assertEquals(List.of("4"), hex.numbers());
    }

    @Test
    void dynamicNumberMaskerSkipsVersionsOrdinalsColorsAndIds() {
        String text = "§6Version v1.20.1 (1st) {{AT0}} minecraft:iron_ingot %1$s";
        DynamicNumberMasker.Result res = DynamicNumberMasker.mask(text);
        assertFalse(res.hasNumbers());
        assertEquals(text, res.template());
    }

    @Test
    void dynamicNumberMaskerNormalizesAndValidatesTokens() {
        assertEquals("พลัง {{N0}} ระดับ {{R1}}",
                DynamicNumberMasker.normalizeTokens("พลัง {{ N 0 }} ระดับ {{ R 1 }}"));

        assertTrue(DynamicNumberMasker.preservesAllTokens("Deals {{N0}} at Tier {{R0}}", "ระดับ {{R0}} สร้าง {{ N 0 }}"));
        assertFalse(DynamicNumberMasker.preservesAllTokens("Deals {{N0}} at Tier {{R0}}", "สร้าง {{N0}}"));
    }

    @Test
    void romanNumeralMaskerMasksKeywordsAndSkipsTechnicalTrailingLetters() {
        RomanNumeralMasker.Result masked = RomanNumeralMasker.mask("Strength II and Tier IV");
        assertTrue(masked.hasNumerals());
        assertEquals("Strength {{R0}} and Tier {{R1}}", masked.template());
        assertEquals(List.of("II", "IV"), masked.numerals());
        assertEquals("พละกำลัง II และระดับ IV", RomanNumeralMasker.unmask("พละกำลัง {{R0}} และระดับ {{R1}}", masked.numerals()));

        assertFalse(RomanNumeralMasker.mask("Press I to open").hasNumerals());
        assertFalse(RomanNumeralMasker.mask("Power Input V").hasNumerals());
        assertFalse(RomanNumeralMasker.mask("Redstone Output V").hasNumerals());
        assertFalse(RomanNumeralMasker.mask("Inventory Slot I").hasNumerals());

        RomanNumeralMasker.Result tierV = RomanNumeralMasker.mask("Enchantment Tier V");
        assertTrue(tierV.hasNumerals());
        assertEquals("Enchantment Tier {{R0}}", tierV.template());
        assertEquals(List.of("V"), tierV.numerals());
    }

    @Test
    void placeholderGuardExtractsEdgeFormattingAndProtectsMultiSpanHeader() {
        PlaceholderGuard.EdgeFormatting edge = PlaceholderGuard.extractEdgeFormatting("  §aHello §bWorld§r  ");
        assertEquals("  §a", edge.prefix());
        assertEquals("Hello §bWorld", edge.core());
        assertEquals("§r  ", edge.suffix());

        PlaceholderGuard.EdgeFormatting multiSpan = PlaceholderGuard.extractEdgeFormatting("§x§4§1§5§4§0§Hello");
        assertEquals("", multiSpan.prefix());
        assertEquals("§x§4§1§5§4§0§Hello", multiSpan.core());
    }

    @Test
    void placeholderGuardProtectsAndRestoresVariants() {
        String raw = "§aUses 1,200 FE/t at 100°C for %s";
        PlaceholderGuard.Result protectedRes = PlaceholderGuard.protectForAI(raw);

        assertFalse(protectedRes.text().contains("FE/t"));
        assertFalse(protectedRes.text().contains("%s"));
        assertFalse(protectedRes.text().contains("°C"));
        assertTrue(protectedRes.tokens().size() >= 4);
        assertEquals("{{AT0}}Uses 1,200 {{AT3}} at 100{{AT1}} for {{AT2}}", protectedRes.text());

        String simulatedAi = "ใช้ {{AT0}} พลังงาน 1,200 ⟦3⟧ ที่ 100[[1]] สำหรับ {{ AT 2 }}";
        assertEquals("ใช้ §a พลังงาน 1,200 FE/t ที่ 100°C สำหรับ %s",
                PlaceholderGuard.restore(simulatedAi, protectedRes.tokens()));
    }

    @Test
    void placeholderGuardValidatesFormatSpecifiersUnitsAndHtmlEntities() {
        assertTrue(PlaceholderGuard.preservesFormatSpecifiers("Deals %1$s to %d targets (100%%)", "สร้าง %1$s กับ %d เป้า (100%%)"));
        assertFalse(PlaceholderGuard.preservesFormatSpecifiers("Deals %1$s to %d targets", "สร้าง %1$s กับเป้า"));

        assertTrue(PlaceholderGuard.preservesTechnicalUnits("Generates 500 FE/t", "ผลิต 500 FE/t"));
        assertFalse(PlaceholderGuard.preservesTechnicalUnits("Generates 500 FE/t", "ผลิต 500 หน่วย"));

        assertEquals("Iron & Gold 'Sword' \"OK\" !",
                PlaceholderGuard.decodeHtmlEntities("Iron &amp; Gold &#39;Sword&#39; &quot;OK&quot; &#x21;"));

        assertEquals("  ดาบเหล็ก ", PlaceholderGuard.preserveEdgeSpaces("  Iron Sword ", "ดาบเหล็ก"));
    }

    @Test
    void iconPreserverRestoresMissingPuaGlyphsWithoutDuplication() {
        String original = "\uE001 Iron Sword";
        assertEquals("\uE001 ดาบเหล็ก", IconPreserver.restore(original, "\uE002 ดาบเหล็ก"));
        assertEquals("\uE001 ดาบเหล็ก", IconPreserver.restoreMissingPuaIcons(original, "ดาบเหล็ก"));
        assertEquals("\uE001 ดาบเหล็ก", IconPreserver.restoreMissingPuaIcons(original, "\uE001 ดาบเหล็ก"));
    }
}