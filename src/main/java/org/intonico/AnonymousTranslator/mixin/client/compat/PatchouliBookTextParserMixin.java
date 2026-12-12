// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/PatchouliBookTextParserMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.ComponentTranslator;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = {"vazkii.patchouli.client.book.text.BookTextParser"}, remap = false)
public class PatchouliBookTextParserMixin {

    @Unique
    private static final int ANONYMOUSTRANSLATOR_DEFAULT_WIDTH = 116;

    @Unique
    private static final Pattern ANONYMOUSTRANSLATOR_PATCHOULI_MACRO = Pattern.compile("\\$\\([^)]*\\)");

    @Unique
    private static volatile boolean anonymoustranslator$widthLookedUp = false;

    @Unique
    private static volatile Field anonymoustranslator$widthField = null;

    @ModifyVariable(
            method = "parse(Lnet/minecraft/network/chat/Component;)Ljava/util/List;",
            at = @At("HEAD"),
            argsOnly = true,
            remap = false,
            require = 0
    )
    private Component anonymoustranslator$parse(Component text) {
        if (text == null
                || !TranslationManager.shouldTranslateLiterals()
                || ComponentTranslator.isProtectedOrExcluded(text)) {
            return text;
        }

        boolean hasTranslatable = anonymoustranslator$containsKnownTranslatable(text);

        String original;
        TranslationManager.pushSkipLiterals();
        try {
            original = text.getString();
        } finally {
            TranslationManager.popSkipLiterals();
        }
        if (original.isEmpty()) {
            return text;
        }

        String target;
        boolean changed = false;

        if (hasTranslatable || TranslationManager.isAlreadyInTargetScript(original)) {
            target = original;
        } else {
            String prepared = TranslationManager.prepareBookText(original);
            String translated = TranslationManager.lookupLiteral(prepared, true);
            target = (translated != null && !translated.isBlank()) ? translated : prepared;
            changed = !target.equals(original) && !target.equals(prepared);
        }

        if (TextLayout.containsThai(target)) {
            int maxWidth = anonymoustranslator$resolvePageWidth();
            String wrapped = anonymoustranslator$wrapThaiForBook(target, maxWidth);
            if (changed || !wrapped.equals(target)) {
                return Component.literal(wrapped).setStyle(TranslationManager.readableStyle(text.getStyle(), wrapped));
            }
        } else if (changed) {
            String forBook = target.replace("$(br2)", "$(br)$(br)")
                    .replace("$(p)", "$(br)$(br)")
                    .replace("\n", "$(br)");
            return Component.literal(forBook).setStyle(TranslationManager.readableStyle(text.getStyle(), forBook));
        }
        return text;
    }

    @Unique
    private static boolean anonymoustranslator$containsKnownTranslatable(Component comp) {
        if (comp == null) {
            return false;
        }
        if (comp.getContents() instanceof TranslatableContents tc) {
            if (TranslationManager.isKeyExcluded(tc.getKey()) || TranslationManager.isKeyKnownTranslatable(tc.getKey())) {
                return true;
            }
        }
        for (Component sib : comp.getSiblings()) {
            if (anonymoustranslator$containsKnownTranslatable(sib)) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private int anonymoustranslator$resolvePageWidth() {
        if (!anonymoustranslator$widthLookedUp) {
            synchronized (PatchouliBookTextParserMixin.class) {
                if (!anonymoustranslator$widthLookedUp) {
                    for (String name : new String[]{"width", "pageWidth"}) {
                        try {
                            Field f = getClass().getDeclaredField(name);
                            if (f.getType() == int.class) {
                                f.setAccessible(true);
                                anonymoustranslator$widthField = f;
                                break;
                            }
                        } catch (NoSuchFieldException ignored) {}
                    }
                    anonymoustranslator$widthLookedUp = true;
                }
            }
        }
        Field f = anonymoustranslator$widthField;
        if (f != null) {
            try {
                int w = f.getInt(this);
                if (w >= 48 && w <= 300) {
                    return w;
                }
            } catch (Exception ignored) {}
        }
        return ANONYMOUSTRANSLATOR_DEFAULT_WIDTH;
    }

    @Unique
    private static String anonymoustranslator$wrapThaiForBook(String text, int maxWidth) {
        String normalized = text.replace("$(br2)", "\n\n")
                .replace("$(p)", "\n\n")
                .replace("$(br)", "\n");

        String[] paragraphs = normalized.split("\n", -1);
        StringBuilder sb = new StringBuilder(normalized.length() + 16);

        for (int i = 0; i < paragraphs.length; i++) {
            String p = paragraphs[i];
            if (!p.isEmpty()) {
                if (TextLayout.containsThai(p)) {
                    int effWidth = (p.contains("$(k:") || p.contains("$(playername)"))
                            ? Math.max(64, maxWidth - 28)
                            : maxWidth;
                    sb.append(anonymoustranslator$wrapParagraphPreservingMacros(p, effWidth));
                } else {
                    sb.append(p);
                }
            }
            if (i < paragraphs.length - 1) {
                sb.append("$(br)");
            }
        }

        return sb.toString();
    }

    @Unique
    private static String anonymoustranslator$wrapParagraphPreservingMacros(String paragraph, int maxWidth) {
        if (!paragraph.contains("$(")) {
            return TextLayout.wrapToWidth(paragraph, maxWidth).replace("\n", "$(br)");
        }

        List<Integer> macroPositions = new ArrayList<>();
        List<String> macroRaws = new ArrayList<>();
        List<Boolean> macroClosings = new ArrayList<>();

        StringBuilder visibleBuilder = new StringBuilder(paragraph.length());
        Matcher matcher = ANONYMOUSTRANSLATOR_PATCHOULI_MACRO.matcher(paragraph);
        int lastEnd = 0;
        while (matcher.find()) {
            visibleBuilder.append(paragraph, lastEnd, matcher.start());
            String raw = matcher.group();
            boolean closing = "$()".equals(raw) || "$(0)".equals(raw) || raw.startsWith("$(/");
            macroPositions.add(visibleBuilder.length());
            macroRaws.add(raw);
            macroClosings.add(closing);
            lastEnd = matcher.end();
        }
        visibleBuilder.append(paragraph, lastEnd, paragraph.length());

        String visible = visibleBuilder.toString();
        if (visible.isEmpty()) {
            return paragraph;
        }

        String wrapped = TextLayout.wrapToWidth(visible, maxWidth);
        if (wrapped.indexOf('\n') < 0) {
            return paragraph;
        }

        StringBuilder out = new StringBuilder(paragraph.length() + 16);
        int macroCount = macroPositions.size();
        int mIdx = 0;
        int vIdx = 0;
        int wIdx = 0;

        while (wIdx < wrapped.length()) {
            char wc = wrapped.charAt(wIdx);
            if (wc == '\n') {
                while (mIdx < macroCount && macroPositions.get(mIdx) <= vIdx && Boolean.TRUE.equals(macroClosings.get(mIdx))) {
                    out.append(macroRaws.get(mIdx++));
                }
                out.append("$(br)");
                wIdx++;
                while (vIdx < visible.length() && visible.charAt(vIdx) == ' '
                        && (wIdx >= wrapped.length() || wrapped.charAt(wIdx) != ' ')) {
                    vIdx++;
                }
                int synthLen = anonymoustranslator$detectSyntheticPrefixLen(wrapped, wIdx, visible, vIdx);
                if (synthLen > 0) {
                    out.append(wrapped, wIdx, wIdx + synthLen);
                    wIdx += synthLen;
                }
            } else {
                while (mIdx < macroCount && macroPositions.get(mIdx) <= vIdx) {
                    out.append(macroRaws.get(mIdx++));
                }
                out.append(wc);
                wIdx++;
                if (vIdx < visible.length()) {
                    vIdx++;
                }
            }
        }

        while (mIdx < macroCount) {
            out.append(macroRaws.get(mIdx++));
        }
        return out.toString();
    }

    @Unique
    private static int anonymoustranslator$detectSyntheticPrefixLen(String wrapped, int wIdx, String visible, int vIdx) {
        int lineEnd = wrapped.indexOf('\n', wIdx);
        if (lineEnd < 0) {
            lineEnd = wrapped.length();
        }
        int scan = wIdx;
        while (scan < lineEnd) {
            int remLen = lineEnd - scan;
            if (vIdx + remLen <= visible.length() && wrapped.regionMatches(scan, visible, vIdx, remLen)) {
                return scan - wIdx;
            }
            if (wrapped.charAt(scan) == '§' && scan + 1 < lineEnd) {
                int codeLen = anonymoustranslator$legacyCodeLen(wrapped, scan);
                if (scan + codeLen <= lineEnd) {
                    scan += codeLen;
                    continue;
                }
            }
            break;
        }
        return 0;
    }

    @Unique
    private static int anonymoustranslator$legacyCodeLen(String text, int index) {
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
}