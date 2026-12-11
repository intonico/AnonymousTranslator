package org.intonico.anonymoustranslator.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.intonico.anonymoustranslator.TranslationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin {

    @Unique
    private static final ThreadLocal<Deque<Long>> anonymoustranslator$skipStack =
            ThreadLocal.withInitial(ArrayDeque::new);

    @Inject(
            method = "renderNameTag(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            require = 0
    )
    private void anonymoustranslator$skipStart(
            Entity entity, Component text, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci
    ) {
        Deque<Long> stack = anonymoustranslator$skipStack.get();
        int epoch = TranslationManager.tickEpoch();
        if (!stack.isEmpty() && (int) (stack.peekFirst() >>> 1) != epoch) {
            stack.clear();
        }
        boolean push = (text != null);
        stack.push((((long) epoch) << 1) | (push ? 1L : 0L));
        if (push) {
            TranslationManager.pushSkipLiterals();
        }
    }

    @Inject(
            method = "renderNameTag(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN"),
            require = 0
    )
    private void anonymoustranslator$skipEnd(CallbackInfo ci) {
        Deque<Long> stack = anonymoustranslator$skipStack.get();
        if (!stack.isEmpty()) {
            long top = stack.pop();
            if ((top & 1L) != 0L) {
                TranslationManager.popSkipLiterals();
            }
            if (stack.isEmpty()) {
                anonymoustranslator$skipStack.remove();
            }
        }
    }
}