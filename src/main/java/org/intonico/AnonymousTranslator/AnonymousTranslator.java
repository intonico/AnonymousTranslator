package org.intonico.anonymoustranslator;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorConfigScreen;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(AnonymousTranslator.MOD_ID)
public class AnonymousTranslator {
    public static final String MOD_ID = "anonymoustranslator";
    public static final String DISPLAY_NAME = "AnonymousTranslator";
    public static final Logger LOGGER = LoggerFactory.getLogger(DISPLAY_NAME);

    @SuppressWarnings("removal")
    public AnonymousTranslator() {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            return;
        }
        TranslationManager.init();
        ModLoadingContext.get().registerExtensionPoint(
                ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new AnonymousTranslatorConfigScreen(parent))
        );
        FMLJavaModLoadingContext.get().getModEventBus().addListener(this::onClientSetup);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            try {
                TranslationManager.setWidthChecker(TextLayout::measure);
                Minecraft mc = Minecraft.getInstance();
                if (mc == null) {
                    return;
                }
                if (!TranslationManager.isLanguageInitialized() && mc.options != null) {
                    String currentLang = mc.options.languageCode;
                    TranslationManager.beginLanguageLoad(List.of(currentLang));
                }
                TranslationManager.ensureVanillaKeysLoaded(mc.getResourceManager());
            } catch (Exception e) {
                LOGGER.warn("[{}] Client setup encountered an error", DISPLAY_NAME, e);
            }
        });
    }
}