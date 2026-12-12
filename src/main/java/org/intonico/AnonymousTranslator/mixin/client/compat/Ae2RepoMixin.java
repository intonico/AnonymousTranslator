// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/Ae2RepoMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"appeng.client.gui.me.common.Repo"}, remap = false)
public class Ae2RepoMixin {

    @Inject(method = {"updateView()V"}, at = {@At("HEAD")}, remap = false, require = 0)
    private void anonymoustranslator$beforeUpdateView(CallbackInfo ci) {
        BilingualSearchManager.pushIndexing();
    }

    @Inject(method = {"updateView()V"}, at = {@At("RETURN")}, remap = false, require = 0)
    private void anonymoustranslator$afterUpdateView(CallbackInfo ci) {
        BilingualSearchManager.popIndexing();
    }
}