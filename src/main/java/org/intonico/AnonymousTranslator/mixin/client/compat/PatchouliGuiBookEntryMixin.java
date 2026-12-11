package org.intonico.anonymoustranslator.mixin.client.compat;

import java.lang.reflect.Method;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"vazkii.patchouli.client.book.gui.GuiBook"}, remap = false)
public class PatchouliGuiBookEntryMixin {

    @Unique
    private int anonymoustranslator$layoutGeneration = -1;

    @Unique
    private int anonymoustranslator$relayoutCooldown = 0;

    @Unique
    private boolean anonymoustranslator$relayouting = false;

    @Inject(method = {"method_25393()V"}, at = {@At("HEAD")}, remap = false, require = 0)
    private void anonymoustranslator$tickIntermediary(CallbackInfo ci) {
        anonymoustranslator$refreshPages();
    }

    @Inject(method = {"m_86600_()V"}, at = {@At("HEAD")}, remap = false, require = 0)
    private void anonymoustranslator$tickMojmap(CallbackInfo ci) {
        anonymoustranslator$refreshPages();
    }

    @Inject(method = {"tick()V"}, at = {@At("HEAD")}, remap = false, require = 0)
    private void anonymoustranslator$tickYarn(CallbackInfo ci) {
        anonymoustranslator$refreshPages();
    }

    @Unique
    private void anonymoustranslator$refreshPages() {
        if (this.anonymoustranslator$relayouting || !getClass().getName().contains("GuiBookEntry")) {
            return;
        }
        if (this.anonymoustranslator$relayoutCooldown > 0) {
            this.anonymoustranslator$relayoutCooldown--;
        }
        int generation = TranslationManager.layoutGeneration();
        if (this.anonymoustranslator$layoutGeneration == -1) {
            this.anonymoustranslator$layoutGeneration = generation;
            return;
        }
        if (generation == this.anonymoustranslator$layoutGeneration || this.anonymoustranslator$relayoutCooldown > 0) {
            return;
        }
        this.anonymoustranslator$layoutGeneration = generation;
        this.anonymoustranslator$relayoutCooldown = 40;
        this.anonymoustranslator$relayouting = true;
        try {
            Method method = anonymoustranslator$findSetupPages(getClass());
            if (method != null) {
                method.setAccessible(true);
                method.invoke(this);
            }
        } catch (ReflectiveOperationException ignored) {
        } finally {
            this.anonymoustranslator$relayouting = false;
        }
    }

    @Unique
    private static Method anonymoustranslator$findSetupPages(Class<?> type) {
        for (Class<?> cur = type; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            try {
                return cur.getDeclaredMethod("setupPages");
            } catch (NoSuchMethodException ignored) {}
        }
        return null;
    }
}