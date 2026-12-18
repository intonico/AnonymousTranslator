package org.intonico.anonymoustranslator.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import org.intonico.anonymoustranslator.TranslationManager;

public final class ComponentTranslator {

    private static final int MAX_TAGGED_SPANS = 16;
    private static final String TAG_PREFIX = "§x§4§1§5§4§0§";
    private static final String TAG_HEADER = "§x§4§1§5§4";
    private static final String LEGACY_TAG_HEADER = "§x§7§C§A§F";

    public record StyledSpan(int start, int end, Style style, String text) {}

    private record RawSpan(String text, Style style) {}

    private record MultiSpanCacheKey(List<RawSpan> spans, int generation) {}

    private static final Map<MultiSpanCacheKey, Component> MULTI_SPAN_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(512, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<MultiSpanCacheKey, Component> eldest) {
                    return size() > 1024;
                }
            }
    );

    private ComponentTranslator() {}

    public static void clearMultiSpanCache() {
        MULTI_SPAN_CACHE.clear();
    }

    public static boolean isProtectedOrExcluded(Component component) {
        if (component == null) {
            return false;
        }
        if (TextLayout.isPreserved(component) || TranslationManager.isModNameLine(component)) {
            return true;
        }
        if (component.getSiblings().isEmpty() && component.getContents() instanceof TranslatableContents tc) {
            if (tc.getArgs().length == 0 && TranslationManager.isKeyExcluded(tc.getKey())) {
                return true;
            }
        }
        if (hasCustomFontShallow(component)) {
            List<RawSpan> spans = extractRawSpans(component);
            if (!spans.isEmpty()) {
                boolean hasIcon = false;
                boolean hasWord = false;
                for (RawSpan span : spans) {
                    if (isIconSpan(span)) hasIcon = true;
                    else if (containsMultiLetterWord(span.text())) hasWord = true;
                }
                if (hasIcon && !hasWord) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasCustomFontShallow(Component component) {
        ResourceLocation rootFont = component.getStyle().getFont();
        if (rootFont != null && !Style.DEFAULT_FONT.equals(rootFont)) {
            return true;
        }
        for (Component sibling : component.getSiblings()) {
            ResourceLocation sibFont = sibling.getStyle().getFont();
            if (sibFont != null && !Style.DEFAULT_FONT.equals(sibFont)) {
                return true;
            }
        }
        return false;
    }

    public static Component translateComponent(Component component) {
        if (component == null
                || TextLayout.isPreserved(component)
                || TranslationManager.isModNameLine(component)
                || !TranslationManager.shouldTranslateLiterals()) {
            return component;
        }

        if (component.getContents() instanceof TranslatableContents tc && TranslationManager.isKeyManaged(tc.getKey())) {
            Component managed = translateManagedTranslatable(component, tc);
            if (managed != component) {
                TextLayout.markPreserved(managed);
            }
            return managed;
        }

        List<RawSpan> rawSpans = extractRawSpans(component);
        if (rawSpans.isEmpty()) {
            return component;
        }

        boolean hasAnyIconSpan = false;
        boolean hasTranslatableTextOutsideIcons = false;
        for (RawSpan span : rawSpans) {
            if (isIconSpan(span)) {
                hasAnyIconSpan = true;
            } else if (containsMultiLetterWord(span.text())) {
                hasTranslatableTextOutsideIcons = true;
            }
        }

        if (hasAnyIconSpan) {
            if (!hasTranslatableTextOutsideIcons) {
                return component;
            }
            return translatePreservingIconSpans(component, rawSpans);
        }

        return translateNormalSpans(component, rawSpans);
    }

    public static List<String> extractTaggedKeys(Component component) {
        if (component == null) {
            return List.of();
        }
        List<RawSpan> rawSpans = extractRawSpans(component);
        if (rawSpans.size() <= 1) {
            return List.of();
        }

        boolean hasIcon = false;
        for (RawSpan span : rawSpans) {
            if (isIconSpan(span)) {
                hasIcon = true;
                break;
            }
        }

        if (!hasIcon) {
            String key = buildTaggedKey(rawSpans);
            return (key != null) ? List.of(key) : List.of();
        }

        List<String> keys = new ArrayList<>();
        List<RawSpan> group = new ArrayList<>();
        for (RawSpan span : rawSpans) {
            if (isIconSpan(span)) {
                if (group.size() > 1) {
                    String key = buildTaggedKey(group);
                    if (key != null) keys.add(key);
                }
                group.clear();
            } else {
                group.add(span);
            }
        }
        if (group.size() > 1) {
            String key = buildTaggedKey(group);
            if (key != null) keys.add(key);
        }
        return keys;
    }

    public static String stripSpanTags(String text) {
        return cleanLeftoverTags(text);
    }

    private static String buildTaggedKey(List<RawSpan> spans) {
        if (spans == null || spans.size() <= 1 || spans.size() > MAX_TAGGED_SPANS) {
            return null;
        }
        String fullPlain = joinSpans(spans);
        if (fullPlain.contains(TAG_HEADER) || fullPlain.contains(LEGACY_TAG_HEADER)) {
            return null;
        }
        StringBuilder tagged = new StringBuilder(fullPlain.length() + spans.size() * 16);
        for (int i = 0; i < spans.size(); i++) {
            tagged.append(TAG_PREFIX).append(Character.toUpperCase(Character.forDigit(i, 16)));
            tagged.append(spans.get(i).text());
        }
        return tagged.toString();
    }

    private static Component translateManagedTranslatable(Component original, TranslatableContents tc) {
        Object[] args = tc.getArgs();
        List<Component> siblings = original.getSiblings();

        boolean changed = false;
        Object[] newArgs = (args == null || args.length == 0) ? args : new Object[args.length];
        boolean isChatType = tc.getKey().startsWith("chat.type.");

        if (args != null && args.length > 0) {
            for (int i = 0; i < args.length; i++) {
                Object arg = args[i];
                if (arg instanceof Component argComp) {
                    if (isChatType && i == 0 && args.length >= 2) {
                        newArgs[i] = argComp;
                    } else {
                        Component translatedArg = translateComponent(argComp);
                        if (translatedArg != argComp) {
                            changed = true;
                        }
                        newArgs[i] = translatedArg;
                    }
                } else {
                    newArgs[i] = arg;
                }
            }
        }

        List<Component> newSiblings = null;
        if (!siblings.isEmpty()) {
            newSiblings = new ArrayList<>(siblings.size());
            for (Component sib : siblings) {
                Component translatedSib = translateComponent(sib);
                if (translatedSib != sib) {
                    changed = true;
                }
                newSiblings.add(translatedSib);
            }
        }

        Style newStyle = original.getStyle();
        ResourceLocation origFont = newStyle.getFont();
        if (origFont != null && !Style.DEFAULT_FONT.equals(origFont) && !TranslationManager.isIconFont(origFont)) {
            String plain;
            TranslationManager.pushSkipLiterals();
            try {
                plain = original.getString();
            } finally {
                TranslationManager.popSkipLiterals();
            }
            Style readable = TranslationManager.readableStyle(newStyle, plain);
            if (!Objects.equals(readable, newStyle)) {
                newStyle = readable;
                changed = true;
            }
        }

        if (!changed) {
            return original;
        }

        MutableComponent rebuilt = MutableComponent.create(
                new TranslatableContents(tc.getKey(), tc.getFallback(), newArgs != null ? newArgs : new Object[0])
        ).setStyle(newStyle);

        if (newSiblings != null) {
            for (Component sib : newSiblings) {
                rebuilt.append(sib);
            }
        }
        return rebuilt;
    }

    private static Component translatePreservingIconSpans(Component originalComponent, List<RawSpan> rawSpans) {
        MultiSpanCacheKey cacheKey = new MultiSpanCacheKey(List.copyOf(rawSpans), TranslationManager.layoutGeneration());
        Component memoized = MULTI_SPAN_CACHE.get(cacheKey);
        if (memoized != null) {
            TextLayout.markPreserved(memoized);
            return memoized;
        }

        String fullPlain = joinSpans(rawSpans);
        String fullOverride = TranslationManager.getManualOverrideValue(fullPlain);
        if (fullOverride != null && !fullOverride.equals(fullPlain)) {
            Component overrideComp = rebuildIconOverride(rawSpans, fullOverride);
            if (overrideComp != null) {
                TextLayout.markPreserved(overrideComp);
                MULTI_SPAN_CACHE.put(cacheKey, overrideComp);
                return overrideComp;
            }
        }

        MutableComponent out = Component.empty();
        List<RawSpan> textGroup = new ArrayList<>();
        boolean anyChanged = false;

        for (RawSpan span : rawSpans) {
            if (isIconSpan(span)) {
                if (!textGroup.isEmpty()) {
                    anyChanged |= appendTranslatedGroup(out, textGroup);
                    textGroup.clear();
                }
                out.append(Component.literal(span.text()).setStyle(span.style()));
            } else {
                textGroup.add(span);
            }
        }
        if (!textGroup.isEmpty()) {
            anyChanged |= appendTranslatedGroup(out, textGroup);
        }

        if (!anyChanged) {
            return originalComponent;
        }
        TextLayout.markPreserved(out);
        MULTI_SPAN_CACHE.put(cacheKey, out);
        return out;
    }

    private static Component rebuildIconOverride(List<RawSpan> rawSpans, String overrideText) {
        Style firstTextStyle = Style.EMPTY;
        StringBuilder leadIcons = new StringBuilder();
        StringBuilder trailIcons = new StringBuilder();
        List<RawSpan> leadSpans = new ArrayList<>();
        List<RawSpan> trailSpans = new ArrayList<>();
        boolean seenText = false;

        for (RawSpan span : rawSpans) {
            if (isIconSpan(span)) {
                if (!seenText) {
                    leadSpans.add(span);
                    leadIcons.append(span.text());
                } else {
                    trailSpans.add(span);
                    trailIcons.append(span.text());
                }
            } else {
                if (!seenText) {
                    firstTextStyle = span.style();
                }
                seenText = true;
                trailSpans.clear();
                trailIcons.setLength(0);
            }
        }

        String body = stripPuaGlyphs(overrideText).trim();
        String leadNonPua = stripPuaGlyphs(leadIcons.toString()).trim();
        if (!leadNonPua.isEmpty() && body.startsWith(leadNonPua)) {
            body = body.substring(leadNonPua.length()).trim();
        }
        String trailNonPua = stripPuaGlyphs(trailIcons.toString()).trim();
        if (!trailNonPua.isEmpty() && body.endsWith(trailNonPua)) {
            body = body.substring(0, body.length() - trailNonPua.length()).trim();
        }
        if (body.isEmpty()) {
            return null;
        }

        MutableComponent out = Component.empty();
        for (RawSpan icon : leadSpans) {
            out.append(Component.literal(icon.text()).setStyle(icon.style()));
        }
        boolean leadEndsSpace = leadIcons.length() > 0 && Character.isWhitespace(leadIcons.charAt(leadIcons.length() - 1));
        boolean trailStartsSpace = trailIcons.length() > 0 && Character.isWhitespace(trailIcons.charAt(0));

        if (!leadSpans.isEmpty() && !leadEndsSpace && !body.startsWith(" ")) {
            body = " " + body;
        }
        if (!trailSpans.isEmpty() && !trailStartsSpace && !body.endsWith(" ")) {
            body = body + " ";
        }
        out.append(Component.literal(body).setStyle(TranslationManager.readableStyle(firstTextStyle, body)));
        for (RawSpan icon : trailSpans) {
            out.append(Component.literal(icon.text()).setStyle(icon.style()));
        }
        return out;
    }

    private static String stripPuaGlyphs(String text) {
        if (text == null || text.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (!((cp >= 0xE000 && cp <= 0xF8FF)
                    || (cp >= 0xF0000 && cp <= 0xFFFFD)
                    || (cp >= 0x100000 && cp <= 0x10FFFD))) {
                sb.appendCodePoint(cp);
            }
            i += Character.charCount(cp);
        }
        return sb.toString();
    }

    private static boolean appendTranslatedGroup(MutableComponent out, List<RawSpan> group) {
        if (group.size() == 1) {
            RawSpan only = group.get(0);
            String translated = TranslationManager.lookupLiteral(only.text(), true);
            if (translated != null && !translated.equals(only.text())) {
                out.append(Component.literal(translated).setStyle(TranslationManager.readableStyle(only.style(), translated)));
                return true;
            }
            out.append(Component.literal(only.text()).setStyle(only.style()));
            return false;
        }

        String groupPlain = joinSpans(group);
        String manual = TranslationManager.getManualOverrideValue(groupPlain);
        if (manual != null && !manual.equals(groupPlain)) {
            out.append(Component.literal(manual).setStyle(TranslationManager.readableStyle(group.get(0).style(), manual)));
            return true;
        }

        Component groupComp = translateMultiSpans(group);
        if (groupComp != null) {
            out.append(groupComp);
            return true;
        }
        for (RawSpan span : group) {
            out.append(Component.literal(span.text()).setStyle(span.style()));
        }
        return false;
    }

    private static Component translateNormalSpans(Component component, List<RawSpan> rawSpans) {
        if (rawSpans.size() == 1) {
            RawSpan only = rawSpans.get(0);
            String translated = TranslationManager.lookupLiteral(only.text(), true);
            if (translated == null || translated.equals(only.text())) {
                return component;
            }
            MutableComponent out = Component.literal(translated)
                    .setStyle(TranslationManager.readableStyle(only.style(), translated));
            TextLayout.markPreserved(out);
            return out;
        }

        MultiSpanCacheKey cacheKey = new MultiSpanCacheKey(List.copyOf(rawSpans), TranslationManager.layoutGeneration());
        Component memoized = MULTI_SPAN_CACHE.get(cacheKey);
        if (memoized != null) {
            TextLayout.markPreserved(memoized);
            return memoized;
        }

        String fullPlain = joinSpans(rawSpans);
        String manual = TranslationManager.getManualOverrideValue(fullPlain);
        if (manual != null && !manual.equals(fullPlain)) {
            MutableComponent out = Component.literal(manual)
                    .setStyle(TranslationManager.readableStyle(rawSpans.get(0).style(), manual));
            TextLayout.markPreserved(out);
            MULTI_SPAN_CACHE.put(cacheKey, out);
            return out;
        }

        Component translated = translateMultiSpans(rawSpans);
        if (translated != null) {
            TextLayout.markPreserved(translated);
            MULTI_SPAN_CACHE.put(cacheKey, translated);
            return translated;
        }
        return component;
    }

    private static Component translateMultiSpans(List<RawSpan> rawSpans) {
        String taggedStr = buildTaggedKey(rawSpans);
        if (taggedStr != null) {
            String translated = TranslationManager.lookupLiteral(taggedStr, true);
            if (translated != null && !translated.equals(taggedStr)) {
                Component rebuilt = rebuildFromTagged(translated, rawSpans);
                if (rebuilt != null) {
                    return rebuilt;
                }
            }
            return null;
        }

        boolean changed = false;
        MutableComponent out = Component.empty();
        for (RawSpan span : rawSpans) {
            String trans = TranslationManager.lookupLiteral(span.text(), true);
            if (trans != null && !trans.equals(span.text())) {
                changed = true;
                out.append(Component.literal(trans).setStyle(TranslationManager.readableStyle(span.style(), trans)));
            } else {
                out.append(Component.literal(span.text()).setStyle(span.style()));
            }
        }
        return changed ? out : null;
    }

    private static boolean isIconSpan(RawSpan span) {
        if (span == null || span.text().isEmpty()) {
            return false;
        }
        if (TranslationManager.containsIconGlyphs(span.text())) {
            return true;
        }
        ResourceLocation font = span.style().getFont();
        if (font == null || Style.DEFAULT_FONT.equals(font)) {
            return false;
        }
        if (TranslationManager.isIconFont(font)) {
            return true;
        }
        if (!"minecraft".equals(font.getNamespace())) {
            return !containsMultiLetterWord(span.text().trim());
        }
        return false;
    }

    private static boolean containsMultiLetterWord(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        int consecutiveLetters = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (Character.isLetter(cp) && !TranslationManager.containsIconGlyphs(new String(Character.toChars(cp)))) {
                consecutiveLetters++;
                if (consecutiveLetters >= 2) {
                    return true;
                }
            } else {
                consecutiveLetters = 0;
            }
            i += Character.charCount(cp);
        }
        return false;
    }

    public static List<StyledSpan> extractIndexedSpans(FormattedText text) {
        List<RawSpan> raw = extractRawSpans(text);
        if (raw.isEmpty()) {
            return List.of();
        }
        List<StyledSpan> out = new ArrayList<>(raw.size());
        int offset = 0;
        for (RawSpan r : raw) {
            int len = r.text().length();
            out.add(new StyledSpan(offset, offset + len, r.style(), r.text()));
            offset += len;
        }
        return out;
    }

    private static List<RawSpan> extractRawSpans(FormattedText text) {
        List<RawSpan> spans = new ArrayList<>();
        if (text == null) {
            return spans;
        }

        TranslationManager.pushSkipLiterals();
        try {
            text.visit((style, chunk) -> {
                if (chunk != null && !chunk.isEmpty()) {
                    Style safeStyle = (style == null) ? Style.EMPTY : style;
                    if (!spans.isEmpty()) {
                        int lastIdx = spans.size() - 1;
                        RawSpan prev = spans.get(lastIdx);
                        if (prev.style().equals(safeStyle)) {
                            spans.set(lastIdx, new RawSpan(prev.text() + chunk, safeStyle));
                            return Optional.empty();
                        }
                    }
                    spans.add(new RawSpan(chunk, safeStyle));
                }
                return Optional.empty();
            }, Style.EMPTY);
        } finally {
            TranslationManager.popSkipLiterals();
        }
        return spans;
    }

    private static Component rebuildFromTagged(String translated, List<RawSpan> spans) {
        int tagLen = TAG_PREFIX.length() + 1;
        int pos = 0;
        int currentSpanIdx = 0;
        boolean foundAnyTag = false;

        List<RawSpan> rebuilt = new ArrayList<>();

        while (pos < translated.length()) {
            int nextTag = translated.indexOf(TAG_PREFIX, pos);
            if (nextTag < 0) {
                String tail = cleanLeftoverTags(translated.substring(pos));
                if (!tail.isEmpty()) {
                    rebuilt.add(new RawSpan(tail, spans.get(currentSpanIdx).style()));
                }
                break;
            }

            if (nextTag > pos) {
                String before = cleanLeftoverTags(translated.substring(pos, nextTag));
                if (!before.isEmpty()) {
                    rebuilt.add(new RawSpan(before, spans.get(currentSpanIdx).style()));
                }
            }

            if (nextTag + tagLen <= translated.length()) {
                char hexChar = translated.charAt(nextTag + TAG_PREFIX.length());
                int parsedIdx = Character.digit(hexChar, 16);
                if (parsedIdx >= 0 && parsedIdx < spans.size()) {
                    currentSpanIdx = parsedIdx;
                    foundAnyTag = true;
                }
                pos = nextTag + tagLen;
            } else {
                pos = translated.length();
            }
        }

        if (!foundAnyTag || rebuilt.isEmpty()) {
            String fallback = cleanLeftoverTags(translated);
            if (fallback.isEmpty()) return null;
            Style base = spans.get(0).style();
            return Component.literal(fallback).setStyle(TranslationManager.readableStyle(base, fallback));
        }

        if (rebuilt.size() == 1) {
            RawSpan only = rebuilt.get(0);
            return Component.literal(only.text()).setStyle(TranslationManager.readableStyle(only.style(), only.text()));
        }

        MutableComponent root = Component.empty();
        for (RawSpan span : rebuilt) {
            root.append(Component.literal(span.text()).setStyle(TranslationManager.readableStyle(span.style(), span.text())));
        }
        return root;
    }

    private static String cleanLeftoverTags(String text) {
        if (text == null || (!text.contains(TAG_HEADER) && !text.contains(LEGACY_TAG_HEADER))) {
            return text;
        }
        return text.replaceAll("§x(?:§4§1§5§4|§7§C§A§F)§0§[0-9a-fA-F]?", "");
    }

    private static String joinSpans(List<RawSpan> spans) {
        StringBuilder sb = new StringBuilder();
        for (RawSpan s : spans) {
            sb.append(s.text());
        }
        return sb.toString();
    }
}