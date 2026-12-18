package org.intonico.anonymoustranslator.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.intonico.anonymoustranslator.AICascadeManager;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.CacheTransferManager;
import org.intonico.anonymoustranslator.CacheUpgradeManager;
import org.intonico.anonymoustranslator.ExportManager;
import org.intonico.anonymoustranslator.ForgePlatform;
import org.intonico.anonymoustranslator.ModFilterManager;
import org.intonico.anonymoustranslator.MultiplayerGuard;
import org.intonico.anonymoustranslator.TranslationManager;

public class AnonymousTranslatorConfigScreen extends Screen {
    private static final String[] TONE_ORDER = {"balanced", "rpg", "tech", "bilingual"};
    private static final String[] CHAT_MODE_ORDER = {"ondemand", "auto", "off"};

    private record ScrollLabel(String text, int relX, int relY, int color) {}

    private final Screen parent;
    private final ModWindowController window = new ModWindowController(UiLayoutManager.WIN_CONFIG, 308, 250, 286, 174);
    private final ModWindowController.ScrollbarState scrollbar = new ModWindowController.ScrollbarState();

    private int activeTab = 0; // 0 = ทั่วไป, 1 = AI & Local AI, 2 = กรอง & เซิร์ฟ
    private int scrollOffset = 0;
    private int maxScroll = 0;
    private boolean contentDragging = false;
    private int contentDragStartY = 0;
    private int contentDragStartScroll = 0;
    private boolean resetArmed = false;
    private boolean pendingHudReset = false;
    private boolean hasDraftHudChanges = false;
    private UiLayoutManager.HudBoxLayout draftStatusHud;
    private UiLayoutManager.HudBoxLayout draftInspectorHud;
    private String pendingFocusBoxId = null;
    private String statusBanner = "";

    private boolean enabled;
    private boolean bilingualTooltip;
    private boolean bilingualSearch;
    private boolean translateLiterals;
    private boolean translateVanilla;
    private boolean maskDynamicNumbers;
    private boolean mergeTooltipSentences;
    private boolean showStatusHud;
    private boolean hudAvoidEffects;
    private boolean safeScreenProtection;
    private boolean autoDetectSourceLanguage;
    private boolean translateWhileIndexing;
    private boolean playNotificationSound;
    private boolean showNotificationToast;
    private String targetLanguage;
    private String requestDelayMsStr;
    private String tooltipMaxWidthStr;
    private String maxBatchSizeStr;

    private boolean serverSafeMode;
    private String multiplayerChatMode;
    private boolean translateScoreboard;
    private boolean translateTabList;
    private boolean translateBossBar;
    private boolean translateActionBar;
    private boolean translateSigns;
    private boolean translateCustomItemNames;

    private boolean enableAI;
    private String translationTone;
    private boolean preferLlmOverDeepL;
    private boolean enableLocalAI;
    private boolean localAiFirst;
    private boolean showSecrets = false;
    private boolean testingAi = false;
    private boolean detectingModels = false;
    private int aiTestToken = 0;
    private int modelDetectToken = 0;
    private String geminiKey;
    private String geminiModel;
    private String openaiKey;
    private String openaiModel;
    private String openaiUrl;
    private String deeplKey;
    private String localAiUrl;
    private String localAiModel;
    private String localAiApiKey;
    private String aiTimeoutSecondsStr;
    private String localAiTimeoutSecondsStr;
    private String localBatchSizeStr;
    private String cloudBatchSizeStr;

    private List<String> detectedModels = List.of();
    private int detectedModelIndex = 0;
    private String lastDetectedUrl = "";

    private String ignoredModsCsv;
    private String ignoredScreensCsv;

    private EditBox targetLanguageBox;
    private EditBox requestDelayBox;
    private EditBox tooltipMaxWidthBox;
    private EditBox maxBatchSizeBox;
    private EditBox geminiKeyBox;
    private EditBox geminiModelBox;
    private EditBox openaiKeyBox;
    private EditBox openaiModelBox;
    private EditBox openaiUrlBox;
    private EditBox deeplKeyBox;
    private EditBox localUrlBox;
    private EditBox localModelBox;
    private EditBox localApiKeyBox;
    private EditBox aiTimeoutBox;
    private EditBox localTimeoutBox;
    private EditBox localBatchSizeBox;
    private EditBox cloudBatchSizeBox;
    private EditBox ignoredModsBox;
    private EditBox ignoredScreensBox;
    private Button testAiBtn;
    private Button detectModelsBtn;
    private Button resetDefaultsBtn;

    private final List<AbstractWidget> fixedWidgets = new ArrayList<>();
    private final List<AbstractWidget> scrollableWidgets = new ArrayList<>();
    private final List<Integer> scrollableRelY = new ArrayList<>();
    private final List<ScrollLabel> scrollLabels = new ArrayList<>();

    public AnonymousTranslatorConfigScreen(Screen parent) {
        super(Component.literal("AnonymousTranslator Configuration"));
        this.parent = parent;

        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        this.enabled = cfg.enabled;
        this.bilingualTooltip = cfg.bilingualTooltip;
        this.bilingualSearch = cfg.bilingualSearch;
        this.translateLiterals = cfg.translateLiterals;
        this.translateVanilla = cfg.translateVanilla;
        this.maskDynamicNumbers = cfg.maskDynamicNumbers;
        this.mergeTooltipSentences = cfg.mergeTooltipSentences;
        this.showStatusHud = cfg.showStatusHud;
        this.hudAvoidEffects = cfg.hudAvoidEffects;
        this.draftStatusHud = UiLayoutManager.getStatusHudLayout();
        this.draftInspectorHud = UiLayoutManager.getInspectorHudLayout();
        this.safeScreenProtection = cfg.safeScreenProtection;
        this.autoDetectSourceLanguage = cfg.autoDetectSourceLanguage;
        this.translateWhileIndexing = cfg.translateWhileIndexing;
        this.playNotificationSound = cfg.playNotificationSound;
        this.showNotificationToast = cfg.showNotificationToast;
        this.targetLanguage = safeStr(cfg.targetLanguage);
        this.requestDelayMsStr = String.valueOf(Math.max(0, cfg.requestDelayMs));
        this.tooltipMaxWidthStr = String.valueOf(AnonymousTranslatorConfig.clampTooltipMaxWidth(cfg.tooltipMaxWidth));
        this.maxBatchSizeStr = String.valueOf(Math.max(1, cfg.maxBatchSize));
        this.ignoredModsCsv = ModFilterManager.getIgnoredModsCsv();
        this.ignoredScreensCsv = ModFilterManager.getIgnoredScreensCsv();

        this.serverSafeMode = cfg.serverSafeMode;
        this.multiplayerChatMode = AnonymousTranslatorConfig.normalizeChatMode(cfg.multiplayerChatMode);
        this.translateScoreboard = cfg.translateScoreboard;
        this.translateTabList = cfg.translateTabList;
        this.translateBossBar = cfg.translateBossBar;
        this.translateActionBar = cfg.translateActionBar;
        this.translateSigns = cfg.translateSigns;
        this.translateCustomItemNames = cfg.translateCustomItemNames;

        AICascadeManager.AIConfigFile ai = AICascadeManager.getConfig();
        this.enableAI = ai.enableAI;
        this.translationTone = AICascadeManager.normalizeTone(ai.translationTone);
        this.preferLlmOverDeepL = ai.preferLlmOverDeepL;
        this.enableLocalAI = ai.enableLocalAI;
        this.localAiFirst = ai.localAiFirst;
        this.geminiKey = safeStr(ai.geminiApiKey);
        this.geminiModel = safeStr(ai.geminiModel);
        this.openaiKey = safeStr(ai.openaiApiKey);
        this.openaiModel = safeStr(ai.openaiModel);
        this.openaiUrl = safeStr(ai.openaiApiUrl);
        this.deeplKey = safeStr(ai.deeplApiKey);
        this.localAiUrl = safeStr(ai.localAiUrl);
        this.localAiModel = safeStr(ai.localAiModel);
        this.localAiApiKey = safeStr(ai.localAiApiKey);
        this.aiTimeoutSecondsStr = String.valueOf(Math.max(5, ai.aiTimeoutSeconds));
        this.localAiTimeoutSecondsStr = String.valueOf(Math.max(5, ai.localAiTimeoutSeconds));
        this.localBatchSizeStr = String.valueOf(Math.max(1, ai.localBatchSize));
        this.cloudBatchSizeStr = String.valueOf(Math.max(1, ai.cloudBatchSize));
    }

    private int scrollAreaTop() { return this.window.y() + 40; }
    private int scrollAreaBottom() { return this.window.y() + this.window.height() - 39; }
    private int scrollbarTrackX() { return this.window.x() + this.window.width() - 10; }
    private int scrollbarTrackW() { return 5; }

    @Override
    protected void init() {
        this.setFocused(null);
        clearBoxRefs();
        this.fixedWidgets.clear();
        this.scrollableWidgets.clear();
        this.scrollableRelY.clear();
        this.scrollLabels.clear();

        this.window.resolveBounds(this.width, this.height);
        int winX = this.window.x();
        int winY = this.window.y();
        int winW = this.window.width();
        int winH = this.window.height();

        int innerX = winX + 8;
        int innerW = Math.max(200, winW - 16);
        int tabY = winY + 21;
        int tabGap = 4;
        int tabW = (innerW - tabGap * 2) / 3;

        addTabButton(innerX, tabY, tabW, "⚙ ทั่วไป", 0);
        addTabButton(innerX + tabW + tabGap, tabY, tabW, "🤖 ตั้งค่า AI", 1);
        addTabButton(innerX + (tabW + tabGap) * 2, tabY, innerW - (tabW + tabGap) * 2, "🛡 กรอง & เซิร์ฟ", 2);

        int contentRelBottom;
        int scrollInnerW = Math.max(180, winW - 24);
        if (activeTab == 0) {
            contentRelBottom = initGeneralTab(winX + 8, winY, scrollInnerW);
        } else if (activeTab == 1) {
            contentRelBottom = initAiTab(winX + 8, winY, scrollInnerW);
        } else {
            contentRelBottom = initFilterAndServerTab(winX + 8, winY, scrollInnerW);
        }

        int viewH = Math.max(24, scrollAreaBottom() - scrollAreaTop());
        int contentAbsBottom = winY + contentRelBottom;
        int totalContentH = Math.max(0, contentAbsBottom - scrollAreaTop());
        this.maxScroll = Math.max(0, totalContentH - viewH);
        if (this.scrollOffset > this.maxScroll) {
            this.scrollOffset = this.maxScroll;
        }
        applyScrollToWidgets();

        int footerY = winY + winH - 25;
        int btnGap = 3;
        int availFooter = innerW - btnGap * 4;
        int saveW = Math.round(availFooter * 0.25f);
        int hudW = Math.round(availFooter * 0.17f);
        int guideW = Math.round(availFooter * 0.19f);
        int resetW = Math.round(availFooter * 0.20f);
        int cancelW = availFooter - saveW - hudW - guideW - resetW;

        addFixedWidget(Button.builder(Component.literal("§a✔ บันทึก"), b -> saveAndClose())
                .bounds(innerX, footerY, saveW, 18).build());
        addFixedWidget(Button.builder(Component.literal("§b🎨 HUD"), b -> openHudEditor())
                .bounds(innerX + saveW + btnGap, footerY, hudW, 18).build());
        addFixedWidget(Button.builder(Component.literal("§e📖 คู่มือ"), b -> openGuide())
                .bounds(innerX + saveW + hudW + btnGap * 2, footerY, guideW, 18).build());
        this.resetDefaultsBtn = addFixedWidget(
                Button.builder(Component.literal(this.resetArmed ? "§4§l✔ ยืนยัน?" : "§6↺ ค่าเดิม"), b -> handleResetDefaultsClick())
                        .bounds(innerX + saveW + hudW + guideW + btnGap * 3, footerY, resetW, 18).build()
        );
        addFixedWidget(Button.builder(Component.literal("§c✖ ยกเลิก"), b -> onClose())
                .bounds(innerX + saveW + hudW + guideW + resetW + btnGap * 4, footerY, cancelW, 18).build());

        restoreFocusedBox();
    }

    private <T extends AbstractWidget> T addFixedWidget(T widget) {
        this.addRenderableWidget(widget);
        this.fixedWidgets.add(widget);
        return widget;
    }

    private <T extends AbstractWidget> T addScrollWidget(T widget) {
        this.addWidget(widget);
        this.scrollableWidgets.add(widget);
        this.scrollableRelY.add(widget.getY() - this.window.y());
        return widget;
    }

    private void addScrollLabel(String text, int absX, int absY, int color) {
        this.scrollLabels.add(new ScrollLabel(text, absX - this.window.x(), absY - this.window.y(), color));
    }

    private void applyScrollToWidgets() {
        int viewTop = scrollAreaTop();
        int viewBottom = scrollAreaBottom();
        int winY = this.window.y();
        GuiEventListener focused = this.getFocused();
        for (int i = 0; i < scrollableWidgets.size(); i++) {
            AbstractWidget w = scrollableWidgets.get(i);
            int newY = winY + scrollableRelY.get(i) - this.scrollOffset;
            w.setY(newY);
            w.visible = (newY + w.getHeight() > viewTop) && (newY < viewBottom);
            if (!w.visible && focused == w) {
                this.setFocused(null);
                focused = null;
            }
        }
    }

    private void ensureFocusedWidgetVisible() {
        GuiEventListener focused = this.getFocused();
        if (!(focused instanceof AbstractWidget w) || this.maxScroll <= 0) {
            return;
        }
        int idx = this.scrollableWidgets.indexOf(w);
        if (idx < 0) return;

        int viewTop = scrollAreaTop();
        int viewBottom = scrollAreaBottom();
        int relTop = this.window.y() + this.scrollableRelY.get(idx);
        int curY = relTop - this.scrollOffset;
        int curBottom = curY + w.getHeight();

        int nextScroll = this.scrollOffset;
        if (curY < viewTop + 2) {
            nextScroll = Math.max(0, relTop - (viewTop + 12));
        } else if (curBottom > viewBottom - 2) {
            nextScroll = Math.min(this.maxScroll, (relTop + w.getHeight()) - (viewBottom - 4));
        }
        if (nextScroll != this.scrollOffset) {
            this.scrollOffset = nextScroll;
            applyScrollToWidgets();
        }
    }

    private void shiftAllWidgets(int dx, int dy) {
        if (dx == 0 && dy == 0) return;
        for (GuiEventListener child : this.children()) {
            if (child instanceof AbstractWidget w) {
                w.setX(w.getX() + dx);
                w.setY(w.getY() + dy);
            }
        }
    }

    private void relayoutWindow() {
        this.pendingFocusBoxId = captureFocusedBoxId();
        syncFieldsFromBoxes();
        this.clearWidgets();
        this.setFocused(null);
        this.init();
    }

    private String captureFocusedBoxId() {
        GuiEventListener f = this.getFocused();
        if (f == null) return null;
        if (f == this.targetLanguageBox) return "targetLanguage";
        if (f == this.requestDelayBox) return "requestDelay";
        if (f == this.tooltipMaxWidthBox) return "tooltipMaxWidth";
        if (f == this.maxBatchSizeBox) return "maxBatchSize";
        if (f == this.geminiKeyBox) return "geminiKey";
        if (f == this.geminiModelBox) return "geminiModel";
        if (f == this.openaiKeyBox) return "openaiKey";
        if (f == this.openaiModelBox) return "openaiModel";
        if (f == this.openaiUrlBox) return "openaiUrl";
        if (f == this.deeplKeyBox) return "deeplKey";
        if (f == this.localUrlBox) return "localUrl";
        if (f == this.localModelBox) return "localModel";
        if (f == this.localApiKeyBox) return "localApiKey";
        if (f == this.aiTimeoutBox) return "aiTimeout";
        if (f == this.localTimeoutBox) return "localTimeout";
        if (f == this.localBatchSizeBox) return "localBatchSize";
        if (f == this.cloudBatchSizeBox) return "cloudBatchSize";
        if (f == this.ignoredModsBox) return "ignoredMods";
        if (f == this.ignoredScreensBox) return "ignoredScreens";
        return null;
    }

    private void restoreFocusedBox() {
        if (this.pendingFocusBoxId == null) return;
        String id = this.pendingFocusBoxId;
        this.pendingFocusBoxId = null;
        EditBox target = switch (id) {
            case "targetLanguage" -> this.targetLanguageBox;
            case "requestDelay" -> this.requestDelayBox;
            case "tooltipMaxWidth" -> this.tooltipMaxWidthBox;
            case "maxBatchSize" -> this.maxBatchSizeBox;
            case "geminiKey" -> this.geminiKeyBox;
            case "geminiModel" -> this.geminiModelBox;
            case "openaiKey" -> this.openaiKeyBox;
            case "openaiModel" -> this.openaiModelBox;
            case "openaiUrl" -> this.openaiUrlBox;
            case "deeplKey" -> this.deeplKeyBox;
            case "localUrl" -> this.localUrlBox;
            case "localModel" -> this.localModelBox;
            case "localApiKey" -> this.localApiKeyBox;
            case "aiTimeout" -> this.aiTimeoutBox;
            case "localTimeout" -> this.localTimeoutBox;
            case "localBatchSize" -> this.localBatchSizeBox;
            case "cloudBatchSize" -> this.cloudBatchSizeBox;
            case "ignoredMods" -> this.ignoredModsBox;
            case "ignoredScreens" -> this.ignoredScreensBox;
            default -> null;
        };
        if (target != null && target.visible) {
            this.setFocused(target);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.window.mouseClicked(mouseX, mouseY, button, this::relayoutWindow, this::onClose)) {
            return true;
        }
        int viewTop = scrollAreaTop();
        int viewBottom = scrollAreaBottom();
        int trackH = Math.max(20, viewBottom - viewTop);
        int barScroll = this.scrollbar.handleMouseClicked(
                mouseX, mouseY, button,
                scrollbarTrackX(), viewTop, scrollbarTrackW(), trackH,
                this.scrollOffset, this.maxScroll, trackH + this.maxScroll, trackH
        );
        if (barScroll >= 0) {
            this.scrollOffset = barScroll;
            applyScrollToWidgets();
            return true;
        }

        if (mouseY < viewTop || mouseY >= viewBottom) {
            for (AbstractWidget w : fixedWidgets) {
                if (w.mouseClicked(mouseX, mouseY, button)) {
                    if (w != this.resetDefaultsBtn && this.resetArmed) {
                        this.resetArmed = false;
                        if (this.resetDefaultsBtn != null) {
                            this.resetDefaultsBtn.setMessage(Component.literal("§6↺ ค่าเดิม"));
                        }
                    }
                    if (this.minecraft != null && this.minecraft.screen == this && this.children().contains(w)) {
                        this.setFocused(w);
                        if (button == 0) {
                            this.setDragging(true);
                        }
                    }
                    return true;
                }
            }
            this.setFocused(null);
            return false;
        }

        if (this.resetArmed) {
            this.resetArmed = false;
            if (this.resetDefaultsBtn != null) {
                this.resetDefaultsBtn.setMessage(Component.literal("§6↺ ค่าเดิม"));
            }
        }

        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        if (!handled) {
            this.setFocused(null);
            if (button == 0 && this.maxScroll > 0
                    && mouseX >= this.window.x() + 4 && mouseX < this.window.x() + this.window.width() - 4) {
                this.contentDragging = true;
                this.contentDragStartY = (int) Math.round(mouseY);
                this.contentDragStartScroll = this.scrollOffset;
                return true;
            }
        }
        return handled;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.window.mouseDragged(mouseX, mouseY, button, this::shiftAllWidgets, this::relayoutWindow)) {
            return true;
        }
        int viewTop = scrollAreaTop();
        int trackH = Math.max(20, scrollAreaBottom() - viewTop);
        int barScroll = this.scrollbar.handleMouseDragged(
                mouseY, button,
                viewTop, trackH,
                this.maxScroll, trackH + this.maxScroll, trackH
        );
        if (barScroll >= 0) {
            this.scrollOffset = barScroll;
            applyScrollToWidgets();
            return true;
        }
        if (button == 0 && this.contentDragging && this.maxScroll > 0) {
            int dy = (int) Math.round(mouseY) - this.contentDragStartY;
            this.scrollOffset = Math.max(0, Math.min(this.maxScroll, this.contentDragStartScroll - dy));
            applyScrollToWidgets();
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.window.mouseReleased(button)) {
            return true;
        }
        if (this.scrollbar.handleMouseReleased(button)) {
            return true;
        }
        if (button == 0 && this.contentDragging) {
            this.contentDragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (this.maxScroll > 0) {
            this.scrollOffset = Math.max(0, Math.min(this.maxScroll, this.scrollOffset - (int) Math.round(delta * 14.0)));
            applyScrollToWidgets();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean handled = super.keyPressed(keyCode, scanCode, modifiers);
        if (keyCode == 258) {
            ensureFocusedWidgetVisible();
        }
        return handled;
    }

    private void addTabButton(int x, int y, int w, String label, int tabIdx) {
        String text = (activeTab == tabIdx) ? "§e§l" + label : "§7" + label;
        Button btn = Button.builder(Component.literal(text), b -> switchTab(tabIdx))
                .bounds(x, y, w, 16).build();
        btn.active = (activeTab != tabIdx);
        addFixedWidget(btn);
    }

    private int initGeneralTab(int leftX, int winY, int innerW) {
        int colW = (innerW - 4) / 2;
        int rightX = leftX + colW + 4;
        int rightW = innerW - colW - 4;
        int h = 18;
        int step = 20;
        int y = winY + 42;

        addScrollWidget(createToggleButton(leftX, y, colW, h,
                "เปิดใช้งานม็อด", this.enabled, v -> this.enabled = v));
        addScrollWidget(createToggleButton(rightX, y, rightW, h,
                "แสดง 2 ภาษา", this.bilingualTooltip, v -> this.bilingualTooltip = v));

        y += step;
        addScrollWidget(createToggleButton(leftX, y, colW, h,
                "ค้นหา 2 ภาษา", this.bilingualSearch, v -> this.bilingualSearch = v));
        addScrollWidget(createToggleButton(rightX, y, rightW, h,
                "แปลเควสต์/หนังสือ", this.translateLiterals, v -> this.translateLiterals = v));

        y += step;
        addScrollWidget(createToggleButton(leftX, y, colW, h,
                "แปล Vanilla", this.translateVanilla, v -> this.translateVanilla = v));
        addScrollWidget(createToggleButton(rightX, y, rightW, h,
                "รวบตัวเลขวิ่ง", this.maskDynamicNumbers, v -> this.maskDynamicNumbers = v));

        y += step;
        addScrollWidget(createToggleButton(leftX, y, colW, h,
                "แถบสถานะ HUD", this.showStatusHud, v -> this.showStatusHud = v));
        addScrollWidget(createToggleButton(rightX, y, rightW, h,
                "HUD หลบไอคอนยา", this.hudAvoidEffects, v -> this.hudAvoidEffects = v));

        y += step;
        addScrollWidget(createToggleButton(leftX, y, colW, h,
                "กันจอแช็ต/โค้ด", this.safeScreenProtection, v -> this.safeScreenProtection = v));
        addScrollWidget(createToggleButton(rightX, y, rightW, h,
                "ตรวจจับภาษาอัตโนมัติ", this.autoDetectSourceLanguage, v -> this.autoDetectSourceLanguage = v));

        y += step;
        addScrollWidget(createToggleButton(leftX, y, colW, h,
                "รวมประโยค Tooltip", this.mergeTooltipSentences, v -> this.mergeTooltipSentences = v));
        addScrollWidget(createToggleButton(rightX, y, rightW, h,
                "แปลตอนทำดัชนีค้นหา", this.translateWhileIndexing, v -> this.translateWhileIndexing = v));

        y += step;
        addScrollWidget(createToggleButton(leftX, y, colW, h,
                "เสียงแจ้งเตือน", this.playNotificationSound, v -> this.playNotificationSound = v));
        addScrollWidget(createToggleButton(rightX, y, rightW, h,
                "Toast แจ้งเตือน", this.showNotificationToast, v -> this.showNotificationToast = v));

        y += step;
        addScrollWidget(Button.builder(Component.literal("§b🔎 คลังคำแปล/แทนที่"), b -> openCacheBrowser())
                .bounds(leftX, y, colW, h).build());
        addScrollWidget(Button.builder(Component.literal("§e📘 พจนานุกรมศัพท์"), b -> openGlossaryScreen())
                .bounds(rightX, y, rightW, h).build());

        y += step + 2;
        addScrollLabel("§7ภาษาเป้าหมาย (auto / th_th):", leftX, y, 0xCCCCCC);
        addScrollLabel("§7หน่วงเวลาต่อชุด (ms):", rightX, y, 0xCCCCCC);
        y += 10;
        this.targetLanguageBox = createTextBox(leftX, y, colW, 16, this.targetLanguage, "auto หรือ th_th");
        this.requestDelayBox = createTextBox(rightX, y, rightW, 16, this.requestDelayMsStr, "250");

        y += 20;
        addScrollLabel("§7ความกว้าง Tooltip (120-420):", leftX, y, 0xCCCCCC);
        addScrollLabel("§7Batch พื้นฐาน (1-30):", rightX, y, 0xCCCCCC);
        y += 10;
        this.tooltipMaxWidthBox = createTextBox(leftX, y, colW, 16, this.tooltipMaxWidthStr, "200");
        this.maxBatchSizeBox = createTextBox(rightX, y, rightW, 16, this.maxBatchSizeStr, "15");

        return (y + 20) - winY;
    }

    private int initAiTab(int leftX, int winY, int innerW) {
        int colW = (innerW - 4) / 2;
        int rightX = leftX + colW + 4;
        int rightW = innerW - colW - 4;
        int y = winY + 42;

        int topA = Math.round((innerW - 4) * 0.40f);
        int topB = Math.round((innerW - 4) * 0.32f);
        int topC = innerW - topA - topB - 4;
        addScrollWidget(createToggleButton(leftX, y, topA, 16,
                "AI Cascade", this.enableAI, v -> this.enableAI = v));
        addScrollWidget(Button.builder(Component.literal(toneButtonLabel()), b -> {
                    cycleTone();
                    b.setMessage(Component.literal(toneButtonLabel()));
                })
                .bounds(leftX + topA + 2, y, topB, 16).build());
        addScrollWidget(Button.builder(
                        Component.literal(showSecrets ? "§e👁 ซ่อน Key" : "§7👁 ดู Key"),
                        b -> {
                            syncFieldsFromBoxes();
                            this.showSecrets = !this.showSecrets;
                            relayoutWindow();
                        })
                .bounds(leftX + topA + topB + 4, y, topC, 16).build());

        y += 19;
        int pGap = 2;
        int pAvail = innerW - pGap * 4;
        int pW1 = Math.round(pAvail * 0.19f);
        int pW2 = Math.round(pAvail * 0.22f);
        int pW3 = Math.round(pAvail * 0.16f);
        int pW4 = Math.round(pAvail * 0.24f);
        int pW5 = pAvail - pW1 - pW2 - pW3 - pW4;
        int px = leftX;
        addScrollWidget(Button.builder(Component.literal("§bOllama"), b -> applyPreset("ollama"))
                .bounds(px, y, pW1, 15).build());
        px += pW1 + pGap;
        addScrollWidget(Button.builder(Component.literal("§bLM Studio"), b -> applyPreset("lmstudio"))
                .bounds(px, y, pW2, 15).build());
        px += pW2 + pGap;
        addScrollWidget(Button.builder(Component.literal("§aGroq"), b -> applyPreset("groq"))
                .bounds(px, y, pW3, 15).build());
        px += pW3 + pGap;
        addScrollWidget(Button.builder(Component.literal("§dOpenRouter"), b -> applyPreset("openrouter"))
                .bounds(px, y, pW4, 15).build());
        px += pW4 + pGap;
        addScrollWidget(Button.builder(Component.literal("§eGemini"), b -> applyPreset("gemini"))
                .bounds(px, y, pW5, 15).build());

        y += 19;
        addScrollLabel("§7Gemini API Key:", leftX, y, 0xCCCCCC);
        addScrollLabel("§7Gemini Model:", rightX, y, 0xCCCCCC);
        y += 9;
        this.geminiKeyBox = createSecretBox(leftX, y, colW, 15, this.geminiKey, "Gemini API Key");
        this.geminiModelBox = createTextBox(rightX, y, rightW, 15, this.geminiModel, "gemini-3.5-flash-lite");

        y += 18;
        addScrollLabel("§7OpenAI / Groq Key:", leftX, y, 0xCCCCCC);
        addScrollLabel("§7OpenAI / Groq Model:", rightX, y, 0xCCCCCC);
        y += 9;
        this.openaiKeyBox = createSecretBox(leftX, y, colW, 15, this.openaiKey, "OpenAI/Groq Key");
        this.openaiModelBox = createTextBox(rightX, y, rightW, 15, this.openaiModel, "gpt-4o-mini");

        y += 18;
        addScrollLabel("§7OpenAI / Groq URL:", leftX, y, 0xCCCCCC);
        addScrollLabel("§7DeepL API Key:", rightX, y, 0xCCCCCC);
        y += 9;
        this.openaiUrlBox = createTextBox(leftX, y, colW, 15, this.openaiUrl, "https://api.openai.com/v1/chat/completions");
        this.deeplKeyBox = createSecretBox(rightX, y, rightW, 15, this.deeplKey, "DeepL API Key");

        y += 19;
        int lW1 = Math.round((innerW - 6) * 0.27f);
        int lW2 = Math.round((innerW - 6) * 0.31f);
        int lW3 = Math.round((innerW - 6) * 0.21f);
        int lW4 = innerW - lW1 - lW2 - lW3 - 6;
        addScrollWidget(createToggleButton(leftX, y, lW1, 16,
                "Local", this.enableLocalAI, v -> this.enableLocalAI = v));
        addScrollWidget(createToggleButton(leftX + lW1 + 2, y, lW2, 16,
                "Local ก่อน", this.localAiFirst, v -> this.localAiFirst = v));
        this.detectModelsBtn = addScrollWidget(
                Button.builder(Component.literal("§e🔍 โมเดล"), b -> handleDetectModelsClick())
                        .bounds(leftX + lW1 + lW2 + 4, y, lW3, 16).build()
        );
        this.detectModelsBtn.active = !this.detectingModels;
        this.testAiBtn = addScrollWidget(
                Button.builder(Component.literal("§b🔌 ทดสอบ"), b -> runQuickAiTest())
                        .bounds(leftX + lW1 + lW2 + lW3 + 6, y, lW4, 16).build()
        );
        this.testAiBtn.active = !this.testingAi;

        y += 19;
        int urlW = Math.round((innerW - 4) * 0.62f);
        int modW = innerW - urlW - 4;
        addScrollLabel("§7Local AI Endpoint URL:", leftX, y, 0xCCCCCC);
        addScrollLabel("§7Local Model:", leftX + urlW + 4, y, 0xCCCCCC);
        y += 9;
        this.localUrlBox = createTextBox(leftX, y, urlW, 15, this.localAiUrl, "http://localhost:11434/v1/chat/completions");
        this.localModelBox = createTextBox(leftX + urlW + 4, y, modW, 15, this.localAiModel, "qwen2.5:7b");

        y += 18;
        int tW = (rightW - 4) / 2;
        addScrollLabel("§7Local AI Key (ถ้ามี):", leftX, y, 0xCCCCCC);
        addScrollLabel("§7Timeout Cloud / Local (วิ):", rightX, y, 0xCCCCCC);
        y += 9;
        this.localApiKeyBox = createSecretBox(leftX, y, colW, 15, this.localAiApiKey, "เว้นว่างได้");
        this.aiTimeoutBox = createTextBox(rightX, y, tW, 15, this.aiTimeoutSecondsStr, "15");
        this.localTimeoutBox = createTextBox(rightX + tW + 4, y, rightW - tW - 4, 15, this.localAiTimeoutSecondsStr, "30");

        y += 18;
        addScrollLabel("§7Batch Local (แนะนำ 5-8):", leftX, y, 0xCCCCCC);
        addScrollLabel("§7Batch Cloud (แนะนำ 15-30):", rightX, y, 0xCCCCCC);
        y += 9;
        this.localBatchSizeBox = createTextBox(leftX, y, colW, 15, this.localBatchSizeStr, "6");
        this.cloudBatchSizeBox = createTextBox(rightX, y, rightW, 15, this.cloudBatchSizeStr, "20");

        y += 19;
        addScrollWidget(createToggleButton(leftX, y, innerW, 16,
                "ใช้ LLM (Gemini/OpenAI) ก่อน DeepL", this.preferLlmOverDeepL, v -> this.preferLlmOverDeepL = v));

        return (y + 20) - winY;
    }

    private int initFilterAndServerTab(int leftX, int winY, int innerW) {
        int colW = (innerW - 4) / 2;
        int rightX = leftX + colW + 4;
        int rightW = innerW - colW - 4;
        int y = winY + 42;

        addScrollLabel("§7Mod ID ที่ยกเว้นไม่แปล (คั่นด้วย ,):", leftX, y, 0xCCCCCC);
        y += 10;
        this.ignoredModsBox = createTextBox(leftX, y, innerW, 16, this.ignoredModsCsv, "computercraft, advancedperipherals");

        y += 20;
        addScrollLabel("§7หน้าจอ GUI ที่ยกเว้น (ใช้ /at inspect ดูชื่อจอ):", leftX, y, 0xCCCCCC);
        y += 10;
        this.ignoredScreensBox = createTextBox(leftX, y, innerW, 16, this.ignoredScreensCsv, "XaeroMinimap, FullscreenMapScreen");

        y += 21;
        addScrollWidget(createToggleButton(leftX, y, colW, 18,
                "โหมดกันสแปมเซิร์ฟ", this.serverSafeMode, v -> this.serverSafeMode = v));
        addScrollWidget(Button.builder(Component.literal(chatModeBtnLabel()), b -> {
                    cycleChatMode();
                    b.setMessage(Component.literal(chatModeBtnLabel()));
                })
                .bounds(rightX, y, rightW, 18).build());

        y += 21;
        addScrollWidget(createToggleButton(leftX, y, colW, 18,
                "แปล Scoreboard", this.translateScoreboard, v -> this.translateScoreboard = v));
        addScrollWidget(createToggleButton(rightX, y, rightW, 18,
                "แปล TabList", this.translateTabList, v -> this.translateTabList = v));

        y += 21;
        addScrollWidget(createToggleButton(leftX, y, colW, 18,
                "แปล BossBar", this.translateBossBar, v -> this.translateBossBar = v));
        addScrollWidget(createToggleButton(rightX, y, rightW, 18,
                "แปล ActionBar", this.translateActionBar, v -> this.translateActionBar = v));

        y += 21;
        addScrollWidget(createToggleButton(leftX, y, colW, 18,
                "แปลป้าย Sign", this.translateSigns, v -> this.translateSigns = v));
        addScrollWidget(createToggleButton(rightX, y, rightW, 18,
                "แปลชื่อไอเทมตั้งเอง", this.translateCustomItemNames, v -> this.translateCustomItemNames = v));

        y += 21;
        addScrollWidget(Button.builder(Component.literal(inspectorBtnLabel()), b -> {
                    MultiplayerGuard.toggleInspector();
                    b.setMessage(Component.literal(inspectorBtnLabel()));
                })
                .bounds(leftX, y, colW, 18).build());
        addScrollWidget(Button.builder(Component.literal(pauseBtnLabel()), b -> {
                    TranslationManager.togglePaused();
                    b.setMessage(Component.literal(pauseBtnLabel()));
                })
                .bounds(rightX, y, rightW, 18).build());

        y += 23;
        addScrollWidget(Button.builder(Component.literal("§a📥 นำเข้าแคช (ผสาน)"), b -> runImport(false))
                .bounds(leftX, y, colW, 18).build());
        addScrollWidget(Button.builder(Component.literal("§e📥 นำเข้า (เขียนทับ)"), b -> runImport(true))
                .bounds(rightX, y, rightW, 18).build());

        y += 21;
        addScrollWidget(Button.builder(Component.literal("§6📂 เปิดโฟลเดอร์ Import"), b -> openImportFolder())
                .bounds(leftX, y, colW, 18).build());
        addScrollWidget(Button.builder(Component.literal("§d🔄 ซิงก์ค้นหา 2 ภาษา"), b -> syncSearchNow())
                .bounds(rightX, y, rightW, 18).build());

        y += 21;
        addScrollWidget(Button.builder(Component.literal("§7📂 โฟลเดอร์ Config"), b -> openModConfigFolder())
                .bounds(leftX, y, colW, 18).build());
        addScrollWidget(Button.builder(Component.literal("§7📂 ResourcePacks"), b -> openResourcePacksFolder())
                .bounds(rightX, y, rightW, 18).build());

        y += 21;
        addScrollWidget(Button.builder(Component.literal("§3🔎 คลังคำแปล/แทนที่"), b -> openCacheBrowser())
                .bounds(leftX, y, colW, 18).build());
        addScrollWidget(Button.builder(Component.literal("§e📖 จัดการ Glossary"), b -> openGlossaryScreen())
                .bounds(rightX, y, rightW, 18).build());

        y += 21;
        addScrollWidget(Button.builder(Component.literal("§b✨ อัปเกรดคำแปลด้วย AI"), b -> runUpgradeFromUi())
                .bounds(leftX, y, colW, 18).build());
        addScrollWidget(Button.builder(Component.literal("§a📦 ส่งออก Bundle (.zip)"), b -> runExportBundleFromUi())
                .bounds(rightX, y, rightW, 18).build());

        return (y + 22) - winY;
    }

    private void handleResetDefaultsClick() {
        if (!this.resetArmed) {
            this.resetArmed = true;
            if (this.resetDefaultsBtn != null) {
                this.resetDefaultsBtn.setMessage(Component.literal("§4§l✔ ยืนยัน?"));
            }
            this.statusBanner = "§e⚠ กดอีกครั้งเพื่อคืนค่าตั้งต้นทั้งหมด (เก็บ API Key ไว้ | Shift+คลิก = ล้าง Key ด้วย)";
            return;
        }
        boolean clearApiKeys = Screen.hasShiftDown();
        resetDraftsToDefault(clearApiKeys);
    }

    private void resetDraftsToDefault(boolean clearApiKeys) {
        syncFieldsFromBoxes();
        AnonymousTranslatorConfig def = new AnonymousTranslatorConfig();
        AICascadeManager.AIConfigFile aiDef = new AICascadeManager.AIConfigFile();

        this.enabled = def.enabled;
        this.bilingualTooltip = def.bilingualTooltip;
        this.bilingualSearch = def.bilingualSearch;
        this.translateLiterals = def.translateLiterals;
        this.translateVanilla = def.translateVanilla;
        this.maskDynamicNumbers = def.maskDynamicNumbers;
        this.mergeTooltipSentences = def.mergeTooltipSentences;
        this.showStatusHud = def.showStatusHud;
        this.hudAvoidEffects = def.hudAvoidEffects;
        this.draftStatusHud = new UiLayoutManager.HudBoxLayout("TOP_RIGHT", 6, 6, 1.0f);
        this.draftInspectorHud = new UiLayoutManager.HudBoxLayout("TOP_LEFT", 4, 4, 1.0f);
        this.hasDraftHudChanges = true;
        this.safeScreenProtection = def.safeScreenProtection;
        this.autoDetectSourceLanguage = def.autoDetectSourceLanguage;
        this.translateWhileIndexing = def.translateWhileIndexing;
        this.playNotificationSound = def.playNotificationSound;
        this.showNotificationToast = def.showNotificationToast;
        this.targetLanguage = safeStr(def.targetLanguage);
        this.requestDelayMsStr = String.valueOf(def.requestDelayMs);
        this.tooltipMaxWidthStr = String.valueOf(def.tooltipMaxWidth);
        this.maxBatchSizeStr = String.valueOf(def.maxBatchSize);
        this.ignoredModsCsv = String.join(", ", def.ignoredMods);
        this.ignoredScreensCsv = String.join(", ", def.ignoredScreens);

        this.serverSafeMode = def.serverSafeMode;
        this.multiplayerChatMode = def.multiplayerChatMode;
        this.translateScoreboard = def.translateScoreboard;
        this.translateTabList = def.translateTabList;
        this.translateBossBar = def.translateBossBar;
        this.translateActionBar = def.translateActionBar;
        this.translateSigns = def.translateSigns;
        this.translateCustomItemNames = def.translateCustomItemNames;

        this.enableAI = aiDef.enableAI;
        this.translationTone = aiDef.translationTone;
        this.preferLlmOverDeepL = aiDef.preferLlmOverDeepL;
        this.enableLocalAI = aiDef.enableLocalAI;
        this.localAiFirst = aiDef.localAiFirst;
        this.geminiModel = safeStr(aiDef.geminiModel);
        this.openaiModel = safeStr(aiDef.openaiModel);
        this.openaiUrl = safeStr(aiDef.openaiApiUrl);
        this.localAiUrl = safeStr(aiDef.localAiUrl);
        this.localAiModel = safeStr(aiDef.localAiModel);
        this.aiTimeoutSecondsStr = String.valueOf(aiDef.aiTimeoutSeconds);
        this.localAiTimeoutSecondsStr = String.valueOf(aiDef.localAiTimeoutSeconds);
        this.localBatchSizeStr = String.valueOf(aiDef.localBatchSize);
        this.cloudBatchSizeStr = String.valueOf(aiDef.cloudBatchSize);

        if (clearApiKeys) {
            this.geminiKey = "";
            this.openaiKey = "";
            this.deeplKey = "";
            this.localAiApiKey = "";
        }

        this.pendingHudReset = true;
        this.resetArmed = false;
        this.scrollOffset = 0;
        clearBoxRefs();
        this.clearWidgets();
        this.setFocused(null);
        this.init();

        this.statusBanner = clearApiKeys
                ? "§a↺ คืนค่าตั้งต้นทั้งหมด + ล้าง API Key แล้ว (กด '✔ บันทึก' เพื่อเซฟ)"
                : "§a↺ คืนค่าตั้งต้นแล้ว (คง API Key เดิมไว้ — กด '✔ บันทึก' เพื่อเซฟ)";
    }

    private String toneButtonLabel() {
        return switch (this.translationTone) {
            case "rpg" -> "โทน: §dRPG";
            case "tech" -> "โทน: §bTech";
            case "bilingual" -> "โทน: §e2ภาษา";
            default -> "โทน: §aสมดุล";
        };
    }

    private void cycleTone() {
        for (int i = 0; i < TONE_ORDER.length; i++) {
            if (TONE_ORDER[i].equals(this.translationTone)) {
                this.translationTone = TONE_ORDER[(i + 1) % TONE_ORDER.length];
                return;
            }
        }
        this.translationTone = "balanced";
    }

    private String chatModeBtnLabel() {
        return switch (this.multiplayerChatMode) {
            case "auto" -> "แช็ตเซิร์ฟ: §aอัตโนมัติ";
            case "off" -> "แช็ตเซิร์ฟ: §cปิด";
            default -> "แช็ตเซิร์ฟ: §bกด [แปล]";
        };
    }

    private void cycleChatMode() {
        for (int i = 0; i < CHAT_MODE_ORDER.length; i++) {
            if (CHAT_MODE_ORDER[i].equals(this.multiplayerChatMode)) {
                this.multiplayerChatMode = CHAT_MODE_ORDER[(i + 1) % CHAT_MODE_ORDER.length];
                return;
            }
        }
        this.multiplayerChatMode = "ondemand";
    }

    private static String inspectorBtnLabel() {
        return "🔍 Inspector: " + (MultiplayerGuard.isInspectorEnabled() ? "§aON" : "§7OFF");
    }

    private static String pauseBtnLabel() {
        return TranslationManager.isPaused() ? "§e⏸ พักแปล: ON" : "§a▶ พักแปล: OFF";
    }

    private void openHudEditor() {
        syncFieldsFromBoxes();
        if (this.minecraft != null) {
            this.minecraft.setScreen(new HudLayoutEditorScreen(
                    this,
                    this.draftStatusHud,
                    this.draftInspectorHud,
                    this.hudAvoidEffects,
                    result -> {
                        this.draftStatusHud = result.statusHud();
                        this.draftInspectorHud = result.inspectorHud();
                        this.hudAvoidEffects = result.avoidEffects();
                        this.hasDraftHudChanges = true;
                        this.pendingHudReset = false;
                        this.statusBanner = "§b🎨 ปรับ HUD แล้ว (กด '✔ บันทึก' เพื่อเซฟถาวร)";
                    }
            ));
        }
    }

    private void openGuide() {
        syncFieldsFromBoxes();
        if (this.minecraft != null) {
            this.minecraft.setScreen(new AnonymousTranslatorGuideScreen(this));
        }
    }

    private void openCacheBrowser() {
        syncFieldsFromBoxes();
        if (this.minecraft != null) {
            this.minecraft.setScreen(new CacheBrowserScreen(this));
        }
    }

    private void openGlossaryScreen() {
        syncFieldsFromBoxes();
        if (this.minecraft != null) {
            this.minecraft.setScreen(new GlossaryScreen(this));
        }
    }

    private void runExportBundleFromUi() {
        if (this.minecraft == null || this.minecraft.player == null) {
            this.statusBanner = "§7เข้าสู่โลกเกมก่อนเพื่อส่งออก Modpack Bundle";
            return;
        }
        ExportManager.exportBundle();
        this.statusBanner = "§a📦 กำลังสร้างไฟล์ Bundle .zip (ดูตำแหน่งไฟล์ในแช็ต)";
    }

    private void applyPreset(String preset) {
        syncFieldsFromBoxes();
        this.enableAI = true;
        boolean autoDetect = false;
        String focusTarget = null;

        switch (preset) {
            case "ollama" -> {
                this.enableLocalAI = true;
                this.localAiFirst = true;
                this.localAiUrl = "http://localhost:11434/v1/chat/completions";
                if (this.localAiModel.isBlank() || "local-model".equals(this.localAiModel)) {
                    this.localAiModel = "qwen2.5:7b";
                }
                this.statusBanner = "§b✔ Preset: Ollama (กำลังเช็กโมเดลในเครื่อง...)";
                autoDetect = true;
            }
            case "lmstudio" -> {
                this.enableLocalAI = true;
                this.localAiFirst = true;
                this.localAiUrl = "http://localhost:1234/v1/chat/completions";
                if (this.localAiModel.isBlank() || "qwen2.5:7b".equals(this.localAiModel)) {
                    this.localAiModel = "local-model";
                }
                this.statusBanner = "§b✔ Preset: LM Studio (กำลังเช็กโมเดลในเครื่อง...)";
                autoDetect = true;
            }
            case "groq" -> {
                this.enableLocalAI = false;
                this.openaiUrl = "https://api.groq.com/openai/v1/chat/completions";
                this.openaiModel = "llama-3.3-70b-versatile";
                this.statusBanner = "§a✔ Preset: Groq แล้ว — กรุณาวาง Groq Key แล้วกด บันทึก";
                focusTarget = "openaiKey";
            }
            case "openrouter" -> {
                this.enableLocalAI = false;
                this.openaiUrl = "https://openrouter.ai/api/v1/chat/completions";
                this.openaiModel = "google/gemini-3.5-flash-lite";
                this.statusBanner = "§d✔ Preset: OpenRouter แล้ว — กรุณาวาง Key แล้วกด บันทึก";
                focusTarget = "openaiKey";
            }
            case "gemini" -> {
                this.enableLocalAI = false;
                this.geminiModel = "gemini-3.5-flash-lite";
                this.statusBanner = "§e✔ Preset: Gemini แล้ว — กรุณาวาง Gemini Key แล้วกด บันทึก";
                focusTarget = "geminiKey";
            }
            default -> {}
        }

        relayoutWindow();

        if ("openaiKey".equals(focusTarget) && this.openaiKeyBox != null) {
            this.setFocused(this.openaiKeyBox);
        } else if ("geminiKey".equals(focusTarget) && this.geminiKeyBox != null) {
            this.setFocused(this.geminiKeyBox);
        }

        if (autoDetect) {
            detectLocalModelsAsync(true);
        }
    }

    private void handleDetectModelsClick() {
        syncFieldsFromBoxes();
        String url = this.localAiUrl.trim();
        if (!Screen.hasShiftDown()
                && url.equals(this.lastDetectedUrl)
                && this.detectedModels.size() > 1) {
            this.detectedModelIndex = (this.detectedModelIndex + 1) % this.detectedModels.size();
            String selected = this.detectedModels.get(this.detectedModelIndex);
            this.localAiModel = selected;
            if (this.localModelBox != null) {
                this.localModelBox.setValue(selected);
            }
            this.statusBanner = "§a✔ โมเดล (" + (this.detectedModelIndex + 1) + "/" + this.detectedModels.size()
                    + "): §f" + selected + " §7(Shift+คลิก สแกนใหม่)";
            return;
        }
        detectLocalModelsAsync(false);
    }

    private void detectLocalModelsAsync(boolean fromPreset) {
        if (this.detectingModels) return;
        syncFieldsFromBoxes();
        String url = this.localAiUrl.trim();
        String apiKey = this.localAiApiKey.trim();
        int token = ++this.modelDetectToken;

        this.detectingModels = true;
        if (this.detectModelsBtn != null) this.detectModelsBtn.active = false;
        if (!fromPreset) {
            this.statusBanner = "§e⏳ กำลังค้นหาโมเดลจาก Local AI...";
        }

        CompletableFuture.supplyAsync(() -> AICascadeManager.fetchLocalModels(url, apiKey))
                .thenAccept(models -> {
                    if (this.minecraft != null) {
                        this.minecraft.execute(() -> {
                            if (token != this.modelDetectToken) {
                                return;
                            }
                            this.detectingModels = false;
                            if (this.detectModelsBtn != null) this.detectModelsBtn.active = true;

                            if (models == null || models.isEmpty()) {
                                if (!fromPreset) {
                                    this.statusBanner = "§c✖ ไม่พบโมเดลที่ " + truncate(url, 32) + " (เปิด Ollama/LM Studio ก่อน)";
                                } else {
                                    this.statusBanner = "§e✔ ตั้งค่า Preset แล้ว (เปิด Ollama/LM Studio แล้วกด 🔍 โมเดล ได้เลย)";
                                }
                                return;
                            }

                            this.detectedModels = List.copyOf(models);
                            this.lastDetectedUrl = url;
                            int idx = findPreferredModelIndex(models, this.localAiModel);
                            this.detectedModelIndex = idx;
                            String picked = models.get(idx);
                            this.localAiModel = picked;
                            if (this.localModelBox != null) {
                                this.localModelBox.setValue(picked);
                            }
                            this.statusBanner = "§a✔ พบ " + models.size() + " โมเดล: §f" + picked
                                    + (models.size() > 1 ? " §7(กด 🔍 โมเดล เพื่อสลับ)" : "");
                        });
                    }
                });
    }

    private static int findPreferredModelIndex(List<String> models, String current) {
        if (current != null && !current.isBlank()) {
            for (int i = 0; i < models.size(); i++) {
                if (models.get(i).equalsIgnoreCase(current.trim())) {
                    return i;
                }
            }
        }
        for (int i = 0; i < models.size(); i++) {
            String lower = models.get(i).toLowerCase(Locale.ROOT);
            if (lower.contains("qwen") || lower.contains("gemma") || lower.contains("llama")) {
                return i;
            }
        }
        return 0;
    }

    private EditBox createTextBox(int x, int y, int w, int h, String value, String hint) {
        EditBox box = new EditBox(this.font, x, y, w, h, Component.literal(hint));
        box.setMaxLength(512);
        box.setValue(value);
        box.setHint(Component.literal("§8" + hint));
        return addScrollWidget(box);
    }

    private EditBox createSecretBox(int x, int y, int w, int h, String value, String hint) {
        EditBox box = createTextBox(x, y, w, h, value, hint);
        if (!this.showSecrets) {
            box.setFormatter((segment, firstIdx) -> FormattedCharSequence.forward("*".repeat(segment.length()), Style.EMPTY));
        }
        return box;
    }

    private Button createToggleButton(int x, int y, int width, int height, String label, boolean initialVal, Consumer<Boolean> onToggle) {
        boolean[] state = new boolean[]{initialVal};
        String suffix = state[0] ? "§aON" : "§cOFF";
        return Button.builder(Component.literal(label + ": " + suffix), b -> {
            state[0] = !state[0];
            onToggle.accept(state[0]);
            b.setMessage(Component.literal(label + ": " + (state[0] ? "§aON" : "§cOFF")));
        }).bounds(x, y, width, height).build();
    }

    private void switchTab(int nextTab) {
        syncFieldsFromBoxes();
        this.activeTab = nextTab;
        this.scrollOffset = 0;
        this.scrollbar.dragging = false;
        this.contentDragging = false;
        this.resetArmed = false;
        this.pendingFocusBoxId = null;
        this.statusBanner = "";
        this.clearWidgets();
        this.setFocused(null);
        this.init();
    }

    private void syncFieldsFromBoxes() {
        if (this.targetLanguageBox != null) this.targetLanguage = this.targetLanguageBox.getValue().trim();
        if (this.requestDelayBox != null) this.requestDelayMsStr = this.requestDelayBox.getValue().trim();
        if (this.tooltipMaxWidthBox != null) this.tooltipMaxWidthStr = this.tooltipMaxWidthBox.getValue().trim();
        if (this.maxBatchSizeBox != null) this.maxBatchSizeStr = this.maxBatchSizeBox.getValue().trim();
        if (this.geminiKeyBox != null) this.geminiKey = this.geminiKeyBox.getValue().trim();
        if (this.geminiModelBox != null) this.geminiModel = this.geminiModelBox.getValue().trim();
        if (this.openaiKeyBox != null) this.openaiKey = this.openaiKeyBox.getValue().trim();
        if (this.openaiModelBox != null) this.openaiModel = this.openaiModelBox.getValue().trim();
        if (this.openaiUrlBox != null) this.openaiUrl = this.openaiUrlBox.getValue().trim();
        if (this.deeplKeyBox != null) this.deeplKey = this.deeplKeyBox.getValue().trim();
        if (this.localUrlBox != null) this.localAiUrl = this.localUrlBox.getValue().trim();
        if (this.localModelBox != null) this.localAiModel = this.localModelBox.getValue().trim();
        if (this.localApiKeyBox != null) this.localAiApiKey = this.localApiKeyBox.getValue().trim();
        if (this.aiTimeoutBox != null) this.aiTimeoutSecondsStr = this.aiTimeoutBox.getValue().trim();
        if (this.localTimeoutBox != null) this.localAiTimeoutSecondsStr = this.localTimeoutBox.getValue().trim();
        if (this.localBatchSizeBox != null) this.localBatchSizeStr = this.localBatchSizeBox.getValue().trim();
        if (this.cloudBatchSizeBox != null) this.cloudBatchSizeStr = this.cloudBatchSizeBox.getValue().trim();
        if (this.ignoredModsBox != null) this.ignoredModsCsv = this.ignoredModsBox.getValue().trim();
        if (this.ignoredScreensBox != null) this.ignoredScreensCsv = this.ignoredScreensBox.getValue().trim();
    }

    private void clearBoxRefs() {
        this.targetLanguageBox = null;
        this.requestDelayBox = null;
        this.tooltipMaxWidthBox = null;
        this.maxBatchSizeBox = null;
        this.geminiKeyBox = null;
        this.geminiModelBox = null;
        this.openaiKeyBox = null;
        this.openaiModelBox = null;
        this.openaiUrlBox = null;
        this.deeplKeyBox = null;
        this.localUrlBox = null;
        this.localModelBox = null;
        this.localApiKeyBox = null;
        this.aiTimeoutBox = null;
        this.localTimeoutBox = null;
        this.localBatchSizeBox = null;
        this.cloudBatchSizeBox = null;
        this.ignoredModsBox = null;
        this.ignoredScreensBox = null;
        this.testAiBtn = null;
        this.detectModelsBtn = null;
        this.resetDefaultsBtn = null;
    }

    private AICascadeManager.AIConfigFile buildCandidateAiConfig() {
        syncFieldsFromBoxes();
        AICascadeManager.AIConfigFile base = AICascadeManager.getConfig();
        AICascadeManager.AIConfigFile candidate = new AICascadeManager.AIConfigFile();
        candidate.enableAI = this.enableAI;
        candidate.translationTone = this.translationTone;
        candidate.preferLlmOverDeepL = this.preferLlmOverDeepL;
        candidate.aiTimeoutSeconds = parseClampedInt(this.aiTimeoutSecondsStr, base.aiTimeoutSeconds, 5, 120);
        candidate.localBatchSize = parseClampedInt(this.localBatchSizeStr, base.localBatchSize, 1, 20);
        candidate.cloudBatchSize = parseClampedInt(this.cloudBatchSizeStr, base.cloudBatchSize, 1, 40);
        candidate.enableLocalAI = this.enableLocalAI;
        candidate.localAiFirst = this.localAiFirst;
        candidate.localAiUrl = this.localAiUrl.isBlank() ? base.localAiUrl : this.localAiUrl;
        candidate.localAiModel = this.localAiModel.isBlank() ? base.localAiModel : this.localAiModel;
        candidate.localAiApiKey = this.localAiApiKey;
        candidate.localAiTimeoutSeconds = parseClampedInt(this.localAiTimeoutSecondsStr, base.localAiTimeoutSeconds, 5, 180);
        candidate.deeplApiKey = this.deeplKey;
        candidate.deeplFreeTier = this.deeplKey.trim().endsWith(":fx");
        candidate.geminiApiKey = this.geminiKey;
        candidate.geminiModel = this.geminiModel.isBlank() ? base.geminiModel : this.geminiModel;
        candidate.openaiApiKey = this.openaiKey;
        candidate.openaiApiUrl = this.openaiUrl.isBlank() ? base.openaiApiUrl : this.openaiUrl;
        candidate.openaiModel = this.openaiModel.isBlank() ? base.openaiModel : this.openaiModel;
        candidate.openaiRequireApiKey = base.openaiRequireApiKey;
        return candidate;
    }

    private void applyToConfigAndSave() {
        syncFieldsFromBoxes();

        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        cfg.enabled = this.enabled;
        cfg.bilingualTooltip = this.bilingualTooltip;
        cfg.bilingualSearch = this.bilingualSearch;
        cfg.translateLiterals = this.translateLiterals;
        cfg.translateVanilla = this.translateVanilla;
        cfg.maskDynamicNumbers = this.maskDynamicNumbers;
        cfg.mergeTooltipSentences = this.mergeTooltipSentences;
        cfg.showStatusHud = this.showStatusHud;
        cfg.hudAvoidEffects = this.hudAvoidEffects;

        if (this.pendingHudReset) {
            UiLayoutManager.applyStatusHudLayout(new UiLayoutManager.HudBoxLayout("TOP_RIGHT", 6, 6, 1.0f), false);
            UiLayoutManager.applyInspectorHudLayout(new UiLayoutManager.HudBoxLayout("TOP_LEFT", 4, 4, 1.0f), true);
            this.pendingHudReset = false;
            this.hasDraftHudChanges = false;
        } else if (this.hasDraftHudChanges) {
            UiLayoutManager.applyStatusHudLayout(this.draftStatusHud, false);
            UiLayoutManager.applyInspectorHudLayout(this.draftInspectorHud, true);
            this.hasDraftHudChanges = false;
        }

        cfg.safeScreenProtection = this.safeScreenProtection;
        cfg.autoDetectSourceLanguage = this.autoDetectSourceLanguage;
        cfg.translateWhileIndexing = this.translateWhileIndexing;
        cfg.playNotificationSound = this.playNotificationSound;
        cfg.showNotificationToast = this.showNotificationToast;
        cfg.targetLanguage = this.targetLanguage.isBlank() ? "auto" : this.targetLanguage;
        cfg.tooltipMaxWidth = AnonymousTranslatorConfig.clampTooltipMaxWidth(
                parseClampedInt(this.tooltipMaxWidthStr, cfg.tooltipMaxWidth, 120, 420)
        );
        cfg.maxBatchSize = parseClampedInt(this.maxBatchSizeStr, cfg.maxBatchSize, 1, 30);

        cfg.serverSafeMode = this.serverSafeMode;
        cfg.multiplayerChatMode = AnonymousTranslatorConfig.normalizeChatMode(this.multiplayerChatMode);
        cfg.translateScoreboard = this.translateScoreboard;
        cfg.translateTabList = this.translateTabList;
        cfg.translateBossBar = this.translateBossBar;
        cfg.translateActionBar = this.translateActionBar;
        cfg.translateSigns = this.translateSigns;
        cfg.translateCustomItemNames = this.translateCustomItemNames;

        try {
            cfg.requestDelayMs = Math.max(0, Integer.parseInt(this.requestDelayMsStr));
        } catch (NumberFormatException ignored) {}
        ModFilterManager.setIgnoredModsFromCsv(this.ignoredModsCsv);
        ModFilterManager.setIgnoredScreensFromCsv(this.ignoredScreensCsv);
        AnonymousTranslatorConfig.save();

        AICascadeManager.AIConfigFile ai = AICascadeManager.getConfig();
        ai.enableAI = this.enableAI;
        ai.translationTone = AICascadeManager.normalizeTone(this.translationTone);
        ai.preferLlmOverDeepL = this.preferLlmOverDeepL;
        ai.enableLocalAI = this.enableLocalAI;
        ai.localAiFirst = this.localAiFirst;
        ai.localAiApiKey = this.localAiApiKey;
        ai.aiTimeoutSeconds = parseClampedInt(this.aiTimeoutSecondsStr, ai.aiTimeoutSeconds, 5, 120);
        ai.localAiTimeoutSeconds = parseClampedInt(this.localAiTimeoutSecondsStr, ai.localAiTimeoutSeconds, 5, 180);
        ai.localBatchSize = parseClampedInt(this.localBatchSizeStr, ai.localBatchSize, 1, 20);
        ai.cloudBatchSize = parseClampedInt(this.cloudBatchSizeStr, ai.cloudBatchSize, 1, 40);
        ai.geminiApiKey = this.geminiKey;
        if (!this.geminiModel.isBlank()) ai.geminiModel = this.geminiModel;
        ai.openaiApiKey = this.openaiKey;
        if (!this.openaiModel.isBlank()) ai.openaiModel = this.openaiModel;
        if (!this.openaiUrl.isBlank()) ai.openaiApiUrl = this.openaiUrl;
        ai.deeplApiKey = this.deeplKey;
        ai.deeplFreeTier = this.deeplKey.trim().endsWith(":fx");
        if (!this.localAiUrl.isBlank()) ai.localAiUrl = this.localAiUrl;
        if (!this.localAiModel.isBlank()) ai.localAiModel = this.localAiModel;
        AICascadeManager.saveConfig();
        AICascadeManager.clearCooldowns();

        if (this.minecraft != null) {
            TranslationManager.ensureVanillaKeysLoaded(this.minecraft.getResourceManager());
        }
        TranslationManager.refreshRuntimeConfig();
        if (this.minecraft != null && this.minecraft.level != null && cfg.bilingualSearch) {
            BilingualSearchManager.requestDelayedSync(false);
        }
    }

    private void runQuickAiTest() {
        if (this.testingAi) return;
        AICascadeManager.AIConfigFile candidate = buildCandidateAiConfig();
        int token = ++this.aiTestToken;
        this.testingAi = true;
        if (this.testAiBtn != null) this.testAiBtn.active = false;
        this.statusBanner = "§e⏳ กำลังทดสอบเชื่อมต่อ AI โดยตรง...";

        String lang = TranslationManager.getGoogleLang();
        if (lang == null || "en".equalsIgnoreCase(lang)) lang = "th";
        String finalLang = lang;

        CompletableFuture.supplyAsync(() -> AICascadeManager.testActiveAiDirect(candidate, finalLang))
                .thenAccept(result -> {
                    if (this.minecraft != null) {
                        this.minecraft.execute(() -> {
                            if (token != this.aiTestToken) {
                                return;
                            }
                            this.testingAi = false;
                            if (this.testAiBtn != null) this.testAiBtn.active = true;
                            if (result.success()) {
                                this.statusBanner = "§a✔ " + result.provider() + " (" + result.elapsedMs()
                                        + " ms): \"Iron Sword\" -> \"" + result.translation() + "\"";
                            } else {
                                this.statusBanner = "§c✖ " + result.provider() + ": " + truncate(result.error(), 62);
                            }
                        });
                    }
                });
    }

    private void runImport(boolean overwrite) {
        this.statusBanner = "§e⏳ กำลังนำเข้าไฟล์จากโฟลเดอร์ import...";
        CompletableFuture.supplyAsync(() -> CacheTransferManager.importFromFolder(overwrite))
                .thenAccept(report -> {
                    if (this.minecraft != null) {
                        this.minecraft.execute(() -> {
                            if (report.filesProcessed() == 0) {
                                this.statusBanner = "§7ไม่พบไฟล์ .json หรือ .zip ใน config/anonymoustranslator/import/";
                            } else {
                                this.statusBanner = "§a✔ นำเข้า " + report.filesProcessed() + " ไฟล์: คำแปล +"
                                        + report.addedTranslations() + ", Glossary +" + report.addedGlossaryTerms();
                                SoundNotificationHelper.notifySuccess("นำเข้าข้อมูลสำเร็จ", "คำแปล +" + report.addedTranslations());
                            }
                        });
                    }
                });
    }

    private void runUpgradeFromUi() {
        if (CacheUpgradeManager.isRunning()) {
            CacheUpgradeManager.cancelUpgrade();
            this.statusBanner = "§c⏹ สั่งหยุดการอัปเกรดคำแปลด้วย AI แล้ว";
            return;
        }
        if (!AICascadeManager.hasReadyNonGoogleProvider()) {
            this.statusBanner = "§cยังไม่มี AI พร้อมใช้งาน (ตั้งค่าในแท็บ 🤖 ตั้งค่า AI แล้วกด บันทึก ก่อน)";
            return;
        }
        CacheUpgradeManager.startUpgrade();
        this.statusBanner = "§b✨ เริ่มอัปเกรดคำแปลเก่าจาก Google ด้วย AI แล้ว (ดูความคืบหน้าในเกม)";
    }

    private void openImportFolder() {
        CacheTransferManager.ensureImportDir();
        Util.getPlatform().openFile(CacheTransferManager.importDir().toFile());
        this.statusBanner = "§7เปิดโฟลเดอร์ config/anonymoustranslator/import/ แล้ว";
    }

    private void openModConfigFolder() {
        try {
            Path dir = ForgePlatform.modConfigDir();
            Files.createDirectories(dir);
            Util.getPlatform().openFile(dir.toFile());
            this.statusBanner = "§7เปิดโฟลเดอร์ config/anonymoustranslator/ แล้ว";
        } catch (Exception e) {
            this.statusBanner = "§cเปิดโฟลเดอร์ Config ไม่สำเร็จ";
        }
    }

    private void openResourcePacksFolder() {
        try {
            Path dir = ForgePlatform.gameDir().resolve("resourcepacks");
            Files.createDirectories(dir);
            Util.getPlatform().openFile(dir.toFile());
            this.statusBanner = "§7เปิดโฟลเดอร์ resourcepacks/ แล้ว";
        } catch (Exception e) {
            this.statusBanner = "§cเปิดโฟลเดอร์ ResourcePacks ไม่สำเร็จ";
        }
    }

    private void syncSearchNow() {
        if (this.minecraft == null || this.minecraft.level == null) {
            this.statusBanner = "§7เข้าสู่โลกเกมก่อนเพื่อซิงก์ดัชนีค้นหา Creative / JEI / EMI";
            return;
        }
        BilingualSearchManager.refreshCreativeSearchNow();
        boolean jei = BilingualSearchManager.refreshJeiFilterNow();
        boolean emi = BilingualSearchManager.refreshEmiSearchNow();
        this.statusBanner = "§a🔄 ซิงก์ค้นหา 2 ภาษาแล้ว (Creative" + (jei ? ", JEI" : "") + (emi ? ", EMI" : "") + ")";
    }

    private void saveAndClose() {
        applyToConfigAndSave();
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.sendSystemMessage(TextLayout.preservedLiteral("§a[AnonymousTranslator] ✔ บันทึกการตั้งค่าทั้งหมดเรียบร้อยแล้ว!"));
        }
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fillGradient(0, 0, this.width, this.height, -1072689136, -804253680);

        this.window.renderWindowChrome(
                graphics, this.font,
                "§6§l⚙ [AnonymousTranslator] ศูนย์ควบคุมการตั้งค่า",
                mouseX, mouseY, 0xAA38BDF8
        );

        super.render(graphics, mouseX, mouseY, delta);

        int winX = this.window.x();
        int winY = this.window.y();
        int winW = this.window.width();
        int winH = this.window.height();
        int viewTop = scrollAreaTop();
        int viewBottom = scrollAreaBottom();
        int clippedMouseY = (mouseY >= viewTop && mouseY < viewBottom) ? mouseY : -1;

        TranslationManager.pushSkipLiterals();
        try {
            graphics.enableScissor(winX + 4, viewTop, winX + winW - 4, viewBottom);
            for (ScrollLabel lbl : this.scrollLabels) {
                int drawY = winY + lbl.relY() - this.scrollOffset;
                if (drawY >= viewTop - 10 && drawY <= viewBottom) {
                    graphics.drawString(this.font, lbl.text(), winX + lbl.relX(), drawY, lbl.color());
                }
            }
            for (AbstractWidget w : this.scrollableWidgets) {
                if (w.visible) {
                    w.render(graphics, mouseX, clippedMouseY, delta);
                }
            }
            graphics.disableScissor();

            int trackH = Math.max(20, viewBottom - viewTop);
            this.scrollbar.render(
                    graphics,
                    scrollbarTrackX(), viewTop, scrollbarTrackW(), trackH,
                    this.scrollOffset, this.maxScroll, trackH + this.maxScroll, trackH,
                    mouseX, mouseY, 0xCC38BDF8
            );

            if (this.statusBanner != null && !this.statusBanner.isBlank()) {
                String fitted = this.font.plainSubstrByWidth(this.statusBanner, Math.max(40, winW - 16));
                graphics.drawCenteredString(this.font, fitted, winX + winW / 2, winY + winH - 36, 0xFFFFFF);
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    @Override
    public void onClose() {
        this.aiTestToken++;
        this.modelDetectToken++;
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    private static int parseClampedInt(String raw, int fallback, int min, int max) {
        try {
            int v = Integer.parseInt(raw);
            return Math.max(min, Math.min(max, v));
        } catch (Exception ignored) {
            return Math.max(min, Math.min(max, fallback));
        }
    }

    private static String safeStr(String s) {
        return (s == null) ? "" : s;
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) return "";
        return s.length() > maxLen ? s.substring(0, maxLen) + "..." : s;
    }
}