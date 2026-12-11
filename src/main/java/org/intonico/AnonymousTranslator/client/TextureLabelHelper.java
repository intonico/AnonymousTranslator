package org.intonico.anonymoustranslator.client;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.intonico.anonymoustranslator.TranslationManager;

public final class TextureLabelHelper {

    private static final Pattern PREFIX_LABEL_PATTERN = Pattern.compile(
            "(?i)(?:label|text)[_-]([a-z0-9_]+?)(?:\\.[a-z0-9]+)?$"
    );
    private static final Pattern TEXT_FOLDER_PATTERN = Pattern.compile(
            "(?i)/textures/text/([^/]+?)\\.[a-z0-9]+$"
    );

    private TextureLabelHelper() {}

    public static String labelFromPath(String assetPath) {
        if (assetPath == null || assetPath.isBlank()) {
            return null;
        }
        String unixPath = assetPath.replace('\\', '/').trim();

        Matcher labelMatcher = PREFIX_LABEL_PATTERN.matcher(unixPath);
        if (labelMatcher.find()) {
            String clean = labelMatcher.group(1).replace('_', ' ').trim();
            return clean.isEmpty() ? null : clean.toUpperCase(Locale.ROOT);
        }

        Matcher textDirMatcher = TEXT_FOLDER_PATTERN.matcher(unixPath);
        if (textDirMatcher.find()) {
            String clean = normalizeSlug(textDirMatcher.group(1));
            return clean.isEmpty() ? null : clean;
        }
        return null;
    }

    public static String translateLabel(String assetPath) {
        String sourceLabel = labelFromPath(assetPath);
        if (sourceLabel == null) {
            return null;
        }
        return TranslationManager.lookupDrawnLiteral(sourceLabel);
    }

    public static boolean isBakedLabelTexture(String assetPath) {
        if (assetPath == null || assetPath.isBlank()) {
            return false;
        }
        String lower = assetPath.replace('\\', '/').toLowerCase(Locale.ROOT);
        return lower.contains("label_") || lower.contains("/textures/text/");
    }

    public static boolean shouldReplaceTexture(String assetPath) {
        if (assetPath == null || assetPath.isBlank()) {
            return false;
        }
        return assetPath.replace('\\', '/').toLowerCase(Locale.ROOT).contains("label_");
    }

    private static String normalizeSlug(String rawName) {
        return rawName.replace('_', ' ').replace('-', ' ').trim();
    }
}