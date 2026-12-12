// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/JadeTooltipMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import net.minecraft.network.chat.Component;
import org.intonico.anonymoustranslator.client.ComponentTranslator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = {"snownee.jade.impl.ui.ElementHelper"}, remap = false)
public class JadeTooltipMixin {

    @ModifyVariable(
            method = {
                    "text(Lnet/minecraft/network/chat/Component;)Lsnownee/jade/api/ui/IElement;",
                    "text(Lnet/minecraft/class_2561;)Lsnownee/jade/api/ui/IElement;"
            },
            at = @At("HEAD"),
            argsOnly = true,
            remap = false,
            require = 0
    )
    private Component anonymoustranslator$jadeText(Component text) {
        return ComponentTranslator.translateComponent(text);
    }

    @ModifyVariable(
            method = {
                    "smallText(Lnet/minecraft/network/chat/Component;)Lsnownee/jade/api/ui/IElement;",
                    "smallText(Lnet/minecraft/class_2561;)Lsnownee/jade/api/ui/IElement;"
            },
            at = @At("HEAD"),
            argsOnly = true,
            remap = false,
            require = 0
    )
    private Component anonymoustranslator$jadeSmallText(Component text) {
        return ComponentTranslator.translateComponent(text);
    }

    @ModifyVariable(
            method = {
                    "progress(FLnet/minecraft/network/chat/Component;Lsnownee/jade/api/ui/IProgressStyle;Lsnownee/jade/api/ui/IBoxStyle;Z)Lsnownee/jade/api/ui/IElement;",
                    "progress(FLnet/minecraft/class_2561;Lsnownee/jade/api/ui/IProgressStyle;Lsnownee/jade/api/ui/IBoxStyle;Z)Lsnownee/jade/api/ui/IElement;"
            },
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            remap = false,
            require = 0
    )
    private Component anonymoustranslator$jadeProgressText(Component text) {
        return ComponentTranslator.translateComponent(text);
    }
}