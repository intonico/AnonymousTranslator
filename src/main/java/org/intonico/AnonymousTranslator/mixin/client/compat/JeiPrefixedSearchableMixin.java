package org.intonico.anonymoustranslator.mixin.client.compat;

import java.util.Collection;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"mezz.jei.core.search.PrefixedSearchable"}, remap = false)
public class JeiPrefixedSearchableMixin {

    @Inject(method = {"getStrings"}, at = @At("HEAD"), remap = false, require = 0)
    private void anonymoustranslator$beforeGetStrings(@Coerce Object element, CallbackInfoReturnable<Collection<String>> cir) {
        BilingualSearchManager.beginJeiGetStrings(this, element);
    }
}