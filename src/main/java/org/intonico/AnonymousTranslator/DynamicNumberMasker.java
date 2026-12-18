package org.intonico.anonymoustranslator;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DynamicNumberMasker {

    private static final Pattern TOKENIZER = Pattern.compile(
            "(?<SKIP>"
                    + "§x(?:§[0-9a-fA-F]){6}|§[0-9a-fk-orxKORX]"
                    + "|&x(?:&[0-9a-fA-F]){6}|&#[0-9a-fA-F]{6}|&[0-9a-fk-orxKORX]"
                    + "|%%|(?<!\\d)%(?:\\d+\\$)?[-#+0,(]*\\d*(?:\\.\\d+)?[bBhHsScCdoxXeEfgGaA]"
                    + "|\\{\\{[^}]+\\}\\}|\\$\\([^)]*\\)|\\{[^{}]+\\}"
                    + "|[a-z][a-z0-9_.-]*:[a-z_][a-z0-9_./-]*"
                    + "|\\b0[xX][0-9a-fA-F]+\\b"
                    + "|\\bv?\\d+(?:\\.\\d+){2,}[a-zA-Z0-9_-]*\\b"
                    + "|\\b\\d+(?:st|nd|rd|th)\\b"
                    + "|(?<=\\d)[xX×](?=\\d)"
                    + "|[A-Za-z_][A-Za-z0-9_]*"
                    + ")"
                    + "|(?<NUM>(?<!\\.)(?:\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?))"
    );

    private static final Pattern NUMBER_TOKEN = Pattern.compile("\\{\\{\\s*N\\s*(\\d+)\\s*\\}\\}");

    private DynamicNumberMasker() {}

    public static Result mask(String text) {
        if (text == null || text.isEmpty()) {
            return new Result(text, List.of(), List.of());
        }

        String afterNum = text;
        List<String> numbers = List.of();

        if (containsDigit(text)) {
            Matcher matcher = TOKENIZER.matcher(text);
            StringBuilder out = new StringBuilder(text.length() + 16);
            List<String> foundNums = new ArrayList<>();
            int lastEnd = 0;

            while (matcher.find()) {
                String num = matcher.group("NUM");
                if (num != null) {
                    out.append(text, lastEnd, matcher.start());
                    out.append("{{N").append(foundNums.size()).append("}}");
                    foundNums.add(num);
                    lastEnd = matcher.end();
                }
            }

            if (!foundNums.isEmpty()) {
                out.append(text, lastEnd, text.length());
                afterNum = out.toString();
                numbers = foundNums;
            }
        }

        RomanNumeralMasker.Result romanRes = RomanNumeralMasker.mask(afterNum);
        return new Result(romanRes.template(), numbers, romanRes.numerals());
    }

    public static String unmask(String template, List<String> numbers) {
        return unmask(template, numbers, List.of());
    }

    public static String unmask(String template, Result maskedResult) {
        if (maskedResult == null) {
            return template;
        }
        return unmask(template, maskedResult.numbers(), maskedResult.romans());
    }

    public static String unmask(String template, List<String> numbers, List<String> romans) {
        if (template == null) {
            return null;
        }
        String result = normalizeTokens(template);
        if (numbers != null && !numbers.isEmpty()) {
            for (int i = 0; i < numbers.size(); i++) {
                result = result.replace("{{N" + i + "}}", numbers.get(i));
            }
        }
        if (romans != null && !romans.isEmpty()) {
            result = RomanNumeralMasker.unmask(result, romans);
        }
        return result;
    }

    public static String normalizeTokens(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String normNums = NUMBER_TOKEN.matcher(text).replaceAll("{{N$1}}");
        return RomanNumeralMasker.normalizeTokens(normNums);
    }

    public static boolean preservesAllTokens(String originalTemplate, String translatedTemplate) {
        if (originalTemplate == null) {
            return true;
        }
        if (originalTemplate.contains("{{N")) {
            if (translatedTemplate == null) {
                return false;
            }
            String normalizedTranslated = normalizeTokens(translatedTemplate);
            Matcher matcher = NUMBER_TOKEN.matcher(originalTemplate);
            while (matcher.find()) {
                String expected = "{{N" + matcher.group(1) + "}}";
                if (!normalizedTranslated.contains(expected)) {
                    return false;
                }
            }
        }
        return RomanNumeralMasker.preservesAllTokens(originalTemplate, translatedTemplate);
    }

    private static boolean containsDigit(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') {
                return true;
            }
        }
        return false;
    }

    public record Result(String template, List<String> numbers, List<String> romans) {
        public Result(String template, List<String> numbers) {
            this(template, numbers, List.of());
        }

        public boolean hasNumbers() {
            return (numbers != null && !numbers.isEmpty()) || (romans != null && !romans.isEmpty());
        }
    }
}