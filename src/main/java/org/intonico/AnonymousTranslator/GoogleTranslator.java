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
import java.util.Locale;
import org.intonico.anonymoustranslator.client.TranslationStatusHud;

public final class GoogleTranslator {
    private static final String BATCH_DELIMITER = "\n¶0¶\n";
    private static final String DELIMITER_SPLIT_REGEX = "\\R?[ \\t]*¶\\s*(?:0|AT|TC)\\s*¶[ \\t]*\\R?";
    private static final int MAX_POST_ENCODED_LENGTH = 4200;
    private static final int MAX_CHUNK_ENCODED_LENGTH = 3800;
    private static final int ENDPOINT_COUNT = 3;

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_2)
            .connectTimeout(Duration.ofSeconds(4L))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private static final Object COOLDOWN_LOCK = new Object();
    private static final long[] ENDPOINT_COOLDOWN_UNTIL = new long[ENDPOINT_COUNT];
    private static final int[] ENDPOINT_RATE_HITS = new int[ENDPOINT_COUNT];

    private GoogleTranslator() {}

    public static boolean isBackingOff() {
        long now = System.currentTimeMillis();
        synchronized (COOLDOWN_LOCK) {
            for (int i = 0; i < ENDPOINT_COUNT; i++) {
                if (now >= ENDPOINT_COOLDOWN_UNTIL[i]) {
                    return false;
                }
            }
            return true;
        }
    }

    public static long getBackoffRemainingMs() {
        long now = System.currentTimeMillis();
        long minRemaining = Long.MAX_VALUE;
        synchronized (COOLDOWN_LOCK) {
            for (int i = 0; i < ENDPOINT_COUNT; i++) {
                long rem = ENDPOINT_COOLDOWN_UNTIL[i] - now;
                if (rem <= 0L) {
                    return 0L;
                }
                if (rem < minRemaining) {
                    minRemaining = rem;
                }
            }
        }
        return (minRemaining == Long.MAX_VALUE) ? 0L : minRemaining;
    }

    public static void clearBackoff() {
        synchronized (COOLDOWN_LOCK) {
            for (int i = 0; i < ENDPOINT_COUNT; i++) {
                ENDPOINT_COOLDOWN_UNTIL[i] = 0L;
                ENDPOINT_RATE_HITS[i] = 0;
            }
        }
    }

    private static boolean isEndpointOnCooldown(int idx) {
        synchronized (COOLDOWN_LOCK) {
            return System.currentTimeMillis() < ENDPOINT_COOLDOWN_UNTIL[idx];
        }
    }

    private static void recordEndpointSuccess(int idx) {
        synchronized (COOLDOWN_LOCK) {
            ENDPOINT_RATE_HITS[idx] = 0;
            ENDPOINT_COOLDOWN_UNTIL[idx] = 0L;
        }
    }

    private static void triggerEndpointCooldown(int idx, String reason) {
        long now = System.currentTimeMillis();
        boolean allCooling;
        long minRemainingSec;
        int seconds;
        synchronized (COOLDOWN_LOCK) {
            int hits = ++ENDPOINT_RATE_HITS[idx];
            seconds = Math.min(180, 30 * (1 << Math.min(2, hits - 1)));
            ENDPOINT_COOLDOWN_UNTIL[idx] = now + (seconds * 1000L);

            allCooling = true;
            long minRem = Long.MAX_VALUE;
            for (int i = 0; i < ENDPOINT_COUNT; i++) {
                long rem = ENDPOINT_COOLDOWN_UNTIL[i] - now;
                if (rem <= 0L) {
                    allCooling = false;
                    break;
                }
                if (rem < minRem) {
                    minRem = rem;
                }
            }
            minRemainingSec = (minRem == Long.MAX_VALUE) ? seconds : Math.max(1L, (minRem + 999L) / 1000L);
        }

        if (allCooling) {
            TranslationStatusHud.reportWarning("Google พัก " + minRemainingSec + " วิ (" + reason + ")");
            AnonymousTranslator.LOGGER.warn("[{}] Google Translate ทุก Endpoint ถูกจำกัดอัตรา ({}) -> พัก {} วินาที",
                    AnonymousTranslator.DISPLAY_NAME, reason, minRemainingSec);
        } else {
            AnonymousTranslator.LOGGER.debug("[{}] Google Endpoint #{} พัก {} วิ ({}) -> สลับไปตัวสำรองทันที",
                    AnonymousTranslator.DISPLAY_NAME, idx, seconds, reason);
        }
    }

    public static List<String> translateBatch(List<String> texts, String targetLang) {
        if (texts == null || texts.isEmpty()) return List.of();
        if (isBackingOff()) return texts;
        if (texts.size() == 1) return List.of(translate(texts.get(0), targetLang));

        List<PlaceholderGuard.EdgeFormatting> edges = new ArrayList<>(texts.size());
        List<PlaceholderGuard.Result> guarded = new ArrayList<>(texts.size());
        List<String> guardedTexts = new ArrayList<>(texts.size());
        for (String text : texts) {
            PlaceholderGuard.EdgeFormatting edge = PlaceholderGuard.extractEdgeFormatting(text);
            edges.add(edge);
            PlaceholderGuard.Result g = PlaceholderGuard.protect(edge.core(), targetLang);
            guarded.add(g);
            guardedTexts.add(g.text());
        }

        List<String> translated = translateBatchPreGuarded(guardedTexts, targetLang);
        if (translated == null) {
            return texts;
        }

        List<String> out = new ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            String rawOut = (i < translated.size()) ? translated.get(i) : null;
            if (rawOut == null || rawOut.isBlank()) {
                out.add(texts.get(i));
            } else {
                String restored = PlaceholderGuard.restore(rawOut, guarded.get(i).tokens());
                PlaceholderGuard.EdgeFormatting edge = edges.get(i);
                out.add(edge.prefix() + restored + edge.suffix());
            }
        }
        return out;
    }

    public static List<String> translateBatchPreGuarded(List<String> protectedTexts, String targetLang) {
        if (protectedTexts == null || protectedTexts.isEmpty() || targetLang == null || targetLang.isBlank() || isBackingOff()) {
            return null;
        }
        if (protectedTexts.size() == 1) {
            String single = translatePreGuardedOrNull(protectedTexts.get(0), targetLang);
            return (single == null) ? null : List.of(single);
        }

        String sourceLang = resolveSourceLang(protectedTexts, targetLang);

        if (!isEndpointOnCooldown(0) && totalMultiQEncodedLength(protectedTexts) <= MAX_POST_ENCODED_LENGTH) {
            List<String> multiRes = postClients5Multi(protectedTexts, sourceLang, targetLang);
            if (multiRes != null) {
                return multiRes;
            }
            if (isBackingOff()) {
                return null;
            }
        }

        String joined = String.join(BATCH_DELIMITER, protectedTexts);
        if (encodedLength(joined) > MAX_POST_ENCODED_LENGTH) {
            return splitBatchPreGuarded(protectedTexts, targetLang);
        }

        String translated = postGtxEndpoints(joined, sourceLang, targetLang);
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
        pauseQuietly(60L);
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

        PlaceholderGuard.EdgeFormatting edge = PlaceholderGuard.extractEdgeFormatting(text);
        if (edge.core().isBlank()) return text;

        PlaceholderGuard.Result guarded = PlaceholderGuard.protect(edge.core(), targetLang);
        if (guarded.text().isBlank()) return text;

        String translated = translatePreGuardedOrNull(guarded.text(), targetLang);
        if (translated == null || translated.isBlank()) return text;
        String restored = PlaceholderGuard.restore(translated, guarded.tokens());
        return edge.prefix() + restored + edge.suffix();
    }

    private static String translatePreGuardedOrNull(String guardedText, String targetLang) {
        if (guardedText == null || guardedText.isBlank() || targetLang == null || targetLang.isBlank() || isBackingOff()) {
            return null;
        }
        String translated = (guardedText.length() > 1200 || encodedLength(guardedText) > MAX_POST_ENCODED_LENGTH)
                ? translateChunked(guardedText, targetLang)
                : translateSingleOrNull(guardedText, targetLang);
        return (translated == null || translated.isBlank()) ? null : translated;
    }

    private static String translateChunked(String text, String targetLang) {
        List<String> chunks = splitForPostLimit(text);
        if (chunks.size() <= 1) {
            return chunks.isEmpty() ? null : translateSingleOrNull(chunks.get(0), targetLang);
        }

        StringBuilder result = new StringBuilder(text.length());
        for (int i = 0; i < chunks.size(); i++) {
            if (isBackingOff() || Thread.currentThread().isInterrupted()) {
                return null;
            }
            if (i > 0) {
                pauseQuietly(50L);
            }
            String part = translateSingleOrNull(chunks.get(i), targetLang);
            if (part == null) {
                return null;
            }
            result.append(part);
        }
        return result.toString();
    }

    private static List<String> splitForPostLimit(String text) {
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        String[] parts = text.split("(?<=[.!?\\n])");
        for (String part : parts) {
            if (!part.isEmpty()) {
                if (encodedLength(current + part) > MAX_CHUNK_ENCODED_LENGTH && current.length() > 0) {
                    chunks.add(current.toString());
                    current.setLength(0);
                }
                if (encodedLength(part) > MAX_CHUNK_ENCODED_LENGTH) {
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
            int end = Math.min(text.length(), index + 900);
            while (end > index + 1 && encodedLength(text.substring(index, end)) > MAX_CHUNK_ENCODED_LENGTH) {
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

    private static String resolveSourceLang(List<String> texts, String targetLang) {
        if (targetLang != null && targetLang.toLowerCase(Locale.ROOT).startsWith("en")) {
            return "auto";
        }
        if (!AnonymousTranslatorConfig.get().autoDetectSourceLanguage) {
            return "en";
        }
        for (String text : texts) {
            if (text == null || text.isEmpty()) continue;
            for (int i = 0; i < text.length(); ) {
                int cp = text.codePointAt(i);
                if (cp > 0x007F && Character.isLetter(cp) && !IconPreserver.isIconGlyph(cp)) {
                    return "auto";
                }
                i += Character.charCount(cp);
            }
        }
        return "en";
    }

    private static int totalMultiQEncodedLength(List<String> texts) {
        int total = 0;
        for (String t : texts) {
            total += 2 + encodedLength(t);
        }
        return total;
    }

    private static int encodedLength(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).length();
    }

    private static String translateSingleOrNull(String text, String targetLang) {
        if (isBackingOff()) return null;
        String sourceLang = resolveSourceLang(List.of(text), targetLang);

        if (!isEndpointOnCooldown(0)) {
            List<String> res = postClients5Multi(List.of(text), sourceLang, targetLang);
            if (res != null && !res.isEmpty() && res.get(0) != null && !res.get(0).isBlank()) {
                return res.get(0);
            }
        }
        return postGtxEndpoints(text, sourceLang, targetLang);
    }

    private static List<String> postClients5Multi(List<String> texts, String sourceLang, String targetLang) {
        if (isEndpointOnCooldown(0) || texts == null || texts.isEmpty()) {
            return null;
        }
        try {
            String encodedSl = URLEncoder.encode(sourceLang, StandardCharsets.UTF_8);
            String encodedTl = URLEncoder.encode(targetLang, StandardCharsets.UTF_8);
            String url = "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=" + encodedSl + "&tl=" + encodedTl;

            StringBuilder formBody = new StringBuilder(texts.size() * 64);
            for (int i = 0; i < texts.size(); i++) {
                if (i > 0) formBody.append('&');
                formBody.append("q=").append(URLEncoder.encode(texts.get(i), StandardCharsets.UTF_8));
            }

            HttpResponse<String> response = sendPost(url, formBody.toString());
            int status = response.statusCode();
            String body = response.body();

            if (status == 429 || status == 403 || status == 503) {
                triggerEndpointCooldown(0, "HTTP " + status);
                return null;
            }
            if (body != null && body.trim().startsWith("<")) {
                triggerEndpointCooldown(0, "CAPTCHA/HTML");
                return null;
            }
            if (status == 200) {
                List<String> parsed = parseClients5Response(body, texts.size());
                if (parsed != null) {
                    recordEndpointSuccess(0);
                    return parsed;
                }
            }
            return null;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String postGtxEndpoints(String text, String sourceLang, String targetLang) {
        String encodedSl = URLEncoder.encode(sourceLang, StandardCharsets.UTF_8);
        String encodedTl = URLEncoder.encode(targetLang, StandardCharsets.UTF_8);
        String bodyStr = "q=" + URLEncoder.encode(text, StandardCharsets.UTF_8);

        String[] gtxUrls = {
                "https://translate.googleapis.com/translate_a/single?client=gtx&sl=" + encodedSl + "&tl=" + encodedTl + "&dt=t",
                "https://translate.google.com/translate_a/single?client=gtx&sl=" + encodedSl + "&tl=" + encodedTl + "&dt=t"
        };

        for (int k = 0; k < gtxUrls.length; k++) {
            int endpointIdx = k + 1;
            if (isEndpointOnCooldown(endpointIdx)) {
                continue;
            }
            try {
                HttpResponse<String> response = sendPost(gtxUrls[k], bodyStr);
                int status = response.statusCode();
                String body = response.body();

                if (status == 429 || status == 403 || status == 503) {
                    triggerEndpointCooldown(endpointIdx, "HTTP " + status);
                    continue;
                }
                if (body != null && body.trim().startsWith("<")) {
                    triggerEndpointCooldown(endpointIdx, "CAPTCHA/HTML");
                    continue;
                }
                if (status == 200) {
                    String translated = parseTranslation(body);
                    if (translated != null && !translated.isBlank()) {
                        recordEndpointSuccess(endpointIdx);
                        return translated;
                    }
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                return null;
            } catch (Exception ignored) {}
        }
        return null;
    }

    private static HttpResponse<String> sendPost(String url, String formBody) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(6L))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                .header("Accept", "*/*")
                .POST(HttpRequest.BodyPublishers.ofString(formBody, StandardCharsets.UTF_8))
                .build();
        return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static List<String> parseClients5Response(String body, int expectedCount) {
        if (body == null || body.isBlank() || body.trim().startsWith("<")) {
            return null;
        }
        try {
            JsonElement root = JsonParser.parseString(body);
            if (!root.isJsonArray()) return null;
            JsonArray arr = root.getAsJsonArray();
            if (arr.isEmpty()) return null;

            if (expectedCount == 1 && arr.size() > 1 && arr.get(0).isJsonPrimitive()) {
                StringBuilder joined = new StringBuilder();
                for (JsonElement el : arr) {
                    if (el.isJsonPrimitive()) joined.append(el.getAsString());
                }
                String s = joined.toString();
                return s.isBlank() ? null : List.of(s);
            }

            if (arr.size() != expectedCount) {
                return null;
            }

            List<String> out = new ArrayList<>(expectedCount);
            boolean anyHit = false;
            for (JsonElement el : arr) {
                if (el.isJsonPrimitive()) {
                    String val = el.getAsString();
                    if (val != null && !val.isBlank()) {
                        out.add(val);
                        anyHit = true;
                    } else {
                        out.add(null);
                    }
                } else if (el.isJsonArray()) {
                    JsonArray inner = el.getAsJsonArray();
                    if (!inner.isEmpty() && inner.get(0).isJsonPrimitive()) {
                        String val = inner.get(0).getAsString();
                        if (val != null && !val.isBlank()) {
                            out.add(val);
                            anyHit = true;
                        } else {
                            out.add(null);
                        }
                    } else {
                        return null;
                    }
                } else {
                    return null;
                }
            }
            return anyHit ? out : null;
        } catch (Exception ignored) {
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