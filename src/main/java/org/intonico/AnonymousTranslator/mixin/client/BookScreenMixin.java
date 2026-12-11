package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BookViewScreen.class)
public abstract class BookScreenMixin {

    @Shadow
    private int cachedPage;

    @Unique
    private int anonymoustranslator$layoutGeneration = -1;

    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void anonymoustranslator$invalidateBookCache(CallbackInfo ci) {
        int currentGeneration = TranslationManager.layoutGeneration();
        if (this.anonymoustranslator$layoutGeneration != currentGeneration) {
            this.anonymoustranslator$layoutGeneration = currentGeneration;
            this.cachedPage = -1;
        }
    }
}