package org.intonico.anonymoustranslator.mixin.client.compat;

import java.lang.reflect.Field;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"dev.ftb.mods.ftbquests.quest.QuestObjectBase"}, remap = false)
public class FtbQuestObjectMixin {

    @Unique
    private static volatile boolean anonymoustranslator$fieldLookedUp = false;

    @Unique
    private static volatile Field anonymoustranslator$cachedTitleField = null;

    @Unique
    private int anonymoustranslator$titleGeneration = -1;

    @Inject(method = {"getTitle"}, at = {@At("HEAD")}, remap = false, require = 0)
    private void anonymoustranslator$refreshCachedTitle(CallbackInfoReturnable<?> cir) {
        int generation = TranslationManager.layoutGeneration();
        if (this.anonymoustranslator$titleGeneration == generation) {
            return;
        }
        this.anonymoustranslator$titleGeneration = generation;

        Field titleField = anonymoustranslator$resolveTitleField(getClass());
        if (titleField != null) {
            try {
                titleField.set(this, null);
            } catch (ReflectiveOperationException ignored) {}
        }
    }

    @Unique
    private static Field anonymoustranslator$resolveTitleField(Class<?> type) {
        if (!anonymoustranslator$fieldLookedUp) {
            synchronized (FtbQuestObjectMixin.class) {
                if (!anonymoustranslator$fieldLookedUp) {
                    for (Class<?> cur = type; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
                        try {
                            Field f = cur.getDeclaredField("cachedTitle");
                            f.setAccessible(true);
                            anonymoustranslator$cachedTitleField = f;
                            break;
                        } catch (NoSuchFieldException ignored) {}
                    }
                    anonymoustranslator$fieldLookedUp = true;
                }
            }
        }
        return anonymoustranslator$cachedTitleField;
    }
}