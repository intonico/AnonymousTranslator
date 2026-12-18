package org.intonico.anonymoustranslator;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AICascadeJsonParserTest {

    @Test
    void parsesStandardJsonBatchResponse() {
        String raw = "{\"translations\":[{\"id\":0,\"text\":\"ดาบเหล็ก\"},{\"id\":1,\"text\":\"ขวานทอง\"}]}";
        List<String> result = AICascadeManager.parseJsonBatchResponse(raw, 2);
        assertEquals(List.of("ดาบเหล็ก", "ขวานทอง"), result);
    }

    @Test
    void stripsThinkBlocksAndMarkdownFences() {
        String raw = """
                <think>
                Drafting: {"translations":[{"id":0,"text":"wrong"}]}
                </think>
                ```json
                {"translations":[{"id":0,"text":"ดาบเหล็ก"}]}
                ```
                """;
        List<String> result = AICascadeManager.parseJsonBatchResponse(raw, 1);
        assertEquals(List.of("ดาบเหล็ก"), result);
    }

    @Test
    void handlesUnclosedThinkTagBeforeJson() {
        String raw = "<think>analyzing context...\n{\"translations\":[{\"id\":0,\"text\":\"ดาบเหล็ก\"}]}";
        List<String> result = AICascadeManager.parseJsonBatchResponse(raw, 1);
        assertEquals(List.of("ดาบเหล็ก"), result);
    }

    @Test
    void handlesOneBasedIdsAndOutOfOrderItems() {
        String raw = "{\"translations\":[{\"id\":2,\"text\":\"ขวานทอง\"},{\"id\":1,\"text\":\"ดาบเหล็ก\"}]}";
        List<String> result = AICascadeManager.parseJsonBatchResponse(raw, 2);
        assertEquals(List.of("ดาบเหล็ก", "ขวานทอง"), result);
    }

    @Test
    void handlesTruncatedOneBasedResponseWithoutShiftingIndices() {
        String raw = "{\"translations\":[{\"id\":1,\"text\":\"ดาบเหล็ก\"},{\"id\":2,\"text\":\"ขวานทอง\"},{\"id\":3,\"text\":\"พลั่วเพชร\"}]}";
        List<String> result = AICascadeManager.parseJsonBatchResponse(raw, 4);
        assertEquals(Arrays.asList("ดาบเหล็ก", "ขวานทอง", "พลั่วเพชร", null), result);
    }

    @Test
    void preservesDoubleBracePlaceholdersInsideJson() {
        String raw = "{\"translations\":[{\"id\":0,\"text\":\"สร้าง {{N0}} ดาเมจ {{AT0}}\"}]}";
        List<String> result = AICascadeManager.parseJsonBatchResponse(raw, 1);
        assertEquals(List.of("สร้าง {{N0}} ดาเมจ {{AT0}}"), result);
    }

    @Test
    void supportsMapAndArrayFallbacksAndRejectsInvalidInputs() {
        assertEquals(List.of("ดาบเหล็ก", "ขวานทอง"),
                AICascadeManager.parseJsonBatchResponse("{\"0\":\"ดาบเหล็ก\",\"1\":\"ขวานทอง\"}", 2));
        assertEquals(List.of("ดาบเหล็ก", "ขวานทอง"),
                AICascadeManager.parseJsonBatchResponse("[\"ดาบเหล็ก\",\"ขวานทอง\"]", 2));

        assertNull(AICascadeManager.parseJsonBatchResponse("", 1));
        assertNull(AICascadeManager.parseJsonBatchResponse("<think>still thinking without json", 1));
        assertNull(AICascadeManager.parseJsonBatchResponse("not json at all", 1));
    }

    @Test
    void normalizesTranslationTonesAndDetectsRetiredGeminiModels() {
        assertEquals("rpg", AICascadeManager.normalizeTone("RPG"));
        assertEquals("tech", AICascadeManager.normalizeTone(" Tech "));
        assertEquals("bilingual", AICascadeManager.normalizeTone("bilingual"));
        assertEquals("balanced", AICascadeManager.normalizeTone("unknown"));
        assertEquals("balanced", AICascadeManager.normalizeTone(null));

        assertTrue(AICascadeManager.isRetiredGeminiModel("gemini-1.5-flash"));
        assertTrue(AICascadeManager.isRetiredGeminiModel("gemini-2.0-flash"));
        assertTrue(AICascadeManager.isRetiredGeminiModel("gemini-2.5-flash"));
        assertTrue(AICascadeManager.isRetiredGeminiModel("gemini-2.5-pro"));
        assertTrue(AICascadeManager.isRetiredGeminiModel("models/gemini-2.5-flash-preview-05-20"));
        assertFalse(AICascadeManager.isRetiredGeminiModel("gemini-2.5-flash-lite"));
        assertFalse(AICascadeManager.isRetiredGeminiModel("gemini-3.5-flash-lite"));
        assertFalse(AICascadeManager.isRetiredGeminiModel("gemini-3.8-flash"));
    }
}