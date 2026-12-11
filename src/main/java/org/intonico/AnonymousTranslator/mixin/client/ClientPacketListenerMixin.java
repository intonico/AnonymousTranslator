package org.intonico.anonymoustranslator.mixin.client;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraftforge.client.ClientCommandHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {

    @Inject(method = "sendUnsignedCommand(Ljava/lang/String;)Z", at = @At("HEAD"), cancellable = true)
    private void anonymoustranslator$handleClientClickCommand(String command, CallbackInfoReturnable<Boolean> cir) {
        if (command != null && anonymoustranslator$isOwnCommand(command)) {
            if (ClientCommandHandler.runCommand(command)) {
                cir.setReturnValue(true);
            }
        }
    }

    @Unique
    private static boolean anonymoustranslator$isOwnCommand(String cmd) {
        return cmd.equals("anonymoustranslator")
                || cmd.startsWith("anonymoustranslator ")
                || cmd.equals("at")
                || cmd.startsWith("at ")
                || cmd.equals("AT")
                || cmd.startsWith("AT ");
    }
}