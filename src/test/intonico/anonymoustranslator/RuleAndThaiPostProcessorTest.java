package org.intonico.anonymoustranslator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RuleAndThaiPostProcessorTest {

    @Test
    void ruleTranslatorHandlesExactPhrasesAndContextDisambiguation() {
        assertEquals("กด Shift ค้างเพื่อดูข้อมูลเพิ่มเติม",
                MinecraftRuleTranslator.tryTranslate("tooltip", "Hold Shift for more info", "th"));

        assertEquals("ตะกั่ว", MinecraftRuleTranslator.tryTranslate("item: metal ingot (mekanism)", "Lead", "th"));
        assertEquals("เชือกจูง", MinecraftRuleTranslator.tryTranslate("item: leash (minecraft)", "Lead", "th"));

        assertEquals("หีบ", MinecraftRuleTranslator.tryTranslate("block: storage (minecraft)", "Chest", "th"));
        assertNull(MinecraftRuleTranslator.tryTranslate("ui label", "Chest", "th"));
    }

    @Test
    void ruleTranslatorHandlesStatsTiersDurabilityAndStackSize() {
        assertEquals("+7 พลังโจมตี", MinecraftRuleTranslator.tryTranslate("stat/tooltip", "+7 Attack Damage", "th"));
        assertEquals("ระดับ IV", MinecraftRuleTranslator.tryTranslate("stat/tooltip", "Tier IV", "th"));
        assertEquals("ความทนทาน: 100 / 250", MinecraftRuleTranslator.tryTranslate("stat/tooltip", "Durability: 100 / 250", "th"));
        assertEquals("ซ้อนได้สูงสุด: 64", MinecraftRuleTranslator.tryTranslate("stat/tooltip", "Max Stack Size: 64", "th"));
    }

    @Test
    void ruleTranslatorHandlesMetalsOresToolsMobsAndBuildingBlocks() {
        assertEquals("แท่งเหล็ก", MinecraftRuleTranslator.tryTranslate("item", "Iron Ingot", "th"));
        assertEquals("แร่ทองแดงหินชนวนลึก", MinecraftRuleTranslator.tryTranslate("block", "Deepslate Copper Ore", "th"));
        assertEquals("บล็อกทองคำดิบ", MinecraftRuleTranslator.tryTranslate("block", "Block of Raw Gold", "th"));
        assertEquals("ไข่เกิดครีปเปอร์", MinecraftRuleTranslator.tryTranslate("item", "Creeper Spawn Egg", "th"));
        assertEquals("อีเต้อเพชร", MinecraftRuleTranslator.tryTranslate("item", "Diamond Pickaxe", "th"));

        assertEquals("แผ่นไม้โอ๊ก", MinecraftRuleTranslator.tryTranslate("block", "Oak Planks", "th"));
        assertEquals("ท่อนไม้เบิร์ชปอกเปลือก", MinecraftRuleTranslator.tryTranslate("block", "Stripped Birch Log", "th"));
        assertEquals("บันไดอิฐหิน", MinecraftRuleTranslator.tryTranslate("block", "Stone Bricks Stairs", "th"));
        assertEquals("แผ่นพื้นหินชนวนลึกขัดเงา", MinecraftRuleTranslator.tryTranslate("block", "Polished Deepslate Slab", "th"));
        assertEquals("กำแพงทองแดงตัด", MinecraftRuleTranslator.tryTranslate("block", "Cut Copper Wall", "th"));
        assertEquals("ประตูรั้วไม้ซากุระ", MinecraftRuleTranslator.tryTranslate("block", "Cherry Fence Gate", "th"));
    }

    @Test
    void ruleTranslatorPreservesEdgeFormattingAndSkipsMultiSpanOrNonThai() {
        assertEquals("  §bแผ่นไม้โอ๊ก§r ", MinecraftRuleTranslator.tryTranslate("block", "  §bOak Planks§r ", "th"));
        assertNull(MinecraftRuleTranslator.tryTranslate("block", "§x§4§1§5§4§0§Oak Planks", "th"));
        assertNull(MinecraftRuleTranslator.tryTranslate("item", "Iron Ingot", "en"));
        assertNull(MinecraftRuleTranslator.tryTranslate("item", "Iron Ingot", "ja"));
    }

    @Test
    void thaiPostProcessorPolishesSpacingHoldKeyCompoundAndPeriods() {
        assertEquals("ดีๆ มาก", ThaiPostProcessor.polish("Good very", "ดี ๆมาก", "th"));
        assertEquals("ไอเทม (เหล็ก)", ThaiPostProcessor.polish("Item ( Iron )", "ไอเทม ( เหล็ก )", "th"));
        assertEquals("กด [Shift] ค้างเพื่อดูข้อมูล",
                ThaiPostProcessor.polish("Hold [Shift] for info", "ถือ [Shift] ค้างเพื่อดูข้อมูล", "th"));
        assertEquals("แท่งเหล็ก", ThaiPostProcessor.polish("Iron Ingot", "แท่ง เหล็ก", "th"));
        assertEquals("แท่ง และ เหล็ก", ThaiPostProcessor.polish("Ingot and Iron", "แท่ง และ เหล็ก", "th"));
        assertEquals("แท่งเหล็ก", ThaiPostProcessor.polish("Iron Ingot", "แท่งเหล็ก.", "th"));
        assertEquals("สร้างความเสียหาย.", ThaiPostProcessor.polish("Deals damage.", "สร้างความเสียหาย.", "th"));
    }

    @Test
    void thaiPostProcessorDetectsSuspectHallucinationsAndForeignScripts() {
        assertTrue(ThaiPostProcessor.isSuspectTranslation("Iron Sword", "", "th"));
        assertTrue(ThaiPostProcessor.isSuspectTranslation("Iron", "วนซ้ำคำนี้".repeat(5), "th"));
        assertTrue(ThaiPostProcessor.isSuspectTranslation("Iron Sword", "ดาบ铁", "th"));
        assertFalse(ThaiPostProcessor.isSuspectTranslation("铁 Sword", "ดาบ铁", "th"));
        assertFalse(ThaiPostProcessor.isSuspectTranslation("Iron Sword", "ดาบเหล็ก", "th"));
    }
}