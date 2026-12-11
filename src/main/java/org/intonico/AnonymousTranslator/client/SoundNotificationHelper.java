package org.intonico.anonymoustranslator.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;

public final class SoundNotificationHelper {

    private SoundNotificationHelper() {}

    public static void notifySuccess(String title, String message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        mc.execute(() -> {
            AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
            if (cfg.playNotificationSound) {
                try {
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.25f, 0.45f));
                } catch (Throwable ignored) {}
            }
            if (cfg.showNotificationToast) {
                try {
                    SystemToast.add(
                            mc.getToasts(),
                            SystemToast.SystemToastIds.PERIODIC_NOTIFICATION,
                            TextLayout.preservedLiteral("§6[AnonymousTranslator] §a" + title),
                            TextLayout.preservedLiteral("§f" + message)
                    );
                } catch (Throwable ignored) {}
            }
        });
    }

    public static void notifyWarning(String title, String message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        mc.execute(() -> {
            AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
            if (cfg.playNotificationSound) {
                try {
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.get(), 0.9f, 0.4f));
                } catch (Throwable ignored) {}
            }
            if (cfg.showNotificationToast) {
                try {
                    SystemToast.add(
                            mc.getToasts(),
                            SystemToast.SystemToastIds.PERIODIC_NOTIFICATION,
                            TextLayout.preservedLiteral("§6[AnonymousTranslator] §e" + title),
                            TextLayout.preservedLiteral("§f" + message)
                    );
                } catch (Throwable ignored) {}
            }
        });
    }

    public static void playClickSound() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        try {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.get(), 1.0f, 0.3f));
        } catch (Throwable ignored) {}
    }
}