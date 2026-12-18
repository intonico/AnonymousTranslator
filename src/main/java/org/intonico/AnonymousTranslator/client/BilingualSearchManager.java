package org.intonico.anonymoustranslator.client;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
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
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import org.intonico.anonymoustranslator.AnonymousTranslator;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.TranslationManager;

public final class BilingualSearchManager {
    private static final ThreadLocal<Integer> INDEXING_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final Pattern MC_FORMAT_TOKEN = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");

    private record JeiStringFrame(Object searchable, Object element) {}

    private static final ThreadLocal<Deque<JeiStringFrame>> JEI_STRING_FRAMES =
            ThreadLocal.withInitial(ArrayDeque::new);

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
    private record IngredientAccessor(
            Method getDisplayNameMethod,
            Method getNameMethod,
            Method getTextComponentMethod,
            Method getTranslationKeyMethod,
            Method getItemStackMethod,
            Method getFluidMethod
    ) {}

    private static final Map<Class<?>, SearchableAccessor> SEARCHABLE_ACCESSORS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, ElementAccessor> ELEMENT_ACCESSORS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, IngredientAccessor> INGREDIENT_ACCESSORS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Optional<Method>> REI_GET_VALUE_METHODS = new ConcurrentHashMap<>();
    private static volatile Method cachedGetIngredientMethod;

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
        JEI_STRING_FRAMES.remove();
    }

    public static boolean isIndexing() {
        return INDEXING_DEPTH.get() > 0;
    }

    public static void beginJeiGetStrings(Object searchable, Object element) {
        Deque<JeiStringFrame> stack = JEI_STRING_FRAMES.get();
        if (stack.size() >= 16) {
            stack.clear();
        }
        stack.push(new JeiStringFrame(searchable, element));
        pushIndexing();
    }

    public static Collection<String> endJeiGetStrings(Collection<String> original) {
        Deque<JeiStringFrame> stack = JEI_STRING_FRAMES.get();
        JeiStringFrame frame = stack.isEmpty() ? null : stack.pop();
        if (stack.isEmpty()) {
            JEI_STRING_FRAMES.remove();
        }
        try {
            if (frame == null) {
                return original;
            }
            AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
            if (!cfg.enabled || !cfg.bilingualSearch) {
                return original;
            }
            Collection<String> augmented = augmentJeiStrings(frame.searchable(), frame.element(), original);
            return (augmented != null) ? augmented : original;
        } finally {
            popIndexing();
        }
    }

    public static Set<String> endJeiGetStringsSet(Collection<String> original) {
        Collection<String> res = endJeiGetStrings(original);
        if (res instanceof Set<String> set) {
            return set;
        }
        return (res == null) ? Set.of() : new LinkedHashSet<>(res);
    }

    public static List<String> endJeiGetStringsList(Collection<String> original) {
        Collection<String> res = endJeiGetStrings(original);
        if (res instanceof List<String> list) {
            return list;
        }
        return (res == null) ? List.of() : new ArrayList<>(res);
    }

    public static void cancelJeiGetStrings() {
        Deque<JeiStringFrame> stack = JEI_STRING_FRAMES.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
        if (stack.isEmpty()) {
            JEI_STRING_FRAMES.remove();
        }
        popIndexing();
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

    public static Component augmentEmiName(Object emiStack, Component original) {
        if (emiStack == null || original == null) {
            return original;
        }
        Set<String> extra = new LinkedHashSet<>();
        TranslationManager.pushSkipLiterals();
        String origStr;
        try {
            origStr = original.getString();
            String enFromComp = resolveEnglishComponent(original);
            if (enFromComp != null && !enFromComp.isBlank()) {
                extra.add(enFromComp);
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }
        collectBilingualFromObject(emiStack, origStr, extra);

        if (extra.isEmpty()) {
            return original;
        }
        String origLower = origStr.toLowerCase(Locale.ROOT);
        MutableComponent combined = null;
        for (String term : extra) {
            if (term != null && !term.isBlank() && !origLower.contains(term.toLowerCase(Locale.ROOT))) {
                if (combined == null) {
                    combined = original.copy();
                }
                combined.append(" ").append(term);
            }
        }
        return (combined != null) ? combined : original;
    }

    public static List<Component> augmentEmiTooltip(Object emiStack, List<Component> original) {
        if (emiStack == null || original == null) {
            return original;
        }
        Set<String> extra = new LinkedHashSet<>();
        String firstPlain = "";
        TranslationManager.pushSkipLiterals();
        try {
            if (!original.isEmpty() && original.get(0) != null) {
                firstPlain = original.get(0).getString();
                String enComp = resolveEnglishComponent(original.get(0));
                if (enComp != null && !enComp.isBlank()) {
                    extra.add(enComp);
                }
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }
        collectBilingualFromObject(emiStack, firstPlain, extra);

        if (extra.isEmpty()) {
            return original;
        }

        StringBuilder existingJoined = new StringBuilder();
        TranslationManager.pushSkipLiterals();
        try {
            for (Component c : original) {
                if (c != null) {
                    existingJoined.append(c.getString().toLowerCase(Locale.ROOT)).append('\n');
                }
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }
        String existingLower = existingJoined.toString();

        List<Component> out = null;
        for (String term : extra) {
            if (term != null && !term.isBlank() && !existingLower.contains(term.toLowerCase(Locale.ROOT))) {
                if (out == null) {
                    out = new ArrayList<>(original.size() + extra.size());
                    out.addAll(original);
                }
                out.add(TextLayout.preservedLiteral(term));
            }
        }
        return (out != null) ? out : original;
    }

    public static Set<String> extractBilingualKeywords(Object obj, String fallbackDisplay) {
        Set<String> keywords = new LinkedHashSet<>();
        if (fallbackDisplay != null && !fallbackDisplay.isBlank()) {
            keywords.add(fallbackDisplay);
        }
        collectBilingualFromObject(obj, fallbackDisplay, keywords);
        return keywords;
    }

    public static String augmentReiText(Object entryStack, String original) {
        if (entryStack == null || original == null) {
            return original;
        }
        try {
            Optional<Method> getValueOpt = REI_GET_VALUE_METHODS.computeIfAbsent(entryStack.getClass(), cls -> {
                try {
                    Method m = cls.getMethod("getValue");
                    m.setAccessible(true);
                    return Optional.of(m);
                } catch (NoSuchMethodException ignored) {
                    return Optional.empty();
                }
            });
            if (getValueOpt.isEmpty()) {
                return original;
            }
            Object value = getValueOpt.get().invoke(entryStack);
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
            } else if (value != null) {
                Set<String> found = new LinkedHashSet<>();
                collectBilingualFromObject(value, original, found);
                for (String term : found) {
                    if (term != null && !term.isBlank()) {
                        String lower = term.toLowerCase(Locale.ROOT);
                        if (!origLower.contains(lower)) {
                            extra.append('\n').append(lower);
                        }
                    }
                }
            }
            return extra.toString();
        } catch (Exception ignored) {
            return original;
        }
    }

    private static void collectBilingualFromObject(Object obj, String fallbackText, Set<String> out) {
        if (obj == null) return;

        if (obj instanceof ItemStack stack) {
            if (!stack.isEmpty()) {
                String en = resolveEnglishItemName(stack, fallbackText);
                if (en != null && !en.isBlank()) out.add(en);
                String th = resolveThaiItemName(stack, fallbackText);
                if (th != null && !th.isBlank()) out.add(th);
            }
            return;
        }

        if (obj instanceof FluidStack fluid) {
            if (!fluid.isEmpty()) {
                TranslationManager.pushSkipLiterals();
                try {
                    Component disp = fluid.getDisplayName();
                    if (disp != null) {
                        String enComp = resolveEnglishComponent(disp);
                        if (enComp != null && !enComp.isBlank()) out.add(enComp);
                        String plain = disp.getString();
                        if (!plain.isBlank()) {
                            out.add(plain);
                            addLiteralBilingual(plain, out);
                        }
                    }
                } finally {
                    TranslationManager.popSkipLiterals();
                }
                String transKey = fluid.getTranslationKey();
                addKeyBilingual(transKey, out);
            }
            return;
        }

        IngredientAccessor acc = getIngredientAccessor(obj);
        if (acc.getItemStackMethod() != null) {
            try {
                Object innerStack = acc.getItemStackMethod().invoke(obj);
                if (innerStack instanceof ItemStack stack && !stack.isEmpty()) {
                    collectBilingualFromObject(stack, fallbackText, out);
                    return;
                }
            } catch (Exception ignored) {}
        }

        if (acc.getTranslationKeyMethod() != null) {
            try {
                Object keyObj = acc.getTranslationKeyMethod().invoke(obj);
                if (keyObj instanceof String key && !key.isBlank()) {
                    addKeyBilingual(key, out);
                }
            } catch (Exception ignored) {}
        }

        if (acc.getFluidMethod() != null) {
            try {
                Object fluidObj = acc.getFluidMethod().invoke(obj);
                if (fluidObj != null) {
                    Method getType = fluidObj.getClass().getMethod("getFluidType");
                    Object fluidType = getType.invoke(fluidObj);
                    if (fluidType != null) {
                        Method getDescId = fluidType.getClass().getMethod("getDescriptionId");
                        Object descId = getDescId.invoke(fluidType);
                        if (descId instanceof String key) {
                            addKeyBilingual(key, out);
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        for (Method m : new Method[]{acc.getDisplayNameMethod(), acc.getNameMethod(), acc.getTextComponentMethod()}) {
            if (m == null) continue;
            try {
                Object res = m.invoke(obj);
                if (res instanceof Component comp) {
                    TranslationManager.pushSkipLiterals();
                    try {
                        String enComp = resolveEnglishComponent(comp);
                        if (enComp != null && !enComp.isBlank()) out.add(enComp);
                        String plain = comp.getString();
                        if (!plain.isBlank()) {
                            out.add(plain);
                            addLiteralBilingual(plain, out);
                        }
                    } finally {
                        TranslationManager.popSkipLiterals();
                    }
                } else if (res instanceof String str && !str.isBlank()) {
                    out.add(str);
                    addLiteralBilingual(str, out);
                }
            } catch (Exception ignored) {}
        }

        if (fallbackText != null && !fallbackText.isBlank()) {
            addLiteralBilingual(fallbackText, out);
        }
    }

    private static void addKeyBilingual(String key, Set<String> out) {
        if (key == null || key.isBlank()) return;
        String en = TranslationManager.getEnglishTranslation(key);
        if (en != null && !en.isBlank()) out.add(en);
        String cached = TranslationManager.getCachedValue(key);
        if (cached != null && !cached.isBlank()) out.add(cached);
    }

    private static void addLiteralBilingual(String text, Set<String> out) {
        if (text == null || text.isBlank()) return;
        String th = TranslationManager.cachedLiteralOrOriginal(text);
        if (th != null && !th.isBlank()) out.add(th);
        String en = TranslationManager.lookupEnglishForTranslated(text);
        if (en != null && !en.isBlank()) out.add(en);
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
                String rendered = comp.getString();
                String reversed = TranslationManager.lookupEnglishForTranslated(rendered);
                if (reversed != null && !reversed.isBlank()) {
                    sb.append(reversed);
                    anyEnglish = true;
                } else if (tc.getArgs().length == 0 && tc.getFallback() != null && !tc.getFallback().isBlank()) {
                    sb.append(tc.getFallback());
                    anyEnglish = true;
                } else {
                    sb.append(rendered);
                }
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
                if (ingredient != null) {
                    Set<String> ingTerms = new LinkedHashSet<>();
                    collectBilingualFromObject(ingredient, null, ingTerms);
                    for (String term : ingTerms) {
                        if (term != null && !term.isBlank()) {
                            augmented.add(term.toLowerCase(Locale.ROOT));
                        }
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

    private static IngredientAccessor getIngredientAccessor(Object obj) {
        return INGREDIENT_ACCESSORS.computeIfAbsent(obj.getClass(), cls -> new IngredientAccessor(
                findNoArgMethod(cls, "getDisplayName"),
                findNoArgMethod(cls, "getName"),
                findNoArgMethod(cls, "getTextComponent"),
                findNoArgMethod(cls, "getTranslationKey"),
                findNoArgMethod(cls, "getItemStack"),
                findNoArgMethod(cls, "getFluid")
        ));
    }

    private static Method findNoArgMethod(Class<?> cls, String name) {
        try {
            Method m = cls.getMethod(name);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException ignored) {
            return null;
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
            Method getName = findNoArgMethod(cls, "getName");
            Method getTyped = findNoArgMethod(cls, "getTypedIngredient");
            Method getIng = cachedGetIngredientMethod;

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