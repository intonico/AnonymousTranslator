package org.intonico.anonymoustranslator.client;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.intonico.anonymoustranslator.AnonymousTranslatorConfig;
import org.intonico.anonymoustranslator.ClientCommandEvents;
import org.intonico.anonymoustranslator.TranslationManager;

public class HudLayoutEditorScreen extends Screen {
    private static final int TARGET_STATUS = 0;
    private static final int TARGET_INSPECTOR = 1;

    private static final List<String> SAMPLE_SHORT = List.of(
            "§e🌐 กำลังแปล §f(12 คิว) §7• §bGemini"
    );
    private static final List<String> SAMPLE_FULL = List.of(
            "§e🌐 กำลังแปล §f(12 คิว) §7• §bGemini",
            "§b⚡ Prefetch:all: §f240/600 §7(40%)",
            "§7ความเร็ว: §a18.5/วิ §7• เหลือ ~19 วิ"
    );
    private static final String SAMPLE_INSPECTOR = "§6🔍 Inspector §7| จอ: §fInventoryScreen §8(/at ignore screen InventoryScreen)";

    public record HudDraftResult(
            UiLayoutManager.HudBoxLayout statusHud,
            UiLayoutManager.HudBoxLayout inspectorHud,
            boolean avoidEffects
    ) {}

    private final Screen parent;
    private final Consumer<HudDraftResult> onDraftSaved;
    private final boolean persistImmediately;
    private UiLayoutManager.HudBoxLayout statusDraft;
    private UiLayoutManager.HudBoxLayout inspectorDraft;
    private boolean avoidEffectsDraft;

    private int selectedTarget = TARGET_STATUS;
    private boolean showFullSample = true;
    private boolean showGrid = true;
    private boolean toolbarAtTop = false;

    private int draggingTarget = -1;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    private Button targetBtn;
    private Button previewBtn;
    private Button avoidEffectsBtn;
    private Button gridBtn;

    public HudLayoutEditorScreen(Screen parent) {
        this(parent, AnonymousTranslatorConfig.get().hudAvoidEffects, null);
    }

    public HudLayoutEditorScreen(Screen parent, boolean initialAvoidEffects, Consumer<Boolean> onSavedAvoidEffects) {
        super(Component.literal("AnonymousTranslator HUD Layout Editor"));
        this.parent = parent;
        this.persistImmediately = true;
        this.statusDraft = copyHudLayout(UiLayoutManager.getStatusHudLayout());
        this.inspectorDraft = copyHudLayout(UiLayoutManager.getInspectorHudLayout());
        this.avoidEffectsDraft = initialAvoidEffects;
        this.onDraftSaved = (onSavedAvoidEffects == null)
                ? null
                : result -> onSavedAvoidEffects.accept(result.avoidEffects());
    }

    public HudLayoutEditorScreen(
            Screen parent,
            UiLayoutManager.HudBoxLayout initialStatus,
            UiLayoutManager.HudBoxLayout initialInspector,
            boolean initialAvoidEffects,
            Consumer<HudDraftResult> onDraftSaved
    ) {
        super(Component.literal("AnonymousTranslator HUD Layout Editor"));
        this.parent = parent;
        this.persistImmediately = (onDraftSaved == null);
        this.statusDraft = copyHudLayout(initialStatus != null ? initialStatus : UiLayoutManager.getStatusHudLayout());
        this.inspectorDraft = copyHudLayout(initialInspector != null ? initialInspector : UiLayoutManager.getInspectorHudLayout());
        this.avoidEffectsDraft = initialAvoidEffects;
        this.onDraftSaved = onDraftSaved;
    }

    private static UiLayoutManager.HudBoxLayout copyHudLayout(UiLayoutManager.HudBoxLayout src) {
        return new UiLayoutManager.HudBoxLayout(src.anchor, src.offsetX, src.offsetY, src.scale);
    }

    private int toolbarWidth() {
        return Math.min(304, Math.max(220, this.width - 8));
    }

    @Override
    protected void init() {
        this.setFocused(null);
        int panelW = toolbarWidth();
        int panelX = (this.width - panelW) / 2;
        int panelY = this.toolbarAtTop ? 8 : Math.max(8, this.height - 52);

        int innerX = panelX + 4;
        int innerW = panelW - 8;

        int gap1 = 2;
        int scaleBtnW = 20;
        int flipBtnW = 20;
        int flexW1 = Math.max(60, innerW - scaleBtnW * 2 - flipBtnW - gap1 * 5);
        int targetW = Math.round(flexW1 * 0.54f);
        int previewW = Math.round(flexW1 * 0.30f);
        int gridW = flexW1 - targetW - previewW;

        int x1 = innerX;
        this.targetBtn = this.addRenderableWidget(
                Button.builder(Component.literal(targetBtnLabel()), b -> {
                    this.selectedTarget = (this.selectedTarget == TARGET_STATUS) ? TARGET_INSPECTOR : TARGET_STATUS;
                    b.setMessage(Component.literal(targetBtnLabel()));
                }).bounds(x1, panelY + 4, targetW, 17).build()
        );
        x1 += targetW + gap1;

        this.addRenderableWidget(
                Button.builder(Component.literal("§c-"), b -> adjustScale(-0.1f))
                        .bounds(x1, panelY + 4, scaleBtnW, 17).build()
        );
        x1 += scaleBtnW + gap1;

        this.addRenderableWidget(
                Button.builder(Component.literal("§a+"), b -> adjustScale(0.1f))
                        .bounds(x1, panelY + 4, scaleBtnW, 17).build()
        );
        x1 += scaleBtnW + gap1;

        this.previewBtn = this.addRenderableWidget(
                Button.builder(Component.literal(previewBtnLabel()), b -> {
                    this.showFullSample = !this.showFullSample;
                    b.setMessage(Component.literal(previewBtnLabel()));
                }).bounds(x1, panelY + 4, previewW, 17).build()
        );
        x1 += previewW + gap1;

        this.gridBtn = this.addRenderableWidget(
                Button.builder(Component.literal(gridBtnLabel()), b -> {
                    this.showGrid = !this.showGrid;
                    b.setMessage(Component.literal(gridBtnLabel()));
                }).bounds(x1, panelY + 4, gridW, 17).build()
        );
        x1 += gridW + gap1;

        this.addRenderableWidget(
                Button.builder(Component.literal("⇅"), b -> {
                    this.toolbarAtTop = !this.toolbarAtTop;
                    this.clearWidgets();
                    this.init();
                }).bounds(x1, panelY + 4, flipBtnW, 17).build()
        );

        int gap2 = 3;
        int avail2 = innerW - gap2 * 3;
        int avoidW = Math.round(avail2 * 0.31f);
        int resetW = Math.round(avail2 * 0.22f);
        int saveW = Math.round(avail2 * 0.24f);
        int cancelW = avail2 - avoidW - resetW - saveW;

        this.avoidEffectsBtn = this.addRenderableWidget(
                Button.builder(Component.literal(avoidEffectsLabel()), b -> {
                    this.avoidEffectsDraft = !this.avoidEffectsDraft;
                    b.setMessage(Component.literal(avoidEffectsLabel()));
                }).bounds(innerX, panelY + 24, avoidW, 17).build()
        );

        this.addRenderableWidget(
                Button.builder(Component.literal("§6⌖ รีเซ็ต"), b -> resetCurrentOrAll())
                        .bounds(innerX + avoidW + gap2, panelY + 24, resetW, 17).build()
        );

        this.addRenderableWidget(
                Button.builder(Component.literal("§a✔ บันทึก"), b -> saveAndClose())
                        .bounds(innerX + avoidW + resetW + gap2 * 2, panelY + 24, saveW, 17).build()
        );

        this.addRenderableWidget(
                Button.builder(Component.literal("§c✖ ยกเลิก"), b -> onClose())
                        .bounds(innerX + avoidW + resetW + saveW + gap2 * 3, panelY + 24, cancelW, 17).build()
        );
    }

    private String targetBtnLabel() {
        return (this.selectedTarget == TARGET_STATUS)
                ? "§bกำลังแก้: Status HUD"
                : "§6กำลังแก้: Inspector";
    }

    private String previewBtnLabel() {
        return this.showFullSample ? "§eตัวอย่าง: เต็ม" : "§7ตัวอย่าง: ย่อ";
    }

    private String gridBtnLabel() {
        return this.showGrid ? "§aGrid" : "§7Grid";
    }

    private String avoidEffectsLabel() {
        return "หลบยา: " + (this.avoidEffectsDraft ? "§aON" : "§cOFF");
    }

    private UiLayoutManager.HudBoxLayout activeDraft() {
        return (this.selectedTarget == TARGET_STATUS) ? this.statusDraft : this.inspectorDraft;
    }

    private void adjustScale(float delta) {
        UiLayoutManager.HudBoxLayout draft = activeDraft();
        draft.scale = AnonymousTranslatorConfig.clampHudScale(draft.scale + delta);
    }

    private void resetCurrentOrAll() {
        if (Screen.hasShiftDown()) {
            this.statusDraft = new UiLayoutManager.HudBoxLayout("TOP_RIGHT", 6, 6, 1.0f);
            this.inspectorDraft = new UiLayoutManager.HudBoxLayout("TOP_LEFT", 4, 4, 1.0f);
            this.avoidEffectsDraft = true;
            if (this.avoidEffectsBtn != null) {
                this.avoidEffectsBtn.setMessage(Component.literal(avoidEffectsLabel()));
            }
        } else if (this.selectedTarget == TARGET_STATUS) {
            this.statusDraft = new UiLayoutManager.HudBoxLayout("TOP_RIGHT", 6, 6, 1.0f);
        } else {
            this.inspectorDraft = new UiLayoutManager.HudBoxLayout("TOP_LEFT", 4, 4, 1.0f);
        }
    }

    private void saveAndClose() {
        if (this.persistImmediately) {
            AnonymousTranslatorConfig.get().hudAvoidEffects = this.avoidEffectsDraft;
            UiLayoutManager.applyStatusHudLayout(this.statusDraft, true);
            UiLayoutManager.applyInspectorHudLayout(this.inspectorDraft, true);
            if (this.onDraftSaved != null) {
                this.onDraftSaved.accept(new HudDraftResult(
                        copyHudLayout(this.statusDraft),
                        copyHudLayout(this.inspectorDraft),
                        this.avoidEffectsDraft
                ));
            }
            if (this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.sendSystemMessage(
                        TextLayout.preservedLiteral("§a[AnonymousTranslator] ✔ บันทึกตำแหน่งและขนาด HUD เรียบร้อยแล้ว!")
                );
            }
        } else if (this.onDraftSaved != null) {
            this.onDraftSaved.accept(new HudDraftResult(
                    copyHudLayout(this.statusDraft),
                    copyHudLayout(this.inspectorDraft),
                    this.avoidEffectsDraft
            ));
        }
        onClose();
    }

    private List<String> sampleStatusLines() {
        return this.showFullSample ? SAMPLE_FULL : SAMPLE_SHORT;
    }

    private UiLayoutManager.HudRect computeStatusRect(Minecraft mc, int[] outRawSize) {
        List<String> lines = sampleStatusLines();
        int[] size = TranslationStatusHud.measureBox(mc, lines, this.showFullSample);
        outRawSize[0] = size[0];
        outRawSize[1] = size[1];
        return UiLayoutManager.computeHudBounds(this.statusDraft, this.width, this.height, size[0], size[1], 0);
    }

    private UiLayoutManager.HudRect computeInspectorRect(Minecraft mc, int[] outRawSize) {
        TranslationManager.pushSkipLiterals();
        int boxW;
        try {
            boxW = mc.font.width(SAMPLE_INSPECTOR) + 10;
        } finally {
            TranslationManager.popSkipLiterals();
        }
        int boxH = 13;
        outRawSize[0] = boxW;
        outRawSize[1] = boxH;
        return UiLayoutManager.computeHudBounds(this.inspectorDraft, this.width, this.height, boxW, boxH, 0);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button != 0 || this.minecraft == null) {
            return false;
        }

        int mx = (int) Math.round(mouseX);
        int my = (int) Math.round(mouseY);
        int[] dummy = new int[2];

        UiLayoutManager.HudRect statusRect = computeStatusRect(this.minecraft, dummy);
        UiLayoutManager.HudRect inspRect = computeInspectorRect(this.minecraft, dummy);

        if (this.selectedTarget == TARGET_INSPECTOR && insideRect(mx, my, inspRect)) {
            startDrag(TARGET_INSPECTOR, mx, my, inspRect);
            return true;
        }
        if (insideRect(mx, my, statusRect)) {
            startDrag(TARGET_STATUS, mx, my, statusRect);
            return true;
        }
        if (insideRect(mx, my, inspRect)) {
            startDrag(TARGET_INSPECTOR, mx, my, inspRect);
            return true;
        }
        return false;
    }

    private void startDrag(int target, int mx, int my, UiLayoutManager.HudRect rect) {
        this.selectedTarget = target;
        this.draggingTarget = target;
        this.dragOffsetX = mx - rect.x();
        this.dragOffsetY = my - rect.y();
        if (this.targetBtn != null) {
            this.targetBtn.setMessage(Component.literal(targetBtnLabel()));
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && this.draggingTarget >= 0 && this.minecraft != null) {
            int mx = (int) Math.round(mouseX);
            int my = (int) Math.round(mouseY);
            int[] rawSize = new int[2];
            UiLayoutManager.HudRect rect = (this.draggingTarget == TARGET_STATUS)
                    ? computeStatusRect(this.minecraft, rawSize)
                    : computeInspectorRect(this.minecraft, rawSize);

            UiLayoutManager.HudBoxLayout cur = (this.draggingTarget == TARGET_STATUS) ? this.statusDraft : this.inspectorDraft;
            UiLayoutManager.HudBoxLayout snapped = UiLayoutManager.snapFromScreenPosition(
                    this.width, this.height,
                    mx - this.dragOffsetX, my - this.dragOffsetY,
                    rect.width(), rect.height(), cur.scale
            );
            if (this.draggingTarget == TARGET_STATUS) {
                this.statusDraft = snapped;
            } else {
                this.inspectorDraft = snapped;
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && this.draggingTarget >= 0) {
            this.draggingTarget = -1;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (this.minecraft != null) {
            int mx = (int) Math.round(mouseX);
            int my = (int) Math.round(mouseY);
            int[] dummy = new int[2];
            UiLayoutManager.HudRect statusRect = computeStatusRect(this.minecraft, dummy);
            UiLayoutManager.HudRect inspRect = computeInspectorRect(this.minecraft, dummy);
            if (insideRect(mx, my, statusRect)) {
                this.selectedTarget = TARGET_STATUS;
            } else if (insideRect(mx, my, inspRect)) {
                this.selectedTarget = TARGET_INSPECTOR;
            }
            if (this.targetBtn != null) {
                this.targetBtn.setMessage(Component.literal(targetBtnLabel()));
            }
        }
        adjustScale(delta > 0 ? 0.05f : -0.05f);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        int step = Screen.hasShiftDown() ? 5 : 1;
        int dx = 0;
        int dy = 0;
        if (keyCode == 263) dx = -step;
        else if (keyCode == 262) dx = step;
        else if (keyCode == 265) dy = -step;
        else if (keyCode == 264) dy = step;

        if ((dx != 0 || dy != 0) && this.minecraft != null) {
            int[] dummy = new int[2];
            UiLayoutManager.HudRect rect = (this.selectedTarget == TARGET_STATUS)
                    ? computeStatusRect(this.minecraft, dummy)
                    : computeInspectorRect(this.minecraft, dummy);
            UiLayoutManager.HudBoxLayout cur = activeDraft();
            UiLayoutManager.HudBoxLayout moved = UiLayoutManager.snapFromScreenPosition(
                    this.width, this.height, rect.x() + dx, rect.y() + dy, rect.width(), rect.height(), cur.scale
            );
            if (this.selectedTarget == TARGET_STATUS) {
                this.statusDraft = moved;
            } else {
                this.inspectorDraft = moved;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, this.width, this.height, 0x55060810);

        if (this.showGrid) {
            int cx = this.width / 2;
            int cy = this.height / 2;
            int thirdL = (int) (this.width * 0.34);
            int thirdR = (int) (this.width * 0.66);
            graphics.fill(cx, 0, cx + 1, this.height, 0x3338BDF8);
            graphics.fill(0, cy, this.width, cy + 1, 0x3338BDF8);
            graphics.fill(thirdL, 0, thirdL + 1, this.height, 0x1AFFFFFF);
            graphics.fill(thirdR, 0, thirdR + 1, this.height, 0x1AFFFFFF);
        }

        if (this.minecraft != null) {
            int[] statusSize = new int[2];
            UiLayoutManager.HudRect statusRect = computeStatusRect(this.minecraft, statusSize);

            if (this.avoidEffectsDraft) {
                renderPotionZonePreview(graphics, statusRect);
            }

            TranslationStatusHud.renderStatusBox(
                    graphics,
                    this.minecraft,
                    sampleStatusLines(),
                    statusSize[0],
                    statusSize[1],
                    statusRect,
                    this.showFullSample,
                    240,
                    600,
                    false,
                    false,
                    this.selectedTarget == TARGET_STATUS
            );

            int[] inspSize = new int[2];
            UiLayoutManager.HudRect inspRect = computeInspectorRect(this.minecraft, inspSize);
            ClientCommandEvents.renderInspectorBox(
                    graphics,
                    this.minecraft,
                    SAMPLE_INSPECTOR,
                    inspSize[0],
                    inspSize[1],
                    inspRect,
                    false,
                    this.selectedTarget == TARGET_INSPECTOR
            );
        }

        int panelW = toolbarWidth();
        int panelX = (this.width - panelW) / 2;
        int panelY = this.toolbarAtTop ? 8 : Math.max(8, this.height - 52);

        graphics.fill(panelX, panelY, panelX + panelW, panelY + 45, 0xDD0E121B);
        graphics.renderOutline(panelX, panelY, panelW, 45, 0xAA38BDF8);

        TranslationManager.pushSkipLiterals();
        try {
            UiLayoutManager.HudBoxLayout active = activeDraft();
            String infoLine = String.format(
                    Locale.ROOT,
                    "§e%s §7| มุมยึด: §b%s §7| X:%d Y:%d | Scale: §a%.2fx §8(ลากเพื่อย้าย • Scroll ย่อขยาย)",
                    (this.selectedTarget == TARGET_STATUS ? "Status HUD" : "Inspector"),
                    active.anchor, active.offsetX, active.offsetY, active.scale
            );
            int infoY = this.toolbarAtTop ? (panelY + 49) : (panelY - 12);
            String fitted = fitByWidth(this.font, infoLine, Math.max(80, this.width - 12));
            graphics.drawCenteredString(this.font, fitted, this.width / 2, infoY, 0xFFFFFF);
        } finally {
            TranslationManager.popSkipLiterals();
        }

        super.render(graphics, mouseX, mouseY, delta);
    }

    private void renderPotionZonePreview(GuiGraphics graphics, UiLayoutManager.HudRect statusRect) {
        int yBase = this.minecraft.isDemo() ? 16 : 1;
        int box1X = Math.max(2, this.width - 25);
        int box2X = Math.max(2, this.width - 50);

        TranslationManager.pushSkipLiterals();
        try {
            graphics.fill(box2X, yBase, box2X + 24, yBase + 24, 0x4422C55E);
            graphics.renderOutline(box2X, yBase, 24, 24, 0xAA4ADE80);
            graphics.fill(box1X, yBase, box1X + 24, yBase + 24, 0x4422C55E);
            graphics.renderOutline(box1X, yBase, 24, 24, 0xAA4ADE80);
            graphics.drawCenteredString(this.font, "§aยา", box2X + 24, yBase + 8, 0xFFFFFF);

            UiLayoutManager.HudRect avoided = TranslationStatusHud.applyPotionAvoidance(
                    this.minecraft, statusRect, this.width, this.height, 2, 0
            );
            if (avoided.y() != statusRect.y()) {
                graphics.fill(avoided.x(), avoided.y(), avoided.x() + avoided.width(), avoided.y() + avoided.height(), 0x3338BDF8);
                graphics.renderOutline(avoided.x(), avoided.y(), avoided.width(), avoided.height(), 0xCC38BDF8);
                graphics.drawString(this.font, "§b↓ ตำแหน่งหลบยา", avoided.x() + 4, avoided.y() + 4, 0xFFFFFF, true);
            }
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    private static boolean insideRect(int mx, int my, UiLayoutManager.HudRect r) {
        return mx >= r.x() && mx < r.x() + r.width() && my >= r.y() && my < r.y() + r.height();
    }

    private static String fitByWidth(Font font, String s, int maxPx) {
        if (s == null) return "";
        if (maxPx <= 12 || font.width(s) <= maxPx) {
            return s;
        }
        int ellW = font.width("...");
        String sub = font.plainSubstrByWidth(s, Math.max(8, maxPx - ellW));
        return sub.length() < s.length() ? (sub + "...") : sub;
    }
}