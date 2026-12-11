package org.intonico.anonymoustranslator;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.intonico.anonymoustranslator.client.TranslationStatusHud;

public final class GoogleTranslator {
    private static final String BATCH_DELIMITER = "\n¶AT¶\n";
    private static final String DELIMITER_SPLIT_REGEX = "\\R?[ \\t]*¶\\s*(?:AT|TC)\\s*¶[ \\t]*\\R?";
    private static final int MAX_ENCODED_LENGTH = 2000;
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_2)
            .connectTimeout(Duration.ofSeconds(4L))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private static volatile long backoffUntilMs = 0L;
    private static volatile int preferredUrlIndex = 0;
    private static final AtomicInteger CONSECUTIVE_RATE_LIMITS = new AtomicInteger(0);

    private GoogleTranslator() {}

    public static boolean isBackingOff() {
        return System.currentTimeMillis() < backoffUntilMs;
    }

    public static long getBackoffRemainingMs() {
        return Math.max(0L, backoffUntilMs - System.currentTimeMillis());
    }

    public static void clearBackoff() {
        backoffUntilMs = 0L;
        CONSECUTIVE_RATE_LIMITS.set(0);
    }

    private static void triggerBackoff(String reason) {
        int hits = CONSECUTIVE_RATE_LIMITS.incrementAndGet();
        int seconds = Math.min(180, 30 * (1 << Math.min(2, hits - 1)));
        backoffUntilMs = System.currentTimeMillis() + (seconds * 1000L);
        TranslationStatusHud.reportWarning("Google พัก " + seconds + " วิ (" + reason + ")");
        AnonymousTranslator.LOGGER.warn("[{}] Google Translate ถูกจำกัดอัตรา ({}) -> พัก {} วินาที",
                AnonymousTranslator.DISPLAY_NAME, reason, seconds);
    }

    public static List<String> translateBatch(List<String> texts, String targetLang) {
        if (texts == null || texts.isEmpty()) return List.of();
        if (isBackingOff()) return texts;
        if (texts.size() == 1) return List.of(translate(texts.get(0), targetLang));

        String joined = String.join(BATCH_DELIMITER, texts);
        String translated = (encodedLength(joined) > 1800) ? null : translate(joined, targetLang);
        if (translated == null || isBackingOff()) {
            return splitBatch(texts, targetLang);
        }

        String[] parts = translated.split(DELIMITER_SPLIT_REGEX, -1);
        if (parts.length == texts.size()) {
            List<String> result = new ArrayList<>(parts.length);
            for (int i = 0; i < parts.length; i++) {
                String part = parts[i];
                result.add(part.isBlank() ? texts.get(i) : part);
            }
            return result;
        }
        return splitBatch(texts, targetLang);
    }

    public static List<String> translateBatchPreGuarded(List<String> protectedTexts, String targetLang) {
        if (protectedTexts == null || protectedTexts.isEmpty() || isBackingOff()) {
            return null;
        }
        if (protectedTexts.size() == 1) {
            String single = translatePreGuardedOrNull(protectedTexts.get(0), targetLang);
            return (single == null) ? null : List.of(single);
        }

        String joined = String.join(BATCH_DELIMITER, protectedTexts);
        if (encodedLength(joined) > 1800) {
            return splitBatchPreGuarded(protectedTexts, targetLang);
        }

        String translated = translatePreGuardedOrNull(joined, targetLang);
        if (translated == null) {
            if (isBackingOff()) return null;
            return splitBatchPreGuarded(protectedTexts, targetLang);
        }

        String[] parts = translated.split(DELIMITER_SPLIT_REGEX, -1);
        if (parts.length == protectedTexts.size()) {
            List<String> result = new ArrayList<>(parts.length);
            boolean anyHit = false;
            for (String part : parts) {
                if (part != null && !part.isBlank()) {
                    result.add(part);
                    anyHit = true;
                } else {
                    result.add(null);
                }
            }
            return anyHit ? result : null;
        }
        return splitBatchPreGuarded(protectedTexts, targetLang);
    }

    private static List<String> splitBatch(List<String> texts, String targetLang) {
        if (isBackingOff()) return texts;
        if (texts.size() == 1) return List.of(translate(texts.get(0), targetLang));
        int mid = texts.size() / 2;
        List<String> left = translateBatch(texts.subList(0, mid), targetLang);
        if (isBackingOff()) {
            List<String> partial = new ArrayList<>(texts.size());
            partial.addAll(left);
            partial.addAll(texts.subList(mid, texts.size()));
            return partial;
        }
        pauseQuietly(75L);
        List<String> right = translateBatch(texts.subList(mid, texts.size()), targetLang);
        List<String> result = new ArrayList<>(texts.size());
        result.addAll(left);
        result.addAll(right);
        return result;
    }

    private static List<String> splitBatchPreGuarded(List<String> protectedTexts, String targetLang) {
        if (isBackingOff()) return null;
        if (protectedTexts.size() == 1) {
            String single = translatePreGuardedOrNull(protectedTexts.get(0), targetLang);
            return (single == null) ? null : List.of(single);
        }
        int mid = protectedTexts.size() / 2;
        List<String> leftRes = translateBatchPreGuarded(protectedTexts.subList(0, mid), targetLang);
        if (isBackingOff()) {
            return mergeSplitResults(leftRes, null, mid, protectedTexts.size() - mid);
        }
        pauseQuietly(75L);
        List<String> rightRes = translateBatchPreGuarded(protectedTexts.subList(mid, protectedTexts.size()), targetLang);
        return mergeSplitResults(leftRes, rightRes, mid, protectedTexts.size() - mid);
    }

    private static List<String> mergeSplitResults(List<String> leftRes, List<String> rightRes, int leftSize, int rightSize) {
        if (leftRes == null && rightRes == null) {
            return null;
        }
        List<String> result = new ArrayList<>(leftSize + rightSize);
        if (leftRes != null) {
            result.addAll(leftRes);
        } else {
            result.addAll(Collections.nCopies(leftSize, null));
        }
        if (rightRes != null) {
            result.addAll(rightRes);
        } else {
            result.addAll(Collections.nCopies(rightSize, null));
        }
        return result;
    }

    public static String translate(String text, String targetLang) {
        if (text == null || text.isBlank() || targetLang == null || targetLang.isBlank() || isBackingOff()) {
            return text;
        }

        PlaceholderGuard.Result guarded = PlaceholderGuard.protect(text, targetLang);
        if (guarded.text().isBlank()) return text;

        String translated = translatePreGuardedOrNull(guarded.text(), targetLang);
        if (translated == null || translated.isBlank()) return text;
        return PlaceholderGuard.preserveEdgeSpaces(text, PlaceholderGuard.restore(translated, guarded.tokens()));
    }

    private static String translatePreGuardedOrNull(String guardedText, String targetLang) {
        if (guardedText == null || guardedText.isBlank() || targetLang == null || targetLang.isBlank() || isBackingOff()) {
            return null;
        }
        String translated = (guardedText.length() > 500 || encodedLength(guardedText) > MAX_ENCODED_LENGTH)
                ? translateChunked(guardedText, targetLang)
                : translateSingleOrNull(guardedText, targetLang);
        return (translated == null || translated.isBlank()) ? null : translated;
    }

    private static String translateChunked(String text, String targetLang) {
        List<String> chunks = splitForUrlLimit(text);
        if (chunks.size() <= 1) {
            return chunks.isEmpty() ? null : translateSingleOrNull(chunks.get(0), targetLang);
        }

        StringBuilder result = new StringBuilder(text.length());
        for (int i = 0; i < chunks.size(); i++) {
            if (isBackingOff() || Thread.currentThread().isInterrupted()) {
                return null;
            }
            if (i > 0) {
                pauseQuietly(60L);
            }
            String part = translateSingleOrNull(chunks.get(i), targetLang);
            if (part == null) {
                return null;
            }
            result.append(part);
        }
        return result.toString();
    }

    private static List<String> splitForUrlLimit(String text) {
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        String[] parts = text.split("(?<=[.!?\\n])");
        for (String part : parts) {
            if (!part.isEmpty()) {
                if (encodedLength(current + part) > 1700 && current.length() > 0) {
                    chunks.add(current.toString());
                    current.setLength(0);
                }
                if (encodedLength(part) > 1700) {
                    if (current.length() > 0) {
                        chunks.add(current.toString());
                        current.setLength(0);
                    }
                    chunks.addAll(splitHard(part));
                } else {
                    current.append(part);
                }
            }
        }
        if (current.length() > 0) chunks.add(current.toString());
        return chunks;
    }

    private static List<String> splitHard(String text) {
        List<String> chunks = new ArrayList<>();
        int index = 0;
        while (index < text.length()) {
            int end = Math.min(text.length(), index + 380);
            while (end > index + 1 && encodedLength(text.substring(index, end)) > 1700) {
                end = index + Math.max(1, ((end - index) * 3) / 4);
            }
            if (end < text.length()) {
                int open = (end > 0) ? text.lastIndexOf("{{", end - 1) : -1;
                int close = (end >= 2) ? text.lastIndexOf("}}", end - 2) : -1;
                if (open > close && open > index) {
                    end = open;
                }
                if (end < text.length() && Character.isLowSurrogate(text.charAt(end)) && end > index + 1) {
                    end--;
                }
            }
            if (end <= index) {
                end = Math.min(text.length(), index + 1);
            }
            chunks.add(text.substring(index, end));
            index = end;
        }
        return chunks;
    }

    private static int encodedLength(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).length();
    }

    private static String translateSingleOrNull(String text, String targetLang) {
        if (isBackingOff()) return null;
        try {
            String encodedText = URLEncoder.encode(text, StandardCharsets.UTF_8);
            if (encodedText.length() > MAX_ENCODED_LENGTH) return null;

            String encodedLang = URLEncoder.encode(targetLang, StandardCharsets.UTF_8);
            String sourceLang = AnonymousTranslatorConfig.get().autoDetectSourceLanguage ? "auto" : "en";

            String[] urlPool = {
                    "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=" + sourceLang + "&tl=" + encodedLang + "&q=" + encodedText,
                    "https://translate.googleapis.com/translate_a/single?client=gtx&sl=" + sourceLang + "&tl=" + encodedLang + "&dt=t&q=" + encodedText
            };

            int first = preferredUrlIndex;
            String rateLimitReason = null;
            for (int attempt = 0; attempt < urlPool.length; attempt++) {
                int idx = (first + attempt) % urlPool.length;
                String url = urlPool[idx];
                try {
                    HttpRequest request = HttpRequest.newBuilder()
                            .uri(URI.create(url))
                            .timeout(Duration.ofSeconds(6L))
                            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36")
                            .header("Accept", "*/*")
                            .GET()
                            .build();

                    HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
                    int status = response.statusCode();
                    String body = response.body();

                    if (status == 429 || status == 403 || status == 503) {
                        rateLimitReason = "HTTP " + status;
                        continue;
                    }
                    if (body != null && body.trim().startsWith("<")) {
                        rateLimitReason = "CAPTCHA/HTML";
                        continue;
                    }
                    if (status == 200) {
                        String translated = parseTranslation(body);
                        if (translated != null && !translated.isBlank()) {
                            CONSECUTIVE_RATE_LIMITS.set(0);
                            preferredUrlIndex = idx;
                            return translated;
                        }
                    }
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return null;
                } catch (Exception ignored) {}
            }
            if (rateLimitReason != null) {
                triggerBackoff(rateLimitReason);
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static void pauseQuietly(long ms) {
        if (ms <= 0L) return;
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String parseTranslation(String body) {
        if (body == null || body.isBlank() || body.trim().startsWith("<")) {
            return null;
        }

        try {
            JsonElement root = JsonParser.parseString(body);
            if (!root.isJsonArray()) return null;
            JsonArray jsonArray = root.getAsJsonArray();
            if (jsonArray.isEmpty()) return null;

            if (jsonArray.get(0).isJsonPrimitive()) {
                StringBuilder result = new StringBuilder();
                for (JsonElement el : jsonArray) {
                    if (el.isJsonPrimitive()) result.append(el.getAsString());
                }
                return result.toString();
            }

            if (jsonArray.get(0).isJsonArray()) {
                JsonArray firstInner = jsonArray.get(0).getAsJsonArray();
                if (firstInner.isEmpty()) return null;

                if (firstInner.get(0).isJsonPrimitive()) {
                    StringBuilder result = new StringBuilder();
                    for (JsonElement pairEl : jsonArray) {
                        if (pairEl.isJsonArray()) {
                            JsonArray pair = pairEl.getAsJsonArray();
                            if (!pair.isEmpty() && pair.get(0).isJsonPrimitive()) {
                                result.append(pair.get(0).getAsString());
                            }
                        }
                    }
                    return result.toString();
                }

                if (firstInner.get(0).isJsonArray()) {
                    StringBuilder result = new StringBuilder();
                    for (JsonElement sentence : firstInner) {
                        if (sentence.isJsonArray()) {
                            JsonArray parts = sentence.getAsJsonArray();
                            if (!parts.isEmpty() && parts.get(0).isJsonPrimitive()) {
                                result.append(parts.get(0).getAsString());
                            }
                        }
                    }
                    return result.toString();
                }
            }
        } catch (Exception e) {
            return null;
        }
        return null;
    }
}