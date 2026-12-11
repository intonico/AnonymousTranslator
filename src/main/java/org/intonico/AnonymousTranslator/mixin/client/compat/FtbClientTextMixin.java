package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = {"dev.ftb.mods.ftblibrary.util.client.ClientTextComponentUtils"}, remap = false)
public class FtbClientTextMixin {

    @ModifyVariable(
            method = {
                    "parse(Ljava/lang/String;)Lnet/minecraft/network/chat/Component;",
                    "parse(Ljava/lang/String;)Lnet/minecraft/class_2561;"
            },
            at = @At("HEAD"),
            argsOnly = true,
            remap = false,
            require = 0
    )
    private static String anonymoustranslator$translateClientRawText(String rawText) {
        return TranslationManager.lookupFtbRawText(rawText);
    }
}