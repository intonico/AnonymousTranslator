package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"me.shedaniel.rei.impl.client.search.argument.type.TextArgumentType"}, remap = false)
public class ReiTextArgumentMixin {

    @Inject(
            method = {"cacheData(Lme/shedaniel/rei/api/common/entry/EntryStack;)Ljava/lang/String;"},
            at = {@At("HEAD")},
            remap = false,
            require = 0
    )
    private void anonymoustranslator$beforeCacheText(@Coerce Object stack, CallbackInfoReturnable<String> cir) {
        BilingualSearchManager.pushIndexing();
    }

    @Inject(
            method = {"cacheData(Lme/shedaniel/rei/api/common/entry/EntryStack;)Ljava/lang/String;"},
            at = {@At("RETURN")},
            cancellable = true,
            remap = false,
            require = 0
    )
    private void anonymoustranslator$afterCacheText(@Coerce Object stack, CallbackInfoReturnable<String> cir) {
        try {
            AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
            if (!cfg.enabled || !cfg.bilingualSearch) {
                return;
            }
            String original = cir.getReturnValue();
            String augmented = BilingualSearchManager.augmentReiText(stack, original);
            if (augmented != null && !augmented.equals(original)) {
                cir.setReturnValue(augmented);
            }
        } finally {
            BilingualSearchManager.popIndexing();
        }
    }
}