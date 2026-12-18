package org.intonico.anonymoustranslator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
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

public final class PrefetchManager {

    public enum Scope {
        ALL("ทั้งหมด"),
        LANG("ไฟล์ภาษาของม็อด (Lang)"),
        ITEMS("ชื่อไอเทมและบล็อก"),
        QUESTS("เควสต์ (FTB Quests)"),
        BOOKS("หนังสือคู่มือ (Patchouli/GuideME)"),
        ADVANCEMENTS("ความก้าวหน้า (Advancements)");

        public final String displayName;

        Scope(String displayName) {
            this.displayName = displayName;
        }
    }

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AnonymousTranslator-Prefetch");
        t.setDaemon(true);
        return t;
    });

    private static final ExecutorService CLOUD_POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "AnonymousTranslator-PrefetchCloud");
        t.setDaemon(true);
        return t;
    });

    private static final AtomicBoolean IS_RUNNING = new AtomicBoolean(false);
    private static volatile boolean SHOULD_CANCEL = false;

    private PrefetchManager() {}

    public static boolean isRunning() {
        return IS_RUNNING.get();
    }

    public static void startPrefetch() {
        startPrefetch(Scope.ALL, null, false, false, false);
    }

    public static void startPrefetch(Scope scope) {
        startPrefetch(scope, null, false, false, false);
    }

    public static void startPrefetchMod(String modId, Scope scope, boolean aiOnly, boolean dryRun) {
        startPrefetch(scope, modId, aiOnly, dryRun, false);
    }

    public static void startPrefetchMissing(boolean aiOnly) {
        startPrefetch(Scope.ALL, null, aiOnly, false, true);
    }

    public static void startPrefetchEstimate(Scope scope, String modFilter) {
        startPrefetch(scope, modFilter, false, true, false);
    }

    public static void startPrefetch(Scope scope, String modFilter, boolean aiOnly, boolean dryRun, boolean retryMissing) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        String cleanMod = (modFilter == null || modFilter.isBlank()) ? null : modFilter.trim().toLowerCase(Locale.ROOT);

        if (!AnonymousTranslatorConfig.get().enabled) {
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§c[AnonymousTranslator] ม็อดถูกปิดใช้งานอยู่ กรุณาเปิดใช้งานก่อน"));
            return;
        }

        String targetGoogleLang = TranslationManager.getGoogleLang();
        if (targetGoogleLang == null || targetGoogleLang.isBlank() || "en".equalsIgnoreCase(targetGoogleLang)) {
            client.player.sendSystemMessage(TextLayout.preservedLiteral(
                    "§c[AnonymousTranslator] ยังไม่ได้เลือกภาษาเป้าหมาย (ตอนนี้เป็นภาษาอังกฤษ) — เปลี่ยนภาษาเกมเป็น §aภาษาไทย §cหรือตั้ง §e\"targetLanguage\": \"th_th\" §cใน config.json ก่อนครับ"
            ));
            return;
        }

        if (cleanMod != null && ModFilterManager.isNamespaceIgnored(cleanMod)) {
            client.player.sendSystemMessage(TextLayout.preservedLiteral(
                    "§c[AnonymousTranslator] ม็อด '" + cleanMod + "' อยู่ในรายชื่อยกเว้น (ignoredMods) กรุณานำออกก่อนสั่ง Prefetch"
            ));
            return;
        }

        if (aiOnly && !dryRun && !AICascadeManager.hasReadyNonGoogleProvider()) {
            client.player.sendSystemMessage(TextLayout.preservedLiteral(
                    "§c[AnonymousTranslator] โหมด AI-Only ต้องเปิด Local AI หรือกรอก API Key ก่อน (ตั้งค่าที่ §e/at config§c)"
            ));
            return;
        }

        String label = buildLabel(scope, cleanMod, aiOnly, retryMissing);

        if (dryRun) {
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§e[AnonymousTranslator] 📊 กำลังประเมินจำนวนข้อความ (" + label + ")..."));
            try {
                PrefetchScanner.Snapshot snapshot = PrefetchScanner.captureSnapshot(client, scope, cleanMod);
                CompletableFuture.runAsync(() -> runEstimateReport(client, snapshot, scope, cleanMod, label));
            } catch (Throwable t) {
                client.player.sendSystemMessage(TextLayout.preservedLiteral("§c[AnonymousTranslator] ประเมินข้อมูลไม่สำเร็จ: " + t.getMessage()));
            }
            return;
        }

        if (CacheUpgradeManager.isRunning()) {
            client.player.sendSystemMessage(TextLayout.preservedLiteral(
                    "§e[AnonymousTranslator] กำลังอัปเกรดคำแปลด้วย AI อยู่! กรุณารอให้เสร็จหรือพิมพ์ §c/at upgrade cancel §eก่อนเริ่ม Prefetch"
            ));
            return;
        }

        if (!IS_RUNNING.compareAndSet(false, true)) {
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§e[AnonymousTranslator] การแปลล่วงหน้ากำลังทำงานอยู่แล้ว! (พิมพ์ §c/at prefetch cancel §eเพื่อหยุด)"));
            return;
        }

        if (CacheUpgradeManager.isRunning()) {
            IS_RUNNING.set(false);
            client.player.sendSystemMessage(TextLayout.preservedLiteral(
                    "§e[AnonymousTranslator] กำลังอัปเกรดคำแปลด้วย AI อยู่! กรุณารอให้เสร็จหรือพิมพ์ §c/at upgrade cancel §eก่อนเริ่ม Prefetch"
            ));
            return;
        }

        if (retryMissing) {
            TranslationManager.clearTransientFailures();
        }
        if ("minecraft".equals(cleanMod) && !AnonymousTranslatorConfig.get().translateVanilla) {
            client.player.sendSystemMessage(TextLayout.preservedLiteral(
                    "§e[AnonymousTranslator] หมายเหตุ: คุณปิด 'แปล Vanilla' อยู่ (แปลแคชล่วงหน้าได้ แต่ต้องเปิด 'แปล Vanilla' ใน Config จึงจะแสดงในเกม)"
            ));
        }

        int startEpoch = TranslationManager.cacheEpoch();
        SHOULD_CANCEL = false;
        client.player.sendSystemMessage(TextLayout.preservedLiteral("§e[AnonymousTranslator] 🔍 กำลังสแกนหาข้อความ (" + label + ")..."));

        try {
            PrefetchScanner.Snapshot snapshot = PrefetchScanner.captureSnapshot(client, scope, cleanMod);

            WORKER.execute(() -> {
                try {
                    runPrefetchProcess(client, snapshot, scope, cleanMod, aiOnly, label, startEpoch, targetGoogleLang);
                } catch (Exception e) {
                    AnonymousTranslator.LOGGER.error("[{}] เกิดข้อผิดพลาดขณะทำการ Prefetch", AnonymousTranslator.DISPLAY_NAME, e);
                    sendChat(client, "§c[AnonymousTranslator] การแปลล่วงหน้าขัดข้อง: " + e.getMessage());
                    SoundNotificationHelper.notifyWarning("Prefetch ขัดข้อง", String.valueOf(e.getMessage()));
                } finally {
                    TranslationStatusHud.clearBackgroundProgress();
                    IS_RUNNING.set(false);
                }
            });
        } catch (Throwable t) {
            TranslationStatusHud.clearBackgroundProgress();
            IS_RUNNING.set(false);
            AnonymousTranslator.LOGGER.error("[{}] สแกนข้อมูลก่อนเริ่ม Prefetch ไม่สำเร็จ", AnonymousTranslator.DISPLAY_NAME, t);
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§c[AnonymousTranslator] สแกนข้อมูลไม่สำเร็จ: " + t.getMessage()));
        }
    }

    public static void cancelPrefetch() {
        Minecraft client = Minecraft.getInstance();
        if (!IS_RUNNING.get()) {
            if (client.player != null) {
                client.player.sendSystemMessage(TextLayout.preservedLiteral("§7[AnonymousTranslator] ไม่มีการแปลล่วงหน้าที่กำลังทำงานอยู่"));
            }
            return;
        }
        SHOULD_CANCEL = true;
        if (client.player != null) {
            client.player.sendSystemMessage(TextLayout.preservedLiteral("§c[AnonymousTranslator] ⏹ กำลังสั่งหยุดการแปลล่วงหน้า..."));
        }
    }

    private static String buildLabel(Scope scope, String mod, boolean aiOnly, boolean retryMissing) {
        StringBuilder sb = new StringBuilder();
        if (retryMissing) {
            sb.append("เก็บตก/Fail");
        } else {
            sb.append(scope.displayName);
        }
        if (mod != null) {
            sb.append(" [mod: ").append(mod).append(']');
        }
        if (aiOnly) {
            sb.append(" [AI-Only]");
        }
        return sb.toString();
    }

    private static void runEstimateReport(
            Minecraft client, PrefetchScanner.Snapshot snapshot, Scope scope, String mod, String label
    ) {
        try {
            PrefetchScanner.ScanResult scan = PrefetchScanner.scan(snapshot, scope, mod);
            int total = scan.items().size();
            int batchSize = Math.max(1, AICascadeManager.effectiveBatchSize());
            int batches = (total + batchSize - 1) / batchSize;
            int conc = Math.max(1, AICascadeManager.recommendedPrefetchConcurrency());
            double estSecPerRound = AICascadeManager.isLocalPrimary() ? 3.5 : (AICascadeManager.hasReadyNonGoogleProvider() ? 1.8 : 1.2);
            long estSeconds = Math.round(((double) batches / conc) * estSecPerRound);

            sendChat(client, "§6=== 📊 ผลการประเมิน Prefetch (" + label + ") ===");
            sendChat(client, "  §7• ข้อความที่ยังต้องแปล: §e" + String.format("%,d", total) + " §7ข้อความ "
                    + "§8(Lang: " + scan.langCount()
                    + ", Quests: " + scan.questCount()
                    + ", Books: " + scan.bookCount()
                    + ", Adv: " + scan.advancementCount() + ")");
            if (scan.skippedExistingTarget() > 0) {
                sendChat(client, "  §7• ข้ามข้อความที่มีไฟล์แปลแล้ว: §a" + String.format("%,d", scan.skippedExistingTarget()) + " §7รายการ");
            }
            if (total > 0) {
                sendChat(client, "  §7• จำนวนชุดโดยประมาณ: §b" + batches + " §7ชุด (Batch " + batchSize + ", ขนาน " + conc + "x) — เวลาประมาณ ~§f" + formatEta(estSeconds));
            } else {
                sendChat(client, "  §a✔ แปลครบ 100% แล้ว!");
            }
        } catch (Exception e) {
            sendChat(client, "§c[AnonymousTranslator] ประเมินไม่สำเร็จ: " + e.getMessage());
        }
    }

    private static void runPrefetchProcess(
            Minecraft client,
            PrefetchScanner.Snapshot snapshot,
            Scope scope,
            String mod,
            boolean aiOnly,
            String label,
            int startEpoch,
            String targetLang
    ) throws Exception {
        if (!TranslationManager.isCacheContextValid(startEpoch, targetLang)) {
            sendChat(client, "§e[AnonymousTranslator] ⏹ หยุดการแปลล่วงหน้าอัตโนมัติ (มีการเปลี่ยนภาษาหรือล้างแคชระหว่างทำงาน)");
            return;
        }

        PrefetchScanner.ScanResult scan = PrefetchScanner.scan(snapshot, scope, mod);
        List<PrefetchScanner.PrefetchItem> items = new ArrayList<>(scan.items());
        int total = items.size();

        if (scan.skippedExistingTarget() > 0) {
            sendChat(client, "§7[AnonymousTranslator] ข้ามข้อความที่มีคำแปลภาษาปลายทางอยู่แล้ว: §f" + scan.skippedExistingTarget() + " §7รายการ");
        }

        if (total == 0) {
            sendChat(client, "§a[AnonymousTranslator] ข้อความในหมวด '" + label + "' ถูกแปลและเก็บไว้ในแคชครบ 100% แล้ว!");
            return;
        }

        items.sort(Comparator.comparing(PrefetchScanner.PrefetchItem::context, String.CASE_INSENSITIVE_ORDER));

        sendChat(client, "§b[AnonymousTranslator] สแกนพบข้อความที่ต้องแปล (" + label + "): §e" + total + " §bข้อความ "
                + "§7(Lang: " + scan.langCount()
                + ", Quests: " + scan.questCount()
                + ", Books: " + scan.bookCount()
                + ", Adv: " + scan.advancementCount() + ")");
        sendChat(client, "§7(ระบบกำลังแปลในพื้นหลัง คุณสามารถเล่นเกมต่อได้ตามปกติ)");

        long startMs = System.currentTimeMillis();
        String hudTask = (mod != null) ? ("Prefetch:" + mod) : ("Prefetch:" + scope.name().toLowerCase(Locale.ROOT));
        TranslationStatusHud.setBackgroundProgress(hudTask, 0, total, 0.0);

        int completed = 0;
        int savedCount = 0;
        int savedSinceLastFlush = 0;
        int skippedBatches = 0;
        int consecutiveHardFailures = 0;
        boolean abortedByLimit = false;
        boolean abortedByContextChange = false;

        int i = 0;
        while (i < total) {
            if (!TranslationManager.isCacheContextValid(startEpoch, targetLang)) {
                abortedByContextChange = true;
                break;
            }
            if (SHOULD_CANCEL) {
                sendChat(client, "§c[AnonymousTranslator] การแปลล่วงหน้าถูกยกเลิก (ประมวลผลไป " + completed + "/" + total + " ข้อความ)");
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
                sendChat(client, "§c[AnonymousTranslator] การแปลล่วงหน้าถูกยกเลิก (ประมวลผลไป " + completed + "/" + total + " ข้อความ)");
                break;
            }

            if (aiOnly && !AICascadeManager.hasReadyNonGoogleProvider()) {
                abortedByLimit = true;
                sendChat(client, "§c[AnonymousTranslator] ⚠ AI ทุกตัวติด Cooldown หรือไม่พร้อมใช้งาน จึงหยุดโหมด AI-Only (บันทึกแล้ว " + savedCount + " ข้อความ)");
                SoundNotificationHelper.notifyWarning("Prefetch หยุดชั่วคราว", "AI ติด Cooldown (บันทึกแล้ว " + savedCount + ")");
                break;
            }

            if (!aiOnly && GoogleTranslator.isBackingOff() && !AICascadeManager.hasReadyNonGoogleProvider()) {
                if (!waitOutBackoff(client, completed, total, startEpoch, targetLang)) {
                    if (!TranslationManager.isCacheContextValid(startEpoch, targetLang)) {
                        abortedByContextChange = true;
                    } else {
                        sendChat(client, "§c[AnonymousTranslator] การแปลล่วงหน้าถูกยกเลิกขณะรอโควต้า (บันทึกแล้ว " + savedCount + " ข้อความ)");
                    }
                    break;
                }
                continue;
            }

            int batchSize = Math.max(1, AICascadeManager.effectiveBatchSize());
            int concurrency = AICascadeManager.recommendedPrefetchConcurrency();

            List<List<PrefetchScanner.PrefetchItem>> roundChunks = new ArrayList<>(concurrency);
            int cursor = i;
            for (int c = 0; c < concurrency && cursor < total; c++) {
                int end = Math.min(cursor + batchSize, total);
                roundChunks.add(items.subList(cursor, end));
                cursor = end;
            }

            List<AICascadeManager.BatchResult> roundResults = executePrefetchRound(roundChunks, targetLang, aiOnly);

            if (!TranslationManager.isCacheContextValid(startEpoch, targetLang)) {
                abortedByContextChange = true;
                break;
            }

            boolean allNull = true;
            for (AICascadeManager.BatchResult r : roundResults) {
                if (r != null && r.translations() != null) {
                    allNull = false;
                    break;
                }
            }

            if (allNull) {
                if (!aiOnly && GoogleTranslator.isBackingOff() && !AICascadeManager.hasReadyNonGoogleProvider()) {
                    continue;
                }
                consecutiveHardFailures++;
                if (consecutiveHardFailures >= 3) {
                    abortedByLimit = true;
                    sendChat(client, "§c[AnonymousTranslator] ⚠ หยุดการแปลล่วงหน้าชั่วคราวเนื่องจากตัวแปลเชื่อมต่อไม่ได้ (บันทึกสิ่งที่แปลไปแล้ว " + savedCount + " ข้อความ)");
                    SoundNotificationHelper.notifyWarning("Prefetch หยุดชั่วคราว", "ตัวแปลไม่ตอบสนอง (บันทึกแล้ว " + savedCount + ")");
                    break;
                }
                skippedBatches += roundChunks.size();
                for (List<PrefetchScanner.PrefetchItem> chunk : roundChunks) {
                    completed += chunk.size();
                }
                i = cursor;
                Thread.sleep(1500L);
                continue;
            }

            consecutiveHardFailures = 0;
            int prevCompleted = completed;

            for (int cIdx = 0; cIdx < roundChunks.size(); cIdx++) {
                if (!TranslationManager.isCacheContextValid(startEpoch, targetLang)) {
                    abortedByContextChange = true;
                    break;
                }
                List<PrefetchScanner.PrefetchItem> currentChunk = roundChunks.get(cIdx);
                AICascadeManager.BatchResult batchRes = roundResults.get(cIdx);
                List<String> translatedList = (batchRes == null) ? null : batchRes.translations();
                boolean[] fromAi = (batchRes == null) ? null : batchRes.fromAi();

                if (translatedList == null) {
                    skippedBatches++;
                    completed += currentChunk.size();
                    continue;
                }

                for (int k = 0; k < currentChunk.size(); k++) {
                    PrefetchScanner.PrefetchItem item = currentChunk.get(k);
                    String trans = (k < translatedList.size()) ? translatedList.get(k) : null;

                    if (trans != null && !trans.isBlank()) {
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
                            String tier = (aiOnly || (fromAi != null && k < fromAi.length && fromAi[k]))
                                    ? TranslationManager.SOURCE_AI
                                    : TranslationManager.SOURCE_GOOGLE;
                            TranslationManager.putCacheWithSource(item.cacheKey(), cleaned, tier);
                            savedCount++;
                            savedSinceLastFlush++;
                        }
                    }
                }
                completed += currentChunk.size();
            }

            if (abortedByContextChange) {
                break;
            }

            i = cursor;

            double elapsedSec = Math.max(0.5, (System.currentTimeMillis() - startMs) / 1000.0);
            TranslationStatusHud.setBackgroundProgress(hudTask, completed, total, completed / elapsedSec);

            if (savedSinceLastFlush >= 150) {
                savedSinceLastFlush = 0;
                ComponentTranslator.clearMultiSpanCache();
                TextLayout.clearWrapCache();
                TranslationManager.bumpLayoutGeneration();
                TranslationManager.saveDiskCache();
            }

            int percent = (int) (((double) completed / total) * 100);
            int finalCompleted = completed;
            if ((completed / 25 != prevCompleted / 25) || completed >= total) {
                client.execute(() -> {
                    if (client.player != null) {
                        client.player.displayClientMessage(
                                TextLayout.preservedLiteral("§e[AnonymousTranslator] §aกำลังแปล (" + label + "): " + finalCompleted + "/" + total + " §7(" + percent + "%)"),
                                true
                        );
                    }
                });
            }

            long pauseMs = Math.max(concurrency > 1 ? 120L : 250L, AnonymousTranslatorConfig.get().requestDelayMs);
            Thread.sleep(pauseMs);
        }

        if (abortedByContextChange) {
            sendChat(client, "§e[AnonymousTranslator] ⏹ หยุดการแปลล่วงหน้าอัตโนมัติ (มีการเปลี่ยนภาษาหรือล้างแคชระหว่างทำงาน)");
            return;
        }

        if (savedCount > 0 && TranslationManager.isCacheContextValid(startEpoch, targetLang)) {
            ComponentTranslator.clearMultiSpanCache();
            TextLayout.clearWrapCache();
            TranslationManager.bumpLayoutGeneration();
            TranslationManager.saveDiskCache();
            BilingualSearchManager.requestDelayedSync(false);
        }

        if (!SHOULD_CANCEL && !abortedByLimit) {
            if (skippedBatches > 0) {
                sendChat(client, "§e[AnonymousTranslator] แปลล่วงหน้า (" + label + ") เสร็จสิ้น (บันทึกเพิ่ม " + savedCount + " ข้อความ, ข้ามชุดที่ขัดข้อง " + skippedBatches + " ชุด)");
            } else {
                sendChat(client, "§a[AnonymousTranslator] 🎉 แปลล่วงหน้า (" + label + ") สำเร็จ! (บันทึกเพิ่ม " + savedCount + " ข้อความ)");
            }
            sendChat(client, "§7พิมพ์คำสั่ง §e/at export §7เพื่อส่งออก Resource Pack ภาษาไทยได้เลย!");
            SoundNotificationHelper.notifySuccess("แปลล่วงหน้าเสร็จสิ้น", label + " (+" + savedCount + " ข้อความ)");
        }
    }

    private static List<AICascadeManager.BatchResult> executePrefetchRound(
            List<List<PrefetchScanner.PrefetchItem>> chunks, String targetLang, boolean aiOnly
    ) {
        if (chunks.size() == 1) {
            return List.of(translateSinglePrefetchChunk(chunks.get(0), targetLang, aiOnly));
        }
        List<CompletableFuture<AICascadeManager.BatchResult>> futures = new ArrayList<>(chunks.size());
        for (List<PrefetchScanner.PrefetchItem> chunk : chunks) {
            futures.add(CompletableFuture.supplyAsync(() -> {
                if (SHOULD_CANCEL) return null;
                return translateSinglePrefetchChunk(chunk, targetLang, aiOnly);
            }, CLOUD_POOL));
        }
        List<AICascadeManager.BatchResult> results = new ArrayList<>(chunks.size());
        for (CompletableFuture<AICascadeManager.BatchResult> f : futures) {
            results.add(f.join());
        }
        return results;
    }

    private static AICascadeManager.BatchResult translateSinglePrefetchChunk(
            List<PrefetchScanner.PrefetchItem> chunk, String targetLang, boolean aiOnly
    ) {
        List<AICascadeManager.TranslationEntry> entriesBatch = new ArrayList<>(chunk.size());
        for (PrefetchScanner.PrefetchItem item : chunk) {
            entriesBatch.add(new AICascadeManager.TranslationEntry(item.context(), item.sourceText()));
        }
        if (aiOnly) {
            List<String> aiOut = AICascadeManager.translateBatchAiOnly(entriesBatch, targetLang);
            if (aiOut == null) return null;
            boolean[] flags = new boolean[aiOut.size()];
            Arrays.fill(flags, true);
            return new AICascadeManager.BatchResult(aiOut, flags);
        }
        return AICascadeManager.translateBatchDetailed(entriesBatch, targetLang);
    }

    private static boolean waitOutBackoff(
            Minecraft client, int completed, int total, int startEpoch, String targetLang
    ) throws InterruptedException {
        long lastMsgMs = 0L;
        while (!SHOULD_CANCEL
                && TranslationManager.isCacheContextValid(startEpoch, targetLang)
                && GoogleTranslator.isBackingOff()
                && !AICascadeManager.hasReadyNonGoogleProvider()) {
            long now = System.currentTimeMillis();
            if (now - lastMsgMs >= 3000L) {
                lastMsgMs = now;
                long sec = (GoogleTranslator.getBackoffRemainingMs() + 999L) / 1000L;
                client.execute(() -> {
                    if (client.player != null) {
                        client.player.displayClientMessage(
                                TextLayout.preservedLiteral("§e[AnonymousTranslator] ⏸ รอโควต้า Google " + sec + " วิ (" + completed + "/" + total + ") — พิมพ์ §c/at prefetch cancel §eเพื่อยกเลิก"),
                                true
                        );
                    }
                });
            }
            Thread.sleep(500L);
        }
        return !SHOULD_CANCEL && TranslationManager.isCacheContextValid(startEpoch, targetLang);
    }

    private static String formatEta(long sec) {
        if (sec < 60L) return sec + " วินาที";
        long mins = sec / 60L;
        long rem = sec % 60L;
        if (mins < 60L) return mins + " นาที " + rem + " วินาที";
        return (mins / 60L) + " ชั่วโมง " + (mins % 60L) + " นาที";
    }

    private static void sendChat(Minecraft client, String msg) {
        client.execute(() -> {
            if (client.player != null) {
                client.player.sendSystemMessage(TextLayout.preservedLiteral(msg));
            }
        });
    }
}