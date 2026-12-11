package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = {"dev.ftb.mods.ftbquests.util.TextUtils"}, remap = false)
public class FtbTextUtilsMixin {

    @ModifyVariable(
            method = {
                    "parseRawText(Ljava/lang/String;)Lnet/minecraft/network/chat/Component;",
                    "parseRawText(Ljava/lang/String;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/network/chat/Component;",
                    "parseRawText(Ljava/lang/String;)Lnet/minecraft/class_2561;",
                    "parseRawText(Ljava/lang/String;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/class_2561;"
            },
            at = @At("HEAD"),
            argsOnly = true,
            remap = false,
            require = 0
    )
    private static String anonymoustranslator$translateQuestRawText(String rawText) {
        return TranslationManager.lookupFtbRawText(rawText);
    }
}