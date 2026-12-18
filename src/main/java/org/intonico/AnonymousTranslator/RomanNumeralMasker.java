package org.intonico.anonymoustranslator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RomanNumeralMasker {

    private static final Pattern SKIP_AND_MULTI_ROMAN = Pattern.compile(
            "(?<SKIP>"
                    + "§x(?:§[0-9a-fA-F]){6}|§[0-9a-fk-orxKORX]"
                    + "|&x(?:&[0-9a-fA-F]){6}|&#[0-9a-fA-F]{6}|&[0-9a-fk-orxKORX]"
                    + "|%%|(?<![\\d}])%(?:\\d+\\$)?[-#+0,(]*\\d*(?:\\.\\d+)?[bBhHsScCdoxXeEfgGaA]"
                    + "|\\{\\{[^}]+\\}\\}|\\$\\([^)]*\\)|\\{[^{}]+\\}"
                    + "|https?://\\S+"
                    + "|[a-z][a-z0-9_.-]*:[a-z_][a-z0-9_./-]*"
                    + ")"
                    + "|(?<ROMAN>(?<![A-Za-z0-9_])(?:X{1,3}(?:IX|IV|VI{0,3}|I{1,3})|X{2,3}|I{2,3}|IV|VI{1,3}|IX)(?![A-Za-z0-9_-]))"
    );

    private static final Pattern KEYWORD_ROMAN = Pattern.compile(
            "(?i)\\b(?:tier|level|lvl?|rank|mark|mk|phase|stage|grade|class|chapter|ch|part|pt|act|wave|floor|book|tome|scroll|potency|enchantment|spell|rune|seal|sigil|aura|cycle|age|era|epoch|gen|generation|step|circle|realm|volume|vol)"
                    + "(?:\\s+|[-.#]\\s*)"
                    + "(?<ROMAN>(?-i:X{1,3}(?:IX|IV|V?I{0,3})|XL|L|IX|IV|V?I{1,3}|V))(?![A-Za-z0-9_-])"
    );

    private static final Pattern TRAILING_TITLE_ROMAN = Pattern.compile(
            "^(?:[A-Z][a-z]{2,}(?:'s)?(?:\\s+(?:of|the)\\s+|\\s+)){1,5}(?<ROMAN>I|V)(?=\\s*(?:$|[:(\\[,–]|\\s+-))"
    );

    private static final Set<String> EXCLUDED_BEFORE_SINGLE_ROMAN = Set.of(
            "press", "hold", "click", "tap", "hit", "key", "button", "option", "type",
            "model", "team", "player", "vitamin", "group", "axis", "plan", "project",
            "factor", "section", "column", "row", "slot", "input", "output", "mode",
            "channel", "port", "bus", "side", "wire", "cable", "pin", "line", "bank",
            "unit", "world", "tab", "node", "core", "block", "item", "tank", "cell",
            "coil", "am", "was", "were", "do", "did", "can", "could", "should", "would",
            "will", "shall", "may", "might", "must", "have", "has", "had", "as", "if",
            "when", "while", "where", "why", "how", "who", "what", "which", "that",
            "this", "then", "yes", "no", "or", "not", "but", "and", "you", "me", "he",
            "she", "they", "we", "say", "said", "tell", "told", "know", "think", "see",
            "saw", "feel", "felt", "letter"
    );

    private static final Pattern ROMAN_TOKEN = Pattern.compile("\\{\\{\\s*R\\s*(\\d+)\\s*\\}\\}");

    private RomanNumeralMasker() {}

    public record Result(String template, List<String> numerals) {
        public boolean hasNumerals() {
            return numerals != null && !numerals.isEmpty();
        }
    }

    public static Result mask(String text) {
        if (text == null || text.isEmpty() || !containsRomanCandidate(text)) {
            return new Result(text, List.of());
        }

        List<Span> spans = new ArrayList<>();
        collectKeywordSpans(text, spans);
        collectMultiRomanSpans(text, spans);
        collectTrailingTitleSpan(text, spans);

        if (spans.isEmpty()) {
            return new Result(text, List.of());
        }

        spans.sort(Comparator.comparingInt(Span::start));
        List<Span> merged = new ArrayList<>(spans.size());
        int lastEnd = -1;
        for (Span s : spans) {
            if (s.start >= lastEnd) {
                merged.add(s);
                lastEnd = s.end;
            }
        }

        StringBuilder out = new StringBuilder(text.length() + merged.size() * 6);
        List<String> numerals = new ArrayList<>(merged.size());
        int cursor = 0;
        for (Span s : merged) {
            out.append(text, cursor, s.start);
            out.append("{{R").append(numerals.size()).append("}}");
            numerals.add(text.substring(s.start, s.end));
            cursor = s.end;
        }
        out.append(text, cursor, text.length());
        return new Result(out.toString(), numerals);
    }

    public static String unmask(String template, List<String> numerals) {
        if (template == null || numerals == null || numerals.isEmpty()) {
            return template;
        }
        String result = normalizeTokens(template);
        for (int i = 0; i < numerals.size(); i++) {
            result = result.replace("{{R" + i + "}}", numerals.get(i));
        }
        return result;
    }

    public static String normalizeTokens(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return ROMAN_TOKEN.matcher(text).replaceAll("{{R$1}}");
    }

    public static boolean preservesAllTokens(String originalTemplate, String translatedTemplate) {
        if (originalTemplate == null || !originalTemplate.contains("{{R")) {
            return true;
        }
        if (translatedTemplate == null) {
            return false;
        }
        String normalizedTranslated = normalizeTokens(translatedTemplate);
        Matcher matcher = ROMAN_TOKEN.matcher(originalTemplate);
        while (matcher.find()) {
            String expected = "{{R" + matcher.group(1) + "}}";
            if (!normalizedTranslated.contains(expected)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isPureRomanOrToken(String text) {
        if (text == null || text.isBlank()) return false;
        String stripped = text.trim();
        return stripped.matches("^(?:\\{\\{R\\d+\\}\\}|X{1,3}(?:IX|IV|V?I{0,3})|IX|IV|V?I{1,3}|V)$");
    }

    private static void collectKeywordSpans(String text, List<Span> out) {
        Matcher m = KEYWORD_ROMAN.matcher(text);
        while (m.find()) {
            int s = m.start("ROMAN");
            int e = m.end("ROMAN");
            if (s >= 0 && e > s && !isInsideProtectedConstruct(text, s, e)) {
                out.add(new Span(s, e));
            }
        }
    }

    private static void collectMultiRomanSpans(String text, List<Span> out) {
        Matcher m = SKIP_AND_MULTI_ROMAN.matcher(text);
        while (m.find()) {
            String roman = m.group("ROMAN");
            if (roman != null) {
                out.add(new Span(m.start("ROMAN"), m.end("ROMAN")));
            }
        }
    }

    private static void collectTrailingTitleSpan(String text, List<Span> out) {
        String trimmed = text.trim();
        int leadOffset = text.indexOf(trimmed);
        if (leadOffset < 0 || trimmed.isEmpty()) return;

        Matcher m = TRAILING_TITLE_ROMAN.matcher(trimmed);
        if (!m.find()) return;

        int rs = m.start("ROMAN");
        int re = m.end("ROMAN");
        if (rs <= 0) return;

        String before = trimmed.substring(0, rs).trim();
        int lastSpace = before.lastIndexOf(' ');
        String prevWord = (lastSpace >= 0 ? before.substring(lastSpace + 1) : before)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z]", "");
        if (prevWord.isEmpty() || EXCLUDED_BEFORE_SINGLE_ROMAN.contains(prevWord)) {
            return;
        }

        int absStart = leadOffset + rs;
        int absEnd = leadOffset + re;
        if (!isInsideProtectedConstruct(text, absStart, absEnd)) {
            out.add(new Span(absStart, absEnd));
        }
    }

    private static boolean isInsideProtectedConstruct(String text, int start, int end) {
        Matcher m = SKIP_AND_MULTI_ROMAN.matcher(text);
        while (m.find()) {
            if (m.group("SKIP") != null && start < m.end() && end > m.start()) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsRomanCandidate(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == 'I' || c == 'V' || c == 'X' || c == 'L') {
                return true;
            }
        }
        return false;
    }

    private record Span(int start, int end) {}
}