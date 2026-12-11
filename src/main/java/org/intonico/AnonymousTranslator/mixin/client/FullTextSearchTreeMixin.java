package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.searchtree.FullTextSearchTree;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FullTextSearchTree.class)
public class FullTextSearchTreeMixin {

    @Inject(method = "refresh()V", at = @At("HEAD"), require = 0)
    private void anonymoustranslator$pushSearchIndex(CallbackInfo ci) {
        BilingualSearchManager.pushIndexing();
    }

    @Inject(method = "refresh()V", at = @At("RETURN"), require = 0)
    private void anonymoustranslator$popSearchIndex(CallbackInfo ci) {
        BilingualSearchManager.popIndexing();
    }
}