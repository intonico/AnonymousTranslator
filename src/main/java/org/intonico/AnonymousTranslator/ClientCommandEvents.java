package org.intonico.anonymoustranslator;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorConfigScreen;
import org.intonico.anonymoustranslator.client.AnonymousTranslatorGuideScreen;
import org.intonico.anonymoustranslator.client.BilingualSearchManager;
import org.intonico.anonymoustranslator.client.CacheBrowserScreen;
import org.intonico.anonymoustranslator.client.GlossaryScreen;
import org.intonico.anonymoustranslator.client.HudLayoutEditorScreen;
import org.intonico.anonymoustranslator.client.LiveEditScreen;
import org.intonico.anonymoustranslator.client.LiveEditorManager;
import org.intonico.anonymoustranslator.client.TextLayout;
import org.intonico.anonymoustranslator.client.UiLayoutManager;

@Mod.EventBusSubscriber(modid = AnonymousTranslator.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ClientCommandEvents {

    private static boolean shownEnglishTip = false;

    private static final SuggestionProvider<CommandSourceStack> MOD_ID_SUGGESTIONS = (ctx, builder) -> {
        List<String> ids = new ArrayList<>();
        for (ForgePlatform.ModName mod : ForgePlatform.mods()) {
            ids.add(mod.id().toLowerCase(Locale.ROOT));
        }
        return SharedSuggestionProvider.suggest(ids, builder);
    };

    private static final SuggestionProvider<CommandSourceStack> IGNORED_MOD_SUGGESTIONS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(AnonymousTranslatorConfig.get().ignoredMods, builder);

    private static final SuggestionProvider<CommandSourceStack> IGNORED_SCREEN_SUGGESTIONS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(AnonymousTranslatorConfig.get().ignoredScreens, builder);

    @SubscribeEvent
    public static void onPlayerLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        if (shownEnglishTip) return;
        if (TranslationManager.shouldShowEnglishLanguageTip()) {
            shownEnglishTip = true;
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (mc.player != null) {
                    mc.player.sendSystemMessage(TextLayout.preservedLiteral(
                            "§e[AnonymousTranslator] §7เกมของคุณยังตั้งเป็นภาษา §fEnglish (en_us) §7อยู่ — เปลี่ยนภาษาเกมเป็น §aภาษาไทย §7หรือตั้ง §b\"targetLanguage\": \"th_th\" §7ในหน้า Config เพื่อเริ่มแปลอัตโนมัติได้เลย (พิมพ์ §e/at stats §7หรือ §e/at guide §7เพื่อเริ่มต้น)"
                    ));
                }
            });
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        TranslationManager.saveDiskCache();
    }

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        if (!MultiplayerGuard.isInspectorEnabled()) {
            return;
        }
        Screen screen = event.getScreen();
        if (screen == null
                || screen instanceof AnonymousTranslatorConfigScreen
                || screen instanceof LiveEditScreen
                || screen instanceof AnonymousTranslatorGuideScreen
                || screen instanceof CacheBrowserScreen
                || screen instanceof GlossaryScreen
                || screen instanceof HudLayoutEditorScreen) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.font == null) return;

        String simple = screen.getClass().getSimpleName();
        if (simple.isEmpty()) simple = screen.getClass().getName();
        boolean isProtected = ModFilterManager.isScreenProtected(screen);
        String msg = "§6🔍 Inspector §7| จอ: §f" + simple
                + (isProtected ? " §e[ยกเว้นอยู่]" : " §8(/at ignore screen " + simple + ")");

        TranslationManager.pushSkipLiterals();
        int boxW;
        try {
            boxW = mc.font.width(msg) + 10;
        } finally {
            TranslationManager.popSkipLiterals();
        }
        int boxH = 13;

        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        UiLayoutManager.HudRect rect = UiLayoutManager.computeHudBounds(
                UiLayoutManager.getInspectorHudLayout(), screenW, screenH, boxW, boxH, 0
        );
        renderInspectorBox(event.getGuiGraphics(), mc, msg, boxW, boxH, rect, isProtected, false);
    }

    public static void renderInspectorBox(
            GuiGraphics graphics,
            Minecraft mc,
            String msg,
            int boxW,
            int boxH,
            UiLayoutManager.HudRect rect,
            boolean isProtected,
            boolean selectedInEditor
    ) {
        TranslationManager.pushSkipLiterals();
        try {
            PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(rect.x(), rect.y(), 0.0f);
            pose.scale(rect.scale(), rect.scale(), 1.0f);

            graphics.fill(0, 0, boxW, boxH, 0xCC10141E);
            int borderColor = selectedInEditor ? 0xFFFFFFFF : (isProtected ? 0xAAFFAA00 : 0xAA38BDF8);
            graphics.renderOutline(0, 0, boxW, boxH, borderColor);
            graphics.drawString(mc.font, msg, 5, 3, 0xFFFFFF, true);

            pose.popPose();
        } finally {
            TranslationManager.popSkipLiterals();
        }
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(buildRootCommand("anonymoustranslator"));
        event.getDispatcher().register(buildRootCommand("at"));
        event.getDispatcher().register(buildRootCommand("AT"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildRootCommand(String literal) {
        return Commands.literal(literal)
                .executes(ctx -> { StatsManager.showDashboard(); return 1; })
                .then(Commands.literal("guide").executes(ctx -> {
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new AnonymousTranslatorGuideScreen(null)));
                    return 1;
                }))
                .then(Commands.literal("help").executes(ctx -> {
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new AnonymousTranslatorGuideScreen(null)));
                    return 1;
                }))
                .then(Commands.literal("stats").executes(ctx -> { StatsManager.showDashboard(); return 1; }))
                .then(Commands.literal("config").executes(ctx -> {
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new AnonymousTranslatorConfigScreen(null)));
                    return 1;
                }))
                .then(Commands.literal("hud").executes(ctx -> {
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new HudLayoutEditorScreen(null)));
                    return 1;
                }))
                .then(Commands.literal("layout").executes(ctx -> {
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new HudLayoutEditorScreen(null)));
                    return 1;
                }))
                .then(Commands.literal("browser").executes(ctx -> {
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new CacheBrowserScreen(null)));
                    return 1;
                }))
                .then(Commands.literal("search").executes(ctx -> {
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new CacheBrowserScreen(null)));
                    return 1;
                }))
                .then(Commands.literal("find").executes(ctx -> {
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new CacheBrowserScreen(null)));
                    return 1;
                }))
                .then(Commands.literal("glossary").executes(ctx -> {
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new GlossaryScreen(null)));
                    return 1;
                }))
                .then(Commands.literal("inspect").executes(ctx -> {
                    boolean enabled = MultiplayerGuard.toggleInspector();
                    sendLocalMsg(enabled
                            ? "§e[AnonymousTranslator] 🔍 เปิดโหมด Inspector แล้ว — ชี้เมาส์ที่ไอเทม/Tooltip เพื่อดู Mod ID, Key และแหล่งที่มาคำแปล (พิมพ์คำสั่งเดิมซ้ำเพื่อปิด)"
                            : "§7[AnonymousTranslator] ปิดโหมด Inspector แล้ว");
                    return 1;
                }))
                .then(Commands.literal("pause").executes(ctx -> {
                    boolean paused = TranslationManager.togglePaused();
                    sendLocalMsg(paused
                            ? "§e[AnonymousTranslator] ⏸ พักการส่งแปลอัตโนมัติแล้ว (คำแปลเดิมในแคชยังแสดงปกติ — พิมพ์คำสั่งเดิมซ้ำเพื่อแปลต่อ)"
                            : "§a[AnonymousTranslator] ▶ เปิดรับการแปลอัตโนมัติต่อแล้ว!");
                    return 1;
                }))
                .then(Commands.literal("trchat")
                        .then(Commands.argument("id", IntegerArgumentType.integer(1))
                                .executes(ctx -> {
                                    MultiplayerGuard.translateChatSlot(IntegerArgumentType.getInteger(ctx, "id"));
                                    return 1;
                                })))
                .then(Commands.literal("chatmode")
                        .executes(ctx -> {
                            sendLocalMsg("§b[AnonymousTranslator] โหมดแช็ต Multiplayer ปัจจุบัน: §e" + AnonymousTranslatorConfig.get().multiplayerChatMode
                                    + " §7(เปลี่ยนได้ด้วย: auto / ondemand / off)");
                            return 1;
                        })
                        .then(Commands.literal("auto").executes(ctx -> setChatMode("auto")))
                        .then(Commands.literal("ondemand").executes(ctx -> setChatMode("ondemand")))
                        .then(Commands.literal("off").executes(ctx -> setChatMode("off"))))
                .then(Commands.literal("ignore")
                        .then(Commands.literal("mod")
                                .then(Commands.argument("modid", StringArgumentType.word()).suggests(MOD_ID_SUGGESTIONS)
                                        .executes(ctx -> ignoreMod(StringArgumentType.getString(ctx, "modid")))))
                        .then(Commands.literal("screen")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .executes(ctx -> {
                                            String name = StringArgumentType.getString(ctx, "name");
                                            if (ModFilterManager.addIgnoredScreen(name)) {
                                                TranslationManager.refreshRuntimeConfig();
                                                sendLocalMsg("§a[AnonymousTranslator] 🛡 เพิ่มหน้าจอ '" + name + "' เข้ารายการยกเว้นไม่แปลแล้ว");
                                            } else {
                                                sendLocalMsg("§7[AnonymousTranslator] หน้าจอ '" + name + "' อยู่ในรายการยกเว้นอยู่แล้ว");
                                            }
                                            return 1;
                                        }))))
                .then(Commands.literal("unignore")
                        .then(Commands.literal("mod")
                                .then(Commands.argument("modid", StringArgumentType.word()).suggests(IGNORED_MOD_SUGGESTIONS)
                                        .executes(ctx -> unignoreMod(StringArgumentType.getString(ctx, "modid")))))
                        .then(Commands.literal("screen")
                                .then(Commands.argument("name", StringArgumentType.word()).suggests(IGNORED_SCREEN_SUGGESTIONS)
                                        .executes(ctx -> {
                                            String name = StringArgumentType.getString(ctx, "name");
                                            if (ModFilterManager.removeIgnoredScreen(name)) {
                                                TranslationManager.refreshRuntimeConfig();
                                                sendLocalMsg("§a[AnonymousTranslator] ✔ นำหน้าจอ '" + name + "' ออกจากรายการยกเว้นแล้ว");
                                            } else {
                                                sendLocalMsg("§7[AnonymousTranslator] ไม่พบหน้าจอ '" + name + "' ในรายการยกเว้น");
                                            }
                                            return 1;
                                        }))))
                .then(Commands.literal("test").executes(ctx -> { AICascadeManager.testProviders(); return 1; }))
                .then(Commands.literal("sync").executes(ctx -> { BilingualSearchManager.syncAllFromCommand(); return 1; }))
                .then(Commands.literal("repair").executes(ctx -> { TranslationManager.repairCacheWithFeedback(); return 1; }))
                .then(Commands.literal("save").executes(ctx -> { StatsManager.forceSave(); return 1; }))
                .then(Commands.literal("clear")
                        .executes(ctx -> { StatsManager.requestClearCacheConfirmation(); return 1; })
                        .then(Commands.literal("confirm").executes(ctx -> { StatsManager.clearCache(); return 1; })))
                .then(Commands.literal("export")
                        .executes(ctx -> { ExportManager.exportResourcePack(); return 1; })
                        .then(Commands.literal("pack").executes(ctx -> { ExportManager.exportResourcePack(); return 1; }))
                        .then(Commands.literal("quests").executes(ctx -> { ExportManager.exportFtbQuests(); return 1; }))
                        .then(Commands.literal("bundle").executes(ctx -> { ExportManager.exportBundle(); return 1; })))
                .then(Commands.literal("import")
                        .executes(ctx -> { CacheTransferManager.importWithFeedback(false); return 1; })
                        .then(Commands.literal("merge").executes(ctx -> { CacheTransferManager.importWithFeedback(false); return 1; }))
                        .then(Commands.literal("overwrite").executes(ctx -> { CacheTransferManager.importWithFeedback(true); return 1; })))
                .then(Commands.literal("upgrade")
                        .executes(ctx -> { CacheUpgradeManager.startUpgrade(); return 1; })
                        .then(Commands.literal("cancel").executes(ctx -> { CacheUpgradeManager.cancelUpgrade(); return 1; })))
                .then(Commands.literal("prefetch")
                        .executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.ALL); return 1; })
                        .then(Commands.literal("all").executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.ALL); return 1; }))
                        .then(Commands.literal("lang").executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.LANG); return 1; }))
                        .then(Commands.literal("items").executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.ITEMS); return 1; }))
                        .then(Commands.literal("quests").executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.QUESTS); return 1; }))
                        .then(Commands.literal("books").executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.BOOKS); return 1; }))
                        .then(Commands.literal("advancements").executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.ADVANCEMENTS); return 1; }))
                        .then(Commands.literal("missing").executes(ctx -> { PrefetchManager.startPrefetchMissing(false); return 1; }))
                        .then(Commands.literal("retry").executes(ctx -> { PrefetchManager.startPrefetchMissing(false); return 1; }))
                        .then(Commands.literal("ai")
                                .executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.ALL, null, true, false, false); return 1; })
                                .then(Commands.literal("all").executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.ALL, null, true, false, false); return 1; }))
                                .then(Commands.literal("lang").executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.LANG, null, true, false, false); return 1; }))
                                .then(Commands.literal("items").executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.ITEMS, null, true, false, false); return 1; }))
                                .then(Commands.literal("quests").executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.QUESTS, null, true, false, false); return 1; }))
                                .then(Commands.literal("books").executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.BOOKS, null, true, false, false); return 1; }))
                                .then(Commands.literal("advancements").executes(ctx -> { PrefetchManager.startPrefetch(PrefetchManager.Scope.ADVANCEMENTS, null, true, false, false); return 1; }))
                                .then(Commands.literal("missing").executes(ctx -> { PrefetchManager.startPrefetchMissing(true); return 1; })))
                        .then(Commands.literal("estimate")
                                .executes(ctx -> { PrefetchManager.startPrefetchEstimate(PrefetchManager.Scope.ALL, null); return 1; })
                                .then(Commands.literal("all").executes(ctx -> { PrefetchManager.startPrefetchEstimate(PrefetchManager.Scope.ALL, null); return 1; }))
                                .then(Commands.literal("lang").executes(ctx -> { PrefetchManager.startPrefetchEstimate(PrefetchManager.Scope.LANG, null); return 1; }))
                                .then(Commands.literal("items").executes(ctx -> { PrefetchManager.startPrefetchEstimate(PrefetchManager.Scope.ITEMS, null); return 1; }))
                                .then(Commands.literal("quests").executes(ctx -> { PrefetchManager.startPrefetchEstimate(PrefetchManager.Scope.QUESTS, null); return 1; }))
                                .then(Commands.literal("books").executes(ctx -> { PrefetchManager.startPrefetchEstimate(PrefetchManager.Scope.BOOKS, null); return 1; }))
                                .then(Commands.literal("advancements").executes(ctx -> { PrefetchManager.startPrefetchEstimate(PrefetchManager.Scope.ADVANCEMENTS, null); return 1; }))
                                .then(Commands.literal("mod")
                                        .then(Commands.argument("modid", StringArgumentType.word()).suggests(MOD_ID_SUGGESTIONS)
                                                .executes(ctx -> {
                                                    String modid = StringArgumentType.getString(ctx, "modid");
                                                    PrefetchManager.startPrefetchEstimate(PrefetchManager.Scope.ALL, modid);
                                                    return 1;
                                                }))))
                        .then(Commands.literal("mod")
                                .then(Commands.argument("modid", StringArgumentType.word()).suggests(MOD_ID_SUGGESTIONS)
                                        .executes(ctx -> {
                                            String modid = StringArgumentType.getString(ctx, "modid");
                                            PrefetchManager.startPrefetchMod(modid, PrefetchManager.Scope.ALL, false, false);
                                            return 1;
                                        })
                                        .then(Commands.literal("all").executes(ctx -> {
                                            PrefetchManager.startPrefetchMod(StringArgumentType.getString(ctx, "modid"), PrefetchManager.Scope.ALL, false, false);
                                            return 1;
                                        }))
                                        .then(Commands.literal("lang").executes(ctx -> {
                                            PrefetchManager.startPrefetchMod(StringArgumentType.getString(ctx, "modid"), PrefetchManager.Scope.LANG, false, false);
                                            return 1;
                                        }))
                                        .then(Commands.literal("items").executes(ctx -> {
                                            PrefetchManager.startPrefetchMod(StringArgumentType.getString(ctx, "modid"), PrefetchManager.Scope.ITEMS, false, false);
                                            return 1;
                                        }))
                                        .then(Commands.literal("quests").executes(ctx -> {
                                            PrefetchManager.startPrefetchMod(StringArgumentType.getString(ctx, "modid"), PrefetchManager.Scope.QUESTS, false, false);
                                            return 1;
                                        }))
                                        .then(Commands.literal("books").executes(ctx -> {
                                            PrefetchManager.startPrefetchMod(StringArgumentType.getString(ctx, "modid"), PrefetchManager.Scope.BOOKS, false, false);
                                            return 1;
                                        }))
                                        .then(Commands.literal("advancements").executes(ctx -> {
                                            PrefetchManager.startPrefetchMod(StringArgumentType.getString(ctx, "modid"), PrefetchManager.Scope.ADVANCEMENTS, false, false);
                                            return 1;
                                        }))
                                        .then(Commands.literal("ai").executes(ctx -> {
                                            PrefetchManager.startPrefetchMod(StringArgumentType.getString(ctx, "modid"), PrefetchManager.Scope.ALL, true, false);
                                            return 1;
                                        }))
                                        .then(Commands.literal("estimate").executes(ctx -> {
                                            PrefetchManager.startPrefetchMod(StringArgumentType.getString(ctx, "modid"), PrefetchManager.Scope.ALL, false, true);
                                            return 1;
                                        }))))
                        .then(Commands.literal("cancel").executes(ctx -> { PrefetchManager.cancelPrefetch(); return 1; })))
                .then(Commands.literal("edit").executes(ctx -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (LiveEditorManager.hasAnyCapturedItem()) {
                        mc.execute(() -> mc.setScreen(new LiveEditScreen(null)));
                    } else if (mc.player != null) {
                        mc.player.sendSystemMessage(TextLayout.preservedLiteral(
                                "§e[AnonymousTranslator] §7กรุณาชี้เมาส์ที่ไอเทมหรือข้อความในหน้าจอ GUI แล้วกด §fAlt + T §7(หรือค่อยพิมพ์คำสั่งนี้)"
                        ));
                    }
                    return 1;
                }));
    }

    private static int setChatMode(String mode) {
        AnonymousTranslatorConfig cfg = AnonymousTranslatorConfig.get();
        cfg.multiplayerChatMode = AnonymousTranslatorConfig.normalizeChatMode(mode);
        AnonymousTranslatorConfig.save();
        TranslationManager.refreshRuntimeConfig();
        sendLocalMsg("§a[AnonymousTranslator] ✔ ตั้งโหมดแช็ต Multiplayer เป็น: §e" + cfg.multiplayerChatMode);
        return 1;
    }

    private static int ignoreMod(String modid) {
        String clean = modid.trim().toLowerCase(Locale.ROOT);
        List<String> list = new ArrayList<>(AnonymousTranslatorConfig.get().ignoredMods);
        if (!list.contains(clean)) {
            list.add(clean);
            AnonymousTranslatorConfig.get().ignoredMods = list;
            AnonymousTranslatorConfig.save();
            TranslationManager.refreshRuntimeConfig();
            sendLocalMsg("§a[AnonymousTranslator] 🛡 เพิ่มม็อด '" + clean + "' เข้ารายการยกเว้นแล้ว");
        } else {
            sendLocalMsg("§7[AnonymousTranslator] ม็อด '" + clean + "' อยู่ในรายการยกเว้นอยู่แล้ว");
        }
        return 1;
    }

    private static int unignoreMod(String modid) {
        String clean = modid.trim().toLowerCase(Locale.ROOT);
        List<String> list = new ArrayList<>(AnonymousTranslatorConfig.get().ignoredMods);
        if (list.removeIf(s -> s != null && s.equalsIgnoreCase(clean))) {
            AnonymousTranslatorConfig.get().ignoredMods = list;
            AnonymousTranslatorConfig.save();
            TranslationManager.refreshRuntimeConfig();
            sendLocalMsg("§a[AnonymousTranslator] ✔ นำม็อด '" + clean + "' ออกจากรายการยกเว้นแล้ว");
        } else {
            sendLocalMsg("§7[AnonymousTranslator] ไม่พบม็อด '" + clean + "' ในรายการยกเว้น");
        }
        return 1;
    }

    private static void sendLocalMsg(String msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.sendSystemMessage(TextLayout.preservedLiteral(msg));
        }
    }
}