package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.Minecraft;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.ModFilterManager;
import org.intonico.anonymoustranslator.MultiplayerGuard;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorKeybinds;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftClientMixin {

    @Unique
    private boolean anonymoustranslator$wasPeeking = false;

    @Unique
    private boolean anonymoustranslator$wasScreenProtected = false;

    @Inject(method = "runTick", at = @At("HEAD"))
    private void anonymoustranslator$resetWrap(CallbackInfo ci) {
        TranslationManager.advanceTickEpoch();
        TranslationManager.resetSkipLiterals();
        TranslationManager.resetWrapping();
        TranslationManager.resetVisible();
        TranslationManager.tickAutoSave();
        MultiplayerGuard.tickRefreshOnlinePlayers();
        BilingualSearchManager.resetIndexing();
        BilingualSearchManager.tick();

        boolean peeking = AnonymousTranslatorConfig.get().enabled && AnonymousTranslatorKeybinds.isPeekActive();
        if (peeking != this.anonymoustranslator$wasPeeking) {
            this.anonymoustranslator$wasPeeking = peeking;
            TranslationManager.bumpLayoutGeneration();
        }

        boolean screenProtected = ModFilterManager.isCurrentScreenProtected();
        if (this.anonymoustranslator$wasScreenProtected && !screenProtected) {
            TranslationManager.bumpLayoutGeneration();
        }
        this.anonymoustranslator$wasScreenProtected = screenProtected;
    }
}