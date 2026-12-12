// --- START OF FILE main/java/org/intonico/anonymoustranslator/client/TranslationStatusHud.java ---

package org.intonico.anonymoustranslator.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.intonico.anonymoustranslator.AnonymousTranslator;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.GoogleTranslator;
import org.intonico.anonymoustranslator.ModFilterManager;
import org.intonico.anonymoustranslator.TranslationManager;

@Mod.EventBusSubscriber(modid = AnonymousTranslator.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TranslationStatusHud {

    private static volatile int activeQueueCount = 0;
    private static volatile String activeProvider = "";
    private static volatile long activityExpireMs = 0L;
    private static volatile String warningText = "";
    private static volatile long warningExpireMs = 0L;

    private static volatile String bgTaskLabel = "";
    private static volatile int bgCompleted = 0;
    private static volatile int bgTotal = 0;
    private static volatile double bgRatePerSec = 0.0;
    private static volatile long bgLastUpdateMs = 0L;

    private TranslationStatusHud() {}

    public static void setActiveQueueCount(int count) {
        activeQueueCount = Math.max(0, count);
        if (count > 0) {
            activityExpireMs = System.currentTimeMillis() + 2000L;
        }
    }

    public static void recordProviderSuccess(String provider) {
        if (provider != null && !provider.isBlank()) {
            activeProvider = provider;
            activityExpireMs = System.currentTimeMillis() + 3500L;
        }
    }

    public static void reportWarning(String warning) {
        if (warning != null && !warning.isBlank()) {
            warningText = warning;
            warningExpireMs = System.currentTimeMillis() + 6500L;
        }
    }

    public static void setBackgroundProgress(String taskLabel, int completed, int total, double itemsPerSec) {
        bgTaskLabel = (taskLabel == null) ? "" : taskLabel;
        bgCompleted = Math.max(0, completed);
        bgTotal = Math.max(0, total);
        bgRatePerSec = Math.max(0.0, itemsPerSec);
        bgLastUpdateMs = System.currentTimeMillis();
    }

    public static void clearBackgroundProgress() {
        bgTaskLabel = "";
        bgCompleted = 0;
        bgTotal = 0;
        bgRatePerSec = 0.0;
        bgLastUpdateMs = 0L;
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) {
            return;
        }
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        if (!cfg.enabled || !cfg.showStatusHud) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.options.hideGui || mc.options.renderDebug || mc.font == null) {
            return;
        }
        if (mc.screen instanceof HudLayoutEditorScreen) {
            return;
        }
        if (mc.screen != null && ModFilterManager.isScreenProtected(mc.screen) && !(mc.screen instanceof ChatScreen)) {
            return;
        }

        long now = System.currentTimeMillis();
        long googleWaitSec = (GoogleTranslator.getBackoffRemainingMs() + 999L) / 1000L;
        boolean showWarning = (now < warningExpireMs && !warningText.isBlank()) || googleWaitSec > 0;
        int queued = activeQueueCount;
        boolean showActivity = queued > 0 || now < activityExpireMs;
        boolean showBgProgress = bgTotal > 0 && (now - bgLastUpdateMs) < 15_000L;
        boolean paused = TranslationManager.isPaused();

        if (!showWarning && !showActivity && !showBgProgress && !paused) {
            return;
        }

        List<String> lines = new ArrayList<>(4);

        if (paused) {
            lines.add("§e⏸ พักแปลอัตโนมัติ §7(ใช้แคชเดิม)");
        } else if (showActivity) {
            String providerPart = activeProvider.isBlank() ? "" : " §7• §b" + activeProvider;
            if (queued > 0 && googleWaitSec > 0) {
                lines.add("§e⏸ พักรอโควต้า Google " + googleWaitSec + "วิ §7(" + queued + " คิว)");
            } else {
                lines.add((queued > 0)
                        ? "§e🌐 กำลังแปล §f(" + queued + " คิว)" + providerPart
                        : "§a✔ แปลเรียบร้อย" + providerPart);
            }
        }

        if (showBgProgress) {
            int pct = (bgTotal > 0) ? Math.min(100, (int) (((double) bgCompleted / bgTotal) * 100.0)) : 0;
            String label = bgTaskLabel.isBlank() ? "กำลังทำงาน" : bgTaskLabel;
            lines.add("§b⚡ " + label + ": §f" + bgCompleted + "/" + bgTotal + " §7(" + pct + "%)");
            if (bgRatePerSec >= 0.1 && bgCompleted < bgTotal) {
                long etaSec = Math.round((bgTotal - bgCompleted) / bgRatePerSec);
                lines.add(String.format(Locale.ROOT, "§7ความเร็ว: §a%.1f/วิ §7• เหลือ ~%s", bgRatePerSec, formatDuration(etaSec)));
            }
        }

        if (now < warningExpireMs && !warningText.isBlank()) {
            lines.add("§6⚠ " + warningText);
        } else if (googleWaitSec > 0 && !showActivity) {
            lines.add("§6⚠ Google พักรอโควต้า (" + googleWaitSec + " วิ)");
        }

        if (lines.isEmpty()) {
            return;
        }

        int beneficialCount = 0;
        int nonBeneficialCount = 0;
        if (mc.player != null) {
            for (MobEffectInstance effect : mc.player.getActiveEffects()) {
                if (effect.showIcon()) {
                    if (effect.getEffect().isBeneficial()) {
                        beneficialCount++;
                    } else {
                        nonBeneficialCount++;
                    }
                }
            }
        }

        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        UiLayoutManager.HudBoxLayout hudLayout = UiLayoutManager.getStatusHudLayout();

        int[] rawSize = measureBox(mc, lines, showBgProgress);
        UiLayoutManager.HudRect rect = UiLayoutManager.computeHudBounds(
                hudLayout, screenW, screenH, rawSize[0], rawSize[1], 0
        );
        if (cfg.hudAvoidEffects && (beneficialCount > 0 || nonBeneficialCount > 0)) {
            rect = applyPotionAvoidance(mc, rect, screenW, screenH, beneficialCount, nonBeneficialCount);
        }

        renderStatusBox(
                event.getGuiGraphics(),
                mc,
                lines,
                rawSize[0],
                rawSize[1],
                rect,
                showBgProgress,
                bgCompleted,
                bgTotal,
                showWarning,
                paused,
                false
        );
    }

    public static UiLayoutManager.HudRect applyPotionAvoidance(
            Minecraft mc,
            UiLayoutManager.HudRect rect,
            int screenW,
            int screenH,
            int beneficialCount,
            int nonBeneficialCount
    ) {
        if (beneficialCount <= 0 && nonBeneficialCount <= 0) {
            return rect;
        }

        if (mc != null && mc.screen instanceof EffectRenderingInventoryScreen<?> effScreen && effScreen.canSeeEffects()) {
            int invEffectsX = effScreen.getGuiLeft() + effScreen.getXSize() + 2;
            int availW = screenW - invEffectsX;
            if (availW < 32) {
                return rect;
            }
            int effW = (availW >= 120) ? 120 : 32;
            int totalEffects = beneficialCount + nonBeneficialCount;
            int step = (totalEffects > 5) ? (132 / Math.max(1, totalEffects - 1)) : 33;
            int effTop = effScreen.getGuiTop();
            int effBottom = effTop + (totalEffects - 1) * step + 32;
            int effRight = Math.min(screenW, invEffectsX + effW);

            if (!rectsOverlap(rect.x(), rect.y(), rect.width(), rect.height(),
                    invEffectsX - 2, effTop - 2, effRight + 2, effBottom + 2)) {
                return rect;
            }

            int aboveY = effTop - rect.height() - 4;
            if (aboveY >= 2) {
                return new UiLayoutManager.HudRect(rect.x(), aboveY, rect.width(), rect.height(), rect.scale(), rect.anchor());
            }
            int belowY = effBottom + 4;
            if (belowY + rect.height() <= screenH - 2) {
                return new UiLayoutManager.HudRect(rect.x(), belowY, rect.width(), rect.height(), rect.scale(), rect.anchor());
            }
            return rect;
        }

        int yBase = (mc != null && mc.isDemo()) ? 16 : 1;
        int minAvoidY = rect.y();
        boolean overlapsAny = false;

        if (beneficialCount > 0) {
            int row1Left = Math.max(0, screenW - beneficialCount * 25 - 2);
            int row1Top = yBase;
            int row1Bottom = yBase + 25;
            if (rectsOverlap(rect.x(), rect.y(), rect.width(), rect.height(),
                    row1Left, row1Top - 2, screenW, row1Bottom + 2)) {
                overlapsAny = true;
                minAvoidY = Math.max(minAvoidY, row1Bottom + 4);
            }
        }

        if (nonBeneficialCount > 0) {
            int row2Left = Math.max(0, screenW - nonBeneficialCount * 25 - 2);
            int row2Top = yBase + 26;
            int row2Bottom = yBase + 51;
            int checkTop = Math.max(rect.y(), minAvoidY);
            if (rectsOverlap(rect.x(), checkTop, rect.width(), rect.height(),
                    row2Left, row2Top - 2, screenW, row2Bottom + 2)) {
                overlapsAny = true;
                minAvoidY = Math.max(minAvoidY, row2Bottom + 4);
            }
        }

        if (!overlapsAny || minAvoidY == rect.y()) {
            return rect;
        }

        int maxY = Math.max(2, screenH - rect.height() - 2);
        int clampedY = Math.min(maxY, minAvoidY);
        return new UiLayoutManager.HudRect(rect.x(), clampedY, rect.width(), rect.height(), rect.scale(), rect.anchor());
    }

    private static boolean rectsOverlap(int ax, int ay, int aw, int ah, int bx1, int by1, int bx2, int by2) {
        return ax < bx2 && (ax + aw) > bx1 && ay < by2 && (ay + ah) > by1;
    }

    public static int[] measureBox(Minecraft mc, List<String> lines, boolean showBgProgress) {
        TranslationManager.pushSkipLiterals();
        try {
            int maxW = 0;
            for (String l : lines) {
                maxW = Math.max(maxW, mc.font.width(l));
            }
            if (showBgProgress) {
                maxW = Math.max(maxW, 132);
            }
            int boxW = maxW + 12;
            int barExtra = showBgProgress ? 6 : 0;
            int boxH = lines.size() * 11 + 6 + barExtra;
            return new int[]{boxW, boxH};
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    public static void renderStatusBox(
            GuiGraphics graphics,
            Minecraft mc,
            List<String> lines,
            int boxW,
            int boxH,
            UiLayoutManager.HudRect rect,
            boolean showBgProgress,
            int completed,
            int total,
            boolean showWarning,
            boolean paused,
            boolean selectedInEditor
    ) {
        TranslationManager.pushSkipLiterals();
        try {
            PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(rect.x(), rect.y(), 0.0f);
            pose.scale(rect.scale(), rect.scale(), 1.0f);

            graphics.fill(0, 0, boxW, boxH, 0xB010121A);
            int borderColor = selectedInEditor
                    ? 0xFFFFFFFF
                    : (showWarning ? 0xAAFFAA00 : (paused ? 0xAAFFCC44 : 0xAA38BDF8));
            graphics.renderOutline(0, 0, boxW, boxH, borderColor);

            int textY = 4;
            for (String l : lines) {
                graphics.drawString(mc.font, l, 6, textY, 0xFFFFFF, true);
                textY += 11;
            }

            if (showBgProgress) {
                int barX = 6;
                int barY = textY + 1;
                int barW = boxW - 12;
                int fillW = (total > 0) ? Math.max(2, (int) (((double) Math.min(completed, total) / total) * barW)) : 0;
                graphics.fill(barX, barY, barX + barW, barY + 3, 0x44FFFFFF);
                graphics.fill(barX, barY, barX + fillW, barY + 3, 0xFF38BDF8);
            }

            pose.popPose();
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    private static String formatDuration(long sec) {
        if (sec < 60L) return sec + " วิ";
        long mins = sec / 60L;
        long remSec = sec % 60L;
        if (mins < 60L) return mins + "น. " + remSec + "วิ";
        long hrs = mins / 60L;
        return hrs + "ชม. " + (mins % 60L) + "น.";
    }
}