package org.intonico.anonymoustranslator.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.intonico.anonymoustranslator.TranslationManager;

public class AnonymousTranslatorGuideScreen extends Screen {
    private final Screen parent;
    private final ModWindowController window = new ModWindowController(UiLayoutManager.WIN_GUIDE, 344, 246, 286, 174);
    private final ModWindowController.ScrollbarState scrollbar = new ModWindowController.ScrollbarState();

    private int page = 0;
    private int scrollOffset = 0;
    private int maxScroll = 0;
    private int lastTotalH = 1;
    private int lastViewH = 1;
    private boolean contentDragging = false;
    private int contentDragStartY = 0;
    private int contentDragStartScroll = 0;

    private static final String[] TAB_TITLES = {
            "1. เริ่มต้น",
            "2. ปุ่ม&แก้สด",
            "3. AI & โทน",
            "4. คลัง&ศัพท์",
            "5. แปลล่วงหน้า",
            "6. จัดวาง GUI",
            "7. Server",
            "8. คำสั่ง&FAQ"
    };

    private static final String[][] PAGES = {
            // 1. เริ่มต้น
            {
                    "§6§lยินดีต้อนรับสู่ AnonymousTranslator (v1.0 by intonico)",
                    "§fม็อดแปลภาษาอัตโนมัติแบบเรียลไทม์สำหรับ Minecraft Forge 1.20.1 และ Modpack ขนาดใหญ่",
                    "",
                    "§b• สิ่งที่ม็อดช่วยแปลให้อัตโนมัติ:",
                    "  §71) ชื่อไอเทม บล็อก ม็อบ เอฟเฟกต์ ความสำเร็จ (Lang Keys & Advancements)",
                    "  §72) คำอธิบายไอเทม (Tooltips), ป้าย GUI/UI, ปุ่มเมนูต่างๆ แบบรวมประโยคให้อ่านเป็นธรรมชาติ",
                    "  §73) เควสต์ FTB Quests (.snbt), หนังสือ Patchouli และคู่มือ GuideME / AE2",
                    "  §74) ช่องค้นหา Creative, JEI, EMI, REI (พิมพ์หาได้ทั้งไทยและอังกฤษพร้อมกัน)",
                    "  §75) แช็ตผู้เล่น, BossBar, ActionBar, Scoreboard, TabList และป้าย Sign",
                    "",
                    "§b• วิธีเปิดใช้งานครั้งแรก (เลือกได้ 2 แบบ):",
                    "  §aแบบที่ 1: §7เปลี่ยนภาษาเกมใน §fOptions -> Language §7เป็น §aภาษาไทย",
                    "  §aแบบที่ 2: §7อยากเปิดเมนูหลักเป็นอังกฤษ แต่ให้แปลม็อดเป็นไทย -> เข้า §e/at config §7แล้วตั้ง §f\"ภาษาเป้าหมาย\" §7เป็น §eth_th",
                    "",
                    "§b• โครงสร้างไฟล์ข้อมูลใน §fconfig/anonymoustranslator/§b:",
                    "  §7• §fconfig.json §7: ตั้งค่าทั่วไป, ความกว้าง Tooltip, HUD, และการป้องกันเซิร์ฟเวอร์",
                    "  §7• §fai_config.json §7: ตั้งค่า API Key (Gemini / Groq / OpenAI / DeepL) และ Local AI",
                    "  §7• §fui_layout.json §7: บันทึกตำแหน่ง & ขนาดหน้าต่างม็อดและ Inspector HUD",
                    "  §7• §fcache_<lang>.json §7: คำแปลอัตโนมัติที่แปลเก็บไว้แล้ว (ดึงมาแสดงทันทีไม่เสียโควต้าซ้ำ)",
                    "  §7• §foverrides_<lang>.json §7: คำแปลที่คุณแก้เองกับมือ (ถูกล็อกป้องกันการเขียนทับตลอดไป)",
                    "  §7• §fsources_<lang>.json §7: บันทึกแหล่งที่มาของแต่ละคำแปล (แก้เอง / AI / Google)",
                    "  §7• §fdictionary.json §7: พจนานุกรมคำศัพท์เฉพาะทางที่คุณกำหนดเอง",
                    "",
                    "§7(หมายเหตุ: หากเคยใช้ TranslateCraft เดิม ม็อดจะย้ายไฟล์จาก config/translatecraft/ มาให้อัตโนมัติในครั้งแรก)"
            },

            // 2. ปุ่ม&แก้สด
            {
                    "§6§lปุ่มลัดในเกม & ระบบแก้ไขคำแปลสด (Live Editor)",
                    "§7(ตั้งค่า/เปลี่ยนปุ่มลัดทั้งหมดได้ที่ §fOptions -> Controls -> Key Binds -> AnonymousTranslator§7)",
                    "",
                    "§b• ปุ่มลัดมาตรฐาน:",
                    "  §e• กดค้าง Left Alt §7: แอบดูข้อความต้นฉบับภาษาอังกฤษชั่วคราว (สะดวกเวลาดูชื่อม็อดหรือไอเทม)",
                    "  §e• กด Alt + T §7: ชี้เมาส์บนไอเทม, ช่องเก็บของ, หรือปุ่มที่มี Tooltip แล้วกดเปิดหน้าแก้ไขสด",
                    "  §e• สลับเปิด/ปิดม็อด §7: ตั้งปุ่มลัดเองใน Key Binds เพื่อปิด/เปิดการแปลได้ทันที",
                    "  §e• เปิดตัวจัดวาง HUD §7: ตั้งปุ่มลัดเพื่อเข้าหน้าลากวาง HUD ได้จากทุกที่",
                    "",
                    "§b• วิธีใช้งาน Live Editor (Alt + T) แบบละเอียด:",
                    "  §71) หากไอเทมมีหลายบรรทัด (ชื่อไอเทม + คำอธิบาย) ใช้ปุ่ม §f◀ ▶ §7เพื่อสลับทีละบรรทัด",
                    "  §72) ป้ายสีแสดงแหล่งที่มา: §d[แก้เอง] §7(overrides) / §a[AI] §7/ §7[Google] §7/ §8[ยังไม่แปล]",
                    "  §73) ช่อง §bAI Hint (คำสั่งเสริม)§7: พิมพ์บอก AI เพิ่มได้ เช่น §f\"ให้สั้นลง\"§7, §f\"นี่คือชื่อแร่\" §7แล้วกด §b✨ แปล AI",
                    "  §74) กด §e🌐 Google §7เพื่อเทียบคำแปลจาก Google Translate ได้ทันที",
                    "  §75) กด §6↩ คืนค่าเดิม §7เพื่อลบคำแปลคีย์นั้นออกจากแคชให้ระบบแปลใหม่",
                    "  §76) กดแถบ §6📖 เพิ่มคำศัพท์เข้า Glossary §7เพื่อสอนศัพท์เฉพาะให้ AI จดจำถาวร",
                    "",
                    "§c• ข้อควรระวังสำคัญเรื่องโทเคน (เพื่อไม่ให้เกม Error):",
                    "  §7• ห้ามลบโทเคน §e{{N0}} §7(ตัวเลข), §e{{R0}} §7(เลขโรมัน), หรือ §e%s / %d §7ออกจากคำแปล",
                    "  §7• คุณสามารถย้ายตำแหน่งโทเคนให้เข้ากับไวยากรณ์ไทยได้ เช่น §f\"Deals {{N0}} damage\" -> \"สร้างความเสียหาย {{N0}} หน่วย\"",
                    "  §7• ไอคอนพิเศษ (PUA Glyphs) ของม็อดจะถูกกู้คืนให้อัตโนมัติแม้เผลอลบไปในช่องแก้ไข"
            },

            // 3. AI & โทน
            {
                    "§6§lระบบแปลแบบน้ำตก (AI Cascade), Preset และโทนคำแปล",
                    "§7ระบบจะไล่เรียกตัวแปลตามลำดับอัตโนมัติ หากตัวใดติดโควต้า (429) หรือขัดข้องจะพักชั่วคราวแล้วสลับไปตัวถัดไปทันที:",
                    "  §bLocal AI (ถ้าเลือกใช้ก่อน) -> DeepL -> Gemini -> OpenAI/Compat -> Local AI (สำรอง) -> Google (ฟรี)",
                    "",
                    "§b• ปุ่มตั้งค่าด่วน (Presets) ในแท็บ §f🤖 ตั้งค่า AI§b:",
                    "  §7• §bOllama (ฟรีในเครื่อง)§7: ใช้ URL §fhttp://localhost:11434/v1/chat/completions",
                    "    §7แนะนำโมเดล §fqwen2.5:7b §7หรือ §fgemma3 §7กดปุ่ม §e🔍 โมเดล §7เพื่อสแกนชื่อโมเดลในเครื่องอัตโนมัติ (Shift+คลิก เพื่อสแกนซ้ำ)",
                    "  §7• §bLM Studio (ฟรีในเครื่อง)§7: เปิด Local Server พอร์ต §f1234 §7แล้วกด Preset + §e🔍 โมเดล",
                    "  §7• §aGroq / §dOpenRouter / §fOpenAI§7: วาง API Key แล้วแก้ชื่อโมเดลได้ตามต้องการ",
                    "  §7• §eGemini§7: ใส่ Gemini API Key (ค่าเริ่มต้นแนะนำ §fgemini-3.5-flash-lite§7)",
                    "  §7• §fDeepL§7: วาง Key ได้เลย (ถ้าเป็น Free API ที่ลงท้ายด้วย §f:fx §7ระบบจะสลับ endpoint ให้เอง)",
                    "  §7• กดปุ่ม §b🔌 ทดสอบ §7เพื่อเทสต์คำว่า §f\"Iron Sword\" §7ได้ทันทีแม้ยังอยู่หน้า Main Menu!",
                    "",
                    "§b• โทนคำแปลของ AI (4 สไตล์):",
                    "  §7• §aสมดุล (balanced) §7: แปลเข้าใจง่าย เป็นธรรมชาติ เหมาะกับทุกม็อด",
                    "  §7• §dRPG (rpg) §7: ใช้สำนวนแฟนตาซี เหมาะกับ Modpack ผจญภัย เวทมนตร์ เควสต์",
                    "  §7• §bTech (tech) §7: กระชับแนววิศวกรรม คงตัวย่อ ME, AE, RF, FE, EU ไว้ให้ชัดเจน",
                    "  §7• §e2 ภาษา (bilingual) §7: ต่อท้ายคำศัพท์อังกฤษในวงเล็บสำหรับชื่อไอเทม เช่น §fแท่งเหล็ก (Iron Ingot)",
                    "",
                    "§b• การปรับแต่ง Batch & Timeout ในแท็บ AI:",
                    "  §7• §fBatch Local §7แนะนำ §e5-8 §7(ประหยัดเวลาการ์ดจอ), §fBatch Cloud §7แนะนำ §e15-30",
                    "  §7• ตั้ง §fLocal AI Key §7(กรณีมีรหัสผ่าน Proxy) และ §fTimeout Cloud / Local (วิ) §7ได้จากหน้า Config โดยตรง"
            },

            // 4. คลัง&ศัพท์
            {
                    "§6§lคลังคำแปล (Browser), แทนที่ทั้งแคช, Glossary และแชร์ไฟล์",
                    "",
                    "§b1. คลังคำแปล & ค้นหา/แทนที่ทั้งแคช (§e/at browser §bหรือ §e/at search§b):",
                    "  §7• ค้นหาด้วยคำภาษาอังกฤษ, คำแปลไทย, หรือ Language Key พร้อมตัวกรองแหล่งที่มา (§dแก้เอง / §aAI / §7Google)",
                    "  §7• คลิกเลือกรายการเพื่อแก้ไขรายบรรทัด (จะบันทึกเป็น §dแก้เอง §7ทันที) หรือกดลบคำแปลนั้น",
                    "  §7• §eโหมดแทนที่ทั้งแคช (🔁)§7: เปลี่ยนคำแปลที่ใช้ผิดซ้ำๆ ทั้งแคชในครั้งเดียว!",
                    "    §7เลือกว่าจะ §fรวมคำที่แก้เอง §7ด้วยไหม และจะ §fล็อกเป็นแก้เอง §7หรือไม่ (ต้องกดยืนยัน 2 ครั้งเพื่อความปลอดภัย)",
                    "",
                    "§b2. พจนานุกรมคำศัพท์เฉพาะ (§e/at glossary§b):",
                    "  §7• บันทึกลง §fdictionary.json §7เพื่อให้ AI ใช้ศัพท์ตรงตามที่คุณต้องการ และล็อกคำไม่ให้ Google แปลเพี้ยน",
                    "  §7• โหมด §e✨ แนะนำจากที่แก้§7: ระบบจะช่วยดึงคำศัพท์สั้นๆ จากที่ผู้เล่นเคยแก้ไว้ใน overrides มาให้กดเพิ่มลงพจนานุกรมได้ในคลิกเดียว",
                    "",
                    "§b3. การส่งออก & นำเข้าแชร์กับเพื่อน:",
                    "  §7• §e/at export pack §7: สร้าง Resource Pack (.zip) ไปไว้ในโฟลเดอร์ §fresourcepacks/",
                    "  §7• §e/at export quests §7: สร้างไฟล์ FTB Quests (.snbt) ฉบับแปลลงใน §fconfig/anonymoustranslator/exported_ftbquests/",
                    "  §7• §e/at export bundle §7: รวม Resource Pack + แคช + คำแก้เอง + Glossary + เควสต์ เป็นไฟล์ §f.zip เดียว",
                    "  §7• §e/at import [merge|overwrite] §7: นำไฟล์ .json หรือ Bundle .zip มาวางใน §fconfig/anonymoustranslator/import/ §7แล้วรันคำสั่ง"
            },

            // 5. แปลล่วงหน้า
            {
                    "§6§lการแปลล่วงหน้า (Prefetch), อัปเกรด AI และซ่อมแซมแคช",
                    "",
                    "§b• คำสั่งแปลล่วงหน้า (§e/at prefetch ...§b) — ทำงานเบื้องหลังเล่นต่อได้เลย:",
                    "  §7• §f/at prefetch all §7: สแกนและแปลทั้งหมด (Lang + Quests + Books + Advancements)",
                    "  §7• §f/at prefetch items §7: แปลเฉพาะชื่อไอเทมและบล็อกก่อน (แนะนำสำหรับเปิดค้นหา JEI/Creative เร็วๆ)",
                    "  §7• §f/at prefetch lang §7/ §fquests §7/ §fbooks §7/ §fadvancements §7: เลือกแปลเฉพาะหมวดที่ต้องการ",
                    "  §7• §f/at prefetch mod <modid> [หมวด] §7: แปลเฉพาะม็อดที่เลือก (กด Tab ดูชื่อม็อดได้)",
                    "  §7• §f/at prefetch missing §7: ล้างประวัติรายการที่เคยพลาดชั่วคราวแล้วลองเก็บตกใหม่อีกครั้ง",
                    "  §7• §f/at prefetch ai [หมวด] §7: บังคับใช้เฉพาะ AI (ไม่ตกไป Google) เพื่อคุณภาพสูงสุด",
                    "  §7• §f/at prefetch estimate [หมวด|mod <id>] §7: นับจำนวนข้อความและประเมินเวลาก่อนเริ่มแปลจริง",
                    "  §7• §f/at prefetch cancel §7: หยุดกลางคันได้ทุกเมื่อ (สิ่งที่แปลไปแล้วจะถูกบันทึกเก็บไว้ไม่หาย)",
                    "",
                    "§b• อัปเกรดคำแปลเก่าจาก Google ด้วย AI (§e/at upgrade§b):",
                    "  §7• ไล่แปลเฉพาะรายการที่เคยแปลผ่าน Google ให้เป็น §a[AI] §7โดย §dไม่แตะต้องคำที่คุณแก้เองใน overrides",
                    "  §7• หยุดกลางคันได้ด้วย §c/at upgrade cancel",
                    "",
                    "§b• ซ่อมแซมแคช (§e/at repair§b):",
                    "  §7• ล้างแคชที่โทเคนเสีย, มีภาษาแปลกปลอมปน, รหัส HTML entities หรือข้อความซ้ำต้นฉบับ โดยคง overrides ที่ถูกต้องไว้ครบ"
            },

            // 6. จัดวาง GUI
            {
                    "§6§lระบบกำหนดขนาดและตำแหน่ง GUI / HUD บนหน้าจอได้เอง",
                    "",
                    "§b1. ตัวจัดวาง HUD แบบลากวาง (§e/at hud §bหรือปุ่ม §b🎨 HUD §bในหน้า Config):",
                    "  §7• ครอบคลุมทั้ง §bStatus HUD §7(แถบคิว/Progress Bar) และ §6Inspector HUD",
                    "  §7• §eคลิกซ้ายลากกล่อง §7ย้ายไปตรงไหนของหน้าจอก็ได้ — ระบบจะ §aSnap หามุมยึดที่ใกล้ที่สุด (6 มุม) §7อัตโนมัติ",
                    "    §7(ทำให้เวลาปรับขนาดจอเกมหรือ GUI Scale กล่องจะยังเกาะขอบเดิม ไม่หลุดหายนอกจอ)",
                    "  §7• §eหมุน Scroll Wheel บนกล่อง §7หรือกดปุ่ม §a+ §7/ §c- §7เพื่อย่อ-ขยายขนาด (Scale 0.50x – 1.80x)",
                    "  §7• ใช้ §fปุ่มลูกศร ↑↓←→ §7เพื่อขยับละเอียดทีละ 1 px (กด §fShift + ลูกศร §7ขยับทีละ 5 px)",
                    "  §7• ปุ่มเสริม: เปิด/ปิด §fGrid §7ช่วยเล็ง, สลับดู §fตัวอย่างเต็ม/ย่อ§7, ปุ่ม §fหลบยา ON/OFF§7, และ §f⇅ §7ย้ายแผงเครื่องมือบน/ล่าง",
                    "",
                    "§b2. หน้าต่างเมนูของม็อดที่ย้ายตำแหน่ง & ยืดหดขนาดได้:",
                    "  §7• ใช้ได้กับทั้ง 5 หน้าต่าง: §fConfig, Guide, Browser, Glossary, Live Editor",
                    "  §7• §eลากแถบด้านบนสุด (Title Bar) §7เพื่อย้ายหน้าต่างไปด้านข้าง (เช่น ลาก Live Editor หลบไอเทมที่ชี้อยู่)",
                    "  §7• §eลากมุมขวาล่าง (◢) หรือขอบขวา/ล่าง §7เพื่อขยายกว้าง-สูงได้อิสระ — รายการคำแปลจะแสดงยาวขึ้นตามความกว้างจริง!",
                    "  §7• §eคลิกซ้ายลาก Scrollbar หรือพื้นที่เนื้อหา §7เพื่อเลื่อนอ่านขึ้น-ลงได้นอกเหนือจากลูกกลิ้งเมาส์",
                    "  §7• ปุ่มมุมขวาบน: §b[⤢] §7สลับขนาดไว (ปกติ/กว้าง/เต็มจอ/เล็ก), §e[⌖] §7รีเซ็ตกลับกึ่งกลาง, §c[✕] §7ปิด",
                    "",
                    "§b3. ปรับความกว้าง Tooltip:",
                    "  §7• แก้ค่า §fความกว้าง Tooltip (120–420 px) §7ใน §e/at config -> ทั่วไป §7เพื่อให้กล่องคำอธิบายไอเทมพอดีกับจอคุณ"
            },

            // 7. Server
            {
                    "§6§lการใช้งานบน Multiplayer, Public Server และการกรองม็อด",
                    "",
                    "§b1. ระบบความปลอดภัยบน Public Server:",
                    "  §7• ป้องกันชื่อผู้เล่นที่ออนไลน์อยู่ทุกคนไม่ให้โดนแปลมั่ว (รวมถึงคำสั่ง /..., ลิงก์ Discord, IP เซิร์ฟเวอร์)",
                    "  §7• §aโหมดกันสแปมเซิร์ฟ (serverSafeMode)§7: จำกัดอัตราการส่งแปลอัตโนมัติบนเซิร์ฟ เพื่อกันไม่ให้ข้อความเด้งรัวๆ มาเผาโควต้าหรือโดนแบน IP",
                    "",
                    "§b2. โหมดแช็ตบน Multiplayer (§e/at chatmode <auto|ondemand|off>§b):",
                    "  §7• §bondemand (แนะนำ)§7: แสดงแช็ตต้นฉบับพร้อมแปะปุ่ม §8[§bแปล§8] §7ท้ายข้อความ — คลิกเฉพาะอันที่อยากอ่าน!",
                    "  §7• §aauto§7: แปลแช็ตที่เข้ามาให้อัตโนมัติทันที",
                    "  §7• §coff§7: ปิดการแปลแช็ต",
                    "",
                    "§b3. แปลข้อความก่อนส่งให้ผู้เล่นต่างชาติ:",
                    "  §7• ในช่องพิมพ์แช็ต กดปุ่ม §b🌐 แปล->EN §7เพื่อแปลข้อความภาษาไทยในช่องเป็นอังกฤษให้ตรวจทานก่อนกด Enter ส่ง",
                    "  §7• หรือพิมพ์รหัสภาษานำหน้า เช่น §e@en สวัสดี§7, §e@ja ขอบคุณ§7, §e@ko ยินดีด้วย§7, §e@zh-tw ... §7แล้วกด Enter/ปุ่ม",
                    "",
                    "§b4. คุม HUD แยกส่วน, Inspector และ Blacklist:",
                    "  §7• เปิด/ปิดแยกได้อิสระในแท็บ §f🛡 กรอง & เซิร์ฟ§7: Scoreboard, TabList, BossBar, ActionBar, ป้าย Sign, ชื่อไอเทมตั้งเอง",
                    "  §7• ใช้ §e/at inspect §7ส่องชื่อ Mod ID, Key และชื่อหน้าจอ GUI เพื่อเพิ่มลง Blacklist ด้วย §e/at ignore <mod|screen> <ชื่อ>"
            },

            // 8. คำสั่ง&FAQ
            {
                    "§6§lตารางคำสั่งทั้งหมด & แก้ปัญหาเบื้องต้น (FAQ)",
                    "§7(คำสั่งหลัก §f/anonymoustranslator §7สามารถย่อเป็น §e/at §7หรือ §e/AT §7ได้ทั้งหมด)",
                    "",
                    "§b• สรุปคำสั่งด่วน:",
                    "  §e/at stats §7| §e/at guide §7| §e/at config §7| §e/at hud §7| §e/at browser §7| §e/at glossary",
                    "  §e/at inspect §7| §e/at pause §7| §e/at edit §7| §e/at test §7| §e/at sync §7| §e/at repair §7| §e/at save",
                    "  §e/at chatmode <auto|ondemand|off> §7| §e/at ignore/unignore <mod|screen> <ชื่อ>",
                    "  §e/at prefetch [all|lang|items|quests|books|advancements|missing|ai|estimate|mod <id>|cancel]",
                    "  §e/at upgrade [cancel] §7| §e/at export [pack|quests|bundle] §7| §e/at import [merge|overwrite]",
                    "  §e/at clear §7(ต้องยืนยันเพื่อลบแคชอัตโนมัติ — ไม่ลบคำแก้เองใน overrides)",
                    "",
                    "§b• คำถามที่พบบ่อย (FAQ):",
                    "  §eQ: เข้าเกมแล้วยังเป็นภาษาอังกฤษ ไม่ยอมแปล?",
                    "  §7A: เช็กว่าตั้งภาษาเกมเป็นไทย หรือใส่ §ftargetLanguage = th_th §7ใน §e/at config §7แล้วกดบันทึก",
                    "  §eQ: มีม็อดคอมพิวเตอร์/แผนที่ที่ไม่อยากให้แปลทำยังไง?",
                    "  §7A: เปิด §e/at inspect §7เพื่อดูชื่อ Mod ID หรือชื่อ Screen แล้วใช้คำสั่ง §e/at ignore §7หรือใส่ในแท็บที่ 3",
                    "  §eQ: แถบสถานะมุมจอบอก Google พักรอโควต้า 429?",
                    "  §7A: เกิดจากแปลถี่เกินไป (เช่น เปิดเซิร์ฟใหญ่) แนะนำใช้ Local AI ฟรี (Ollama) หรือใส่ Gemini/Groq Key ในแท็บ AI",
                    "  §eQ: คำแปลเก่าจาก Google อ่านไม่ค่อยรู้เรื่อง อยากแก้จำนวนมาก?",
                    "  §7A: ใช้ §e/at upgrade §7ให้ AI แปลทับเฉพาะของ Google หรือใช้โหมดแทนที่คำทั้งแคชใน §e/at browser"
            }
    };

    public AnonymousTranslatorGuideScreen(Screen parent) {
        super(Component.literal("AnonymousTranslator Guide"));
        this.parent = parent;
    }

    private int boxX() { return this.window.x() + 8; }
    private int boxY() { return this.window.y() + 56; }
    private int boxW() { return Math.max(120, this.window.width() - 16); }
    private int boxH() { return Math.max(44, this.window.height() - 85); }
    private int barTrackX() { return boxX() + boxW() - 7; }
    private int barTrackY() { return boxY() + 4; }
    private int barTrackW() { return 5; }
    private int barTrackH() { return Math.max(16, boxH() - 8); }

    @Override
    protected void init() {
        this.setFocused(null);
        this.window.resolveBounds(this.width, this.height);

        int winX = this.window.x();
        int winY = this.window.y();
        int winW = this.window.width();
        int winH = this.window.height();

        int innerX = winX + 8;
        int innerW = Math.max(200, winW - 16);
        int tabGap = 3;
        int tabW = (innerW - tabGap * 3) / 4;

        for (int i = 0; i < TAB_TITLES.length; i++) {
            int idx = i;
            int row = i / 4;
            int col = i % 4;
            int bx = innerX + col * (tabW + tabGap);
            int bw = (col == 3) ? (innerW - col * (tabW + tabGap)) : tabW;
            int by = winY + 21 + row * 17;

            String label = (page == idx) ? "§e§l" + TAB_TITLES[i] : "§7" + TAB_TITLES[i];
            Button btn = Button.builder(Component.literal(label), b -> switchPage(idx))
                    .bounds(bx, by, bw, 15).build();
            btn.active = (page != idx);
            this.addRenderableWidget(btn);
        }

        int footerY = winY + winH - 25;
        int fGap = 6;
        int navW = Math.min(92, (innerW - fGap * 2) / 3);
        int closeW = innerW - navW * 2 - fGap * 2;

        Button prev = this.addRenderableWidget(Button.builder(Component.literal("◀ ก่อนหน้า"), b -> switchPage(page - 1))
                .bounds(innerX, footerY, navW, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("§c✖ ปิดคู่มือ"), b -> onClose())
                .bounds(innerX + navW + fGap, footerY, closeW, 18).build());
        Button next = this.addRenderableWidget(Button.builder(Component.literal("ถัดไป ▶"), b -> switchPage(page + 1))
                .bounds(innerX + navW + fGap + closeW + fGap, footerY, navW, 18).build());

        prev.active = page > 0;
        next.active = page < PAGES.length - 1;
    }

    private void switchPage(int nextPage) {
        this.page = Math.max(0, Math.min(nextPage, PAGES.length - 1));
        this.scrollOffset = 0;
        this.maxScroll = 0;
        this.scrollbar.dragging = false;
        this.contentDragging = false;
        this.clearWidgets();
        this.setFocused(null);
        this.init();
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
        this.clearWidgets();
        this.setFocused(null);
        this.init();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.window.mouseClicked(mouseX, mouseY, button, this::relayoutWindow, this::onClose)) {
            return true;
        }
        int barScroll = this.scrollbar.handleMouseClicked(
                mouseX, mouseY, button,
                barTrackX(), barTrackY(), barTrackW(), barTrackH(),
                this.scrollOffset, this.maxScroll, this.lastTotalH, this.lastViewH
        );
        if (barScroll >= 0) {
            this.scrollOffset = barScroll;
            return true;
        }
        if (button == 0 && this.maxScroll > 0
                && mouseX >= boxX() && mouseX < boxX() + boxW()
                && mouseY >= boxY() && mouseY < boxY() + boxH()) {
            this.contentDragging = true;
            this.contentDragStartY = (int) Math.round(mouseY);
            this.contentDragStartScroll = this.scrollOffset;
            this.setFocused(null);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.window.mouseDragged(mouseX, mouseY, button, this::shiftAllWidgets, this::relayoutWindow)) {
            return true;
        }
        int barScroll = this.scrollbar.handleMouseDragged(
                mouseY, button,
                barTrackY(), barTrackH(),
                this.maxScroll, this.lastTotalH, this.lastViewH
        );
        if (barScroll >= 0) {
            this.scrollOffset = barScroll;
            return true;
        }
        if (button == 0 && this.contentDragging && this.maxScroll > 0) {
            int dy = (int) Math.round(mouseY) - this.contentDragStartY;
            this.scrollOffset = Math.max(0, Math.min(this.maxScroll, this.contentDragStartScroll - dy));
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
            this.scrollOffset = Math.max(0, Math.min(this.maxScroll, this.scrollOffset - (int) Math.round(delta * 16.0)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.maxScroll > 0) {
            if (keyCode == 264) {
                this.scrollOffset = Math.min(this.maxScroll, this.scrollOffset + 16);
                return true;
            }
            if (keyCode == 265) {
                this.scrollOffset = Math.max(0, this.scrollOffset - 16);
                return true;
            }
            if (keyCode == 267) {
                this.scrollOffset = Math.min(this.maxScroll, this.scrollOffset + 64);
                return true;
            }
            if (keyCode == 266) {
                this.scrollOffset = Math.max(0, this.scrollOffset - 64);
                return true;
            }
        }
        if (keyCode == 263 && this.page > 0) {
            switchPage(this.page - 1);
            return true;
        }
        if (keyCode == 262 && this.page < PAGES.length - 1) {
            switchPage(this.page + 1);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fillGradient(0, 0, this.width, this.height, -1072689136, -804253680);

        this.window.renderWindowChrome(
                graphics, this.font,
                "§6§l📖 [AnonymousTranslator] คู่มือการใช้งาน (" + (page + 1) + "/" + PAGES.length + ")",
                mouseX, mouseY, 0xAA38BDF8
        );

        int boxX = boxX();
        int boxY = boxY();
        int boxW = boxW();
        int boxH = boxH();

        graphics.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0x9910141E);
        graphics.renderOutline(boxX, boxY, boxW, boxH, 0xAA38BDF8);

        TranslationManager.pushSkipLiterals();
        try {
            int textX = boxX + 7;
            int maxLineW = Math.max(60, boxW - 22);

            List<FormattedCharSequence> linesToDraw = new ArrayList<>();
            int totalH = 0;
            for (String rawLine : PAGES[page]) {
                if (rawLine.isEmpty()) {
                    linesToDraw.add(FormattedCharSequence.EMPTY);
                    totalH += 6;
                } else {
                    List<FormattedCharSequence> split = this.font.split(Component.literal(rawLine), maxLineW);
                    linesToDraw.addAll(split);
                    totalH += split.size() * 11;
                }
            }

            int viewH = Math.max(16, boxH - 12);
            this.lastTotalH = Math.max(1, totalH);
            this.lastViewH = viewH;
            this.maxScroll = Math.max(0, totalH - viewH);
            if (this.scrollOffset > this.maxScroll) {
                this.scrollOffset = this.maxScroll;
            }

            graphics.enableScissor(boxX + 3, boxY + 3, boxX + boxW - 10, boxY + boxH - 3);
            int textY = boxY + 6 - this.scrollOffset;
            for (FormattedCharSequence line : linesToDraw) {
                if (textY >= boxY - 12 && textY <= boxY + boxH) {
                    if (line != FormattedCharSequence.EMPTY) {
                        graphics.drawString(this.font, line, textX, textY, 0xFFFFFF, true);
                    }
                }
                textY += (line == FormattedCharSequence.EMPTY) ? 6 : 11;
            }
            graphics.disableScissor();

            this.scrollbar.render(
                    graphics,
                    barTrackX(), barTrackY(), barTrackW(), barTrackH(),
                    this.scrollOffset, this.maxScroll, this.lastTotalH, this.lastViewH,
                    mouseX, mouseY, 0xCC38BDF8
            );
        } finally {
            TranslationManager.popSkipLiterals();
        }

        super.render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}