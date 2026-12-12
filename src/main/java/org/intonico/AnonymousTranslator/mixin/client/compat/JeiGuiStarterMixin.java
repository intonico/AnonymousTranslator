// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/JeiGuiStarterMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"mezz.jei.gui.startup.JeiGuiStarter"}, remap = false)
public class JeiGuiStarterMixin {

    @Inject(method = {"start"}, at = @At("HEAD"), remap = false, require = 0)
    private static void anonymoustranslator$beforeStart(CallbackInfo ci) {
        BilingualSearchManager.pushIndexing();
    }

    @Inject(method = {"start"}, at = @At("RETURN"), remap = false, require = 0)
    private static void anonymoustranslator$afterStart(CallbackInfo ci) {
        BilingualSearchManager.popIndexing();
    }
}