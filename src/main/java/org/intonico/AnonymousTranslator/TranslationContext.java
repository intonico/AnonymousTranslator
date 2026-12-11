package org.intonico.anonymoustranslator;

import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.LeadItem;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.RecordItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TippedArrowItem;
import net.minecraft.world.item.TridentItem;
import net.minecraftforge.registries.ForgeRegistries;

public final class TranslationContext {

    private record CachedItemDetail(String detail, boolean resolvedInWorld) {}

    private static final ConcurrentHashMap<String, CachedItemDetail> ITEM_CONTEXT_CACHE = new ConcurrentHashMap<>();

    private TranslationContext() {}

    public static void clearCache() {
        ITEM_CONTEXT_CACHE.clear();
    }

    public static String describe(String key, String text) {
        if (key != null && !key.isBlank() && !key.equals(text) && !key.contains(" ")) {
            String category = detectCategory(key);
            String namespace = extractNamespace(key);
            if ("item".equals(category) || "block".equals(category)) {
                String detail = resolveItemOrBlockDetail(key, category);
                if (detail != null && !detail.isEmpty()) {
                    category = category + ": " + detail;
                }
            }
            if (category != null && namespace != null) {
                return category + " (" + namespace + ")";
            }
            if (category != null) {
                return category;
            }
            if (namespace != null) {
                return "ui/text (" + namespace + ")";
            }
            return "game string";
        }

        if (text != null) {
            if (text.contains("{{N") || text.contains("{{R")) {
                return "stat/tooltip";
            }
            String trimmed = text.trim();
            if (trimmed.length() <= 32 && !trimmed.endsWith(".") && !trimmed.contains("\n")) {
                return "ui label";
            }
        }
        return "description/lore";
    }

    private static String resolveItemOrBlockDetail(String key, String category) {
        Minecraft mc = Minecraft.getInstance();
        boolean inWorld = (mc != null && mc.level != null);

        CachedItemDetail cached = ITEM_CONTEXT_CACHE.get(key);
        if (cached != null && (cached.resolvedInWorld() || !inWorld)) {
            return cached.detail();
        }

        if (ITEM_CONTEXT_CACHE.size() > 20_000) {
            ITEM_CONTEXT_CACHE.clear();
        }

        String detail = computeItemDetail(key, category, inWorld);
        ITEM_CONTEXT_CACHE.put(key, new CachedItemDetail(detail == null ? "" : detail, inWorld));
        return detail;
    }

    private static String computeItemDetail(String key, String category, boolean inWorld) {
        String prefix = category + ".";
        if (!key.startsWith(prefix)) {
            return null;
        }
        String rest = key.substring(prefix.length());
        int dot = rest.indexOf('.');
        if (dot <= 0 || dot >= rest.length() - 1) {
            return null;
        }
        String ns = rest.substring(0, dot).toLowerCase(Locale.ROOT);
        String rawPath = rest.substring(dot + 1).toLowerCase(Locale.ROOT);
        ResourceLocation id = ForgePlatform.resourceLocation(ns, rawPath);
        if (id == null) {
            return null;
        }

        if (!ForgeRegistries.ITEMS.containsKey(id)) {
            return null;
        }
        Item item = ForgeRegistries.ITEMS.getValue(id);
        if (item == null) {
            return null;
        }

        if (inWorld) {
            try {
                ItemStack stack = new ItemStack(item);
                String tagHint = inspectTags(stack);
                if (tagHint != null) {
                    return tagHint;
                }
            } catch (Exception ignored) {}
        }

        if (item instanceof SwordItem || item instanceof TridentItem) return "weapon";
        if (item instanceof BowItem || item instanceof CrossbowItem) return "ranged weapon";
        if (item instanceof PickaxeItem || item instanceof AxeItem || item instanceof ShovelItem || item instanceof HoeItem) {
            return "tool";
        }
        if (item instanceof ArmorItem) return "armor";
        if (item instanceof ShieldItem) return "shield";
        if (item instanceof PotionItem || item instanceof TippedArrowItem) return "potion";
        if (item instanceof EnchantedBookItem) return "enchantment book";
        if (item instanceof SpawnEggItem) return "spawn egg";
        if (item instanceof BucketItem) return "fluid bucket";
        if (item instanceof DyeItem) return "dye";
        if (item instanceof RecordItem) return "music disc";
        if (item instanceof LeadItem) return "leash";
        if (item.isEdible()) return "food/consumable";
        if (item instanceof BlockItem && "item".equals(category)) return "block";
        return null;
    }

    private static String inspectTags(ItemStack stack) {
        if (stack.isEmpty()) return null;
        for (TagKey<Item> tag : stack.getTags().toList()) {
            String path = tag.location().getPath().toLowerCase(Locale.ROOT);
            if (path.equals("ingots") || path.startsWith("ingots/")) return "metal ingot";
            if (path.equals("ores") || path.startsWith("ores/")) return "ore";
            if (path.equals("gems") || path.startsWith("gems/")) return "gemstone";
            if (path.equals("nuggets") || path.startsWith("nuggets/")) return "metal nugget";
            if (path.equals("dusts") || path.startsWith("dusts/")) return "powder/dust";
            if (path.equals("plates") || path.startsWith("plates/")) return "metal plate";
            if (path.equals("gears") || path.startsWith("gears/")) return "mechanical gear";
            if (path.equals("wires") || path.startsWith("wires/")) return "wire";
            if (path.equals("rods") || path.startsWith("rods/")) return "rod";
            if (path.equals("raw_materials") || path.startsWith("raw_materials/")) return "raw ore";
            if (path.equals("storage_blocks") || path.startsWith("storage_blocks/")) return "storage block";
            if (path.equals("foods") || path.startsWith("foods/")) return "food/consumable";
            if (path.equals("seeds") || path.startsWith("seeds/")) return "seed";
            if (path.equals("crops") || path.startsWith("crops/")) return "crop";
            if (path.equals("saplings") || path.equals("logs") || path.equals("planks")) return "wood/plant";
            if (path.equals("music_discs")) return "music disc";
            if (path.equals("dyes") || path.startsWith("dyes/")) return "dye";
            if (path.equals("buckets") || path.startsWith("buckets/")) return "fluid bucket";
            if (path.equals("swords")) return "weapon/sword";
            if (path.equals("tools") || path.equals("pickaxes") || path.equals("axes") || path.equals("shovels") || path.equals("hoes")) {
                return "tool";
            }
            if (path.equals("armors") || path.startsWith("armors/")) return "armor";
        }
        return null;
    }

    private static String detectCategory(String key) {
        String lower = key.toLowerCase(Locale.ROOT);
        if (lower.startsWith("item.")) return "item";
        if (lower.startsWith("block.")) return "block";
        if (lower.startsWith("entity.")) return "entity/mob";
        if (lower.startsWith("biome.")) return "biome";
        if (lower.startsWith("effect.")) return "status effect";
        if (lower.startsWith("enchantment.")) return "enchantment";
        if (lower.startsWith("fluid.") || lower.startsWith("fluid_type.")) return "fluid";
        if (lower.startsWith("itemgroup.")) return "creative tab";
        if (lower.startsWith("advancement.") || lower.startsWith("advancements.")) return "advancement";
        if (lower.startsWith("death.attack.")) return "death message";
        if (lower.startsWith("subtitles.")) return "sound subtitle";
        if (lower.startsWith("key.")) return "keybind";
        if (lower.startsWith("stat.")) return "statistic";
        if (lower.startsWith("attribute.")) return "attribute";
        if (lower.startsWith("potion.")) return "potion";
        if (lower.startsWith("gamerule.")) return "gamerule";
        if (lower.startsWith("ftbquests.")) return "quest";
        if (lower.startsWith("tooltip.") || lower.startsWith("jei.") || lower.startsWith("jade.")) return "tooltip";
        if (lower.startsWith("gui.") || lower.startsWith("screen.") || lower.startsWith("menu.")
                || lower.startsWith("options.") || lower.startsWith("config.")) {
            return "ui";
        }
        return null;
    }

    private static String extractNamespace(String key) {
        String[] parts = key.split("\\.");
        if (parts.length < 2) return null;

        String first = parts[0].toLowerCase(Locale.ROOT);
        if (first.equals("item") || first.equals("block") || first.equals("entity")
                || first.equals("biome") || first.equals("effect") || first.equals("enchantment")
                || first.equals("fluid") || first.equals("fluid_type") || first.equals("itemgroup")
                || first.equals("advancement") || first.equals("advancements") || first.equals("key")
                || first.equals("gui") || first.equals("tooltip") || first.equals("stat")
                || first.equals("subtitles") || first.equals("attribute") || first.equals("potion")) {
            return parts[1].toLowerCase(Locale.ROOT);
        }

        if (first.equals("death") && parts.length >= 3 && parts[1].equalsIgnoreCase("attack")) {
            return parts[2].toLowerCase(Locale.ROOT);
        }

        if (first.matches("[a-z0-9_-]{2,}") && !first.equals("menu") && !first.equals("options") && !first.equals("gamerule")) {
            return first;
        }
        return "minecraft";
    }
}