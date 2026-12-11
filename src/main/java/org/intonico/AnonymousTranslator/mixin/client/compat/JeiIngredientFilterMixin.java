package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"mezz.jei.gui.ingredients.IngredientFilter"}, remap = false)
public class JeiIngredientFilterMixin {

    @Inject(method = {"rebuildItemFilter()V", "rebuildFilter()V"}, at = @At("HEAD"), remap = false, require = 0)
    private void anonymoustranslator$onRebuild(CallbackInfo ci) {
        BilingualSearchManager.registerJeiFilter(this);
    }

    @Inject(method = {"addIngredient"}, at = @At("HEAD"), remap = false, require = 0)
    private void anonymoustranslator$beforeAddIngredient(@Coerce Object element, CallbackInfo ci) {
        BilingualSearchManager.registerJeiFilter(this);
        BilingualSearchManager.pushIndexing();
    }

    @Inject(method = {"addIngredient"}, at = @At("RETURN"), remap = false, require = 0)
    private void anonymoustranslator$afterAddIngredient(@Coerce Object element, CallbackInfo ci) {
        BilingualSearchManager.popIndexing();
    }
}