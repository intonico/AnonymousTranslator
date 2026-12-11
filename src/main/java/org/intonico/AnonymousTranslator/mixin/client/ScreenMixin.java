package org.intonico.anonymoustranslator.mixin.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraftforge.client.settings.KeyModifier;
import org.intonico.anonymoustranslator.ModFilterManager;
import org.intonico.anonymoustranslator.TranslationManager;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorConfigScreen;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorGuideScreen;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorKeybinds;
import org.intonico.anonymoustranslator.client.CacheBrowserScreen;
import org.intonico.anonymoustranslator.client.GlossaryScreen;
import org.intonico.anonymoustranslator.client.HudLayoutEditorScreen;
import org.intonico.anonymoustranslator.client.LiveEditScreen;
import org.intonico.anonymoustranslator.client.LiveEditorManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Screen.class)
public abstract class ScreenMixin {

    @Unique
    private int anonymoustranslator$layoutGeneration = -1;

    @Unique
    private int anonymoustranslator$relayoutCooldown;

    @Unique
    private boolean anonymoustranslator$relayouting;

    @Inject(method = "tick", at = @At("HEAD"))
    private void anonymoustranslator$relayoutGuides(CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || this.anonymoustranslator$relayouting || self instanceof BookViewScreen
                || self instanceof AbstractContainerScreen || !ModFilterManager.shouldRelayoutScreen(self)) {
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
            anonymoustranslator$rebuildPatchouliPages(self);
        } finally {
            this.anonymoustranslator$relayouting = false;
        }
    }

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

    @Unique
    private static boolean anonymoustranslator$rebuildPatchouliPages(Screen screen) {
        for (Class<?> type = screen.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            try {
                Method method = type.getDeclaredMethod("setupPages");
                method.setAccessible(true);
                method.invoke(screen);
                return true;
            } catch (NoSuchMethodException ignored) {
            } catch (ReflectiveOperationException ignored) {
                return false;
            }
        }
        return false;
    }
}