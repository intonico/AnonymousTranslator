package org.intonico.anonymoustranslator.mixin.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.settings.KeyModifier;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorConfigScreen;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorGuideScreen;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorKeybinds;
import org.intonico.anonymoustranslator.client.CacheBrowserScreen;
import org.intonico.anonymoustranslator.client.GlossaryScreen;
import org.intonico.anonymoustranslator.client.HudLayoutEditorScreen;
import org.intonico.anonymoustranslator.client.LiveEditScreen;
import org.intonico.anonymoustranslator.client.LiveEditorManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Screen.class)
public abstract class ScreenMixin {

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void anonymoustranslator$onKeyPressed(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        Screen self = (Screen) (Object) this;
        if (self instanceof LiveEditScreen
                || self instanceof AnonymousTranslatorConfigScreen
                || self instanceof AnonymousTranslatorGuideScreen
                || self instanceof CacheBrowserScreen
                || self instanceof GlossaryScreen
                || self instanceof HudLayoutEditorScreen
                || self instanceof ChatScreen) {
            return;
        }

        boolean typingInEditBox = (self.getFocused() instanceof EditBox box && box.canConsumeInput());
        boolean hasAnyModifier = Screen.hasAltDown() || Screen.hasControlDown();
        boolean printableKey = keyCode < 256;
        InputConstants.Key pressed = InputConstants.getKey(keyCode, scanCode);

        boolean editAllowed = !typingInEditBox || hasAnyModifier
                || AnonymousTranslatorKeybinds.KEY_LIVE_EDIT.getKeyModifier() != KeyModifier.NONE || !printableKey;
        if (editAllowed && AnonymousTranslatorKeybinds.KEY_LIVE_EDIT.isActiveAndMatches(pressed)) {
            if (LiveEditorManager.hasHoveredItem()) {
                Minecraft.getInstance().setScreen(new LiveEditScreen(self));
                cir.setReturnValue(true);
                return;
            }
        }

        boolean toggleAllowed = !typingInEditBox || hasAnyModifier
                || AnonymousTranslatorKeybinds.KEY_TOGGLE_MOD.getKeyModifier() != KeyModifier.NONE || !printableKey;
        if (toggleAllowed && AnonymousTranslatorKeybinds.KEY_TOGGLE_MOD.isActiveAndMatches(pressed)) {
            AnonymousTranslatorKeybinds.toggleModEnabled();
            cir.setReturnValue(true);
            return;
        }

        boolean hudAllowed = !typingInEditBox || hasAnyModifier
                || AnonymousTranslatorKeybinds.KEY_HUD_EDITOR.getKeyModifier() != KeyModifier.NONE || !printableKey;
        if (hudAllowed && AnonymousTranslatorKeybinds.KEY_HUD_EDITOR.isActiveAndMatches(pressed)) {
            Minecraft.getInstance().setScreen(new HudLayoutEditorScreen(self));
            cir.setReturnValue(true);
        }
    }
}