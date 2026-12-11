package org.intonico.anonymoustranslator.client;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.searchtree.RefreshableSearchTree;
import net.minecraft.client.searchtree.SearchRegistry;
import net.minecraft.client.searchtree.SearchTree;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import org.intonico.anonymoustranslator.AnonymousTranslator;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.TranslationManager;

public final class BilingualSearchManager {
    private static final ThreadLocal<Integer> INDEXING_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final Pattern MC_FORMAT_TOKEN = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");

    private static volatile WeakReference<Object> jeiFilterRef = new WeakReference<>(null);
    private static final AtomicInteger PENDING_NEW_TRANSLATIONS = new AtomicInteger(0);
    private static volatile boolean syncRequested = false;
    private static volatile boolean includeEmiOnSync = false;

    private static int lastCreativeGeneration = -1;
    private static long lastCreativeRefreshMs = 0L;
    private static long lastJeiRefreshMs = 0L;
    private static boolean refreshingCreative = false;
    private static boolean refreshingJei = false;

    private record SearchableAccessor(Field prefixInfoField, Method getPrefixMethod) {}
    private record ElementAccessor(Method getNameMethod, Method getTypedIngredientMethod, Method getIngredientMethod) {}

    private static final Map<Class<?>, SearchableAccessor> SEARCHABLE_ACCESSORS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, ElementAccessor> ELEMENT_ACCESSORS = new ConcurrentHashMap<>();
    private static volatile Method cachedGetIngredientMethod;
    private static volatile Method cachedReiGetValueMethod;

    private BilingualSearchManager() {}

    public static void pushIndexing() {
        INDEXING_DEPTH.set(INDEXING_DEPTH.get() + 1);
    }

    public static void popIndexing() {
        int depth = INDEXING_DEPTH.get() - 1;
        if (depth <= 0) {
            INDEXING_DEPTH.remove();
        } else {
            INDEXING_DEPTH.set(depth);
        }
    }

    public static void resetIndexing() {
        INDEXING_DEPTH.remove();
    }

    public static boolean isIndexing() {
        return INDEXING_DEPTH.get() > 0;
    }

    public static void registerJeiFilter(Object filter) {
        if (filter != null) {
            jeiFilterRef = new WeakReference<>(filter);
        }
    }

    public static void notifyNewTranslations(int count) {
        if (count > 0 && AnonymousTranslatorConfig.get().bilingualSearch) {
            PENDING_NEW_TRANSLATIONS.addAndGet(count);
        }
    }

    public static void requestDelayedSync(boolean includeEmi) {
        if (!AnonymousTranslatorConfig.get().bilingualSearch) return;
        syncRequested = true;
        if (includeEmi) {
            includeEmiOnSync = true;
        }
    }

    public static void tick() {
        if (!AnonymousTranslatorConfig.get().enabled || !AnonymousTranslatorConfig.get().bilingualSearch) {
            PENDING_NEW_TRANSLATIONS.set(0);
            syncRequested = false;
            includeEmiOnSync = false;
            return;
        }

        long now = System.currentTimeMillis();
        if (syncRequested) {
            syncRequested = false;
            boolean emi = includeEmiOnSync;
            includeEmiOnSync = false;
            PENDING_NEW_TRANSLATIONS.set(0);
            refreshCreativeSearchNow();
            refreshJeiFilterNow();
            refreshReiSearchNow();
            if (emi) {
                refreshEmiSearchNow();
            }
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.screen != null
                && PENDING_NEW_TRANSLATIONS.get() >= 80
                && (now - lastJeiRefreshMs) >= 60_000L) {
            PENDING_NEW_TRANSLATIONS.set(0);
            refreshJeiFilterNow();
            refreshReiSearchNow();
        }
    }

    public static void refreshCreativeSearchIfNeeded(boolean force) {
        if (!AnonymousTranslatorConfig.get().enabled || !AnonymousTranslatorConfig.get().bilingualSearch) {
            return;
        }
        if (refreshingCreative) return;
        if (!force && TranslationManager.getCacheSize() == 0) {
            return;
        }

        int currentGen = TranslationManager.layoutGeneration();
        long now = System.currentTimeMillis();
        if (!force && (currentGen == lastCreativeGeneration || (now - lastCreativeRefreshMs) < 15_000L)) {
            return;
        }

        refreshCreativeSearchNow();
    }

    public static void refreshCreativeSearchNow() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread() || refreshingCreative) return;

        refreshingCreative = true;
        pushIndexing();
        try {
            SearchTree<ItemStack> tree = mc.getSearchTree(SearchRegistry.CREATIVE_NAMES);
            if (tree instanceof RefreshableSearchTree<?> refreshable) {
                refreshable.refresh();
                lastCreativeGeneration = TranslationManager.layoutGeneration();
                lastCreativeRefreshMs = System.currentTimeMillis();
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.debug("[{}] รีเฟรช Creative Search ไม่สำเร็จ: {}", AnonymousTranslator.DISPLAY_NAME, e.getMessage());
        } finally {
            popIndexing();
            refreshingCreative = false;
        }
    }

    public static boolean refreshJeiFilterNow() {
        Object filter = jeiFilterRef.get();
        if (filter == null || refreshingJei) return false;

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && !mc.isSameThread()) {
            mc.execute(BilingualSearchManager::refreshJeiFilterNow);
            return true;
        }

        refreshingJei = true;
        pushIndexing();
        try {
            for (String methodName : new String[]{"rebuildItemFilter", "rebuildFilter"}) {
                try {
                    Method m = filter.getClass().getDeclaredMethod(methodName);
                    m.setAccessible(true);
                    m.invoke(filter);
                    lastJeiRefreshMs = System.currentTimeMillis();
                    return true;
                } catch (NoSuchMethodException ignored) {}
            }
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.debug("[{}] รีเฟรช JEI Filter ไม่สำเร็จ: {}", AnonymousTranslator.DISPLAY_NAME, e.getMessage());
        } finally {
            popIndexing();
            refreshingJei = false;
        }
        return false;
    }

    public static boolean refreshEmiSearchNow() {
        try {
            Class<?> reloadMgr = Class.forName("dev.emi.emi.runtime.EmiReloadManager");
            Method reload = reloadMgr.getMethod("reload");
            reload.invoke(null);
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.debug("[{}] รีเฟรช EMI Search ไม่สำเร็จ: {}", AnonymousTranslator.DISPLAY_NAME, e.getMessage());
            return false;
        }
    }

    public static boolean refreshReiSearchNow() {
        try {
            Class<?> reiRuntimeCls = Class.forName("me.shedaniel.rei.api.client.REIRuntime");
            Object runtime = reiRuntimeCls.getMethod("getInstance").invoke(null);
            if (runtime == null) return false;

            String query = "";
            try {
                Object searchField = reiRuntimeCls.getMethod("getSearchTextField").invoke(runtime);
                if (searchField != null) {
                    Object textObj = searchField.getClass().getMethod("getText").invoke(searchField);
                    if (textObj instanceof String s) {
                        query = s;
                    }
                }
            } catch (Exception ignored) {}

            Object overlayOpt = reiRuntimeCls.getMethod("getOverlay").invoke(runtime);
            if (overlayOpt instanceof Optional<?> opt && opt.isPresent()) {
                Object overlay = opt.get();
                Object entryList = overlay.getClass().getMethod("getEntryList").invoke(overlay);
                if (entryList != null) {
                    Method update = entryList.getClass().getMethod("updateSearch", String.class, boolean.class);
                    update.invoke(entryList, query, true);
                    return true;
                }
            }
            return false;
        } catch (ClassNotFoundException ignored) {
            return false;
        } catch (Exception e) {
            AnonymousTranslator.LOGGER.debug("[{}] รีเฟรช REI Search ไม่สำเร็จ: {}", AnonymousTranslator.DISPLAY_NAME, e.getMessage());
            return false;
        }
    }

    public static void syncAllFromCommand() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;

        mc.execute(() -> {
            PENDING_NEW_TRANSLATIONS.set(0);
            refreshCreativeSearchNow();
            boolean jeiUpdated = refreshJeiFilterNow();
            boolean emiUpdated = refreshEmiSearchNow();
            boolean reiUpdated = refreshReiSearchNow();

            StringBuilder status = new StringBuilder("§a[AnonymousTranslator] 🔄 ซิงก์ดัชนีค้นหา 2 ภาษา (TH/EN) เรียบร้อย: Creative");
            if (jeiUpdated) status.append(", JEI");
            if (emiUpdated) status.append(", EMI");
            if (reiUpdated) status.append(", REI");
            if (mc.player != null) {
                mc.player.sendSystemMessage(TextLayout.preservedLiteral(status.toString()));
            }
        });
    }

    public static String augmentReiText(Object entryStack, String original) {
        if (entryStack == null || original == null) {
            return original;
        }
        try {
            Method getValue = cachedReiGetValueMethod;
            if (getValue == null) {
                getValue = entryStack.getClass().getMethod("getValue");
                getValue.setAccessible(true);
                cachedReiGetValueMethod = getValue;
            }
            Object value = getValue.invoke(entryStack);
            String origLower = original.toLowerCase(Locale.ROOT);
            StringBuilder extra = new StringBuilder(original);

            if (value instanceof ItemStack stack && !stack.isEmpty()) {
                String en = resolveEnglishItemName(stack, original);
                if (en != null && !en.isBlank()) {
                    String enLower = en.toLowerCase(Locale.ROOT);
                    if (!origLower.contains(enLower)) {
                        extra.append('\n').append(enLower);
                    }
                }
                String th = resolveThaiItemName(stack, original);
                if (th != null && !th.isBlank()) {
                    String thLower = th.toLowerCase(Locale.ROOT);
                    if (!origLower.contains(thLower)) {
                        extra.append('\n').append(thLower);
                    }
                }
            } else if (!original.isBlank()) {
                String th = TranslationManager.cachedLiteralOrOriginal(original);
                if (th != null && !th.isBlank() && !origLower.contains(th.toLowerCase(Locale.ROOT))) {
                    extra.append('\n').append(th.toLowerCase(Locale.ROOT));
                }
                String en = TranslationManager.lookupEnglishForTranslated(original);
                if (en != null && !en.isBlank() && !origLower.contains(en.toLowerCase(Locale.ROOT))) {
                    extra.append('\n').append(en.toLowerCase(Locale.ROOT));
                }
            }
            return extra.toString();
        } catch (Exception ignored) {
            return original;
        }
    }

    public static String resolveEnglishItemName(ItemStack stack, String fallbackTitle) {
        if (stack != null && !stack.isEmpty() && !stack.hasCustomHoverName()) {
            TranslationManager.pushSkipLiterals();
            try {
                Component hover = stack.getHoverName();
                if (hover != null) {
                    String resolved = resolveEnglishComponent(hover);
                    if (resolved != null && !resolved.isBlank()) {
                        return resolved;
                    }
                }
            } finally {
                TranslationManager.popSkipLiterals();
            }
            String descEn = TranslationManager.getEnglishTranslation(stack.getDescriptionId());
            if (descEn != null && !descEn.isBlank()) {
                return descEn;
            }
        }

        if (fallbackTitle != null && !fallbackTitle.isBlank()) {
            String reversed = TranslationManager.lookupEnglishForTranslated(fallbackTitle);
            if (reversed != null && !reversed.isBlank()) {
                return reversed;
            }
        }
        return null;
    }

    public static String resolveThaiItemName(ItemStack stack, String currentName) {
        if (stack != null && !stack.isEmpty() && !stack.hasCustomHoverName()) {
            TranslationManager.pushSkipLiterals();
            try {
                Component hover = stack.getHoverName();
                if (hover != null && hover.getContents() instanceof TranslatableContents tc && tc.getArgs().length == 0) {
                    String cached = TranslationManager.getCachedValue(tc.getKey());
                    if (cached != null && !cached.isBlank()) {
                        return cached;
                    }
                }
            } finally {
                TranslationManager.popSkipLiterals();
            }
            String cachedDesc = TranslationManager.getCachedValue(stack.getDescriptionId());
            if (cachedDesc != null && !cachedDesc.isBlank()) {
                return cachedDesc;
            }
        }

        if (currentName != null && !currentName.isBlank()) {
            String lit = TranslationManager.cachedLiteralOrOriginal(currentName);
            if (!lit.equals(currentName)) {
                return lit;
            }
        }
        return currentName;
    }

    private static String resolveEnglishComponent(Component comp) {
        if (comp == null) return null;
        StringBuilder sb = new StringBuilder();
        boolean anyEnglish = false;

        if (comp.getContents() instanceof TranslatableContents tc) {
            String resolved = resolveEnglishTranslatable(tc);
            if (resolved != null) {
                sb.append(resolved);
                anyEnglish = true;
            } else {
                sb.append(comp.getString());
            }
        } else if (comp.getContents() instanceof LiteralContents lit) {
            String raw = lit.text();
            String rev = TranslationManager.lookupEnglishForTranslated(raw);
            if (rev != null && !rev.isBlank()) {
                sb.append(rev);
                anyEnglish = true;
            } else {
                sb.append(raw);
            }
        }

        for (Component sib : comp.getSiblings()) {
            String sub = resolveEnglishComponent(sib);
            if (sub != null && !sub.isBlank()) {
                sb.append(sub);
                anyEnglish = true;
            } else if (sib != null) {
                sb.append(sib.getString());
            }
        }
        return anyEnglish && sb.length() > 0 ? sb.toString() : null;
    }

    private static String resolveEnglishTranslatable(TranslatableContents tc) {
        String pattern = TranslationManager.getEnglishTranslation(tc.getKey());
        if (pattern == null || pattern.isBlank()) {
            return null;
        }
        Object[] args = tc.getArgs();
        if (args == null || args.length == 0) {
            return pattern;
        }

        String[] resolvedArgs = new String[args.length];
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (arg instanceof Component comp) {
                String sub = resolveEnglishComponent(comp);
                resolvedArgs[i] = (sub != null) ? sub : comp.getString();
            } else {
                resolvedArgs[i] = String.valueOf(arg);
            }
        }
        return formatMinecraftTemplate(pattern, resolvedArgs);
    }

    private static String formatMinecraftTemplate(String pattern, String[] args) {
        if (pattern.indexOf('%') < 0) {
            return pattern;
        }
        Matcher m = MC_FORMAT_TOKEN.matcher(pattern);
        StringBuilder out = new StringBuilder(pattern.length() + 16);
        int lastEnd = 0;
        int nextArgIdx = 0;

        while (m.find()) {
            String type = m.group(2);
            if ("%".equals(type)) {
                out.append(pattern, lastEnd, m.start()).append('%');
                lastEnd = m.end();
                continue;
            }
            if (!"s".equalsIgnoreCase(type)) {
                continue;
            }
            String posGroup = m.group(1);
            int idx;
            if (posGroup != null) {
                try {
                    idx = Integer.parseInt(posGroup) - 1;
                } catch (NumberFormatException e) {
                    continue;
                }
            } else {
                idx = nextArgIdx++;
            }
            out.append(pattern, lastEnd, m.start());
            if (idx >= 0 && idx < args.length) {
                out.append(args[idx]);
            } else {
                out.append(m.group());
            }
            lastEnd = m.end();
        }
        out.append(pattern, lastEnd, pattern.length());
        return out.toString();
    }

    public static Collection<String> augmentJeiStrings(Object searchable, Object elementInfo, Collection<String> original) {
        if (original == null || searchable == null || elementInfo == null) {
            return original;
        }

        try {
            SearchableAccessor sAcc = getSearchableAccessor(searchable);
            if (sAcc == null || sAcc.prefixInfoField() == null || sAcc.getPrefixMethod() == null) {
                return original;
            }
            Object prefixInfo = sAcc.prefixInfoField().get(searchable);
            if (prefixInfo == null) return original;
            Object prefixObj = sAcc.getPrefixMethod().invoke(prefixInfo);
            if (!(prefixObj instanceof Character prefixChar) || prefixChar != '\0') {
                return original;
            }

            ElementAccessor eAcc = getElementAccessor(elementInfo);
            Set<String> augmented = new LinkedHashSet<>(original);

            if (eAcc.getTypedIngredientMethod() != null && eAcc.getIngredientMethod() != null) {
                Object typed = eAcc.getTypedIngredientMethod().invoke(elementInfo);
                Object ingredient = (typed != null) ? eAcc.getIngredientMethod().invoke(typed) : null;
                if (ingredient instanceof ItemStack stack) {
                    String en = resolveEnglishItemName(stack, null);
                    if (en != null && !en.isBlank()) {
                        augmented.add(en.toLowerCase(Locale.ROOT));
                    }
                    String th = resolveThaiItemName(stack, en);
                    if (th != null && !th.isBlank()) {
                        augmented.add(th.toLowerCase(Locale.ROOT));
                    }
                }
            }

            if (eAcc.getNameMethod() != null) {
                Object rawNameObj = eAcc.getNameMethod().invoke(elementInfo);
                if (rawNameObj instanceof String rawName && !rawName.isBlank()) {
                    String th = TranslationManager.cachedLiteralOrOriginal(rawName);
                    if (!th.isBlank()) {
                        augmented.add(th.toLowerCase(Locale.ROOT));
                    }
                    String en = TranslationManager.lookupEnglishForTranslated(rawName);
                    if (en != null && !en.isBlank()) {
                        augmented.add(en.toLowerCase(Locale.ROOT));
                    }
                }
            }

            for (String existing : original) {
                if (existing == null || existing.isBlank()) continue;
                String th = TranslationManager.cachedLiteralOrOriginal(existing);
                if (!th.equals(existing) && !th.isBlank()) {
                    augmented.add(th.toLowerCase(Locale.ROOT));
                }
                String en = TranslationManager.lookupEnglishForTranslated(existing);
                if (en != null && !en.isBlank()) {
                    augmented.add(en.toLowerCase(Locale.ROOT));
                }
            }

            return augmented;
        } catch (Exception e) {
            return original;
        }
    }

    private static SearchableAccessor getSearchableAccessor(Object searchable) {
        return SEARCHABLE_ACCESSORS.computeIfAbsent(searchable.getClass(), cls -> {
            Field prefixField = null;
            Method getPrefix = null;
            for (Class<?> cur = cls; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
                for (Field f : cur.getDeclaredFields()) {
                    if (f.getType().getSimpleName().contains("PrefixInfo")) {
                        f.setAccessible(true);
                        prefixField = f;
                        break;
                    }
                }
                if (prefixField != null) break;
            }
            if (prefixField != null) {
                try {
                    Object prefixInfo = prefixField.get(searchable);
                    if (prefixInfo != null) {
                        getPrefix = prefixInfo.getClass().getMethod("getPrefix");
                        getPrefix.setAccessible(true);
                    }
                } catch (Exception ignored) {}
            }
            return new SearchableAccessor(prefixField, getPrefix);
        });
    }

    private static ElementAccessor getElementAccessor(Object elementInfo) {
        return ELEMENT_ACCESSORS.computeIfAbsent(elementInfo.getClass(), cls -> {
            Method getName = null;
            Method getTyped = null;
            Method getIng = cachedGetIngredientMethod;
            try {
                getName = cls.getMethod("getName");
                getName.setAccessible(true);
            } catch (NoSuchMethodException ignored) {}
            try {
                getTyped = cls.getMethod("getTypedIngredient");
                getTyped.setAccessible(true);
            } catch (NoSuchMethodException ignored) {}

            if (getIng == null) {
                try {
                    Class<?> typedIface = Class.forName("mezz.jei.api.ingredients.ITypedIngredient");
                    getIng = typedIface.getMethod("getIngredient");
                    cachedGetIngredientMethod = getIng;
                } catch (Exception ignored) {
                    if (getTyped != null) {
                        try {
                            Object typed = getTyped.invoke(elementInfo);
                            if (typed != null) {
                                getIng = typed.getClass().getMethod("getIngredient");
                                getIng.setAccessible(true);
                                cachedGetIngredientMethod = getIng;
                            }
                        } catch (Exception ignored2) {}
                    }
                }
            }
            return new ElementAccessor(getName, getTyped, getIng);
        });
    }
}