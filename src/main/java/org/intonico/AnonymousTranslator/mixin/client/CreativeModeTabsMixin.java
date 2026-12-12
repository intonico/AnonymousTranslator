// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/CreativeModeTabsMixin.java ---

package org.intonico.anonymoustranslator.mixin.client;

import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import net.minecraft.world.item.CreativeModeTabs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CreativeModeTabs.class)
public class CreativeModeTabsMixin {

    @Unique
    private static final ThreadLocal<Integer> anonymoustranslator$depth = ThreadLocal.withInitial(() -> 0);

    @Inject(
            method = "tryRebuildTabContents(Lnet/minecraft/world/flag/FeatureFlagSet;ZLnet/minecraft/core/HolderLookup$Provider;)Z",
            at = @At("HEAD"),
            require = 0
    )
    private static void anonymoustranslator$beforeRebuildTabs(CallbackInfoReturnable<Boolean> cir) {
        BilingualSearchManager.pushIndexing();
        anonymoustranslator$depth.set(anonymoustranslator$depth.get() + 1);
    }

    @Inject(
            method = "tryRebuildTabContents(Lnet/minecraft/world/flag/FeatureFlagSet;ZLnet/minecraft/core/HolderLookup$Provider;)Z",
            at = @At("RETURN"),
            require = 0
    )
    private static void anonymoustranslator$afterRebuildTabs(CallbackInfoReturnable<Boolean> cir) {
        int d = anonymoustranslator$depth.get();
        if (d > 0) {
            if (d == 1) {
                anonymoustranslator$depth.remove();
            } else {
                anonymoustranslator$depth.set(d - 1);
            }
            BilingualSearchManager.popIndexing();
        }
    }
}