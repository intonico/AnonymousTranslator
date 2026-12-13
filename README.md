# AnonymousTranslator

**AnonymousTranslator** is a client-side real-time translation and localization suite for **Minecraft Forge 1.20.1**, designed specifically for large modded modpacks.

It translates mod language keys, dynamic tooltips, UI labels, quests, guidebooks, advancements, and multiplayer chat on the fly—while protecting formatting codes, numbers, Roman numerals, technical units, custom icon fonts, and online player names.

> **Credits:** Inspired by *TranslateCraft* by DarkTea; independently rewritten, redesigned, and expanded under the **MIT License** by **intonico**.

---

## ✨ Key Features

### 🌐 Multi-Layer Real-Time Translation
- **Lang Keys & Missing Keys:** Translates mod language entries (`en_us.json`) and automatically humanizes missing/unregistered lang keys.
- **Dynamic Tooltips & UI Labels:** Merges fragmented multi-line tooltip sentences into natural paragraphs before translating, then wraps them cleanly to configurable widths.
- **Offline Instant Rules (`0 ms`):** Built-in rule translator for common Minecraft & modded materials, ores, tools, armor, mobs, wood/stone building blocks, item stats, and UI labels.
- **Thai Typography Support:** Built-in `BreakIterator` Thai word-wrapping that protects atomic mod terms, units (`FE/t`, `mB/t`), color codes (`§`), and punctuation (`ๆ`, `ฯ`), plus a Thai post-processor to fix spacing and detect AI hallucinations.
- **Token & Icon Protection:** Preserves `{{N}}` numbers, `{{R}}` Roman numerals, `%s`/`%d` format specifiers, `$(...)` Patchouli macros, PUA icon glyphs, and custom icon fonts.

### 🤖 Smart AI Cascade & Local AI
Automatic fallback chain with per-provider cooldown protection:
- **Local AI (Free / Offline):** Ollama, LM Studio, or any OpenAI-compatible local endpoint with one-click presets and automatic model discovery.
- **Cloud LLMs:** Google Gemini (default `gemini-3.5-flash-lite` with low-latency thinking optimization), OpenAI, Groq, OpenRouter, or custom OpenAI-compatible APIs.
- **DeepL & Google Translate:** Supports DeepL (Free `:fx` & Pro) and multi-endpoint Google Translate fallback.
- **Context & Glossary Aware:** Sends item/block/tag context (`metal ingot`, `weapon`, `leash`, `quest`, etc.) and relevant glossary terms from `dictionary.json` to LLMs.
- **4 Translation Tones:** `Balanced`, `RPG`, `Tech`, and `Bilingual` (e.g. `แท่งเหล็ก (Iron Ingot)`).

### 🛠 Interactive In-Game Tools
- **Live Translation Editor (`Alt + T`):** Hover any item, inventory slot, or UI tooltip and press `Alt + T` to edit translations live (saved permanently to `overrides_<lang>.json`), add AI hints, compare with Google, copy original text, or add terms directly to the glossary.
- **Peek Original (`Hold Left Alt`):** Temporarily view original English text anywhere without changing settings.
- **Cache Browser (`/at browser`):** Search EN/TH/Keys, filter by source tier (`Manual`, `AI`, `Google`), edit entries, or run **Batch Find & Replace** across the entire cache.
- **Glossary Manager (`/at glossary`):** Manage custom EN → target-language terminology in `dictionary.json`, with auto-suggested terms mined from your manual edits.
- **Draggable & Resizable Mod Windows:** Drag title bars to move, resize corners/edges, use mouse wheel or **left-click drag scrollbars / content**, and reset defaults anytime in `/at config`.
- **Visual HUD Layout Editor (`/at hud`):** Drag-and-drop Status HUD and Inspector HUD with 6-anchor snapping, scaling (`0.50x` – `1.80x`), and automatic potion-effect icon avoidance.

### 🔍 Bilingual Search & Mod Compatibility
- **Bilingual Search:** Search items by **either your language or English** simultaneously across:
    - **Vanilla Creative Search**
    - **JEI** (*Just Enough Items*)
    - **EMI**
    - **REI** (*Roughly Enough Items*)
    - **Applied Energistics 2** (`ME Terminal`) & **Refined Storage** (`Grid`)
- **Quests & Guidebooks:** FTB Quests (`.snbt` & synced client quests), Heracles (prefetch), Patchouli, GuideME / AE2 Guide, Mantle books, Modonomicon, and Citadel books.
- **HUD & UI Mods:** Jade, WTHIT, The One Probe, Create (Ponder & Goggles), FancyMenu, Apotheosis (`AttributesGui`), and LDLib.

### 🛡 Multiplayer & Public Server Safety
- **Online Player Protection:** Automatically protects online player usernames, `/commands`, Discord links, and server IPs from being translated.
- **Rate-Limit Safe Mode:** Limits raw literal enqueues per window on public servers (`serverSafeMode`).
- **On-Demand Chat Translation (`ondemand`):** Appends a clickable `[แปล]` button to incoming foreign chat messages instead of auto-translating all chat spam.
- **Outgoing Chat Translation:** Translate messages before sending in chat via the **`🌐 แปล->EN`** button (Shift+click to cycle `EN`/`JA`/`KO`/`ZH`) or prefixing `@en`, `@ja`, `@ko`, `@zh-cn`, `@zh-tw`.
- **Granular HUD Toggles & Inspector:** Independently toggle Scoreboard, TabList, BossBar, ActionBar, Signs, and Custom Item Names, and use `/at inspect` to identify Mod IDs, cache tiers, and exact screen class names for blacklisting.

---

## 📦 Installation

1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.x+** (Java 17).
2. Download the latest `anonymoustranslator-<version>.jar` from [Releases](../../releases).
3. Place the `.jar` into your `.minecraft/mods/` folder *(Client-side only — no server installation required)*.
4. Launch the game and either:
    - Set **Options → Language** to your target language (e.g., Thai `th_th`), **or**
    - Keep the game menu in English and run `/at config` → set **Target Language** (`targetLanguage`) to `th_th`.

---

## ⌨️ Default Keybinds
*(Configurable under **Options → Controls → Key Binds → AnonymousTranslator**)*

| Keybind | Action |
| :--- | :--- |
| **Hold `Left Alt`** | Temporarily peek original English text |
| **`Alt + T`** *(in GUI)* | Open Live Translation Editor on hovered item/tooltip |
| *(Unbound)* | Toggle Translation ON/OFF |
| *(Unbound)* | Open Visual HUD Layout Editor |

---

## 💬 Commands
*(Root command `/anonymoustranslator` can be shortened to `/at` or `/AT`)*

| Command | Description |
| :--- | :--- |
| `/at stats` | Open dashboard with cache tier stats and clickable quick actions |
| `/at guide` | Open the 8-page interactive in-game user guide |
| `/at config` | Open the configuration screen (General, AI, Filter & Server tabs) |
| `/at hud` | Open the drag-and-drop HUD Layout Editor |
| `/at browser` | Open the Cache Browser & Batch Find/Replace tool (`Ctrl+F`, `↑/↓`, `Ctrl+S`) |
| `/at glossary` | Open the Custom Glossary Manager (`dictionary.json`) |
| `/at inspect` | Toggle Inspector overlay (shows Mod ID, Key, Tier, and Screen class name) |
| `/at pause` | Pause/resume new background translations (cached entries remain active) |
| `/at edit` | Open Live Editor on the last hovered item or tooltip |
| `/at chatmode <auto\|ondemand\|off>` | Set multiplayer incoming chat translation mode |
| `/at ignore <mod\|screen> <name>` | Blacklist a mod ID or screen class (supports exact names & `*` wildcards) |
| `/at unignore <mod\|screen> <name>` | Remove a mod ID or screen class from the blacklist |
| `/at test` | Reload `ai_config.json` and test all configured AI providers + Google fallback |
| `/at sync` | Force refresh bilingual search indexes (Creative / JEI / EMI / REI) |
| `/at prefetch [scope]` | Translate in background (`all`, `lang`, `items`, `quests`, `books`, `advancements`, `missing`, `ai`, `estimate`, `mod <id>`, `cancel`) |
| `/at upgrade [cancel]` | Upgrade older Google-translated cache entries using AI (preserves manual overrides) |
| `/at export [pack\|quests\|bundle]` | Export translated Resource Pack (`.zip`), FTB Quests (`.snbt`), or full shareable Bundle (`.zip`) |
| `/at import [merge\|overwrite]` | Import `.json` or Bundle `.zip` files from `config/anonymoustranslator/import/` |
| `/at repair` | Clean corrupted markers/entities and revalidate tokens across the cache |
| `/at save` | Flush cache and metadata to disk immediately |
| `/at clear` | Clear automatic cache (requires confirmation; preserves `overrides`) |

---

## 📁 Configuration & Data Files
All mod data is stored under `config/anonymoustranslator/`:
- `config.json` — General, tooltip width, HUD, performance, filter, and multiplayer settings.
- `ai_config.json` — AI provider keys, models, endpoints, timeouts, batch sizes, and tone settings.
- `ui_layout.json` — Saved window positions/sizes and Inspector HUD layout.
- `dictionary.json` — Custom glossary terminology (`EN -> Target`).
- `cache_<lang>.json` — Automatic translation cache.
- `overrides_<lang>.json` — Player-edited translations (protected from overwrites and `/at clear`).
- `sources_<lang>.json` — Translation origin metadata (`manual` / `ai` / `google`).
- `import/` — Drop `.json` or Bundle `.zip` files here for `/at import`.

---

## 🔨 Building & Testing from Source

Requires **JDK 17**.

```bash
# Run unit tests (Masking, PlaceholderGuard, Rules, ThaiPostProcessor, AI JSON parser)
./gradlew test

# Build the mod JAR (output in build/libs/)
./gradlew build