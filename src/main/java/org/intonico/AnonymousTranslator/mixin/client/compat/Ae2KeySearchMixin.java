// --- START OF FILE main/java/org/intonico/anonymoustranslator/mixin/client/compat/Ae2KeySearchMixin.java ---

package org.intonico.anonymoustranslator.mixin.client.compat;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"appeng.api.stacks.AEKey"}, remap = false)
public class Ae2KeySearchMixin {

    @Unique
    private static final ThreadLocal<Boolean> anonymoustranslator$inAugment = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Unique
    private static final Map<Class<?>, Optional<Method>> anonymoustranslator$toStackMethods = new ConcurrentHashMap<>();

    @Inject(
            method = {
                    "getDisplayName()Lnet/minecraft/network/chat/Component;",
                    "getDisplayName()Lnet/minecraft/class_2561;"
            },
            at = {@At("RETURN")},
            cancellable = true,
            remap = false,
            require = 0
    )
    private void anonymoustranslator$augmentAeKeyName(CallbackInfoReturnable<Component> cir) {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        if (!cfg.enabled || !cfg.bilingualSearch || !BilingualSearchManager.isIndexing()) {
            return;
        }
        if (Boolean.TRUE.equals(anonymoustranslator$inAugment.get())) {
            return;
        }
        Component original = cir.getReturnValue();
        if (original == null) {
            return;
        }

        anonymoustranslator$inAugment.set(Boolean.TRUE);
        try {
            Object targetObj = anonymoustranslator$resolveInnerStack(this);
            Component augmented = BilingualSearchManager.augmentEmiName(targetObj, original);
            if (augmented != null && augmented != original) {
                cir.setReturnValue(augmented);
            }
        } finally {
            anonymoustranslator$inAugment.remove();
        }
    }

    @Unique
    private static Object anonymoustranslator$resolveInnerStack(Object key) {
        Optional<Method> opt = anonymoustranslator$toStackMethods.computeIfAbsent(key.getClass(), cls -> {
            try {
                Method m = cls.getMethod("toStack");
                m.setAccessible(true);
                return Optional.of(m);
            } catch (NoSuchMethodException ignored) {
                return Optional.empty();
            }
        });
        if (opt.isPresent()) {
            try {
                Object res = opt.get().invoke(key);
                if (res instanceof ItemStack stack && !stack.isEmpty()) {
                    return stack;
                }
            } catch (Exception ignored) {}
        }
        return key;
    }
}