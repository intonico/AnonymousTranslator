package org.intonico.anonymoustranslator;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.registries.ForgeRegistries;

public final class ForgePlatform {

    private ForgePlatform() {}

    public static Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    public static Path modConfigDir() {
        return configDir().resolve(AnonymousTranslator.MOD_ID);
    }

    public static Path legacyTranslateCraftDir() {
        return configDir().resolve("translatecraft");
    }

    public static Path gameDir() {
        return FMLPaths.GAMEDIR.get();
    }

    public static boolean isClientDist() {
        return FMLEnvironment.dist == Dist.CLIENT;
    }

    public static ResourceLocation resourceLocation(String namespace, String path) {
        return ResourceLocation.tryBuild(namespace, path);
    }

    public static String itemNamespace(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return (id != null) ? id.getNamespace() : null;
    }

    public static List<ModName> mods() {
        List<ModName> out = new ArrayList<>();
        for (IModInfo info : ModList.get().getMods()) {
            out.add(new ModName(info.getDisplayName(), info.getModId()));
        }
        return out;
    }

    public record ModName(String name, String id) {}
}