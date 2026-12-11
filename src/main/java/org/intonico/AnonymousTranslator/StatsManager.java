package org.intonico.anonymoustranslator;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import org.intonico.anonymoustranslator.client.SoundNotificationHelper;
import org.intonico.anonymoustranslator.client.TextLayout;

public final class StatsManager {

    private StatsManager() {}

    public static void showDashboard() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        String mcLang = TranslationManager.getMinecraftLang();
        String googleLang = TranslationManager.getGoogleLang();
        Path cachePath = ForgePlatform.modConfigDir().resolve("cache_" + mcLang + ".json");
        long fileSizeBytes = 0;
        try {
            if (Files.exists(cachePath)) {
                fileSizeBytes = Files.size(cachePath);
            }
        } catch (Exception ignored) {}

        String diskSizeFormatted = formatFileSize(fileSizeBytes);
        TranslationManager.TierStats tiers = TranslationManager.getTierStats();
        int memoryCount = tiers.total();
        String pendingSaveNote = (memoryCount > 0 && fileSizeBytes == 0)
                ? " §7(รอเซฟอัตโนมัติทุก 32 คำ / 45 วิ หรือกด [เซฟแคช])"
                : "";
        String liveState = TranslationManager.isPaused()
                ? "§e⏸ พักแปลอัตโนมัติ (ใช้แคชเดิม)"
                : "§a▶ แปลอัตโนมัติทำงานอยู่";

        sendLine(client, "§6=====================================================");
        sendLine(client, "§6§l📊 [AnonymousTranslator] แผงควบคุมและสถิติแคช");
        sendLine(client, "§6=====================================================");

        sendLine(client, "§b📦 ข้อมูลคำแปลในแคช:");
        sendLine(client, "  §7• คำแปลในหน่วยความจำ: §a" + String.format("%,d", memoryCount) + " §fข้อความ");
        sendLine(client,
                "  §7• แยกตามแหล่งที่มา: §dแก้เอง " + String.format("%,d", tiers.manual())
                        + " §7| §aAI " + String.format("%,d", tiers.ai())
                        + " §7| §7Google/เก่า " + String.format("%,d", tiers.google())
        );
        sendLine(client, "  §7• ขนาดไฟล์บนดิสก์: §e" + diskSizeFormatted + " §8(" + cachePath.getFileName() + ")" + pendingSaveNote);
        sendLine(client, "  §7• ภาษาเป้าหมาย: §d" + mcLang + " §8(API: " + googleLang + ") §7| สถานะ: " + liveState);

        sendLine(client, "\n§b⚡ ปุ่มคำสั่งด่วน §8(คลิกได้เลย หรือพิมพ์ /at /AT):");

        MutableComponent row1 = TextLayout.preservedLiteral("  ")
                .append(createButton("§f[ 📖 คู่มือ ]", "/anonymoustranslator guide", "เปิดหน้าคู่มือการใช้งานฉบับละเอียดในเกม"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§6[ ⚙ ตั้งค่า ]", "/anonymoustranslator config", "เปิดหน้าจอตั้งค่าทั้งหมด"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§b[ 🎨 จัดวาง HUD ]", "/anonymoustranslator hud", "เปิดหน้าจอลากย้ายตำแหน่งและปรับขนาด HUD บนหน้าจอ"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§9[ 🔎 คลังคำแปล ]", "/anonymoustranslator browser", "ค้นหา แก้ไขรายคำ หรือแทนที่คำทั้งแคช"));

        MutableComponent row2 = TextLayout.preservedLiteral("  ")
                .append(createButton("§e[ 📘 ศัพท์ Glossary ]", "/anonymoustranslator glossary", "จัดการพจนานุกรมคำศัพท์และคำแนะนำจากที่แก้เอง"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§a[ 💾 เซฟแคช ]", "/anonymoustranslator save", "เซฟคำแปลทั้งหมดลงดิสก์ทันที"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§e[ 📤 ส่งออกแพ็ก ]", "/anonymoustranslator export", "สร้าง Resource Pack ภาษาเป้าหมาย (.zip)"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§6[ 📜 ส่งออกเควสต์ ]", "/anonymoustranslator export quests", "ส่งออกไฟล์ FTB Quests ฉบับแปล (.snbt)"));

        MutableComponent row3 = TextLayout.preservedLiteral("  ")
                .append(createButton("§2[ 📦 ส่งออก Bundle ]", "/anonymoustranslator export bundle", "รวมแคช+แก้เอง+Glossary+แพ็ก+เควสต์ เป็นไฟล์ .zip เดียวเพื่อแชร์"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§2[ 📥 นำเข้าแคช ]", "/anonymoustranslator import", "นำเข้าไฟล์คำแปล/Bundle/Glossary จากโฟลเดอร์ import/"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§b[ ⚡ แปลทั้งเกม ]", "/anonymoustranslator prefetch", "แปลล่วงหน้าทั้งหมด (หรือพิมพ์ /at prefetch mod <modid>)"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§3[ 🧱 แปลไอเทม ]", "/anonymoustranslator prefetch items", "แปลเฉพาะชื่อไอเทมและบล็อกทั้งหมดก่อน"));

        MutableComponent row4 = TextLayout.preservedLiteral("  ")
                .append(createButton("§a[ ✨ อัปเกรด AI ]", "/anonymoustranslator upgrade", "ใช้ AI แปลอัปเกรดทับเฉพาะรายการที่มาจาก Google เก่า"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton(TranslationManager.isPaused() ? "§a[ ▶ แปลต่อ ]" : "§e[ ⏸ พักแปล ]", "/anonymoustranslator pause", "พัก/เปิดการส่งแปลใหม่อัตโนมัติชั่วคราว"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§6[ 🔍 Inspector ]", "/anonymoustranslator inspect", "เปิด/ปิดโหมดส่อง Mod ID, Key และชื่อหน้าจอ"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§b[ 🔌 ทดสอบ AI ]", "/anonymoustranslator test", "โหลด ai_config.json ใหม่และทดสอบการเชื่อมต่อ AI"));

        MutableComponent row5 = TextLayout.preservedLiteral("  ")
                .append(createButton("§d[ 🔄 ซิงก์ค้นหา ]", "/anonymoustranslator sync", "รีเฟรชดัชนีค้นหา 2 ภาษา (Creative/JEI/EMI/REI)"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§7[ 🛠 ซ่อมแคช ]", "/anonymoustranslator repair", "ล้างแคชเสีย/ซ้ำซ้อน และแก้รหัส HTML Entities เก่า"))
                .append(TextLayout.preservedLiteral(" "))
                .append(createButton("§c[ 🧹 ล้างแคช ]", "/anonymoustranslator clear", "ล้างคำแปลอัตโนมัติในแคช (คงคำแก้เองใน overrides ไว้)"));

        TextLayout.markPreserved(row1);
        TextLayout.markPreserved(row2);
        TextLayout.markPreserved(row3);
        TextLayout.markPreserved(row4);
        TextLayout.markPreserved(row5);

        client.player.sendSystemMessage(row1);
        client.player.sendSystemMessage(row2);
        client.player.sendSystemMessage(row3);
        client.player.sendSystemMessage(row4);
        client.player.sendSystemMessage(row5);
        sendLine(client, "§6=====================================================");
    }

    public static void forceSave() {
        Minecraft mc = Minecraft.getInstance();
        if ("en".equalsIgnoreCase(TranslationManager.getGoogleLang())) {
            if (mc.player != null) {
                sendLine(mc, "§e[AnonymousTranslator] ขณะนี้เกมเป็นภาษาอังกฤษ (ยังไม่ได้เปิดใช้งานภาษาปลายทาง) จึงไม่มีแคชให้บันทึก");
            }
            return;
        }
        TranslationManager.saveDiskCacheFor(TranslationManager.getMinecraftLang());
        if (mc.player != null) {
            Path cachePath = ForgePlatform.modConfigDir()
                    .resolve("cache_" + TranslationManager.getMinecraftLang() + ".json");
            long size = 0;
            try {
                if (Files.exists(cachePath)) size = Files.size(cachePath);
            } catch (Exception ignored) {}
            String formattedSize = formatFileSize(size);
            sendLine(mc, "§a[AnonymousTranslator] ✔ บันทึกคำแปลทั้งหมดลงดิสก์เรียบร้อยแล้ว! (§e" + formattedSize + "§a)");
            SoundNotificationHelper.notifySuccess("บันทึกแคชแล้ว", "ขนาดบนดิสก์ " + formattedSize);
        }
    }

    public static void requestClearCacheConfirmation() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int overrides = TranslationManager.getOverrideCount();
        MutableComponent msg = TextLayout.preservedLiteral("§c[AnonymousTranslator] ⚠ คุณแน่ใจหรือไม่ว่าต้องการล้างแคชคำแปลทั้งหมด ("
                        + String.format("%,d", TranslationManager.getCacheSize()) + " รายการ"
                        + (overrides > 0 ? ", คำแก้เอง " + overrides + " รายการใน overrides จะยังอยู่" : "") + ")?  ")
                .append(createButton("§4§l[ ✔ ยืนยันล้างแคช ]", "/anonymoustranslator clear confirm",
                        "คลิกเพื่อลบคำแปลอัตโนมัติทั้งหมดในแคชและบนดิสก์"));
        TextLayout.markPreserved(msg);
        mc.player.sendSystemMessage(msg);
    }

    public static void clearCache() {
        TranslationManager.clearAllCache();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            int keptOverrides = TranslationManager.getOverrideCount();
            String note = (keptOverrides > 0)
                    ? " §7(คงคำแก้เองไว้ " + keptOverrides + " รายการใน overrides)"
                    : "";
            sendLine(mc, "§e[AnonymousTranslator] 🧹 ล้างคำแปลอัตโนมัติในแคชเรียบร้อยแล้ว!" + note);
        }
    }

    private static void sendLine(Minecraft mc, String msg) {
        if (mc.player != null) {
            mc.player.sendSystemMessage(TextLayout.preservedLiteral(msg));
        }
    }

    private static Component createButton(String title, String command, String hoverText) {
        MutableComponent comp = TextLayout.preservedLiteral(title).withStyle(Style.EMPTY
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, TextLayout.preservedLiteral("§7" + hoverText)))
        );
        TextLayout.markPreserved(comp);
        return comp;
    }

    private static String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        char pre = "KMGTPE".charAt(exp - 1);
        return String.format("%.2f %sB", bytes / Math.pow(1024, exp), pre);
    }
}