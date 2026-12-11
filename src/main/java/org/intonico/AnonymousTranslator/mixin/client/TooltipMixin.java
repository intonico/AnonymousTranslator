package org.intonico.anonymoustranslator.mixin.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.util.FormattedCharSequence;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Tooltip.class)
public abstract class TooltipMixin {

    @Shadow
    private List<FormattedCharSequence> cachedTooltip;

    @Unique
    private int anonymoustranslator$generation = -1;

    @Inject(
            method = "toCharSequence(Lnet/minecraft/client/Minecraft;)Ljava/util/List;",
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$invalidateTooltipCache(Minecraft minecraft, CallbackInfoReturnable<List<FormattedCharSequence>> cir) {
        int gen = TranslationManager.layoutGeneration();
        if (this.anonymoustranslator$generation != gen) {
            this.anonymoustranslator$generation = gen;
            this.cachedTooltip = null;
        }
    }
}