// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/EmiFluidTooltipMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import java.util.List;
import net.minecraft.network.chat.Component;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
        targets = {
                "dev.emi.emi.api.stack.FluidEmiStack",
                "dev.emi.emi.api.stack.ItemEmiStack"
        },
        remap = false
)
public class EmiFluidTooltipMixin {

    @Inject(
            method = {
                    "getTooltipText()Ljava/util/List;"
            },
            at = @At("RETURN"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private void anonymoustranslator$augmentTooltip(CallbackInfoReturnable<List<Component>> cir) {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        if (!cfg.enabled || !cfg.bilingualSearch || !BilingualSearchManager.isIndexing()) {
            return;
        }
        List<Component> original = cir.getReturnValue();
        List<Component> augmented = BilingualSearchManager.augmentEmiTooltip(this, original);
        if (augmented != null && augmented != original) {
            cir.setReturnValue(augmented);
        }
    }

    @Inject(
            method = {
                    "getName()Lnet/minecraft/network/chat/Component;",
                    "getName()Lnet/minecraft/class_2561;"
            },
            at = @At("RETURN"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private void anonymoustranslator$augmentName(CallbackInfoReturnable<Component> cir) {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        if (!cfg.enabled || !cfg.bilingualSearch || !BilingualSearchManager.isIndexing()) {
            return;
        }
        Component original = cir.getReturnValue();
        Component augmented = BilingualSearchManager.augmentEmiName(this, original);
        if (augmented != null && augmented != original) {
            cir.setReturnValue(augmented);
        }
    }
}