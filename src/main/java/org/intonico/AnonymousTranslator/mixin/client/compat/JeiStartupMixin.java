// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/JeiStartupMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"mezz.jei.library.startup.JeiStarter"}, remap = false)
public class JeiStartupMixin {

    @Inject(method = {"start"}, at = @At("HEAD"), remap = false, require = 0)
    private void anonymoustranslator$beforeStart(CallbackInfo ci) {
        BilingualSearchManager.pushIndexing();
    }
}