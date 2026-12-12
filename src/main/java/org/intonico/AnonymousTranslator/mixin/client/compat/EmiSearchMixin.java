package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"dev.emi.emi.search.EmiSearch"}, remap = false)
public class EmiSearchMixin {

    @Inject(method = {"bake()V"}, at = @At("HEAD"), remap = false, require = 0)
    private static void anonymoustranslator$beforeBake(CallbackInfo ci) {
        BilingualSearchManager.resetIndexing();
        BilingualSearchManager.pushIndexing();
    }

    @Inject(method = {"bake()V"}, at = @At("RETURN"), remap = false, require = 0)
    private static void anonymoustranslator$afterBake(CallbackInfo ci) {
        BilingualSearchManager.popIndexing();
    }
}