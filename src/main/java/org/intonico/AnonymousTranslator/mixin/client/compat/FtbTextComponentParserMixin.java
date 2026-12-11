package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = {"dev.ftb.mods.ftblibrary.util.TextComponentParser"}, remap = false)
public class FtbTextComponentParserMixin {

    @ModifyVariable(
            method = {
                    "parse(Ljava/lang/String;Ljava/util/function/Function;)Lnet/minecraft/network/chat/Component;",
                    "parse(Ljava/lang/String;Ljava/util/function/Function;)Lnet/minecraft/class_2561;"
            },
            at = @At("HEAD"),
            argsOnly = true,
            remap = false,
            require = 0
    )
    private static String anonymoustranslator$translateParsedText(String rawText) {
        return TranslationManager.lookupFtbRawText(rawText);
    }
}