package org.intonico.anonymoustranslator.mixin.client.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"guideme.internal.screen.DocumentScreen"}, remap = false)
public abstract class GuidemeDocumentScreenMixin {

    @Unique
    private static volatile boolean anonymoustranslator$reflectionResolved = false;

    @Unique
    private static volatile Method anonymoustranslator$updateLayoutMethod = null;

    @Unique
    private static volatile Field anonymoustranslator$layoutInvalidField = null;

    @Unique
    private int anonymoustranslator$layoutGeneration = -1;

    @Inject(method = {"m_86600_()V", "tick()V"}, at = {@At("HEAD")}, remap = false, require = 0)
    private void anonymoustranslator$relayoutOnUpdate(CallbackInfo ci) {
        int currentGeneration = TranslationManager.layoutGeneration();
        if (this.anonymoustranslator$layoutGeneration == -1) {
            this.anonymoustranslator$layoutGeneration = currentGeneration;
            return;
        }
        if (currentGeneration != this.anonymoustranslator$layoutGeneration) {
            this.anonymoustranslator$layoutGeneration = currentGeneration;
            anonymoustranslator$invalidateDocument();
        }
    }

    @Unique
    private void anonymoustranslator$invalidateDocument() {
        anonymoustranslator$ensureReflection(getClass());
        try {
            if (anonymoustranslator$updateLayoutMethod != null) {
                anonymoustranslator$updateLayoutMethod.invoke(this);
                return;
            }
            if (anonymoustranslator$layoutInvalidField != null) {
                anonymoustranslator$layoutInvalidField.setBoolean(this, true);
            }
        } catch (ReflectiveOperationException ignored) {}
    }

    @Unique
    private static void anonymoustranslator$ensureReflection(Class<?> screenClass) {
        if (anonymoustranslator$reflectionResolved) {
            return;
        }
        synchronized (GuidemeDocumentScreenMixin.class) {
            if (anonymoustranslator$reflectionResolved) {
                return;
            }
            for (Class<?> cur = screenClass; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
                if (anonymoustranslator$updateLayoutMethod == null) {
                    try {
                        Method m = cur.getDeclaredMethod("updateDocumentLayout");
                        m.setAccessible(true);
                        anonymoustranslator$updateLayoutMethod = m;
                    } catch (NoSuchMethodException ignored) {}
                }
                if (anonymoustranslator$layoutInvalidField == null) {
                    try {
                        Field f = cur.getDeclaredField("documentLayoutInvalid");
                        f.setAccessible(true);
                        anonymoustranslator$layoutInvalidField = f;
                    } catch (NoSuchFieldException ignored) {}
                }
            }
            anonymoustranslator$reflectionResolved = true;
        }
    }
}