// --- START OF FILE main/java/org/intonico/anonymoustranslator/PlaceholderGuard.java ---

package org.intonico.anonymoustranslator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PlaceholderGuard {
    private static final Pattern FORMAT_SPECIFIER = Pattern.compile(
            "%%|(?<![\\d}])%(?:\\d+\\$)?[-#+0,(]*\\d*(?:\\.\\d+)?[bBhHsScCdoxXeEfgGaA]"
    );

    private static final Pattern TECH_UNITS = Pattern.compile(
            "\\b(?:[kMGT]?(?:FE|RF|SU)(?:/[tsp])?|[kMGT]?(?:mB|B)/[ts]|[kMGT]?mB|(?-i:[kMG]?)(?:EU|AE|CF|IF|HU|KU|LU)/[tp]|[uµ]I/t|[kMG]?J/[ts]|(?-i:[kMG](?:W|J|SU))|TPS|FPS|MSPT|RPM|DPS|HPS|XP/s|mbar)\\b"
                    + "|(?<=\\{\\{(?:N|AT|TC)\\d{1,3}\\}\\}\\s{0,1}|(?:^|[^A-Za-z_])\\d{1,12}\\s{0,1})(?:EU|AE|CF|IF|FE|RF|SU|fe|rf|mB|mb|mL|RPM|rpm|HU|KU|LU)(?:/[tsp])?(?![A-Za-z0-9_])"
    );

    private static final Pattern PLACEHOLDERS = Pattern.compile(
            "§x(?:§[0-9a-fA-F]){6}|§[0-9a-fk-orxKORX]"
                    + "|&x(?:&[0-9a-fA-F]){6}|&#[0-9a-fA-F]{6}|&[0-9a-fk-orxKORX]"
                    + "|\\{\\{[NR]\\d+\\}\\}"
                    + "|%%|(?<![\\d}])%(?:\\d+\\$)?[-#+0,(]*\\d*(?:\\.\\d+)?[bBhHsScCdoxXeEfgGaA]"
                    + "|\\$\\([^)]*\\)|\\{[^{}]+\\}"
                    + "|</[A-Za-z][A-Za-z0-9_-]*\\s*>"
                    + "|</?#[0-9a-fA-F]{6,8}>"
                    + "|<(?:br|hr|p|div|span|b|i|u|s|em|strong|a|img|font|color|gradient|rainbow|hover|click|insert|key|translate|lang|selector|score|nbt|reset|newline|pre|code|sup|sub|mark)(?:[\\s:=/][^>]*)?>"
                    + "|(?<=\\])\\([^)]+\\)"
                    + "|https?://[^\\s)\\]\"'<>]+"
                    + "|\\b(?:discord\\.gg|dsc\\.gg|bit\\.ly|youtu\\.be)/[A-Za-z0-9_-]+"
                    + "|\\b(?:play|mc|join|hub|eu|na|us|as)\\.[A-Za-z0-9-]+\\.[A-Za-z]{2,}(?::\\d+)?\\b"
                    + "|(?<=^|\\s)/[A-Za-z][A-Za-z0-9_:-]*"
                    + "|\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b"
                    + "|(?<=\\{\\{(?:N|AT|TC)\\d{1,3}\\}\\}|\\d)\\s?°[CFK](?![A-Za-z0-9_])"
                    + "|(?<=\\{\\{(?:N|AT|TC)\\d{1,3}\\}\\}|\\d)[AVWJ](?![A-Za-z0-9_])"
                    + "|(?:♥|❤|⚡|💧|🛡|⚔|★|☆|✦|❖)\\uFE0F?"
    );

    private static final Pattern EDGE_LEADING_CODES = Pattern.compile(
            "^(?:\\s|§x(?:§[0-9a-fA-F]){6}|§[0-9a-fk-orxKORX]|&x(?:&[0-9a-fA-F]){6}|&#[0-9a-fA-F]{6}|&[0-9a-fk-orxKORX])+"
    );
    private static final Pattern EDGE_TRAILING_CODES = Pattern.compile(
            "(?:\\s|§x(?:§[0-9a-fA-F]){6}|§[0-9a-fk-orxKORX]|&x(?:&[0-9a-fA-F]){6}|&#[0-9a-fA-F]{6}|&[0-9a-fk-orxKORX])+$"
    );

    private static final Pattern RESTORE_PATTERN = Pattern.compile(
            "(?i)\\{\\{?\\s*(?:AT|TC)\\s*(\\d+)\\s*\\}?\\}|⟦\\s*(\\d+)\\s*⟧|\\[\\[\\s*(\\d+)\\s*\\]\\]"
    );
    private static final Pattern NUMERIC_ENTITY = Pattern.compile("&#(x?[0-9a-fA-F]+);");

    private PlaceholderGuard() {}

    public record EdgeFormatting(String prefix, String core, String suffix) {}

    public static EdgeFormatting extractEdgeFormatting(String text) {
        if (text == null || text.isEmpty()) {
            return new EdgeFormatting("", text == null ? "" : text, "");
        }
        if (text.contains("§x§4§1§5§4") || text.contains("§x§7§C§A§F")) {
            return new EdgeFormatting("", text, "");
        }

        int start = 0;
        Matcher lead = EDGE_LEADING_CODES.matcher(text);
        if (lead.find()) {
            start = lead.end();
        }
        if (start >= text.length()) {
            return new EdgeFormatting(text, "", "");
        }

        int end = text.length();
        Matcher trail = EDGE_TRAILING_CODES.matcher(text);
        if (trail.find() && trail.start() > start) {
            end = trail.start();
        }
        return new EdgeFormatting(text.substring(0, start), text.substring(start, end), text.substring(end));
    }

    public static Result protect(String text) {
        return protect(text, TranslationManager.getGoogleLang());
    }

    public static Result protect(String text, String targetLang) {
        if (text == null || text.isEmpty()) {
            return new Result(text, List.of());
        }
        List<String> tokens = new ArrayList<>();
        String withIcons = protectIcons(text, tokens);
        String withPlaceholders = replacePattern(PLACEHOLDERS, withIcons, tokens);
        String withUnits = replacePattern(TECH_UNITS, withPlaceholders, tokens);
        String withMods = protectModNames(withUnits, tokens);
        String withPlayers = protectPlayerNames(withMods, tokens);
        String withRomans = protectRomanNumerals(withPlayers, tokens);
        String withGlossary = GlossaryManager.protectSelectiveTerms(withRomans, tokens, targetLang);
        return new Result(withGlossary, tokens);
    }

    public static Result protectForAI(String text) {
        if (text == null || text.isEmpty()) {
            return new Result(text, List.of());
        }
        List<String> tokens = new ArrayList<>();
        String withIcons = protectIcons(text, tokens);
        String withPlaceholders = replacePattern(PLACEHOLDERS, withIcons, tokens);
        String withUnits = replacePattern(TECH_UNITS, withPlaceholders, tokens);
        String withMods = protectModNames(withUnits, tokens);
        String withPlayers = protectPlayerNames(withMods, tokens);
        String withRomans = protectRomanNumerals(withPlayers, tokens);
        return new Result(withRomans, tokens);
    }

    private static String protectRomanNumerals(String text, List<String> tokens) {
        RomanNumeralMasker.Result res = RomanNumeralMasker.mask(text);
        if (!res.hasNumerals()) {
            return text;
        }
        String out = res.template();
        List<String> numerals = res.numerals();
        for (int i = 0; i < numerals.size(); i++) {
            tokens.add(numerals.get(i));
            out = out.replace("{{R" + i + "}}", token(tokens.size() - 1));
        }
        return out;
    }

    public static boolean preservesTechnicalUnits(String original, String translated) {
        if (original == null || original.isEmpty()) {
            return true;
        }
        if (translated == null || translated.isEmpty()) {
            return false;
        }
        Matcher m = TECH_UNITS.matcher(original);
        String upperTranslated = translated.toUpperCase(Locale.ROOT);
        while (m.find()) {
            String unit = m.group();
            int slash = unit.indexOf('/');
            String baseUnit = (slash > 0) ? unit.substring(0, slash) : unit;
            if (!upperTranslated.contains(baseUnit.toUpperCase(Locale.ROOT))) {
                return false;
            }
        }
        return true;
    }

    private static String replacePattern(Pattern pattern, String text, List<String> tokens) {
        Matcher matcher = pattern.matcher(text);
        StringBuilder buffer = new StringBuilder();
        while (matcher.find()) {
            tokens.add(matcher.group());
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(token(tokens.size() - 1)));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    private static String protectModNames(String text, List<String> tokens) {
        Pattern pattern = TranslationManager.modNameGuardPattern();
        if (pattern == null) {
            return text;
        }
        return replacePattern(pattern, text, tokens);
    }

    private static String protectPlayerNames(String text, List<String> tokens) {
        Pattern pattern = MultiplayerGuard.playerGuardPattern();
        if (pattern == null) {
            return text;
        }
        return replacePattern(pattern, text, tokens);
    }

    public static String restore(String translated, List<String> tokens) {
        if (translated == null || translated.isEmpty()) {
            return translated;
        }
        if (tokens == null || tokens.isEmpty()) {
            return cleanup(translated);
        }

        Matcher matcher = RESTORE_PATTERN.matcher(translated);
        StringBuilder sb = new StringBuilder(translated.length());
        while (matcher.find()) {
            String numStr = matcher.group(1);
            if (numStr == null) numStr = matcher.group(2);
            if (numStr == null) numStr = matcher.group(3);

            String replacement = null;
            if (numStr != null) {
                try {
                    int idx = Integer.parseInt(numStr);
                    if (idx >= 0 && idx < tokens.size()) {
                        replacement = tokens.get(idx);
                    }
                } catch (NumberFormatException ignored) {}
            }
            if (replacement != null && replacement.startsWith("(") && replacement.endsWith(")")) {
                int len = sb.length();
                if (len >= 2 && sb.charAt(len - 1) == ' ' && sb.charAt(len - 2) == ']') {
                    sb.setLength(len - 1);
                }
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement != null ? replacement : ""));
        }
        matcher.appendTail(sb);
        return cleanup(sb.toString());
    }

    public static String preserveEdgeSpaces(String original, String translated) {
        if (original == null || original.isEmpty() || translated == null || translated.isEmpty()) {
            return translated;
        }
        int leadEnd = 0;
        while (leadEnd < original.length() && Character.isWhitespace(original.charAt(leadEnd))) {
            leadEnd++;
        }
        if (leadEnd >= original.length()) {
            return translated;
        }
        int trailStart = original.length();
        while (trailStart > leadEnd && Character.isWhitespace(original.charAt(trailStart - 1))) {
            trailStart--;
        }
        if (leadEnd == 0 && trailStart == original.length()) {
            return translated;
        }

        StringBuilder sb = new StringBuilder(translated.length() + leadEnd + (original.length() - trailStart));
        if (leadEnd > 0 && !Character.isWhitespace(translated.charAt(0))) {
            sb.append(original, 0, leadEnd);
        }
        sb.append(translated);
        if (trailStart < original.length() && !Character.isWhitespace(translated.charAt(translated.length() - 1))) {
            sb.append(original, trailStart, original.length());
        }
        return sb.toString();
    }

    public static boolean preservesFormatSpecifiers(String original, String translated) {
        if (original == null || original.indexOf('%') < 0) {
            return true;
        }
        if (translated == null) {
            return false;
        }

        Map<String, Integer> expected = new HashMap<>();
        int nonEscapedCount = 0;
        Matcher origMatcher = FORMAT_SPECIFIER.matcher(original);
        while (origMatcher.find()) {
            String spec = origMatcher.group();
            expected.merge(spec, 1, Integer::sum);
            if (!"%%".equals(spec)) {
                nonEscapedCount++;
            }
        }
        if (nonEscapedCount == 0) {
            return true;
        }

        Map<String, Integer> actual = new HashMap<>();
        Matcher transMatcher = FORMAT_SPECIFIER.matcher(translated);
        while (transMatcher.find()) {
            actual.merge(transMatcher.group(), 1, Integer::sum);
        }

        for (Map.Entry<String, Integer> entry : expected.entrySet()) {
            if (!entry.getValue().equals(actual.getOrDefault(entry.getKey(), 0))) {
                return false;
            }
        }
        return true;
    }

    public static String cleanup(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = decodeHtmlEntities(text);
        result = result.replace('\u00A0', ' ');
        result = result.replaceAll("[\\u200B-\\u200D\\u2060\\uFEFF]", "");
        result = result.replaceAll("(?i)\\{\\{?\\s*(?:AT|TC)\\s*\\d+\\s*\\}?\\}", "");
        result = result.replaceAll("⟦\\s*\\d+\\s*⟧", "");
        result = result.replaceAll("[ \\t\\x0B\\f]+", " ");
        result = result.replaceAll(" +([,.;:!?…])", "$1");
        result = result.replaceAll("([«]) ", "$1");
        result = result.replaceAll(" ([»])", "$1");
        return result.trim();
    }

    public static String decodeHtmlEntities(String text) {
        if (text == null || text.indexOf('&') < 0) {
            return text;
        }
        String result = text
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&");

        if (result.contains("&#")) {
            Matcher m = NUMERIC_ENTITY.matcher(result);
            StringBuilder sb = new StringBuilder();
            while (m.find()) {
                try {
                    String num = m.group(1);
                    int codePoint = num.startsWith("x") || num.startsWith("X")
                            ? Integer.parseInt(num.substring(1), 16)
                            : Integer.parseInt(num, 10);
                    if (Character.isValidCodePoint(codePoint)) {
                        m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(codePoint))));
                        continue;
                    }
                } catch (Exception ignored) {}
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group()));
            }
            m.appendTail(sb);
            result = sb.toString();
        }
        return result;
    }

    private static String protectIcons(String text, List<String> tokens) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            int n = Character.charCount(cp);
            if (IconPreserver.isIconGlyph(cp)) {
                tokens.add(new String(Character.toChars(cp)));
                out.append(token(tokens.size() - 1));
            } else {
                out.appendCodePoint(cp);
            }
            i += n;
        }
        return out.toString();
    }

    private static String token(int index) {
        return "{{AT" + index + "}}";
    }

    public record Result(String text, List<String> tokens) {}
}