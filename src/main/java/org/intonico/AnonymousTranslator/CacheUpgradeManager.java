package org.intonico.anonymoustranslator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.intonico.anonymoustranslator.client.ComponentTranslator;
import org.intonico.anonymoustranslator.client.SoundNotificationHelper;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.intonico.anonymoustranslator.client.TranslationStatusHud;

public final class CacheUpgradeManager {

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AnonymousTranslator-Upgrade");
        t.setDaemon(true);
        return t;
    });

    private static final ExecutorService CLOUD_POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "AnonymousTranslator-UpgradeCloud");
        t.setDaemon(true);
        return t;
    });

    private static final AtomicBoolean IS_RUNNING = new AtomicBoolean(false);
    private static volatile boolean SHOULD_CANCEL = false;

    private CacheUpgradeManager() {}

    public static boolean isRunning() {
        return IS_RUNNING.get();
    }

    public static void startUpgrade() {
        Minecraft client = Minecraft.getInstance();
        if (!AnonymousTranslatorConfig.get().enabled) {
            sendChat(client, "§c[AnonymousTranslator] ม็อดถูกปิดใช้งานอยู่ กรุณาเปิดใช้งานก่อน");
            return;
        }

        String targetLang = TranslationManager.getGoogleLang();
        if (targetLang == null || targetLang.isBlank() || "en".equalsIgnoreCase(targetLang)) {
            sendChat(client, "§c[AnonymousTranslator] ยังไม่ได้เลือกภาษาเป้าหมาย (เปลี่ยนภาษาเกมเป็นภาษาไทย หรือตั้ง targetLanguage: th_th ก่อน)");
            return;
        }

        if (!AICascadeManager.hasReadyNonGoogleProvider()) {
            sendChat(client, "§c[AnonymousTranslator] ยังไม่มี AI พร้อมใช้งาน (Local AI ปิดอยู่ และไม่มี API Key ของ Gemini / OpenAI / DeepL หรือกำลังติด Cooldown)");
            sendChat(client, "§7ตั้งค่า AI ได้ที่ §e/at config §7-> แท็บ 🤖 ตั้งค่า AI ก่อนเริ่มอัปเกรดครับ");
            return;
        }

        if (PrefetchManager.isRunning()) {
            sendChat(client, "§e[AnonymousTranslator] กำลังแปลล่วงหน้า (Prefetch) อยู่! กรุณารอให้เสร็จหรือพิมพ์ §c/at prefetch cancel §eก่อนเริ่มอัปเกรด");
            return;
        }

        if (!IS_RUNNING.compareAndSet(false, true)) {
            sendChat(client, "§e[AnonymousTranslator] กำลังอัปเกรดคำแปลด้วย AI อยู่แล้ว! (พิมพ์ §c/at upgrade cancel §eเพื่อหยุด)");
            return;
        }

        if (PrefetchManager.isRunning()) {
            IS_RUNNING.set(false);
            sendChat(client, "§e[AnonymousTranslator] กำลังแปลล่วงหน้า (Prefetch) อยู่! กรุณารอให้เสร็จหรือพิมพ์ §c/at prefetch cancel §eก่อนเริ่มอัปเกรด");
            return;
        }

        int startEpoch = TranslationManager.cacheEpoch();
        SHOULD_CANCEL = false;
        WORKER.execute(() -> {
            try {
                runUpgradeProcess(client, targetLang, startEpoch);
            } catch (Exception e) {
                AnonymousTranslator.LOGGER.error("[{}] อัปเกรดคำแปลด้วย AI ขัดข้อง", AnonymousTranslator.DISPLAY_NAME, e);
                sendChat(client, "§c[AnonymousTranslator] อัปเกรดคำแปลขัดข้อง: " + e.getMessage());
                SoundNotificationHelper.notifyWarning("อัปเกรด AI ขัดข้อง", String.valueOf(e.getMessage()));
            } finally {
                TranslationStatusHud.clearBackgroundProgress();
                IS_RUNNING.set(false);
            }
        });
    }

    public static void cancelUpgrade() {
        Minecraft client = Minecraft.getInstance();
        if (!IS_RUNNING.get()) {
            sendChat(client, "§7[AnonymousTranslator] ไม่มีการอัปเกรดคำแปลที่กำลังทำงานอยู่");
            return;
        }
        SHOULD_CANCEL = true;
        sendChat(client, "§c[AnonymousTranslator] ⏹ กำลังสั่งหยุดการอัปเกรดคำแปล...");
    }

    private static void runUpgradeProcess(Minecraft client, String targetLang, int startEpoch) throws InterruptedException {
        if (!TranslationManager.isCacheContextValid(startEpoch, targetLang)) {
            sendChat(client, "§e[AnonymousTranslator] ⏹ หยุดการอัปเกรดด้วย AI อัตโนมัติ (มีการเปลี่ยนภาษาหรือล้างแคชระหว่างทำงาน)");
            return;
        }

        List<TranslationManager.UpgradeCandidate> candidates = new ArrayList<>(TranslationManager.collectUpgradeCandidates());
        int total = candidates.size();
        if (total == 0) {
            sendChat(client, "§a[AnonymousTranslator] ✔ ไม่มีคำแปลเก่าจาก Google ที่ต้องอัปเกรดแล้ว! (ทุกคำแปลมาจาก AI หรือการแก้เองเรียบร้อย)");
            return;
        }

        candidates.sort(Comparator.comparing(TranslationManager.UpgradeCandidate::context, String.CASE_INSENSITIVE_ORDER));

        sendChat(client, "§b[AnonymousTranslator] ✨ พบคำแปลเก่า/Google ที่อัปเกรดด้วย AI ได้: §e" + String.format("%,d", total) + " §bรายการ");
        sendChat(client, "§7(คำที่ผู้เล่นแก้เองใน overrides จะไม่ถูกเขียนทับ — กำลังทำงานเบื้องหลัง พิมพ์ §c/at upgrade cancel §7เพื่อหยุด)");

        long startMs = System.currentTimeMillis();
        TranslationStatusHud.setBackgroundProgress("อัปเกรด AI", 0, total, 0.0);

        int completed = 0;
        int upgradedCount = 0;
        int upgradedSinceFlush = 0;
        int consecutiveFailures = 0;
        boolean aborted = false;
        boolean abortedByContextChange = false;

        int i = 0;
        while (i < total) {
            if (!TranslationManager.isCacheContextValid(startEpoch, targetLang)) {
                abortedByContextChange = true;
                break;
            }
            if (SHOULD_CANCEL) {
                sendChat(client, "§c[AnonymousTranslator] หยุดการอัปเกรดแล้ว (อัปเกรดไป §e" + upgradedCount + "§c/" + total + " รายการ)");
                break;
            }

            while (!SHOULD_CANCEL
                    && TranslationManager.isCacheContextValid(startEpoch, targetLang)
                    && TranslationManager.getActiveQueueSize() > 0) {
                Thread.sleep(250L);
            }
            if (!TranslationManager.isCacheContextValid(startEpoch, targetLang)) {
                abortedByContextChange = true;
                break;
            }
            if (SHOULD_CANCEL) {
                sendChat(client, "§c[AnonymousTranslator] หยุดการอัปเกรดแล้ว (อัปเกรดไป §e" + upgradedCount + "§c/" + total + " รายการ)");
                break;
            }

            if (!AICascadeManager.hasReadyNonGoogleProvider()) {
                aborted = true;
                sendChat(client, "§c[AnonymousTranslator] ⚠ AI ทุกตัวติด Cooldown หรือไม่พร้อมใช้งาน จึงหยุดชั่วคราว (บันทึกแล้ว " + upgradedCount + " รายการ)");
                SoundNotificationHelper.notifyWarning("อัปเกรด AI หยุดชั่วคราว", "AI ติด Cooldown (บันทึกแล้ว " + upgradedCount + " รายการ)");
                break;
            }

            int batchSize = Math.max(1, AICascadeManager.effectiveBatchSize());
            int concurrency = AICascadeManager.recommendedPrefetchConcurrency();

            List<List<TranslationManager.UpgradeCandidate>> roundChunks = new ArrayList<>(concurrency);
            int cursor = i;
            for (int c = 0; c < concurrency && cursor < total; c++) {
                int end = Math.min(cursor + batchSize, total);
                roundChunks.add(candidates.subList(cursor, end));
                cursor = end;
            }

            List<List<String>> roundResults = executeUpgradeRound(roundChunks, targetLang);

            if (!TranslationManager.isCacheContextValid(startEpoch, targetLang)) {
                abortedByContextChange = true;
                break;
            }

            boolean allNull = true;
            for (List<String> r : roundResults) {
                if (r != null) {
                    allNull = false;
                    break;
                }
            }

            if (allNull) {
                consecutiveFailures++;
                if (consecutiveFailures >= 3) {
                    aborted = true;
                    sendChat(client, "§c[AnonymousTranslator] ⚠ AI ไม่ตอบสนองติดต่อกัน 3 ชุด จึงหยุดชั่วคราว (บันทึกแล้ว " + upgradedCount + " รายการ)");
                    SoundNotificationHelper.notifyWarning("อัปเกรด AI หยุดชั่วคราว", "AI ไม่ตอบสนอง (บันทึกแล้ว " + upgradedCount + " รายการ)");
                    break;
                }
                for (List<TranslationManager.UpgradeCandidate> chunk : roundChunks) {
                    completed += chunk.size();
                }
                i = cursor;
                Thread.sleep(1200L);
                continue;
            }

            consecutiveFailures = 0;
            int prevCompleted = completed;

            for (int cIdx = 0; cIdx < roundChunks.size(); cIdx++) {
                if (!TranslationManager.isCacheContextValid(startEpoch, targetLang)) {
                    abortedByContextChange = true;
                    break;
                }
                List<TranslationManager.UpgradeCandidate> chunk = roundChunks.get(cIdx);
                List<String> translatedList = roundResults.get(cIdx);
                if (translatedList == null) {
                    completed += chunk.size();
                    continue;
                }

                for (int k = 0; k < chunk.size(); k++) {
                    TranslationManager.UpgradeCandidate item = chunk.get(k);
                    String trans = (k < translatedList.size()) ? translatedList.get(k) : null;
                    if (trans == null || trans.isBlank()) continue;

                    String cleaned = ThaiPostProcessor.polish(
                            item.sourceText(),
                            PlaceholderGuard.preserveEdgeSpaces(
                                    item.sourceText(),
                                    DynamicNumberMasker.normalizeTokens(
                                            PlaceholderGuard.cleanup(IconPreserver.restore(item.sourceText(), trans))
                                    )
                            ),
                            targetLang
                    );
                    if (!cleaned.isBlank()
                            && !TranslationManager.hasCorruptedMarker(item.cacheKey(), cleaned)
                            && DynamicNumberMasker.preservesAllTokens(item.sourceText(), cleaned)
                            && PlaceholderGuard.preservesFormatSpecifiers(item.sourceText(), cleaned)
                            && PlaceholderGuard.preservesTechnicalUnits(item.sourceText(), cleaned)
                            && !ThaiPostProcessor.isSuspectTranslation(item.sourceText(), cleaned, targetLang)
                            && !TranslationManager.visibleText(cleaned).equalsIgnoreCase(TranslationManager.visibleText(item.sourceText()))) {
                        TranslationManager.putCacheWithSource(item.cacheKey(), cleaned, TranslationManager.SOURCE_AI);
                        upgradedCount++;
                        upgradedSinceFlush++;
                    }
                }
                completed += chunk.size();
            }

            if (abortedByContextChange) {
                break;
            }

            i = cursor;

            double elapsedSec = Math.max(0.5, (System.currentTimeMillis() - startMs) / 1000.0);
            TranslationStatusHud.setBackgroundProgress("อัปเกรด AI", completed, total, completed / elapsedSec);

            if (upgradedSinceFlush >= 100) {
                upgradedSinceFlush = 0;
                ComponentTranslator.clearMultiSpanCache();
                TextLayout.clearWrapCache();
                TranslationManager.bumpLayoutGeneration();
                TranslationManager.saveDiskCache();
            }

            int percent = (int) (((double) completed / total) * 100);
            int finalCompleted = completed;
            if ((completed / 20 != prevCompleted / 20) || completed >= total) {
                client.execute(() -> {
                    if (client.player != null) {
                        client.player.displayClientMessage(
                                TextLayout.preservedLiteral("§b[AnonymousTranslator] ✨ กำลังอัปเกรดด้วย AI: " + finalCompleted + "/" + total + " §7(" + percent + "%)"),
                                true
                        );
                    }
                });
            }

            long pauseMs = Math.max(concurrency > 1 ? 100L : 150L, AnonymousTranslatorConfig.get().requestDelayMs);
            Thread.sleep(pauseMs);
        }

        if (abortedByContextChange) {
            sendChat(client, "§e[AnonymousTranslator] ⏹ หยุดการอัปเกรดด้วย AI อัตโนมัติ (มีการเปลี่ยนภาษาหรือล้างแคชระหว่างทำงาน)");
            return;
        }

        if (upgradedCount > 0 && TranslationManager.isCacheContextValid(startEpoch, targetLang)) {
            ComponentTranslator.clearMultiSpanCache();
            TextLayout.clearWrapCache();
            TranslationManager.bumpLayoutGeneration();
            TranslationManager.saveDiskCache();
            BilingualSearchManager.requestDelayedSync(false);
        }

        if (!SHOULD_CANCEL && !aborted) {
            sendChat(client, "§a[AnonymousTranslator] 🎉 อัปเกรดคำแปลด้วย AI เสร็จสิ้น! (อัปเกรดสำเร็จ §e" + upgradedCount + " §aรายการ)");
            SoundNotificationHelper.notifySuccess("อัปเกรดด้วย AI เสร็จสิ้น", "อัปเกรดสำเร็จ " + upgradedCount + " รายการ");
        }
    }

    private static List<List<String>> executeUpgradeRound(
            List<List<TranslationManager.UpgradeCandidate>> chunks, String targetLang
    ) {
        if (chunks.size() == 1) {
            return List.of(translateSingleUpgradeChunk(chunks.get(0), targetLang));
        }
        List<CompletableFuture<List<String>>> futures = new ArrayList<>(chunks.size());
        for (List<TranslationManager.UpgradeCandidate> chunk : chunks) {
            futures.add(CompletableFuture.supplyAsync(() -> {
                if (SHOULD_CANCEL) return null;
                return translateSingleUpgradeChunk(chunk, targetLang);
            }, CLOUD_POOL));
        }
        List<List<String>> results = new ArrayList<>(chunks.size());
        for (CompletableFuture<List<String>> f : futures) {
            results.add(f.join());
        }
        return results;
    }

    private static List<String> translateSingleUpgradeChunk(
            List<TranslationManager.UpgradeCandidate> chunk, String targetLang
    ) {
        List<AICascadeManager.TranslationEntry> entries = new ArrayList<>(chunk.size());
        for (TranslationManager.UpgradeCandidate item : chunk) {
            entries.add(new AICascadeManager.TranslationEntry(item.context(), item.sourceText()));
        }
        return AICascadeManager.translateBatchAiOnly(entries, targetLang);
    }

    private static void sendChat(Minecraft mc, String msg) {
        if (mc == null) return;
        mc.execute(() -> {
            if (mc.player != null) {
                mc.player.sendSystemMessage(TextLayout.preservedLiteral(msg));
            }
        });
    }
}