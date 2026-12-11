package org.intonico.anonymoustranslator.mixin.client.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"dev.ftb.mods.ftbquests.quest.Quest"}, remap = false)
public class FtbQuestMixin {

    @Unique
    private static volatile boolean anonymoustranslator$reflectionLookedUp = false;
    @Unique
    private static volatile Method anonymoustranslator$parseMethod = null;
    @Unique
    private static volatile Method anonymoustranslator$getRawDescMethod = null;
    @Unique
    private static volatile Field anonymoustranslator$rawDescField = null;
    @Unique
    private static volatile Field anonymoustranslator$cachedDescField = null;
    @Unique
    private static volatile Field anonymoustranslator$cachedSubField = null;

    @Unique
    private int anonymoustranslator$descriptionGeneration = -1;
    @Unique
    private int anonymoustranslator$subtitleGeneration = -1;
    @Unique
    private int anonymoustranslator$translatedDescGeneration = -1;
    @Unique
    private List<Component> anonymoustranslator$lastTranslatedDesc = null;

    @Inject(method = {"getDescription"}, at = {@At("HEAD")}, remap = false, require = 0)
    private void anonymoustranslator$refreshDesc(CallbackInfoReturnable<?> cir) {
        int generation = TranslationManager.layoutGeneration();
        if (this.anonymoustranslator$descriptionGeneration != generation) {
            anonymoustranslator$nullField(anonymoustranslator$getCachedDescField());
            this.anonymoustranslator$descriptionGeneration = generation;
            this.anonymoustranslator$translatedDescGeneration = -1;
            this.anonymoustranslator$lastTranslatedDesc = null;
        }
    }

    @Inject(method = {"getSubtitle"}, at = {@At("HEAD")}, remap = false, require = 0)
    private void anonymoustranslator$refreshSub(CallbackInfoReturnable<?> cir) {
        int generation = TranslationManager.layoutGeneration();
        if (this.anonymoustranslator$subtitleGeneration != generation) {
            anonymoustranslator$nullField(anonymoustranslator$getCachedSubField());
            this.anonymoustranslator$subtitleGeneration = generation;
        }
    }

    @Inject(method = {"getDescription"}, at = {@At("RETURN")}, cancellable = true, remap = false, require = 0)
    private void anonymoustranslator$translateDescription(CallbackInfoReturnable<List<?>> cir) {
        int generation = TranslationManager.layoutGeneration();
        if (this.anonymoustranslator$translatedDescGeneration == generation) {
            if (this.anonymoustranslator$lastTranslatedDesc != null && cir.getReturnValue() != this.anonymoustranslator$lastTranslatedDesc) {
                cir.setReturnValue(this.anonymoustranslator$lastTranslatedDesc);
            }
            return;
        }

        List<String> raw = anonymoustranslator$rawDescription();
        if (raw == null || raw.isEmpty()) {
            this.anonymoustranslator$translatedDescGeneration = generation;
            this.anonymoustranslator$lastTranslatedDesc = null;
            return;
        }

        List<Component> translated = new ArrayList<>(raw.size());
        boolean changed = false;

        for (String line : raw) {
            String next = TranslationManager.lookupFtbRawText(line);
            if (!next.equals(line)) {
                changed = true;
            }
            Object parsed = anonymoustranslator$parse(next);
            if (parsed instanceof Component comp) {
                translated.add(comp);
            } else {
                translated.add(Component.literal(next));
            }
        }

        this.anonymoustranslator$translatedDescGeneration = generation;
        if (!changed) {
            this.anonymoustranslator$lastTranslatedDesc = null;
            return;
        }

        List<Component> immutable = List.copyOf(translated);
        this.anonymoustranslator$lastTranslatedDesc = immutable;

        Field descField = anonymoustranslator$getCachedDescField();
        if (descField != null) {
            try {
                descField.set(this, immutable);
            } catch (ReflectiveOperationException ignored) {}
        }

        cir.setReturnValue(immutable);
    }

    @Unique
    private List<String> anonymoustranslator$rawDescription() {
        anonymoustranslator$ensureReflection(getClass());
        if (anonymoustranslator$getRawDescMethod != null) {
            try {
                Object value = anonymoustranslator$getRawDescMethod.invoke(this);
                if (value instanceof List<?> list) {
                    return anonymoustranslator$toStringList(list);
                }
            } catch (ReflectiveOperationException ignored) {}
        }
        if (anonymoustranslator$rawDescField != null) {
            try {
                Object value = anonymoustranslator$rawDescField.get(this);
                if (value instanceof List<?> list) {
                    return anonymoustranslator$toStringList(list);
                }
            } catch (ReflectiveOperationException ignored) {}
        }
        return null;
    }

    @Unique
    private Field anonymoustranslator$getCachedDescField() {
        anonymoustranslator$ensureReflection(getClass());
        return anonymoustranslator$cachedDescField;
    }

    @Unique
    private Field anonymoustranslator$getCachedSubField() {
        anonymoustranslator$ensureReflection(getClass());
        return anonymoustranslator$cachedSubField;
    }

    @Unique
    private void anonymoustranslator$nullField(Field field) {
        if (field == null) return;
        try {
            field.set(this, null);
        } catch (ReflectiveOperationException ignored) {}
    }

    @Unique
    private static void anonymoustranslator$ensureReflection(Class<?> questClass) {
        if (anonymoustranslator$reflectionLookedUp) {
            return;
        }
        synchronized (FtbQuestMixin.class) {
            if (anonymoustranslator$reflectionLookedUp) {
                return;
            }
            try {
                Class<?> type = Class.forName("dev.ftb.mods.ftblibrary.util.client.ClientTextComponentUtils");
                Method m = type.getMethod("parse", String.class);
                m.setAccessible(true);
                anonymoustranslator$parseMethod = m;
            } catch (ReflectiveOperationException ignored) {}

            try {
                Method m = questClass.getMethod("getRawDescription");
                m.setAccessible(true);
                anonymoustranslator$getRawDescMethod = m;
            } catch (ReflectiveOperationException ignored) {}

            anonymoustranslator$rawDescField = anonymoustranslator$findField(questClass, "rawDescription");
            anonymoustranslator$cachedDescField = anonymoustranslator$findField(questClass, "cachedDescription");
            anonymoustranslator$cachedSubField = anonymoustranslator$findField(questClass, "cachedSubtitle");
            anonymoustranslator$reflectionLookedUp = true;
        }
    }

    @Unique
    private static Field anonymoustranslator$findField(Class<?> type, String name) {
        for (Class<?> cur = type; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            try {
                Field field = cur.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {}
        }
        return null;
    }

    @Unique
    private static List<String> anonymoustranslator$toStringList(List<?> list) {
        List<String> out = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item instanceof String s) {
                out.add(s);
            } else if (item != null) {
                out.add(item.toString());
            }
        }
        return out;
    }

    @Unique
    private static Object anonymoustranslator$parse(String text) {
        Method method = anonymoustranslator$parseMethod;
        if (method == null) {
            return Component.literal(text);
        }
        TranslationManager.pushSkipLiterals();
        try {
            return method.invoke(null, text);
        } catch (ReflectiveOperationException ignored) {
            return Component.literal(text);
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }
}