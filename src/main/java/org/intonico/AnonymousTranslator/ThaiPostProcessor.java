// --- START OF FILE main/java/org/intonico/anonymoustranslator/ThaiPostProcessor.java ---

package org.intonico.anonymoustranslator;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ThaiPostProcessor {

    private static final Pattern SPACE_BEFORE_MAIYAMOK = Pattern.compile("([\\u0E01-\\u0E4E])\\s+ๆ");
    private static final Pattern MISSING_SPACE_AFTER_MAIYAMOK = Pattern.compile("ๆ(?=[\\u0E01-\\u0E4EA-Za-z0-9])");
    private static final Pattern INNER_OPEN_PAREN_SPACE = Pattern.compile("([(\\[])\\s+(?!\\s*[)\\]])");
    private static final Pattern INNER_CLOSE_PAREN_SPACE = Pattern.compile("(?<!^)(?<![(\\[\\s])\\s+([)\\]])");
    private static final Pattern TRAILING_STRAY_PERIOD = Pattern.compile("(?<=[\\u0E01-\\u0E4E]{4,})\\.$");
    private static final Pattern REPETITIVE_LOOP = Pattern.compile("(.{6,30}?)\\1{3,}");
    private static final Pattern HOLD_KEY_LITERAL = Pattern.compile("(?i)ถือ\\s*(\\[?(?:Shift|Ctrl|Alt)\\]?)\\s*(?:ค้าง)?");
    private static final Pattern ORIG_HOLD_KEY = Pattern.compile("(?i)\\bhold\\b");
    private static final Pattern COMPOUND_ITEM_SPACE = Pattern.compile(
            "(แท่ง|แร่|ผง|แผ่น|เฟือง|ก้อนย่อย|ไข่เกิด|หัว|บล็อก|ถัง|ดาบ|อีเต้อ|ขวาน|พลั่ว|จอบ|ค้อน|ประแจ|หมวกเกราะ|เสื้อเกราะ|กางเกงเกราะ|รองเท้าเกราะ|ไข่มุก|ดาว)"
                    + " +(?!(?:และ|หรือ|ที่|ใน|ของ|จาก|เพื่อ|เมื่อ|ถ้า|กับ|บน|ใต้|โดย|เป็น|มี|ได้|ไม่|จะ|ให้|นี้|นั้น|หนึ่ง|ๆ))(?=[\\u0E01-\\u0E4E])"
    );
    private static final Pattern FORMAT_AND_TOKENS = Pattern.compile(
            "§x(?:§[0-9a-fA-F]){6}|§[0-9a-fk-orxKORX]|\\{\\{[^}]+\\}\\}|\\$\\([^)]*\\)"
    );

    private ThaiPostProcessor() {}

    public static String polish(String original, String translated, String targetLang) {
        if (translated == null || translated.isEmpty() || !isThaiTarget(targetLang)) {
            return translated;
        }

        String result = translated;
        result = SPACE_BEFORE_MAIYAMOK.matcher(result).replaceAll("$1ๆ");
        result = MISSING_SPACE_AFTER_MAIYAMOK.matcher(result).replaceAll("ๆ ");
        result = INNER_OPEN_PAREN_SPACE.matcher(result).replaceAll("$1");
        result = INNER_CLOSE_PAREN_SPACE.matcher(result).replaceAll("$1");

        if (original != null && ORIG_HOLD_KEY.matcher(original).find()) {
            result = HOLD_KEY_LITERAL.matcher(result).replaceAll("กด $1 ค้าง");
        }

        if (original == null || original.length() <= 64) {
            result = COMPOUND_ITEM_SPACE.matcher(result).replaceAll("$1");
        }

        if (original != null && !originalEndsWithSentencePunctuation(original)) {
            String trimmed = result.trim();
            if (trimmed.length() <= 64 && !trimmed.endsWith("..") && !trimmed.endsWith("ฯลฯ.")) {
                String unperiod = TRAILING_STRAY_PERIOD.matcher(trimmed).replaceFirst("");
                if (!unperiod.equals(trimmed)) {
                    result = unperiod;
                }
            }
        }

        return (original != null) ? PlaceholderGuard.preserveEdgeSpaces(original, result) : result;
    }

    public static boolean isSuspectTranslation(String original, String translated, String targetLang) {
        if (translated == null || translated.isBlank()) {
            return true;
        }
        if (!isThaiTarget(targetLang)) {
            return false;
        }

        String cleanOrig = stripNoise(original);
        String cleanTrans = stripNoise(translated);

        if (cleanTrans.isEmpty()) {
            return true;
        }

        int origLen = cleanOrig.length();
        int transLen = cleanTrans.length();
        if (origLen > 0 && transLen > Math.max(96, origLen * 5)) {
            return true;
        }

        if (transLen >= 40 && REPETITIVE_LOOP.matcher(cleanTrans).find()) {
            return true;
        }

        for (int i = 0; i < cleanTrans.length(); ) {
            int cp = cleanTrans.codePointAt(i);
            int n = Character.charCount(cp);
            if (isUnexpectedNonThaiScript(cp)) {
                String ch = new String(Character.toChars(cp));
                if (original == null || !original.contains(ch)) {
                    return true;
                }
            }
            i += n;
        }

        return false;
    }

    private static boolean isUnexpectedNonThaiScript(int cp) {
        return (cp >= 0x4E00 && cp <= 0x9FFF)
                || (cp >= 0x3400 && cp <= 0x4DBF)
                || (cp >= 0x3040 && cp <= 0x30FF)
                || (cp >= 0xAC00 && cp <= 0xD7AF)
                || (cp >= 0x0400 && cp <= 0x04FF);
    }

    private static boolean originalEndsWithSentencePunctuation(String original) {
        String plain = FORMAT_AND_TOKENS.matcher(original).replaceAll("").trim();
        if (plain.isEmpty()) return false;
        char last = plain.charAt(plain.length() - 1);
        return last == '.' || last == '!' || last == '?' || last == ':' || last == '…'
                || last == '。' || last == '！' || last == '？';
    }

    private static String stripNoise(String text) {
        if (text == null || text.isEmpty()) return "";
        Matcher m = FORMAT_AND_TOKENS.matcher(text);
        return m.replaceAll("").replaceAll("\\s+", "").trim();
    }

    private static boolean isThaiTarget(String targetLang) {
        return targetLang == null || targetLang.isBlank()
                || targetLang.toLowerCase(Locale.ROOT).startsWith("th");
    }
}