// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/RsGridFilterMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"com.refinedmods.refinedstorage.screen.grid.filtering.NameGridFilter"}, remap = false)
public class RsGridFilterMixin {

    @Unique
    private static final Map<Class<?>, Optional<Field>> anonymoustranslator$queryFields = new ConcurrentHashMap<>();

    @Unique
    private static final Map<Class<?>, Optional<Method>> anonymoustranslator$stackMethods = new ConcurrentHashMap<>();

    @Unique
    private static final Map<Class<?>, Optional<Method>> anonymoustranslator$nameMethods = new ConcurrentHashMap<>();

    @Inject(
            method = {"test(Lcom/refinedmods/refinedstorage/screen/grid/stack/IGridStack;)Z"},
            at = {@At("RETURN")},
            cancellable = true,
            remap = false,
            require = 0
    )
    private void anonymoustranslator$bilingualMatch(@Coerce Object gridStack, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue()) || gridStack == null) {
            return;
        }
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        if (!cfg.enabled || !cfg.bilingualSearch) {
            return;
        }

        String query = anonymoustranslator$readQuery(this);
        if (query == null || query.isBlank()) {
            return;
        }
        String queryLower = query.trim().toLowerCase(Locale.ROOT);

        Object stackObj = anonymoustranslator$invokeNoArg(gridStack, anonymoustranslator$stackMethods, "getStack");
        Object nameObj = anonymoustranslator$invokeNoArg(gridStack, anonymoustranslator$nameMethods, "getName");
        String displayName = (nameObj instanceof String s) ? s : "";

        Set<String> keywords = BilingualSearchManager.extractBilingualKeywords(
                stackObj != null ? stackObj : gridStack,
                displayName
        );
        for (String term : keywords) {
            if (term != null && term.toLowerCase(Locale.ROOT).contains(queryLower)) {
                cir.setReturnValue(true);
                return;
            }
        }
    }

    @Unique
    private static String anonymoustranslator$readQuery(Object filter) {
        Optional<Field> opt = anonymoustranslator$queryFields.computeIfAbsent(filter.getClass(), cls -> {
            for (Class<?> cur = cls; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
                for (Field f : cur.getDeclaredFields()) {
                    if (f.getType() == String.class) {
                        f.setAccessible(true);
                        return Optional.of(f);
                    }
                }
            }
            return Optional.empty();
        });
        if (opt.isEmpty()) {
            return null;
        }
        try {
            Object val = opt.get().get(filter);
            return (val instanceof String s) ? s : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Unique
    private static Object anonymoustranslator$invokeNoArg(Object target, Map<Class<?>, Optional<Method>> cache, String methodName) {
        Optional<Method> opt = cache.computeIfAbsent(target.getClass(), cls -> {
            try {
                Method m = cls.getMethod(methodName);
                m.setAccessible(true);
                return Optional.of(m);
            } catch (NoSuchMethodException ignored) {
                return Optional.empty();
            }
        });
        if (opt.isEmpty()) {
            return null;
        }
        try {
            return opt.get().invoke(target);
        } catch (Exception ignored) {
            return null;
        }
    }
}