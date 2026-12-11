package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = {"guideme.layout.flow.LineBuilder"}, remap = false)
public class GuidemeLineBuilderMixin {

    @ModifyVariable(
            method = {"appendText(Ljava/lang/String;Lguideme/document/flow/LytFlowContent;)V"},
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            remap = false,
            require = 0
    )
    private String anonymoustranslator$translateAppendedText(String text) {
        return TranslationManager.lookupLiteral(text, true);
    }
}