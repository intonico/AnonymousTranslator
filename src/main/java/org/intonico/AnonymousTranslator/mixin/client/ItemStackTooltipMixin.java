package org.intonico.anonymoustranslator.mixin.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.ForgePlatform;
import org.intonico.anonymoustranslator.ModFilterManager;
import org.intonico.anonymoustranslator.MultiplayerGuard;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorKeybinds;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.intonico.anonymoustranslator.client.ComponentTranslator;
import org.intonico.anonymoustranslator.client.LiveEditorManager;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public class ItemStackTooltipMixin {

    @Unique
    private static final Pattern ANONYMOUSTRANSLATOR_LIST_PREFIX = Pattern.compile("^\\d+[.)]\\s.*");

    @Unique
    private static final Pattern ANONYMOUSTRANSLATOR_UNIT_END = Pattern.compile(".*(?:%|RF/t|FE/t|EU/t|AE/t|mB/t|RF|FE|EU|AE|mB)$", Pattern.CASE_INSENSITIVE);

    @Unique
    private static final Set<String> ANONYMOUSTRANSLATOR_CONTINUATION_WORDS = Set.of(
            "and", "or", "but", "the", "a", "an", "to", "of", "for", "with", "in", "on",
            "at", "by", "from", "that", "which", "when", "while", "if", "then", "into",
            "onto", "upon", "as", "than", "can", "will", "may", "must", "should", "could",
            "would", "is", "are", "was", "were", "be", "been", "being", "your", "its", "their"
    );

    @Inject(
            method = "getTooltipLines(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/TooltipFlag;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true,
            require = 0
    )
    private void anonymoustranslator$tooltip(Player player, TooltipFlag flag, CallbackInfoReturnable<List<Component>> cir) {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        if (!cfg.enabled) {
            return;
        }

        List<Component> originalLines = cir.getReturnValue();
        if (originalLines == null || originalLines.isEmpty()) {
            return;
        }

        ItemStack self = (ItemStack) (Object) this;
        boolean indexing = BilingualSearchManager.isIndexing();

        if (ModFilterManager.isItemIgnored(self)) {
            if (!indexing) {
                List<Component> safeIgnored = new ArrayList<>(originalLines.size());
                for (Component line : originalLines) {
                    if (line == null) continue;
                    Component copy = line.copy();
                    TextLayout.markPreserved(copy);
                    safeIgnored.add(copy);
                }
                if (MultiplayerGuard.isInspectorEnabled()) {
                    safeIgnored = anonymoustranslator$appendInspectorLines(safeIgnored, self, originalLines.get(0));
                }
                cir.setReturnValue(safeIgnored);
            }
            return;
        }

        String originalTitle = anonymoustranslator$plainText(originalLines.get(0));
        String englishTitle = BilingualSearchManager.resolveEnglishItemName(self, originalTitle);

        if (indexing && !cfg.translateWhileIndexing) {
            if (!cfg.bilingualSearch) {
                return;
            }
            List<Component> indexed = new ArrayList<>(originalLines.size() + 2);
            indexed.addAll(originalLines);
            String thaiTitle = BilingualSearchManager.resolveThaiItemName(self, originalTitle);
            if (thaiTitle != null && !thaiTitle.isBlank() && !thaiTitle.equalsIgnoreCase(originalTitle)) {
                indexed.add(TextLayout.preservedLiteral(thaiTitle));
            }
            if (englishTitle != null && !englishTitle.isBlank()
                    && !englishTitle.equalsIgnoreCase(originalTitle)
                    && !englishTitle.equalsIgnoreCase(thaiTitle)) {
                indexed.add(TextLayout.preservedLiteral(englishTitle));
            }
            cir.setReturnValue(indexed);
            return;
        }

        boolean peeking = !indexing && AnonymousTranslatorKeybinds.isPeekActive();
        if (peeking) {
            LiveEditorManager.captureItemTooltip(self, originalLines);
            List<Component> peekLines = new ArrayList<>(originalLines.size());
            if (englishTitle != null && !englishTitle.isBlank() && !englishTitle.equals(originalTitle)) {
                peekLines.add(TextLayout.preservedLiteral(englishTitle).setStyle(originalLines.get(0).getStyle()));
            } else {
                Component titleCopy = originalLines.get(0).copy();
                TextLayout.markPreserved(titleCopy);
                peekLines.add(titleCopy);
            }
            for (int i = 1; i < originalLines.size(); i++) {
                Component line = originalLines.get(i);
                if (line == null) continue;
                Component copy = line.copy();
                TextLayout.markPreserved(copy);
                peekLines.add(copy);
            }
            if (MultiplayerGuard.isInspectorEnabled()) {
                peekLines = anonymoustranslator$appendInspectorLines(peekLines, self, originalLines.get(0));
            }
            cir.setReturnValue(peekLines);
            return;
        }

        boolean skipCustomTitle = self.hasCustomHoverName() && !cfg.translateCustomItemNames;

        List<Component> workingLines = (!indexing && cfg.mergeTooltipSentences && originalLines.size() > 2)
                ? anonymoustranslator$mergeSentenceLines(originalLines)
                : originalLines;

        if (!indexing) {
            LiveEditorManager.captureItemTooltip(self, workingLines);
        }

        List<Component> translatedLines = anonymoustranslator$translateLines(workingLines, skipCustomTitle);
        if (translatedLines == null || translatedLines.isEmpty()) {
            cir.setReturnValue(translatedLines);
            return;
        }

        String translatedTitle = anonymoustranslator$plainText(translatedLines.get(0));
        String subtitleEnglish = (englishTitle != null && !englishTitle.isBlank()) ? englishTitle : originalTitle;

        boolean differsFromTranslated = !skipCustomTitle
                && subtitleEnglish != null
                && !subtitleEnglish.isBlank()
                && !subtitleEnglish.equalsIgnoreCase(translatedTitle);

        boolean showBilingualSubtitle = !indexing && cfg.bilingualTooltip && differsFromTranslated;
        boolean appendSearchEnglish = indexing && cfg.bilingualSearch && differsFromTranslated;

        List<Component> combined = translatedLines;
        if (showBilingualSubtitle || appendSearchEnglish) {
            combined = new ArrayList<>(translatedLines.size() + 1);
            combined.add(translatedLines.get(0));
            combined.add(TextLayout.preservedLiteral(subtitleEnglish)
                    .withStyle(s -> s.withColor(ChatFormatting.DARK_GRAY).withItalic(false)));
            for (int i = 1; i < translatedLines.size(); i++) {
                combined.add(translatedLines.get(i));
            }
        }

        List<Component> finalLines = indexing ? combined : TextLayout.wrapTexts(combined, TextLayout.tooltipMaxWidth());
        if (!indexing && MultiplayerGuard.isInspectorEnabled()) {
            finalLines = anonymoustranslator$appendInspectorLines(finalLines, self, originalLines.get(0));
        }
        cir.setReturnValue(finalLines);
    }

    @Unique
    private static List<Component> anonymoustranslator$appendInspectorLines(List<Component> base, ItemStack stack, Component titleComp) {
        List<Component> out = new ArrayList<>(base.size() + 3);
        out.addAll(base);

        String modId = ForgePlatform.itemNamespace(stack);
        if (modId == null || modId.isBlank()) modId = "unknown";

        String titleKey = stack.getDescriptionId();
        if (!stack.hasCustomHoverName() && titleComp != null && titleComp.getContents() instanceof TranslatableContents tc) {
            titleKey = tc.getKey();
        } else if (stack.hasCustomHoverName()) {
            titleKey = anonymoustranslator$plainText(titleComp);
        }

        String status;
        if (ModFilterManager.isItemIgnored(stack) || TranslationManager.isKeyExcluded(titleKey)) {
            status = "§e[ถูกยกเว้น]";
        } else if (TranslationManager.hasCached(titleKey)) {
            String tier = TranslationManager.getSourceTier(titleKey);
            if (TranslationManager.SOURCE_MANUAL.equals(tier)) {
                status = "§d[แก้เอง]";
            } else if (TranslationManager.SOURCE_AI.equals(tier)) {
                status = "§a[AI]";
            } else {
                status = "§7[Google]";
            }
        } else {
            status = "§8[ยังไม่แปล/Literal]";
        }

        String shortKey = titleKey.length() > 36 ? titleKey.substring(0, 36) + "..." : titleKey;
        out.add(TextLayout.preservedLiteral("§8─── 🔍 AnonymousTranslator Inspector ───"));
        out.add(TextLayout.preservedLiteral("§7Mod: §b" + modId + " §8| §7สถานะ: " + status));
        out.add(TextLayout.preservedLiteral("§7Key: §f" + shortKey));
        return out;
    }

    @Unique
    private static List<Component> anonymoustranslator$mergeSentenceLines(List<Component> lines) {
        List<Component> merged = new ArrayList<>(lines.size());
        merged.add(lines.get(0));

        int i = 1;
        while (i < lines.size()) {
            Component cur = lines.get(i);
            if (cur == null) {
                i++;
                continue;
            }
            if (!anonymoustranslator$isMergeCandidate(cur)) {
                merged.add(cur);
                i++;
                continue;
            }

            MutableComponent acc = null;
            int j = i + 1;
            while (j < lines.size()) {
                Component base = (acc != null) ? acc : cur;
                Component next = lines.get(j);
                if (next == null || !anonymoustranslator$canMergeLines(base, next)) {
                    break;
                }
                if (acc == null) {
                    acc = cur.copy();
                }
                String baseRaw = anonymoustranslator$plainText(acc);
                String nextRaw = anonymoustranslator$plainText(next);
                if (!baseRaw.isEmpty() && !nextRaw.isEmpty()
                        && !Character.isWhitespace(baseRaw.charAt(baseRaw.length() - 1))
                        && !Character.isWhitespace(nextRaw.charAt(0))) {
                    acc.append(Component.literal(" ").setStyle(cur.getStyle()));
                }
                acc.append(next.copy());
                j++;
            }

            merged.add(acc != null ? acc : cur);
            i = j;
        }
        return (merged.size() == lines.size()) ? lines : merged;
    }

    @Unique
    private static boolean anonymoustranslator$isMergeCandidate(Component comp) {
        if (TextLayout.isPreserved(comp)
                || ComponentTranslator.isProtectedOrExcluded(comp)
                || TranslationManager.isModNameLine(comp)) {
            return false;
        }
        return anonymoustranslator$isPureLiteralTree(comp);
    }

    @Unique
    private static boolean anonymoustranslator$isPureLiteralTree(Component comp) {
        ComponentContents contents = comp.getContents();
        if (!(contents instanceof LiteralContents) && contents != ComponentContents.EMPTY) {
            return false;
        }
        for (Component sib : comp.getSiblings()) {
            if (sib != null && !anonymoustranslator$isPureLiteralTree(sib)) {
                return false;
            }
        }
        return true;
    }

    @Unique
    private static boolean anonymoustranslator$canMergeLines(Component upper, Component lower) {
        if (!anonymoustranslator$isMergeCandidate(lower)) {
            return false;
        }
        if (!Objects.equals(upper.getStyle(), lower.getStyle())) {
            return false;
        }

        String upperRaw = anonymoustranslator$plainText(upper);
        String lowerRaw = anonymoustranslator$plainText(lower);
        if (upperRaw.indexOf('\n') >= 0 || lowerRaw.indexOf('\n') >= 0) {
            return false;
        }
        if (!Objects.equals(anonymoustranslator$leadingColorCode(upperRaw), anonymoustranslator$leadingColorCode(lowerRaw))) {
            return false;
        }

        String upperVis = anonymoustranslator$stripLegacyCodes(upperRaw).trim();
        String lowerVis = anonymoustranslator$stripLegacyCodes(lowerRaw).trim();
        if (upperVis.length() < 18 || lowerVis.length() < 2) {
            return false;
        }
        if (TranslationManager.isAlreadyInTargetScript(upperVis) || TranslationManager.isAlreadyInTargetScript(lowerVis)) {
            return false;
        }
        if (anonymoustranslator$looksStructuredOrBullet(upperVis) || anonymoustranslator$looksStructuredOrBullet(lowerVis)) {
            return false;
        }
        if (upperVis.contains(": ") || lowerVis.contains(": ")) {
            return false;
        }
        if (ANONYMOUSTRANSLATOR_UNIT_END.matcher(upperVis).matches()) {
            return false;
        }

        char lastChar = upperVis.charAt(upperVis.length() - 1);
        if (lastChar == '.' || lastChar == '!' || lastChar == '?' || lastChar == ':'
                || lastChar == ';' || lastChar == '。' || lastChar == '！' || lastChar == '？'
                || lastChar == ')' || lastChar == ']' || lastChar == '”' || lastChar == '"') {
            return false;
        }

        char nextFirst = lowerVis.charAt(0);
        if (nextFirst >= 'a' && nextFirst <= 'z') {
            return true;
        }
        if (lastChar == ',') {
            return true;
        }

        int lastSpace = upperVis.lastIndexOf(' ');
        String lastWord = (lastSpace >= 0 ? upperVis.substring(lastSpace + 1) : upperVis)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z]", "");
        return ANONYMOUSTRANSLATOR_CONTINUATION_WORDS.contains(lastWord);
    }

    @Unique
    private static boolean anonymoustranslator$looksStructuredOrBullet(String vis) {
        if (vis.startsWith("- ") || vis.startsWith("* ") || vis.startsWith("• ")
                || vis.startsWith("+") || vis.startsWith("<") || vis.startsWith("[")) {
            return true;
        }
        return ANONYMOUSTRANSLATOR_LIST_PREFIX.matcher(vis).matches();
    }

    @Unique
    private static String anonymoustranslator$leadingColorCode(String raw) {
        if (raw == null || raw.length() < 2 || raw.charAt(0) != '§') {
            return "";
        }
        char c = Character.toLowerCase(raw.charAt(1));
        if (c == 'x' && raw.length() >= 14) {
            return raw.substring(0, 14).toLowerCase(Locale.ROOT);
        }
        return "§" + c;
    }

    @Unique
    private static String anonymoustranslator$stripLegacyCodes(String raw) {
        if (raw == null || raw.indexOf('§') < 0) {
            return raw == null ? "" : raw;
        }
        return raw.replaceAll("§x(?:§[0-9a-fA-F]){6}|§[0-9a-fk-orxKORX]", "");
    }

    @Unique
    private static List<Component> anonymoustranslator$translateLines(List<Component> lines, boolean skipTitle) {
        List<Component> translated = new ArrayList<>(lines.size());
        boolean changed = false;
        for (int i = 0; i < lines.size(); i++) {
            Component line = lines.get(i);
            if (line == null) continue;
            if (skipTitle && i == 0) {
                Component safeTitle = line.copy();
                TextLayout.markPreserved(safeTitle);
                translated.add(safeTitle);
                changed = true;
                continue;
            }
            if (TextLayout.isPreserved(line)) {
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
        return changed ? translated : lines;
    }

    @Unique
    private static String anonymoustranslator$plainText(Component comp) {
        if (comp == null) return "";
        TranslationManager.pushSkipLiterals();
        try {
            return comp.getString();
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }
}