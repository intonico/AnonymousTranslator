package org.intonico.anonymoustranslator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractCommandBlockEditScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.world.item.ItemStack;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorConfigScreen;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorGuideScreen;
import org.intonico.anonymoustranslator.client.CacheBrowserScreen;
import org.intonico.anonymoustranslator.client.GlossaryScreen;
import org.intonico.anonymoustranslator.client.HudLayoutEditorScreen;
import org.intonico.anonymoustranslator.client.LiveEditScreen;

public final class ModFilterManager {

    private static volatile Set<String> ignoredNamespaces = Set.of("computercraft", "advancedperipherals");
    private static volatile Set<String> ignoredScreenNames = Set.of();

    private ModFilterManager() {}

    public static void reload() {
        List<String> list = AnonymousTranslatorConfig.get().ignoredMods;
        if (list == null || list.isEmpty()) {
            ignoredNamespaces = Set.of();
        } else {
            Set<String> next = new HashSet<>();
            for (String item : list) {
                if (item != null && !item.isBlank()) {
                    next.add(item.trim().toLowerCase(Locale.ROOT));
                }
            }
            ignoredNamespaces = Set.copyOf(next);
        }

        List<String> screenList = AnonymousTranslatorConfig.get().ignoredScreens;
        if (screenList == null || screenList.isEmpty()) {
            ignoredScreenNames = Set.of();
        } else {
            Set<String> nextScreens = new HashSet<>();
            for (String item : screenList) {
                if (item != null && !item.isBlank()) {
                    nextScreens.add(item.trim().toLowerCase(Locale.ROOT));
                }
            }
            ignoredScreenNames = Set.copyOf(nextScreens);
        }
    }

    public static String getIgnoredModsCsv() {
        List<String> list = AnonymousTranslatorConfig.get().ignoredMods;
        if (list == null || list.isEmpty()) return "";
        return String.join(", ", list);
    }

    public static void setIgnoredModsFromCsv(String csv) {
        List<String> next = new ArrayList<>();
        if (csv != null && !csv.isBlank()) {
            for (String part : csv.split("[,;\\s]+")) {
                String clean = part.trim().toLowerCase(Locale.ROOT);
                if (!clean.isEmpty() && !next.contains(clean)) {
                    next.add(clean);
                }
            }
        }
        AnonymousTranslatorConfig.get().ignoredMods = next;
        reload();
    }

    public static String getIgnoredScreensCsv() {
        List<String> list = AnonymousTranslatorConfig.get().ignoredScreens;
        if (list == null || list.isEmpty()) return "";
        return String.join(", ", list);
    }

    public static void setIgnoredScreensFromCsv(String csv) {
        List<String> next = new ArrayList<>();
        if (csv != null && !csv.isBlank()) {
            for (String part : csv.split("[,;\\s]+")) {
                String clean = part.trim();
                if (!clean.isEmpty() && !containsIgnoreCase(next, clean)) {
                    next.add(clean);
                }
            }
        }
        AnonymousTranslatorConfig.get().ignoredScreens = next;
        reload();
    }

    public static boolean addIgnoredScreen(String screenName) {
        if (screenName == null || screenName.isBlank()) return false;
        String clean = screenName.trim();
        List<String> current = new ArrayList<>(AnonymousTranslatorConfig.get().ignoredScreens);
        if (containsIgnoreCase(current, clean)) return false;
        current.add(clean);
        AnonymousTranslatorConfig.get().ignoredScreens = current;
        AnonymousTranslatorConfig.save();
        return true;
    }

    public static boolean removeIgnoredScreen(String screenName) {
        if (screenName == null || screenName.isBlank()) return false;
        String clean = screenName.trim().toLowerCase(Locale.ROOT);
        List<String> current = new ArrayList<>(AnonymousTranslatorConfig.get().ignoredScreens);
        boolean removed = current.removeIf(s -> s != null && s.trim().toLowerCase(Locale.ROOT).equals(clean));
        if (removed) {
            AnonymousTranslatorConfig.get().ignoredScreens = current;
            AnonymousTranslatorConfig.save();
        }
        return removed;
    }

    private static boolean containsIgnoreCase(List<String> list, String target) {
        for (String s : list) {
            if (s != null && s.equalsIgnoreCase(target)) return true;
        }
        return false;
    }

    public static boolean isNamespaceIgnored(String namespace) {
        if (namespace == null || namespace.isBlank() || ignoredNamespaces.isEmpty()) {
            return false;
        }
        return ignoredNamespaces.contains(namespace.trim().toLowerCase(Locale.ROOT));
    }

    public static boolean isItemIgnored(ItemStack stack) {
        if (stack == null || stack.isEmpty() || ignoredNamespaces.isEmpty()) {
            return false;
        }
        String ns = ForgePlatform.itemNamespace(stack);
        return ns != null && isNamespaceIgnored(ns);
    }

    public static boolean isKeyIgnored(String key) {
        if (key == null || key.isBlank() || ignoredNamespaces.isEmpty()) {
            return false;
        }
        if (key.contains(" ")) {
            return false;
        }
        int colonIdx = key.indexOf(':');
        if (colonIdx > 0 && !key.contains(".")) {
            return isNamespaceIgnored(key.substring(0, colonIdx));
        }
        if (!key.contains(".")) {
            return false;
        }
        String[] parts = key.split("\\.");
        if (parts.length >= 1 && isNamespacePartIgnored(parts[0])) {
            return true;
        }
        if (parts.length >= 2 && isNamespacePartIgnored(parts[1])) {
            return true;
        }
        if (parts.length >= 3) {
            boolean threePartModKey = ("death".equalsIgnoreCase(parts[0]) && "attack".equalsIgnoreCase(parts[1]))
                    || ("key".equalsIgnoreCase(parts[0]) && "categories".equalsIgnoreCase(parts[1]))
                    || ("tooltip".equalsIgnoreCase(parts[0]) && "item".equalsIgnoreCase(parts[1]));
            if (threePartModKey && isNamespacePartIgnored(parts[2])) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNamespacePartIgnored(String part) {
        if (part == null || part.isEmpty()) return false;
        if (isNamespaceIgnored(part)) return true;
        int colon = part.indexOf(':');
        return colon > 0 && isNamespaceIgnored(part.substring(0, colon));
    }

    public static boolean isCurrentScreenProtected() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.screen == null) {
            return false;
        }
        return isScreenProtected(mc.screen);
    }

    public static boolean isScreenProtected(Screen screen) {
        if (screen == null) {
            return false;
        }
        if (screen instanceof AnonymousTranslatorConfigScreen
                || screen instanceof LiveEditScreen
                || screen instanceof AnonymousTranslatorGuideScreen
                || screen instanceof CacheBrowserScreen
                || screen instanceof GlossaryScreen
                || screen instanceof HudLayoutEditorScreen) {
            return true;
        }

        if (!ignoredScreenNames.isEmpty()) {
            String fullLower = screen.getClass().getName().toLowerCase(Locale.ROOT);
            String simpleLower = screen.getClass().getSimpleName().toLowerCase(Locale.ROOT);
            for (String pattern : ignoredScreenNames) {
                if (simpleLower.equals(pattern) || fullLower.equals(pattern) || fullLower.contains(pattern)) {
                    return true;
                }
            }
        }

        if (!AnonymousTranslatorConfig.get().safeScreenProtection) {
            return false;
        }
        if (screen instanceof ChatScreen
                || screen instanceof AbstractSignEditScreen
                || screen instanceof BookEditScreen
                || screen instanceof AbstractCommandBlockEditScreen) {
            return true;
        }

        String cls = screen.getClass().getName().toLowerCase(Locale.ROOT);
        return cls.contains("computercraft")
                || cls.contains("advancedperipherals")
                || cls.contains("dan200")
                || cls.contains("opencomputers")
                || cls.contains(".oc2.")
                || cls.contains(".oc2r.")
                || cls.contains("tis3d")
                || cls.contains("codeeditor")
                || cls.contains("scripteditor");
    }

    public static boolean shouldRelayoutScreen(Screen screen) {
        return false;
    }
}