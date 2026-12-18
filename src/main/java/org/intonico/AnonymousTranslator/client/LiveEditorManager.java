package org.intonico.anonymoustranslator.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.DynamicNumberMasker;
import org.intonico.anonymoustranslator.TranslationContext;
import org.intonico.anonymoustranslator.TranslationManager;

public final class LiveEditorManager {

    private static final Pattern MC_FORMAT_TOKEN = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");
    private static final Pattern STRIP_CODES = Pattern.compile("§x(?:§[0-9a-fA-F]){6}|§[0-9a-fk-orxKORX]");

    public record EditableLine(
            String label,
            String cacheKey,
            String altCacheKey,
            String context,
            String originalText,
            String currentTranslation
    ) {
        public EditableLine(String label, String cacheKey, String context, String originalText, String currentTranslation) {
            this(label, cacheKey, null, context, originalText, currentTranslation);
        }
    }

    private static volatile List<EditableLine> lastLines = List.of();
    private static volatile String lastOriginal = "";
    private static volatile String lastTranslated = "";
    private static volatile String lastFingerprint = "";
    private static volatile String lastItemFirstRaw = "";
    private static volatile long lastItemCaptureMs = 0L;
    private static volatile long lastCaptureUpdateMs = 0L;

    private LiveEditorManager() {}

    public static void captureItemTooltip(ItemStack stack, List<Component> originalLines) {
        if (originalLines == null || originalLines.isEmpty()) return;
        long now = System.currentTimeMillis();
        String firstRaw = safePlainString(originalLines.get(0));
        lastItemFirstRaw = firstRaw;
        lastItemCaptureMs = now;
        lastCaptureUpdateMs = now;

        String fingerprint = "ITEM|" + firstRaw + "|" + originalLines.size() + "|" + TranslationManager.layoutGeneration();
        if (fingerprint.equals(lastFingerprint) && !lastLines.isEmpty()) {
            return;
        }
        lastFingerprint = fingerprint;
        setHovered(buildEditableLines(stack, originalLines));
    }

    public static void captureGeneralTooltip(List<Component> rawLines) {
        if (rawLines == null || rawLines.isEmpty()) return;
        long now = System.currentTimeMillis();

        if ((now - lastItemCaptureMs) < 250L && isSameAsLastItemTooltip(rawLines)) {
            lastCaptureUpdateMs = now;
            return;
        }

        List<Component> filtered = new ArrayList<>(rawLines.size());
        TranslationManager.pushSkipLiterals();
        try {
            for (Component comp : rawLines) {
                if (comp == null || TextLayout.isPreserved(comp)) continue;
                String raw = comp.getString();
                if (raw == null || raw.isBlank()) continue;
                if (raw.contains("AnonymousTranslator Inspector")) continue;
                filtered.add(comp);
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }
        if (filtered.isEmpty()) {
            return;
        }

        String firstRaw = safePlainString(filtered.get(0));
        lastCaptureUpdateMs = now;
        String fingerprint = "GEN|" + firstRaw + "|" + filtered.size() + "|" + TranslationManager.layoutGeneration();
        if (fingerprint.equals(lastFingerprint) && !lastLines.isEmpty()) {
            return;
        }
        lastFingerprint = fingerprint;

        List<EditableLine> out = new ArrayList<>(filtered.size());
        int idx = 1;
        TranslationManager.pushSkipLiterals();
        try {
            for (Component comp : filtered) {
                String raw = comp.getString();
                if (raw == null || raw.isBlank()) continue;
                EditableLine entry = buildLineEntry("ข้อความ #" + (idx++), comp, raw);
                if (entry != null) {
                    out.add(entry);
                }
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }
        if (!out.isEmpty()) {
            setHovered(out);
        }
    }

    public static void captureGeneralOrderedTooltip(List<? extends FormattedCharSequence> rawLines) {
        if (rawLines == null || rawLines.isEmpty()) return;
        List<Component> asComp = new ArrayList<>(rawLines.size());
        for (FormattedCharSequence seq : rawLines) {
            if (seq != null && !TextLayout.isPreserved(seq)) {
                asComp.add(TextLayout.orderedToText(seq, Style.EMPTY));
            }
        }
        if (!asComp.isEmpty()) {
            captureGeneralTooltip(asComp);
        }
    }

    private static boolean isSameAsLastItemTooltip(List<Component> rawLines) {
        if (rawLines == null || rawLines.isEmpty()) {
            return false;
        }
        String firstRaw = safePlainString(rawLines.get(0));
        String cleanFirst = normalizeCompare(firstRaw);
        if (cleanFirst.isEmpty()) {
            return false;
        }

        String normLastFirst = normalizeCompare(lastItemFirstRaw);
        if (!normLastFirst.isEmpty() && cleanFirst.equals(normLastFirst)) {
            return true;
        }

        List<EditableLine> current = lastLines;
        if (current != null && !current.isEmpty()) {
            EditableLine head = current.get(0);
            String headOrig = normalizeCompare(head.originalText());
            String headTrans = normalizeCompare(head.currentTranslation());
            if ((!headOrig.isEmpty() && cleanFirst.equals(headOrig))
                    || (!headTrans.isEmpty() && cleanFirst.equals(headTrans))) {
                return true;
            }

            if (rawLines.size() >= 2) {
                StringBuilder joined = new StringBuilder();
                int limit = Math.min(rawLines.size(), 4);
                for (int i = 0; i < limit; i++) {
                    String s = normalizeCompare(safePlainString(rawLines.get(i))).replace(" ", "");
                    if (!s.isEmpty()) joined.append(s);
                }
                String compactJoined = joined.toString();
                String compactOrig = headOrig.replace(" ", "");
                String compactTrans = headTrans.replace(" ", "");
                if ((!compactTrans.isEmpty() && compactTrans.length() >= 4 && compactJoined.startsWith(compactTrans))
                        || (!compactOrig.isEmpty() && compactOrig.length() >= 4 && compactJoined.startsWith(compactOrig))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String normalizeCompare(String s) {
        if (s == null || s.isEmpty()) return "";
        String stripped = ComponentTranslator.stripSpanTags(s);
        stripped = STRIP_CODES.matcher(stripped).replaceAll("");
        return stripped.replaceAll("\\s+", " ").trim();
    }

    public static List<EditableLine> buildEditableLines(ItemStack stack, List<Component> originalLines) {
        if (originalLines == null || originalLines.isEmpty()) {
            return List.of();
        }

        List<EditableLine> out = new ArrayList<>();
        TranslationManager.pushSkipLiterals();
        try {
            Component titleComp = originalLines.get(0);
            if (titleComp != null) {
                String rawTitle = titleComp.getString();
                String englishTitle = BilingualSearchManager.resolveEnglishItemName(stack, rawTitle);
                String titleKey = resolveTitleKey(stack, rawTitle);
                String origDisplay = (englishTitle != null && !englishTitle.isBlank()) ? englishTitle : titleKey;

                String altTitleKey = resolveMultiSpanAltKey(titleComp);
                String currentTrans = lookupCurrentTranslation(titleKey, altTitleKey, rawTitle);

                if (!origDisplay.isBlank()) {
                    out.add(new EditableLine(
                            "ชื่อไอเทม",
                            titleKey,
                            altTitleKey,
                            TranslationContext.describe(titleKey, origDisplay),
                            origDisplay,
                            currentTrans
                    ));
                }
            }

            int descIdx = 1;
            for (int i = 1; i < originalLines.size(); i++) {
                Component comp = originalLines.get(i);
                if (comp == null || TextLayout.isPreserved(comp)) continue;

                String raw = comp.getString();
                if (raw == null || raw.isBlank()) continue;

                EditableLine entry = buildLineEntry("คำอธิบาย #" + (descIdx++), comp, raw);
                if (entry != null) {
                    out.add(entry);
                }
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }

        return out;
    }

    private static EditableLine buildLineEntry(String label, Component comp, String raw) {
        String lineKey = null;
        String altKey = null;
        String origText = resolveEnglishText(comp, raw);

        TranslatableContents tc = extractSingleTranslatable(comp);
        if (tc != null) {
            String key = tc.getKey();
            String en = TranslationManager.getEnglishTranslation(key);
            boolean isRealKey = (en != null && !en.isBlank())
                    || TranslationManager.hasCached(key)
                    || TranslationManager.isKeyFormat(key);
            if (isRealKey) {
                lineKey = key;
                if (en != null && !en.isBlank()) {
                    origText = en;
                }
            }
        }

        if (lineKey == null) {
            String trimmedOrig = origText.trim();
            if (AnonymousTranslatorConfig.get().maskDynamicNumbers) {
                DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(trimmedOrig);
                lineKey = masked.hasNumbers() ? masked.template() : trimmedOrig;
            } else {
                lineKey = trimmedOrig;
            }
            origText = lineKey;
            altKey = resolveMultiSpanAltKey(comp);
        }

        String currentTrans = lookupCurrentTranslation(lineKey, altKey, raw);
        if (currentTrans.equals(raw) && !lineKey.equals(raw)) {
            String rev = TranslationManager.lookupEnglishForTranslated(raw);
            if (rev != null) {
                String resolvedKey = findCacheKeyForTranslated(raw);
                if (resolvedKey != null) {
                    lineKey = resolvedKey;
                    String enForKey = TranslationManager.getEnglishTranslation(resolvedKey);
                    origText = (enForKey != null && !enForKey.isBlank()) ? enForKey : rev;
                    String keyCached = lookupCachedDirectOrMasked(resolvedKey);
                    currentTrans = (keyCached != null && !keyCached.isBlank()) ? keyCached : raw;
                } else {
                    DynamicNumberMasker.Result maskedRev = DynamicNumberMasker.mask(rev);
                    if (maskedRev.hasNumbers()) {
                        lineKey = maskedRev.template();
                        origText = maskedRev.template();
                        String cachedTpl = lookupCachedDirectOrMasked(lineKey);
                        currentTrans = (cachedTpl != null && !cachedTpl.isBlank())
                                ? cachedTpl
                                : DynamicNumberMasker.mask(raw).template();
                    } else {
                        origText = rev;
                        lineKey = rev;
                        currentTrans = raw;
                    }
                }
            }
        }

        return new EditableLine(label, lineKey, altKey, TranslationContext.describe(lineKey, origText), origText, currentTrans);
    }

    private static TranslatableContents extractSingleTranslatable(Component comp) {
        if (comp == null) return null;
        if (comp.getContents() instanceof TranslatableContents tc) {
            return tc;
        }
        if (comp.getContents() instanceof LiteralContents lit && !lit.text().isBlank()) {
            return null;
        }
        TranslatableContents found = null;
        for (Component sib : comp.getSiblings()) {
            if (sib == null) continue;
            TranslatableContents sub = extractSingleTranslatable(sib);
            if (sub != null) {
                if (found != null) {
                    return null;
                }
                found = sub;
            } else if (!isEffectivelyEmpty(sib)) {
                return null;
            }
        }
        return found;
    }

    private static boolean isEffectivelyEmpty(Component comp) {
        if (comp == null) return true;
        if (comp.getContents() instanceof LiteralContents lit && !lit.text().isBlank()) {
            return false;
        }
        if (comp.getContents() instanceof TranslatableContents) {
            return false;
        }
        for (Component sib : comp.getSiblings()) {
            if (!isEffectivelyEmpty(sib)) {
                return false;
            }
        }
        return true;
    }

    private static String lookupCurrentTranslation(String primaryKey, String altKey, String fallbackRaw) {
        String manual = TranslationManager.getManualOverrideValue(primaryKey);
        if (manual != null && !manual.isBlank()) {
            return manual;
        }
        String cached = lookupCachedDirectOrMasked(primaryKey);
        if (cached != null && !cached.isBlank()) {
            return cached;
        }
        if (altKey != null) {
            String altCached = lookupCachedDirectOrMasked(altKey);
            if (altCached != null && !altCached.isBlank()) {
                return ComponentTranslator.stripSpanTags(altCached);
            }
        }
        String rawCached = lookupCachedDirectOrMasked(fallbackRaw);
        if (rawCached != null && !rawCached.isBlank()) {
            return ComponentTranslator.stripSpanTags(rawCached);
        }
        return fallbackRaw;
    }

    private static String lookupCachedDirectOrMasked(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String direct = TranslationManager.getCachedValue(key);
        if (direct != null && !direct.isBlank()) {
            return direct;
        }
        if (AnonymousTranslatorConfig.get().maskDynamicNumbers) {
            DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(key);
            if (masked.hasNumbers()) {
                String tplHit = TranslationManager.getCachedValue(masked.template());
                if (tplHit != null && !tplHit.isBlank()) {
                    return DynamicNumberMasker.unmask(tplHit, masked);
                }
            }
        }
        return null;
    }

    private static String resolveMultiSpanAltKey(Component comp) {
        List<String> taggedKeys = ComponentTranslator.extractTaggedKeys(comp);
        if (taggedKeys.isEmpty()) {
            return null;
        }
        for (String tk : taggedKeys) {
            if (TranslationManager.hasCached(tk)) {
                return tk;
            }
            if (AnonymousTranslatorConfig.get().maskDynamicNumbers) {
                DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(tk);
                if (masked.hasNumbers() && TranslationManager.hasCached(masked.template())) {
                    return masked.template();
                }
            }
        }
        String first = taggedKeys.get(0);
        if (AnonymousTranslatorConfig.get().maskDynamicNumbers) {
            DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(first);
            if (masked.hasNumbers()) {
                return masked.template();
            }
        }
        return first;
    }

    private static String resolveEnglishText(Component comp, String fallback) {
        if (comp == null) return fallback;
        StringBuilder sb = new StringBuilder();
        boolean anyResolved = appendEnglishComponent(comp, sb);
        return (anyResolved && sb.length() > 0) ? sb.toString() : fallback;
    }

    private static boolean appendEnglishComponent(Component comp, StringBuilder out) {
        if (comp == null) return false;
        boolean resolved = false;

        if (comp.getContents() instanceof TranslatableContents tc) {
            String pattern = TranslationManager.getEnglishTranslation(tc.getKey());
            if (pattern != null && !pattern.isBlank()) {
                Object[] args = tc.getArgs();
                if (args == null || args.length == 0) {
                    out.append(pattern);
                } else {
                    String[] resolvedArgs = new String[args.length];
                    for (int i = 0; i < args.length; i++) {
                        Object arg = args[i];
                        if (arg instanceof Component argComp) {
                            StringBuilder argSb = new StringBuilder();
                            appendEnglishComponent(argComp, argSb);
                            resolvedArgs[i] = argSb.toString();
                        } else {
                            resolvedArgs[i] = String.valueOf(arg);
                        }
                    }
                    out.append(formatTemplate(pattern, resolvedArgs));
                }
                resolved = true;
            } else {
                out.append(comp.getString());
            }
        } else if (comp.getContents() instanceof LiteralContents lit) {
            String raw = lit.text();
            String rev = TranslationManager.lookupEnglishForTranslated(raw);
            if (rev != null && !rev.isBlank()) {
                out.append(rev);
                resolved = true;
            } else {
                out.append(raw);
            }
        }

        for (Component sib : comp.getSiblings()) {
            resolved |= appendEnglishComponent(sib, out);
        }
        return resolved;
    }

    private static String formatTemplate(String pattern, String[] args) {
        if (pattern.indexOf('%') < 0) return pattern;
        Matcher m = MC_FORMAT_TOKEN.matcher(pattern);
        StringBuilder out = new StringBuilder(pattern.length() + 16);
        int lastEnd = 0;
        int nextIdx = 0;
        while (m.find()) {
            String type = m.group(2);
            if ("%".equals(type)) {
                out.append(pattern, lastEnd, m.start()).append('%');
                lastEnd = m.end();
                continue;
            }
            if (!"s".equalsIgnoreCase(type)) continue;
            int idx;
            String pos = m.group(1);
            if (pos != null) {
                try {
                    idx = Integer.parseInt(pos) - 1;
                } catch (NumberFormatException e) {
                    continue;
                }
            } else {
                idx = nextIdx++;
            }
            out.append(pattern, lastEnd, m.start());
            if (idx >= 0 && idx < args.length) {
                out.append(args[idx]);
            } else {
                out.append(m.group());
            }
            lastEnd = m.end();
        }
        out.append(pattern, lastEnd, pattern.length());
        return out.toString();
    }

    private static String findCacheKeyForTranslated(String translatedText) {
        if (translatedText == null || translatedText.isBlank()) {
            return null;
        }
        String maskedTemplate = null;
        DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(translatedText);
        if (masked.hasNumbers()) {
            maskedTemplate = masked.template();
        }

        String fallbackMatch = null;
        for (Map.Entry<String, String> entry : TranslationManager.getCacheSnapshot().entrySet()) {
            String val = entry.getValue();
            if (val == null) continue;
            if (val.equals(translatedText) || (maskedTemplate != null && val.equals(maskedTemplate))) {
                String k = entry.getKey();
                if (TranslationManager.getEnglishTranslation(k) != null || TranslationManager.isKeyFormat(k)) {
                    return k;
                }
                if (fallbackMatch == null) {
                    fallbackMatch = k;
                }
            }
        }
        return fallbackMatch;
    }

    private static String resolveTitleKey(ItemStack stack, String rawTitle) {
        if (stack != null && !stack.isEmpty() && !stack.hasCustomHoverName()) {
            Component hover = stack.getHoverName();
            TranslatableContents tc = extractSingleTranslatable(hover);
            if (tc != null && tc.getArgs().length == 0) {
                return tc.getKey();
            }
            if (TranslationManager.getEnglishTranslation(stack.getDescriptionId()) != null
                    || TranslationManager.hasCached(stack.getDescriptionId())) {
                return stack.getDescriptionId();
            }
        }
        DynamicNumberMasker.Result masked = DynamicNumberMasker.mask(rawTitle);
        return masked.hasNumbers() ? masked.template() : rawTitle.trim();
    }

    private static String safePlainString(Component comp) {
        if (comp == null) return "";
        TranslationManager.pushSkipLiterals();
        try {
            return comp.getString();
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    public static void setHovered(List<EditableLine> lines) {
        if (lines == null || lines.isEmpty()) return;
        lastLines = List.copyOf(lines);
        EditableLine first = lines.get(0);
        lastOriginal = first.originalText();
        lastTranslated = first.currentTranslation();
        lastCaptureUpdateMs = System.currentTimeMillis();
    }

    public static void setHovered(String original, String translated) {
        if (original != null && !original.isBlank()) {
            String orig = original.trim();
            String trans = (translated != null) ? translated.trim() : orig;
            lastOriginal = orig;
            lastTranslated = trans;
            lastLines = List.of(new EditableLine("ข้อความ", orig, null, TranslationContext.describe(null, orig), orig, trans));
            lastCaptureUpdateMs = System.currentTimeMillis();
        }
    }

    public static void invalidateFingerprint() {
        lastFingerprint = "";
    }

    public static List<EditableLine> getLines() {
        return lastLines;
    }

    public static String getLastOriginal() {
        return lastOriginal;
    }

    public static String getLastTranslated() {
        return lastTranslated;
    }

    public static boolean hasHoveredItem() {
        if (lastLines.isEmpty() && lastOriginal.isBlank()) {
            return false;
        }
        return (System.currentTimeMillis() - lastCaptureUpdateMs) <= 1500L;
    }

    public static boolean hasAnyCapturedItem() {
        return !lastLines.isEmpty() || !lastOriginal.isBlank();
    }
}