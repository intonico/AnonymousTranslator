package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"me.shedaniel.rei.impl.client.search.argument.type.TooltipArgumentType"}, remap = false)
public class ReiTooltipArgumentMixin {

    @Inject(
            method = {"cacheData(Lme/shedaniel/rei/api/common/entry/EntryStack;)Ljava/lang/String;"},
            at = {@At("HEAD")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$beforeCacheTooltip(CallbackInfoReturnable<String> cir) {
        BilingualSearchManager.pushIndexing();
    }

    @Inject(
            method = {"cacheData(Lme/shedaniel/rei/api/common/entry/EntryStack;)Ljava/lang/String;"},
            at = {@At("RETURN")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$afterCacheTooltip(CallbackInfoReturnable<String> cir) {
        BilingualSearchManager.popIndexing();
    }
}