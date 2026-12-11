package org.intonico.anonymoustranslator.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.intonico.anonymoustranslator.AnonymousTranslator;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.ModFilterManager;
import org.intonico.anonymoustranslator.TranslationManager;
import org.lwjgl.glfw.GLFW;

public final class AnonymousTranslatorKeybinds {

    public static final String CATEGORY = "key.categories.anonymoustranslator";

    public static final KeyMapping KEY_LIVE_EDIT = new KeyMapping(
            "key.anonymoustranslator.live_edit",
            KeyConflictContext.GUI,
            KeyModifier.ALT,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_T,
            CATEGORY
    );

    public static final KeyMapping KEY_PEEK_ORIGINAL = new KeyMapping(
            "key.anonymoustranslator.peek_original",
            KeyConflictContext.UNIVERSAL,
            KeyModifier.NONE,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_ALT,
            CATEGORY
    );

    public static final KeyMapping KEY_TOGGLE_MOD = new KeyMapping(
            "key.anonymoustranslator.toggle_mod",
            KeyConflictContext.UNIVERSAL,
            KeyModifier.NONE,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_UNKNOWN,
            CATEGORY
    );

    public static final KeyMapping KEY_HUD_EDITOR = new KeyMapping(
            "key.anonymoustranslator.hud_editor",
            KeyConflictContext.UNIVERSAL,
            KeyModifier.NONE,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_UNKNOWN,
            CATEGORY
    );

    private AnonymousTranslatorKeybinds() {}

    public static boolean isPeekActive() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null || !mc.isWindowActive()) {
            return false;
        }
        if (mc.screen != null && ModFilterManager.isScreenProtected(mc.screen)) {
            return false;
        }

        InputConstants.Key key = KEY_PEEK_ORIGINAL.getKey();
        if (key == InputConstants.UNKNOWN || key.getValue() == GLFW.GLFW_KEY_UNKNOWN) {
            return false;
        }

        long window = mc.getWindow().getWindow();
        boolean mainDown = switch (key.getType()) {
            case KEYSYM -> InputConstants.isKeyDown(window, key.getValue());
            case MOUSE -> GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
            default -> false;
        };
        if (!mainDown) {
            return false;
        }

        KeyModifier mod = KEY_PEEK_ORIGINAL.getKeyModifier();
        return mod == KeyModifier.NONE || mod.isActive(KEY_PEEK_ORIGINAL.getKeyConflictContext());
    }

    public static void toggleModEnabled() {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        cfg.enabled = !cfg.enabled;
        AnonymousTranslatorConfig.save();
        TranslationManager.refreshRuntimeConfig();

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            String msg = cfg.enabled
                    ? "§e[AnonymousTranslator] §a✔ เปิดใช้งานการแปลภาษาแล้ว"
                    : "§e[AnonymousTranslator] §c✖ ปิดการแปลภาษาชั่วคราว";
            mc.player.displayClientMessage(TextLayout.preservedLiteral(msg), true);
        }
    }

    @Mod.EventBusSubscriber(modid = AnonymousTranslator.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBusEvents {
        @SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            event.register(KEY_LIVE_EDIT);
            event.register(KEY_PEEK_ORIGINAL);
            event.register(KEY_TOGGLE_MOD);
            event.register(KEY_HUD_EDITOR);
        }
    }

    @Mod.EventBusSubscriber(modid = AnonymousTranslator.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeBusEvents {
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            while (KEY_TOGGLE_MOD.consumeClick()) {
                toggleModEnabled();
            }
            while (KEY_HUD_EDITOR.consumeClick()) {
                Minecraft mc = Minecraft.getInstance();
                if (mc != null && mc.screen == null) {
                    mc.setScreen(new HudLayoutEditorScreen(null));
                }
            }
        }
    }
}