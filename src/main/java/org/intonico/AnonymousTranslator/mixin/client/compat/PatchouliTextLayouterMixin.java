package org.intonico.anonymoustranslator.mixin.client.compat;

import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"vazkii.patchouli.client.book.text.TextLayouter"}, remap = false)
public class PatchouliTextLayouterMixin {

    @Unique
    private static final float ANONYMOUSTRANSLATOR_MIN_SCALE = 0.68F;

    @Unique
    private static final int ANONYMOUSTRANSLATOR_PAGE_HEIGHT = 156;

    @Shadow(remap = false)
    private int y;

    @Final
    @Shadow(remap = false)
    private int pageY;

    @Final
    @Shadow(remap = false)
    private int lineHeight;

    @Shadow(remap = false)
    private int pageWidth;

    @Final
    @Shadow(remap = false)
    private int basePageWidth;

    @Unique
    private boolean anonymoustranslator$scaleCapped;

    @Inject(method = {"layout"}, at = {@At("HEAD")}, remap = false, require = 0)
    private void anonymoustranslator$resetCap(CallbackInfo ci) {
        this.anonymoustranslator$scaleCapped = false;
    }

    @Inject(method = {"adjustScale()Z"}, at = {@At("HEAD")}, cancellable = true, remap = false, require = 0)
    private void anonymoustranslator$limitedShrink(CallbackInfoReturnable<Boolean> cir) {
        if (!TranslationManager.shouldUseReadableBookFont()) {
            return;
        }
        if (this.anonymoustranslator$scaleCapped || this.basePageWidth <= 0 || this.pageWidth <= 0) {
            cir.setReturnValue(false);
            return;
        }
        int usable = Math.max(1, ANONYMOUSTRANSLATOR_PAGE_HEIGHT - this.pageY);
        float overflow = (float) (this.y + this.lineHeight - this.pageY) / (float) usable;
        float scale = (float) this.basePageWidth / (float) this.pageWidth;
        if (overflow * scale <= 1.0F) {
            cir.setReturnValue(false);
            return;
        }
        int maxWidth = Math.round(this.basePageWidth / ANONYMOUSTRANSLATOR_MIN_SCALE);
        int nextWidth = 1 + (int) (this.basePageWidth * overflow);
        if (nextWidth > maxWidth) {
            nextWidth = maxWidth;
            this.anonymoustranslator$scaleCapped = true;
        }
        if (nextWidth <= this.pageWidth) {
            cir.setReturnValue(false);
            return;
        }
        this.pageWidth = nextWidth;
        cir.setReturnValue(true);
    }
}