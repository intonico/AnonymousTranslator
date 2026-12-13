package org.intonico.anonymoustranslator.client;

import com.google.common.collect.MapMaker;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.GlossaryManager;
import org.intonico.anonymoustranslator.TranslationManager;

public final class TextLayout {
    public static final int DEFAULT_TOOLTIP_MAX_WIDTH = 200;

    private static final Pattern ATOMIC_UNIT_OR_COMBO = Pattern.compile(
            "[+-]?(?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d+)?\\s?(?:[kMGT]?(?:FE|RF|EU|AE|mB|CF|IF|SU|kJ|MJ|GJ|kW|MW|GW|HU|KU|LU|J|B)(?:/[tsp])?|[uµ]I/t|TPS|FPS|MSPT|RPM|DPS|HPS|XP|HP|MP|LV|Lv|blocks?/s|m/s|km/h|ticks?|ms|s|m|h|x|%)"
                    + "|\\b(?:[kMGT]?(?:FE|RF|SU|mB|B)/[tsp]|EU/[tp]|AE/t|CF/t|IF/t|[uµ]I/t)\\b"
                    + "|[A-Za-z0-9_]+(?:[+/\\-][A-Za-z0-9_]+)+"
    );

    private record ThaiWrapKey(List<ComponentTranslator.StyledSpan> spans, int maxWidth, boolean forceUnicode) {}

    private static final ThreadLocal<BreakIterator> THAI_BREAK_ITERATOR =
            ThreadLocal.withInitial(() -> BreakIterator.getWordInstance(new Locale("th", "TH")));

    private static final Map<ThaiWrapKey, List<Component>> THAI_WRAP_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(512, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<ThaiWrapKey, List<Component>> eldest) {
                    return size() > 1024;
                }
            }
    );

    private static final ConcurrentMap<Component, Boolean> PRESERVED_COMPONENTS =
            new MapMaker().weakKeys().makeMap();
    private static final ConcurrentMap<FormattedCharSequence, Boolean> PRESERVED_SEQUENCES =
            new MapMaker().weakKeys().makeMap();

    private TextLayout() {}

    public static int tooltipMaxWidth() {
        return AnonymousTranslatorConfig.clampTooltipMaxWidth(AnonymousTranslatorConfig.get().tooltipMaxWidth);
    }

    public static void clearWrapCache() {
        THAI_WRAP_CACHE.clear();
    }

    public static MutableComponent preservedLiteral(String text) {
        MutableComponent comp = Component.literal(text == null ? "" : text);
        markPreserved(comp);
        return comp;
    }

    public static Component markPreserved(Component component) {
        if (component != null) {
            PRESERVED_COMPONENTS.put(component, Boolean.TRUE);
        }
        return component;
    }

    public static boolean isPreserved(Component component) {
        return component != null && PRESERVED_COMPONENTS.containsKey(component);
    }

    public static FormattedCharSequence markPreserved(FormattedCharSequence seq) {
        if (seq != null) {
            PRESERVED_SEQUENCES.put(seq, Boolean.TRUE);
        }
        return seq;
    }

    public static boolean isPreserved(FormattedCharSequence seq) {
        return seq != null && PRESERVED_SEQUENCES.containsKey(seq);
    }

    public static List<Component> translateAndWrapTooltip(List<Component> lines) {
        if (lines == null || lines.isEmpty()) {
            return lines;
        }
        List<Component> translated = new ArrayList<>(lines.size());
        boolean changed = false;
        for (Component line : lines) {
            if (line == null) {
                continue;
            }
            if (isPreserved(line)) {
                translated.add(line);
                continue;
            }
            List<Component> single = TranslationManager.translateTexts(List.of(line));
            Component result = single.isEmpty() ? line : single.get(0);
            if (result != line) {
                changed = true;
            }
            translated.add(result);
        }
        return wrapTexts(changed ? translated : lines, tooltipMaxWidth());
    }

    public static List<? extends FormattedText> translateAndWrapFormatted(List<? extends FormattedText> lines) {
        if (lines == null || lines.isEmpty()) {
            return lines;
        }
        List<Component> asComponents = new ArrayList<>(lines.size());
        for (FormattedText ft : lines) {
            if (ft instanceof Component comp) {
                asComponents.add(comp);
            } else if (ft != null) {
                asComponents.add(Component.literal(ft.getString()));
            }
        }
        return translateAndWrapTooltip(asComponents);
    }

    public static List<FormattedCharSequence> translateAndWrapOrdered(List<? extends FormattedCharSequence> lines) {
        if (lines == null || lines.isEmpty()) {
            return (lines == null) ? List.of() : List.copyOf(lines);
        }
        List<Component> asText = new ArrayList<>(lines.size());
        for (FormattedCharSequence line : lines) {
            boolean preserved = isPreserved(line);
            Component comp = orderedToText(line, Style.EMPTY, preserved);
            if (preserved) {
                markPreserved(comp);
            }
            asText.add(comp);
        }
        List<Component> wrapped = translateAndWrapTooltip(asText);
        List<FormattedCharSequence> out = new ArrayList<>(wrapped.size());
        for (Component line : wrapped) {
            FormattedCharSequence seq = line.getVisualOrderText();
            if (isPreserved(line)) {
                markPreserved(seq);
            }
            out.add(seq);
        }
        return out;
    }

    public static List<FormattedText> splitFormattedTextThai(FormattedText text, Style baseStyle, int maxWidth) {
        Minecraft mc = Minecraft.getInstance();
        if (text == null || maxWidth <= 8 || mc == null || mc.font == null || !mc.isSameThread()) {
            return null;
        }
        TranslationManager.pushSkipLiterals();
        String plain;
        try {
            plain = text.getString();
        } finally {
            TranslationManager.popSkipLiterals();
        }
        if (!containsThai(plain)) {
            return null;
        }

        Style safeBase = (baseStyle == null) ? Style.EMPTY : baseStyle;
        Component asComp;
        if (text instanceof Component c && Style.EMPTY.equals(safeBase)) {
            asComp = c;
        } else {
            List<ComponentTranslator.StyledSpan> spans = extractSpansWithBase(text, safeBase);
            if (spans.isEmpty()) {
                asComp = Component.literal(plain).setStyle(safeBase);
            } else if (spans.size() == 1) {
                asComp = Component.literal(spans.get(0).text()).setStyle(spans.get(0).style());
            } else {
                MutableComponent root = Component.empty();
                for (ComponentTranslator.StyledSpan span : spans) {
                    root.append(Component.literal(span.text()).setStyle(span.style()));
                }
                asComp = root;
            }
            if (text instanceof Component c && isPreserved(c)) {
                markPreserved(asComp);
            }
        }

        List<Component> wrapped = wrapTexts(List.of(asComp), maxWidth);
        return new ArrayList<>(wrapped);
    }

    private static List<ComponentTranslator.StyledSpan> extractSpansWithBase(FormattedText text, Style baseStyle) {
        if (Style.EMPTY.equals(baseStyle)) {
            return ComponentTranslator.extractIndexedSpans(text);
        }
        List<ComponentTranslator.StyledSpan> spans = new ArrayList<>();
        int[] offset = { 0 };
        TranslationManager.pushSkipLiterals();
        try {
            text.visit((style, chunk) -> {
                if (chunk != null && !chunk.isEmpty()) {
                    Style safeStyle = (style == null) ? baseStyle : style;
                    if (!spans.isEmpty()) {
                        int lastIdx = spans.size() - 1;
                        ComponentTranslator.StyledSpan prev = spans.get(lastIdx);
                        if (prev.style().equals(safeStyle)) {
                            String merged = prev.text() + chunk;
                            spans.set(lastIdx, new ComponentTranslator.StyledSpan(prev.start(), prev.start() + merged.length(), safeStyle, merged));
                            offset[0] += chunk.length();
                            return Optional.empty();
                        }
                    }
                    int start = offset[0];
                    spans.add(new ComponentTranslator.StyledSpan(start, start + chunk.length(), safeStyle, chunk));
                    offset[0] += chunk.length();
                }
                return Optional.empty();
            }, baseStyle);
        } finally {
            TranslationManager.popSkipLiterals();
        }
        return spans;
    }

    public static List<FormattedCharSequence> splitComponentThai(FormattedText text, Font font, int maxWidth) {
        Minecraft mc = Minecraft.getInstance();
        if (text == null || font == null || maxWidth <= 8 || mc == null || !mc.isSameThread()) {
            return null;
        }
        TranslationManager.pushSkipLiterals();
        String plain;
        try {
            plain = text.getString();
        } finally {
            TranslationManager.popSkipLiterals();
        }
        if (!containsThai(plain)) {
            return null;
        }

        Component asComp;
        if (text instanceof Component c) {
            asComp = c;
        } else {
            List<ComponentTranslator.StyledSpan> spans = ComponentTranslator.extractIndexedSpans(text);
            if (spans.isEmpty()) {
                asComp = Component.literal(plain);
            } else if (spans.size() == 1) {
                asComp = Component.literal(spans.get(0).text()).setStyle(spans.get(0).style());
            } else {
                MutableComponent root = Component.empty();
                for (ComponentTranslator.StyledSpan span : spans) {
                    root.append(Component.literal(span.text()).setStyle(span.style()));
                }
                asComp = root;
            }
        }

        boolean preserved = isPreserved(asComp);
        List<Component> wrapped = wrapTexts(List.of(asComp), maxWidth);
        List<FormattedCharSequence> out = new ArrayList<>(wrapped.size());
        for (Component line : wrapped) {
            FormattedCharSequence seq = line.getVisualOrderText();
            if (preserved || isPreserved(line)) {
                markPreserved(seq);
            }
            out.add(seq);
        }
        return out;
    }

    public static List<Component> wrapTexts(List<Component> lines, int maxWidth) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null || !client.isSameThread() || maxWidth <= 8 || lines == null || lines.isEmpty()) {
            return lines;
        }
        Font font = client.font;
        TranslationManager.pushSkipLiterals();
        try {
            List<Component> out = new ArrayList<>(lines.size());
            boolean changed = false;
            for (Component line : lines) {
                if (line == null) {
                    continue;
                }
                String plain = line.getString();
                boolean hasNewline = plain.indexOf('\n') >= 0;
                if (!hasNewline && font.width(line) <= maxWidth) {
                    out.add(line);
                    continue;
                }
                changed = true;
                boolean preserved = isPreserved(line);

                if (containsThai(plain)) {
                    List<Component> wrappedThai = wrapThaiComponent(line, font, maxWidth);
                    boolean markFrag = preserved || wrappedThai.size() > 1;
                    for (Component part : wrappedThai) {
                        if (markFrag) {
                            markPreserved(part);
                        }
                        out.add(part);
                    }
                } else {
                    List<FormattedCharSequence> split = font.split(line, maxWidth);
                    boolean markFrag = preserved || split.size() > 1;
                    for (FormattedCharSequence ordered : split) {
                        Component part = orderedToText(ordered, line.getStyle(), markFrag);
                        if (markFrag) {
                            markPreserved(part);
                        }
                        out.add(part);
                    }
                }
            }
            return changed ? out : lines;
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    public static String wrapToWidth(String text, int maxWidth) {
        if (text == null || text.isEmpty() || maxWidth < 16) {
            return text;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null || !client.isSameThread()) {
            return text;
        }
        Font font = client.font;
        TranslationManager.pushSkipLiterals();
        try {
            if (text.indexOf('\n') >= 0) {
                String[] parts = text.split("\n", -1);
                StringBuilder stringBuilder = new StringBuilder(text.length() + 8);
                for (int j = 0; j < parts.length; j++) {
                    if (j > 0) {
                        stringBuilder.append('\n');
                    }
                    stringBuilder.append(wrapToWidth(parts[j], maxWidth));
                }
                return stringBuilder.toString();
            }

            if (font.width(text) <= maxWidth) {
                return text;
            }

            if (containsThai(text)) {
                return wrapThaiString(text, font, maxWidth);
            }

            List<FormattedCharSequence> lines = font.split(Component.literal(text), maxWidth);
            StringBuilder out = new StringBuilder(text.length() + 8);
            for (int i = 0; i < lines.size(); i++) {
                if (i > 0) {
                    out.append('\n');
                }
                out.append(orderedToString(lines.get(i)));
            }
            return out.toString();
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    public static boolean containsThai(String text) {
        if (text == null) return false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u0E00' && c <= '\u0E7F') {
                return true;
            }
        }
        return false;
    }

    private static boolean isForceUnicode() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.options != null && Boolean.TRUE.equals(mc.options.forceUnicodeFont().get());
    }

    private static List<Component> wrapThaiComponent(Component line, Font font, int maxWidth) {
        List<ComponentTranslator.StyledSpan> spans = ComponentTranslator.extractIndexedSpans(line);
        if (spans.isEmpty()) {
            return List.of(line);
        }

        StringBuilder fullBuilder = new StringBuilder();
        for (ComponentTranslator.StyledSpan s : spans) {
            fullBuilder.append(s.text());
        }
        String text = fullBuilder.toString();
        if (text.isEmpty()) {
            return List.of(line);
        }

        if (text.indexOf('\n') >= 0) {
            List<Component> out = new ArrayList<>();
            int pos = 0;
            while (pos <= text.length()) {
                int nl = text.indexOf('\n', pos);
                int end = (nl >= 0) ? nl : text.length();
                Component subLine = buildStyledSlice(spans, pos, end);
                if (font.width(subLine) <= maxWidth) {
                    out.add(subLine);
                } else {
                    out.addAll(wrapThaiSingleLine(subLine, font, maxWidth));
                }
                if (nl < 0) break;
                pos = nl + 1;
            }
            return out;
        }

        return wrapThaiSingleLine(line, font, maxWidth);
    }

    private static List<Component> wrapThaiSingleLine(Component line, Font font, int maxWidth) {
        List<ComponentTranslator.StyledSpan> spans = ComponentTranslator.extractIndexedSpans(line);
        if (spans.isEmpty()) {
            return List.of(line);
        }

        ThaiWrapKey cacheKey = new ThaiWrapKey(List.copyOf(spans), maxWidth, isForceUnicode());
        List<Component> cached = THAI_WRAP_CACHE.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        StringBuilder fullBuilder = new StringBuilder();
        for (ComponentTranslator.StyledSpan s : spans) {
            fullBuilder.append(s.text());
        }
        String text = fullBuilder.toString();
        if (text.isEmpty()) {
            return List.of(line);
        }

        List<int[]> atomicRanges = collectAtomicWrapRanges(text);
        BreakIterator boundary = THAI_BREAK_ITERATOR.get();
        boundary.setText(text);

        List<Component> result = new ArrayList<>();
        int lineStart = 0;
        int lineEnd = 0;

        int start = boundary.first();
        while (start != BreakIterator.DONE) {
            int rawEnd = boundary.next();
            if (rawEnd == BreakIterator.DONE) break;
            int end = adjustSafeBoundary(boundary, text, start, rawEnd, atomicRanges);

            Component candidate = buildStyledSlice(spans, lineStart, end);
            if (font.width(candidate) > maxWidth) {
                if (lineEnd > lineStart) {
                    result.add(buildStyledSlice(spans, lineStart, lineEnd));
                    int nextStart = start;
                    while (nextStart < end && text.charAt(nextStart) == ' ') {
                        nextStart++;
                    }
                    if (nextStart >= end) {
                        lineStart = end;
                        lineEnd = end;
                    } else {
                        Component nextCandidate = buildStyledSlice(spans, nextStart, end);
                        if (font.width(nextCandidate) > maxWidth) {
                            splitOversizedSlice(spans, text, nextStart, end, font, maxWidth, result);
                            lineStart = end;
                            lineEnd = end;
                        } else {
                            lineStart = nextStart;
                            lineEnd = end;
                        }
                    }
                } else {
                    splitOversizedSlice(spans, text, lineStart, end, font, maxWidth, result);
                    lineStart = end;
                    lineEnd = end;
                }
            } else {
                lineEnd = end;
            }
            start = end;
        }

        if (lineEnd > lineStart) {
            result.add(buildStyledSlice(spans, lineStart, lineEnd));
        }

        List<Component> finalResult = result.isEmpty() ? List.of(line) : List.copyOf(result);
        THAI_WRAP_CACHE.put(cacheKey, finalResult);
        return finalResult;
    }

    private static List<int[]> collectAtomicWrapRanges(String text) {
        List<int[]> raw = new ArrayList<>(GlossaryManager.findThaiAtomicRanges(text));
        Matcher m = ATOMIC_UNIT_OR_COMBO.matcher(text);
        while (m.find()) {
            raw.add(new int[]{m.start(), m.end()});
        }
        if (raw.size() <= 1) {
            return raw;
        }
        raw.sort(Comparator.comparingInt((int[] a) -> a[0]).thenComparingInt(a -> a[1]));
        List<int[]> merged = new ArrayList<>(raw.size());
        int[] cur = raw.get(0);
        for (int i = 1; i < raw.size(); i++) {
            int[] next = raw.get(i);
            if (next[0] < cur[1]) {
                cur[1] = Math.max(cur[1], next[1]);
            } else {
                merged.add(cur);
                cur = next;
            }
        }
        merged.add(cur);
        return merged;
    }

    private static int adjustSafeBoundary(
            BreakIterator boundary, String text, int tokenStart, int currentEnd, List<int[]> atomicRanges
    ) {
        int end = currentEnd;
        while (end < text.length()) {
            int codeStart = findBrokenFormatCodeStart(text, end);
            if (codeStart >= 0) {
                int codeEnd = codeStart + formatCodeLength(text, codeStart);
                while (end < codeEnd) {
                    int next = boundary.next();
                    if (next == BreakIterator.DONE) {
                        return text.length();
                    }
                    end = next;
                }
                continue;
            }

            int atomicEnd = findEnclosingAtomicEnd(atomicRanges, end);
            if (atomicEnd > end) {
                while (end < atomicEnd) {
                    int next = boundary.next();
                    if (next == BreakIterator.DONE) {
                        return text.length();
                    }
                    end = next;
                }
                continue;
            }

            if (isOnlyFormattingOrOpeners(text, tokenStart, end)) {
                int next = boundary.next();
                if (next == BreakIterator.DONE) {
                    return end;
                }
                end = next;
                continue;
            }

            if (isClosingPunctuationChar(text.charAt(end)) && !isWhitespaceRange(text, tokenStart, end)) {
                int next = boundary.next();
                if (next == BreakIterator.DONE) {
                    return text.length();
                }
                end = next;
                continue;
            }

            break;
        }
        return end;
    }

    private static int findEnclosingAtomicEnd(List<int[]> ranges, int pos) {
        for (int[] range : ranges) {
            if (range[0] >= pos) break;
            if (range[1] > pos) {
                return range[1];
            }
        }
        return -1;
    }

    private static boolean isWhitespaceRange(String text, int start, int end) {
        for (int i = start; i < end; i++) {
            if (!Character.isWhitespace(text.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isClosingPunctuationChar(char c) {
        return c == ')' || c == ']' || c == '}' || c == '»'
                || c == '”' || c == '’'
                || c == ',' || c == '.' || c == ';' || c == ':'
                || c == '!' || c == '?' || c == '…' || c == '%'
                || c == 'ๆ' || c == 'ฯ';
    }

    private static boolean isOpeningBracketChar(char c) {
        return c == '(' || c == '[' || c == '{' || c == '«' || c == '“' || c == '‘';
    }

    private static int findBrokenFormatCodeStart(String text, int boundaryPos) {
        int lookback = Math.max(0, boundaryPos - 13);
        for (int i = lookback; i < boundaryPos; i++) {
            if (text.charAt(i) == '§' && i + 1 < text.length()) {
                int len = formatCodeLength(text, i);
                if (i + len > boundaryPos) {
                    return i;
                }
                i += len - 1;
            }
        }
        return -1;
    }

    private static int formatCodeLength(String text, int index) {
        if (index + 1 >= text.length() || text.charAt(index) != '§') {
            return 1;
        }
        char code = text.charAt(index + 1);
        if ((code == 'x' || code == 'X') && index + 13 < text.length()) {
            boolean hex = true;
            for (int k = 2; k <= 12; k += 2) {
                if (text.charAt(index + k) != '§' || Character.digit(text.charAt(index + k + 1), 16) < 0) {
                    hex = false;
                    break;
                }
            }
            if (hex) {
                return 14;
            }
        }
        return 2;
    }

    private static boolean isOnlyFormattingOrOpeners(String text, int start, int end) {
        int i = start;
        boolean sawGlue = false;
        while (i < end) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                int len = formatCodeLength(text, i);
                if (i + len <= end) {
                    sawGlue = true;
                    i += len;
                    continue;
                }
            }
            if (isOpeningBracketChar(c)) {
                sawGlue = true;
                i++;
                continue;
            }
            return false;
        }
        return sawGlue;
    }

    private static void splitOversizedSlice(
            List<ComponentTranslator.StyledSpan> spans,
            String fullText,
            int sliceStart,
            int sliceEnd,
            Font font,
            int maxWidth,
            List<Component> out
    ) {
        int curStart = sliceStart;
        int curEnd = sliceStart;
        int i = sliceStart;
        while (i < sliceEnd) {
            int nextI = nextGraphemeEnd(fullText, i, sliceEnd);
            Component candidate = buildStyledSlice(spans, curStart, nextI);
            if (font.width(candidate) > maxWidth && curEnd > curStart) {
                out.add(buildStyledSlice(spans, curStart, curEnd));
                curStart = i;
                curEnd = nextI;
            } else {
                curEnd = nextI;
            }
            i = nextI;
        }
        if (curEnd > curStart) {
            out.add(buildStyledSlice(spans, curStart, curEnd));
        }
    }

    private static int nextGraphemeEnd(String text, int start, int limit) {
        int i = start;
        while (i < limit && text.charAt(i) == '§' && i + 1 < limit) {
            int len = formatCodeLength(text, i);
            if (i + len <= limit) {
                i += len;
            } else {
                break;
            }
        }
        if (i >= limit) {
            return limit;
        }
        i += Character.charCount(text.codePointAt(i));
        while (i < limit) {
            int cp = text.codePointAt(i);
            int type = Character.getType(cp);
            if (cp == 0x0E33
                    || type == Character.NON_SPACING_MARK
                    || type == Character.COMBINING_SPACING_MARK
                    || type == Character.ENCLOSING_MARK) {
                i += Character.charCount(cp);
            } else {
                break;
            }
        }
        return i;
    }

    private static Component buildStyledSlice(List<ComponentTranslator.StyledSpan> spans, int sliceStart, int sliceEnd) {
        if (sliceEnd <= sliceStart) {
            return Component.empty();
        }
        MutableComponent root = null;
        Component single = null;

        for (ComponentTranslator.StyledSpan span : spans) {
            if (span.end() <= sliceStart) continue;
            if (span.start() >= sliceEnd) break;

            int localStart = Math.max(0, sliceStart - span.start());
            int localEnd = Math.min(span.text().length(), sliceEnd - span.start());
            if (localEnd <= localStart) continue;

            String part = span.text().substring(localStart, localEnd);
            if (localStart > 0 && span.text().indexOf('§') >= 0) {
                String activePrefix = extractActiveLegacyPrefix(span.text(), localStart);
                if (!activePrefix.isEmpty()) {
                    part = activePrefix + part;
                }
            }
            MutableComponent comp = Component.literal(part).setStyle(span.style());

            if (single == null && root == null) {
                single = comp;
            } else {
                if (root == null) {
                    root = Component.empty().append(single);
                    single = null;
                }
                root.append(comp);
            }
        }

        if (root != null) return root;
        return (single != null) ? single : Component.empty();
    }

    private static String extractActiveLegacyPrefix(String text, int upTo) {
        String activeColor = "";
        StringBuilder formats = new StringBuilder();
        int i = 0;
        while (i < upTo && i + 1 < text.length()) {
            if (text.charAt(i) == '§') {
                int len = formatCodeLength(text, i);
                if (i + len <= upTo) {
                    String code = text.substring(i, i + len);
                    if (len == 14) {
                        activeColor = code;
                        formats.setLength(0);
                    } else {
                        char ch = Character.toLowerCase(text.charAt(i + 1));
                        if (ch == 'r') {
                            activeColor = "";
                            formats.setLength(0);
                        } else if ((ch >= '0' && ch <= '9') || (ch >= 'a' && ch <= 'f')) {
                            activeColor = code;
                            formats.setLength(0);
                        } else if (ch >= 'k' && ch <= 'o') {
                            if (formats.indexOf(code) < 0) {
                                formats.append(code);
                            }
                        }
                    }
                    i += len;
                    continue;
                }
            }
            i++;
        }
        return activeColor + formats;
    }

    private static String wrapThaiString(String text, Font font, int maxWidth) {
        List<int[]> atomicRanges = collectAtomicWrapRanges(text);
        BreakIterator boundary = THAI_BREAK_ITERATOR.get();
        boundary.setText(text);

        StringBuilder result = new StringBuilder();
        StringBuilder currentLine = new StringBuilder();
        String pendingPrefix = "";

        int start = boundary.first();
        while (start != BreakIterator.DONE) {
            int rawEnd = boundary.next();
            if (rawEnd == BreakIterator.DONE) break;
            int end = adjustSafeBoundary(boundary, text, start, rawEnd, atomicRanges);

            String word = text.substring(start, end);
            String candidate = currentLine.toString() + word;

            if (font.width(candidate) > maxWidth && currentLine.length() > 0) {
                if (result.length() > 0) {
                    result.append('\n');
                }
                result.append(currentLine);
                pendingPrefix = extractActiveLegacyPrefix(currentLine.toString(), currentLine.length());
                currentLine.setLength(0);
                word = stripLeadingSpaces(word);
                if (word.isEmpty()) {
                    start = end;
                    continue;
                }
            }

            if (currentLine.length() == 0) {
                String piece = (!pendingPrefix.isEmpty() && !word.startsWith("§"))
                        ? (pendingPrefix + word)
                        : word;
                pendingPrefix = "";

                if (font.width(piece) > maxWidth) {
                    appendOversizedStringPiece(piece, font, maxWidth, result, currentLine);
                } else {
                    currentLine.append(piece);
                }
            } else {
                currentLine.append(word);
            }
            start = end;
        }

        if (currentLine.length() > 0 && (hasVisibleContent(currentLine.toString()) || result.length() == 0)) {
            if (result.length() > 0) {
                result.append('\n');
            }
            result.append(currentLine);
        }

        return result.toString();
    }

    private static void appendOversizedStringPiece(
            String piece, Font font, int maxWidth, StringBuilder result, StringBuilder currentLine
    ) {
        String chunkPrefix = "";
        int gStart = 0;
        int gEnd = 0;
        int pos = 0;
        while (pos < piece.length()) {
            int nextPos = nextGraphemeEnd(piece, pos, piece.length());
            String candidateChunk = chunkPrefix + piece.substring(gStart, nextPos);
            if (font.width(candidateChunk) > maxWidth && gEnd > gStart) {
                String flushed = chunkPrefix + piece.substring(gStart, gEnd);
                if (hasVisibleContent(flushed)) {
                    if (result.length() > 0) {
                        result.append('\n');
                    }
                    result.append(flushed);
                }
                chunkPrefix = extractActiveLegacyPrefix(flushed, flushed.length());
                gStart = pos;
                gEnd = nextPos;
            } else {
                gEnd = nextPos;
            }
            pos = nextPos;
        }
        if (gEnd > gStart) {
            String tail = piece.substring(gStart, gEnd);
            if (!chunkPrefix.isEmpty() && !tail.startsWith("§")) {
                currentLine.append(chunkPrefix);
            }
            currentLine.append(tail);
        }
    }

    private static String stripLeadingSpaces(String s) {
        int i = 0;
        while (i < s.length() && s.charAt(i) == ' ') {
            i++;
        }
        return (i == 0) ? s : s.substring(i);
    }

    private static boolean hasVisibleContent(String s) {
        if (s == null || s.isEmpty()) return false;
        int len = s.length();
        for (int i = 0; i < len; ) {
            char c = s.charAt(i);
            if (c == '§' && i + 1 < len) {
                i += formatCodeLength(s, i);
                continue;
            }
            if (!Character.isWhitespace(c)) {
                return true;
            }
            i++;
        }
        return false;
    }

    public static int measure(String text) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null || !client.isSameThread() || text == null) {
            return (text == null) ? 0 : (text.length() * 6);
        }
        TranslationManager.pushSkipLiterals();
        try {
            return client.font.width(text);
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    public static Component orderedToText(FormattedCharSequence ordered, Style fallback) {
        return orderedToText(ordered, fallback, false);
    }

    public static Component orderedToText(FormattedCharSequence ordered, Style fallback, boolean preserve) {
        if (ordered == null) {
            return Component.empty();
        }
        Style safeFallback = (fallback == null) ? Style.EMPTY : fallback;
        StringBuilder currentBuf = new StringBuilder();
        Style[] currentStyle = { null };
        List<Component> parts = new ArrayList<>();

        ordered.accept((index, style, codePoint) -> {
            Style nextStyle = (style == null) ? safeFallback : style;
            if (currentStyle[0] == null) {
                currentStyle[0] = nextStyle;
            } else if (!currentStyle[0].equals(nextStyle)) {
                if (currentBuf.length() > 0) {
                    MutableComponent seg = preserve
                            ? preservedLiteral(currentBuf.toString())
                            : Component.literal(currentBuf.toString());
                    parts.add(seg.setStyle(currentStyle[0]));
                    currentBuf.setLength(0);
                }
                currentStyle[0] = nextStyle;
            }
            currentBuf.appendCodePoint(codePoint);
            return true;
        });

        if (currentBuf.length() > 0) {
            MutableComponent seg = preserve
                    ? preservedLiteral(currentBuf.toString())
                    : Component.literal(currentBuf.toString());
            parts.add(seg.setStyle(currentStyle[0] != null ? currentStyle[0] : safeFallback));
        }

        if (parts.isEmpty()) return Component.empty();
        if (parts.size() == 1) return parts.get(0);

        MutableComponent root = Component.empty();
        for (Component part : parts) {
            root.append(part);
        }
        if (preserve) {
            markPreserved(root);
        }
        return root;
    }

    private static String orderedToString(FormattedCharSequence ordered) {
        StringBuilder builder = new StringBuilder();
        ordered.accept((index, style, codePoint) -> {
            builder.appendCodePoint(codePoint);
            return true;
        });
        return builder.toString();
    }
}