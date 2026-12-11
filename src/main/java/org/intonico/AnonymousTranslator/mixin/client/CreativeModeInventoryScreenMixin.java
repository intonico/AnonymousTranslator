package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreativeModeInventoryScreen.class)
public class CreativeModeInventoryScreenMixin {

    @Inject(method = "init()V", at = @At("RETURN"), require = 0)
    private void anonymoustranslator$onInit(CallbackInfo ci) {
        BilingualSearchManager.refreshCreativeSearchIfNeeded(false);
    }

    @Inject(method = "refreshSearchResults()V", at = @At("HEAD"), require = 0)
    private void anonymoustranslator$beforeRefreshSearch(CallbackInfo ci) {
        BilingualSearchManager.refreshCreativeSearchIfNeeded(false);
    }
}