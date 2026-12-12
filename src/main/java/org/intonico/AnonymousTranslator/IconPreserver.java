package org.intonico.anonymoustranslator;

import java.util.ArrayList;
import java.util.List;

public final class IconPreserver {

    private IconPreserver() {}

    public static boolean isPuaGlyph(int codePoint) {
        return (codePoint >= 0xE000 && codePoint <= 0xF8FF)
                || (codePoint >= 0xF0000 && codePoint <= 0xFFFFD)
                || (codePoint >= 0x100000 && codePoint <= 0x10FFFD);
    }

    public static boolean isIconGlyph(int codePoint) {
        if (isPuaGlyph(codePoint)) {
            return true;
        }
        if (AnonymousTranslatorConfig.get().autoDetectSourceLanguage || TranslationManager.isTargetCjk()) {
            return false;
        }
        return (codePoint >= 0xF900 && codePoint <= 0xFAFF)
                || (codePoint >= 0x4E00 && codePoint <= 0x9FFF)
                || (codePoint >= 0x3400 && codePoint <= 0x4DBF)
                || (codePoint >= 0x2E80 && codePoint <= 0x2EFF)
                || (codePoint >= 0x3200 && codePoint <= 0x32FF)
                || (codePoint >= 0x3300 && codePoint <= 0x33FF)
                || (codePoint >= 0xFE30 && codePoint <= 0xFE4F);
    }

    public static boolean containsIconGlyphs(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (isIconGlyph(cp)) {
                return true;
            }
            i += Character.charCount(cp);
        }
        return false;
    }

    public static int countIconGlyphs(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (isIconGlyph(cp)) {
                count++;
            }
            i += Character.charCount(cp);
        }
        return count;
    }

    public static String restoreMissingPuaIcons(String original, String edited) {
        if (original == null || original.isEmpty() || edited == null) {
            return edited;
        }
        StringBuilder missing = new StringBuilder();
        for (int i = 0; i < original.length(); ) {
            int cp = original.codePointAt(i);
            int n = Character.charCount(cp);
            if (isPuaGlyph(cp)) {
                String glyph = new String(Character.toChars(cp));
                if (!edited.contains(glyph)) {
                    missing.append(glyph);
                }
            }
            i += n;
        }
        return (missing.length() > 0) ? missing + " " + edited : edited;
    }

    public static String restore(String original, String translated) {
        if (original == null || translated == null || original.equals(translated)) {
            return translated;
        }
        int[] icons = extractIcons(original);
        if (icons.length == 0) {
            return translated;
        }

        StringBuilder out = new StringBuilder(translated.length());
        int iconAt = 0;
        for (int i = 0; i < translated.length(); ) {
            int cp = translated.codePointAt(i);
            int n = Character.charCount(cp);
            if (isIconGlyph(cp)) {
                if (iconAt < icons.length) {
                    out.appendCodePoint(icons[iconAt++]);
                }
                i += n;
                continue;
            }
            out.appendCodePoint(cp);
            i += n;
        }

        String result = out.toString();
        if (iconAt < icons.length) {
            result = restoreMissingEdgeIcons(original, result);
        }
        return result;
    }

    private static int[] extractIcons(String text) {
        List<Integer> icons = new ArrayList<>();
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (isIconGlyph(cp)) {
                icons.add(cp);
            }
            i += Character.charCount(cp);
        }
        int[] result = new int[icons.size()];
        for (int j = 0; j < icons.size(); j++) {
            result[j] = icons.get(j);
        }
        return result;
    }

    private static String restoreMissingEdgeIcons(String original, String translated) {
        StringBuilder leading = new StringBuilder();
        boolean leadingSpace = false;
        int i = 0;
        while (i < original.length()) {
            int cp = original.codePointAt(i);
            int n = Character.charCount(cp);
            if (isIconGlyph(cp)) {
                leading.appendCodePoint(cp);
            } else if (Character.isWhitespace(cp)) {
                if (leading.length() > 0) {
                    leadingSpace = true;
                    break;
                }
            } else {
                break;
            }
            i += n;
        }

        StringBuilder trailing = new StringBuilder();
        boolean trailingSpace = false;
        int j = original.length();
        while (j > i) {
            int cp = original.codePointBefore(j);
            int n = Character.charCount(cp);
            if (isIconGlyph(cp)) {
                trailing.insert(0, new String(Character.toChars(cp)));
            } else if (Character.isWhitespace(cp)) {
                if (trailing.length() > 0) {
                    trailingSpace = true;
                    break;
                }
            } else {
                break;
            }
            j -= n;
        }

        boolean needLead = leading.length() > 0 && !translated.contains(leading.toString());
        boolean needTrail = trailing.length() > 0 && !translated.contains(trailing.toString());
        if (!needLead && !needTrail) {
            return translated;
        }

        StringBuilder rebuilt = new StringBuilder(translated.length() + leading.length() + trailing.length() + 2);
        if (needLead) {
            rebuilt.append(leading);
            if (leadingSpace && !translated.isEmpty() && !Character.isWhitespace(translated.charAt(0))) {
                rebuilt.append(' ');
            }
        }
        rebuilt.append(translated);
        if (needTrail) {
            if (trailingSpace && rebuilt.length() > 0 && !Character.isWhitespace(rebuilt.charAt(rebuilt.length() - 1))) {
                rebuilt.append(' ');
            }
            rebuilt.append(trailing);
        }
        return rebuilt.toString();
    }
}