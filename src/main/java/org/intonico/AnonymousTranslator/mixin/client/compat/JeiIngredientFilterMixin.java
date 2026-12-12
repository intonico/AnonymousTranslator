// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/JeiIngredientFilterMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"mezz.jei.gui.ingredients.IngredientFilter"}, remap = false)
public class JeiIngredientFilterMixin {

    @Inject(method = {"rebuildItemFilter()V", "rebuildFilter()V"}, at = @At("HEAD"), remap = false, require = 0)
    private void anonymoustranslator$onRebuildStart(CallbackInfo ci) {
        BilingualSearchManager.registerJeiFilter(this);
        BilingualSearchManager.pushIndexing();
    }

    @Inject(method = {"addIngredient"}, at = @At("HEAD"), remap = false, require = 0)
    private void anonymoustranslator$beforeAddIngredient(CallbackInfo ci) {
        BilingualSearchManager.registerJeiFilter(this);
        BilingualSearchManager.pushIndexing();
    }
}