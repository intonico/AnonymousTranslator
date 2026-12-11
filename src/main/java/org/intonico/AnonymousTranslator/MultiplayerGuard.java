package org.intonico.anonymoustranslator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import org.intonico.anonymoustranslator.client.TextLayout;

public final class MultiplayerGuard {

    private static final int MAX_MULTIPLAYER_ENQUEUES_PER_WINDOW = 45;
    private static final long RATE_WINDOW_MS = 10_000L;

    private static volatile Set<String> onlinePlayersLower = Set.of();
    private static volatile Pattern onlinePlayerPattern = null;
    private static volatile long lastPlayerScanMs = 0L;
    private static volatile boolean inspectorEnabled = false;

    private static long rateWindowStartMs = 0L;
    private static int rateWindowCount = 0;

    private static final AtomicInteger NEXT_CHAT_ID = new AtomicInteger(1);
    private static final Map<Integer, String> CHAT_SLOTS = Collections.synchronizedMap(
            new LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Integer, String> eldest) {
                    return size() > 256;
                }
            }
    );
    private static final Map<String, Integer> CHAT_TEXT_TO_ID = Collections.synchronizedMap(
            new LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
                    return size() > 256;
                }
            }
    );

    private static final Set<String> AMBIGUOUS_SINGLE_WORDS = Set.of(
            "iron", "gold", "diamond", "emerald", "stone", "wood", "fire", "water",
            "earth", "wind", "dark", "light", "shadow", "frost", "flame", "dragon",
            "knight", "king", "queen", "hero", "soul", "spirit", "magic", "power",
            "storm", "star", "moon", "sun", "void", "ender", "nether", "silver",
            "copper", "steel", "ruby", "sapphire", "crystal", "pearl"
    );

    private MultiplayerGuard() {}

    public static boolean isMultiplayer() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.getConnection() != null && !mc.isLocalServer();
    }

    public static boolean isServerSafeActive() {
        return AnonymousTranslatorConfig.get().serverSafeMode && isMultiplayer();
    }

    public static boolean isInspectorEnabled() {
        return inspectorEnabled;
    }

    public static boolean toggleInspector() {
        inspectorEnabled = !inspectorEnabled;
        return inspectorEnabled;
    }

    public static void setInspectorEnabled(boolean enabled) {
        inspectorEnabled = enabled;
    }

    public static boolean shouldTranslateScoreboard() {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        return cfg.enabled && cfg.translateScoreboard;
    }

    public static boolean shouldTranslateTabList() {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        return cfg.enabled && cfg.translateTabList;
    }

    public static boolean shouldTranslateBossBar() {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        return cfg.enabled && cfg.translateBossBar;
    }

    public static boolean shouldTranslateActionBar() {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        return cfg.enabled && cfg.translateActionBar;
    }

    public static boolean shouldTranslateSigns() {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        return cfg.enabled && cfg.translateSigns;
    }

    public static String effectiveChatMode() {
        String mode = AnonymousTranslatorConfig.normalizeChatMode(AnonymousTranslatorConfig.get().multiplayerChatMode);
        if (isMultiplayer()) {
            return mode;
        }
        return "auto";
    }

    public static synchronized boolean allowMultiplayerEnqueue() {
        if (!isServerSafeActive()) {
            return true;
        }
        long now = System.currentTimeMillis();
        if (now - rateWindowStartMs >= RATE_WINDOW_MS) {
            rateWindowStartMs = now;
            rateWindowCount = 0;
        }
        if (rateWindowCount >= MAX_MULTIPLAYER_ENQUEUES_PER_WINDOW) {
            return false;
        }
        rateWindowCount++;
        return true;
    }

    public static void tickRefreshOnlinePlayers() {
        long now = System.currentTimeMillis();
        if (now - lastPlayerScanMs < 2000L) {
            return;
        }
        lastPlayerScanMs = now;

        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener conn = (mc != null) ? mc.getConnection() : null;
        if (conn == null) {
            if (!onlinePlayersLower.isEmpty()) {
                onlinePlayersLower = Set.of();
                onlinePlayerPattern = null;
            }
            return;
        }

        Set<String> lowerSet = new HashSet<>();
        List<String> sentenceGuardNames = new ArrayList<>();
        try {
            for (PlayerInfo info : conn.getOnlinePlayers()) {
                if (info == null || info.getProfile() == null) continue;
                String name = info.getProfile().getName();
                if (name == null || name.length() < 3 || name.length() > 20 || name.indexOf(' ') >= 0) continue;
                String lower = name.toLowerCase(Locale.ROOT);
                lowerSet.add(lower);
                if (shouldProtectInSentences(name, lower)) {
                    sentenceGuardNames.add(name);
                }
            }
        } catch (Exception ignored) {
            return;
        }

        if (!lowerSet.equals(onlinePlayersLower)) {
            onlinePlayersLower = Set.copyOf(lowerSet);
            onlinePlayerPattern = buildNamePattern(sentenceGuardNames);
        }
    }

    public static boolean isOnlinePlayerName(String text) {
        if (text == null || onlinePlayersLower.isEmpty()) {
            return false;
        }
        String trimmed = text.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty() || trimmed.indexOf(' ') >= 0) {
            return false;
        }
        return onlinePlayersLower.contains(trimmed);
    }

    public static Pattern playerGuardPattern() {
        return onlinePlayerPattern;
    }

    public static Component createTranslateChatButton(String rawPlainText) {
        int id = registerChatMessage(rawPlainText);
        Component btn = TextLayout.preservedLiteral(" §8[§bแปล§8]").withStyle(Style.EMPTY
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/anonymoustranslator trchat " + id))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        TextLayout.preservedLiteral("§7คลิกเพื่อแปลข้อความแช็ตนี้เป็นภาษาไทย")))
        );
        TextLayout.markPreserved(btn);
        return btn;
    }

    public static int registerChatMessage(String rawPlainText) {
        String clean = (rawPlainText == null) ? "" : rawPlainText.trim();
        synchronized (CHAT_TEXT_TO_ID) {
            Integer existing = CHAT_TEXT_TO_ID.get(clean);
            if (existing != null && CHAT_SLOTS.containsKey(existing)) {
                return existing;
            }
            int id = NEXT_CHAT_ID.getAndIncrement();
            CHAT_SLOTS.put(id, clean);
            CHAT_TEXT_TO_ID.put(clean, id);
            return id;
        }
    }

    public static void translateChatSlot(int id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;

        String raw = CHAT_SLOTS.get(id);
        if (raw == null || raw.isBlank()) {
            mc.player.sendSystemMessage(TextLayout.preservedLiteral("§7[AnonymousTranslator] ข้อความแช็ตนี้หมดอายุจากประวัติชั่วคราวแล้ว"));
            return;
        }

        String lang = TranslationManager.getGoogleLang();
        String targetLang = (lang == null || "en".equalsIgnoreCase(lang)) ? "th" : lang;

        mc.player.displayClientMessage(TextLayout.preservedLiteral("§e[AnonymousTranslator] ⏳ กำลังแปลข้อความแช็ต..."), true);

        CompletableFuture.runAsync(() -> {
            List<String> out = AICascadeManager.translateBatchWithContext(
                    List.of(new AICascadeManager.TranslationEntry("player chat message", raw)),
                    targetLang
            );
            String translated = (out != null && !out.isEmpty()) ? out.get(0) : null;
            mc.execute(() -> {
                if (mc.player == null) return;
                if (translated == null || translated.isBlank()) {
                    mc.player.sendSystemMessage(TextLayout.preservedLiteral("§c[AnonymousTranslator] ไม่สามารถแปลข้อความแช็ตนี้ได้ในขณะนี้"));
                } else {
                    mc.player.sendSystemMessage(TextLayout.preservedLiteral("§8[§bแปลแช็ต§8] §f" + translated));
                }
            });
        });
    }

    private static boolean shouldProtectInSentences(String name, String lower) {
        if (name.length() < 4) return false;
        if (lower.indexOf('_') >= 0) return true;
        boolean hasDigit = false;
        int transitions = 0;
        boolean wasUpper = false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c >= '0' && c <= '9') {
                hasDigit = true;
            }
            boolean upper = Character.isUpperCase(c);
            if (i > 0 && upper && !wasUpper) {
                transitions++;
            }
            wasUpper = upper;
        }
        if (hasDigit || transitions >= 2) return true;
        return !AMBIGUOUS_SINGLE_WORDS.contains(lower);
    }

    private static Pattern buildNamePattern(List<String> names) {
        if (names.isEmpty()) return null;
        names.sort((a, b) -> Integer.compare(b.length(), a.length()));
        StringBuilder alt = new StringBuilder();
        Set<String> seen = new HashSet<>();
        for (String name : names) {
            if (!seen.add(name.toLowerCase(Locale.ROOT))) continue;
            if (alt.length() > 0) alt.append('|');
            alt.append(Pattern.quote(name));
        }
        if (alt.length() == 0) return null;
        return Pattern.compile("(?<![\\p{L}\\p{N}_])(?:" + alt + ")(?![\\p{L}\\p{N}_])");
    }
}