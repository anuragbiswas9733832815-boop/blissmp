# BlissMP — Skript → Native Java Plugin Conversion Tracking

Project: `anuragbiswas9733832815-boop/blissmp`
Conversion target: Paper API 1.21.11 (Java 21), Gradle build, single native plugin JAR.
Original `.sk` files are **never modified or deleted** — they remain in the repository as reference.

## Audit summary (before conversion)

| Metric | Count |
|---|---|
| `.sk` files discovered | 47 |
| Total Skript lines | 45,739 |
| Commands (`command /x:`) | 90 |
| Tab-completion events | 33 |
| Function definitions | ~340 |
| Event handlers (`on ...`) | ~700+ registrations |
| Unique variable names | 2,260 |
| Distinct event types | ~110 |

### External dependencies found in Skript sources

| Dependency | Used by | Strategy |
|---|---|---|
| Skript | all files | fully replaced by native Java |
| skript-reflect (`.method()`, `import` of Java classes) | `Dev/blissdev.sk`, `Gems/astra.sk` | native Java calls |
| Citizens (NPC API) | `Gems/astra.sk`, `Gems/NemAstra.sk` | optional soft-dependency, native Citizens API calls, graceful degradation |
| VexBot (console command `vexbot spawn ...`) | `Dev/boss.sk`, `Dev/blisswave.sk`, `Dev/mugm.sk` | executed as console commands; integration optional |
| PlayerKits 2 (console command `playerkits give ...`) | `Dev/boss.sk`, `Dev/mugm.sk` | executed as console commands; integration optional |
| PlaceholderAPI | not found in `.sk` sources | none required |
| Vault / economy | not found in `.sk` sources | none required |

### Cross-file shared state (audit)

- `options.sk` sets `{-...}` option variables read by nearly every file (mace crafting, villager protection, vows, energy options, webhook, MOTD).
- `Main system/functions.sk` defines shared utility functions (`on skript start` initialisers) used across gems/events.
- `{BlissMotd}` and server-list-ping MOTD live in `options.sk`.
- Player profile variables (energy, gems, cooldowns) keyed by UUID across `Main system/bliss.sk`, gems and events files.

## Conversion status legend

- ✅ converted — fully implemented in Java
- 🔄 in progress
- ⬜ not started

## File-by-file tracking

| # | Original `.sk` file | Status | Java target | Notes |
|---|---|---|---|---|
| 1 | `options.sk` | ✅ | `features/OptionsFeature.java` | global options, MOTD, mace/villager rules — compiled |
| 2 | `Main system/functions.sk` | ✅ | `utils/Bliss.java` + `features/FunctionsFeature.java` + `hooks/{ConfigTuning,ActionBars}.java` | shared functions + `on skript start` initialisers — compiled |
| 3 | `Main system/bliss.sk` | ✅ | `features/{BlissCoreFeature,BlissCommands,BlissGemOps,BlissOrbSystem,BlissPedestalData}.java` | core gem system, orb/flight pipeline, all commands, guards, join/loop handlers — compiled |
| 4 | `Main system/items.sk` | ✅ | `features/ItemsFeature.java` | 195 on-load item templates (generated verbatim) + trade-gem builder + /givemythicstest — compiled |
| 5 | `Main system/Recipes.sk` | ✅ | `features/RecipesFeature.java` | shaped recipes + `/recipe` toggle — compiled |
| 6 | `Main system/actionbars.sk` | ✅ | `features/ActionBarsFeature.java` | gem HUD pipeline + 4t/40t per-player loops — compiled |
| 7 | `Main system/embed.sk` | ✅ | `features/EmbedFeature.java` + `integrations/DiscordWebhook.java` | native async Discord webhooks — compiled |
| 8 | `Main system/energy-bottle.sk` | ✅ | `features/EnergyBottleFeature.java` | PDC expiry, scan queue, minute timer — compiled |
| 9 | `Main system/nodupe.sk` | ✅ | `features/NoDupeFeature.java` | click/drop/pickup guards + noextraGems — compiled |
| 10 | `Main system/syntax.sk` | ✅ | `utils/GemSyntax.java` | custom condition/effect mapping — compiled |
| 11 | `Gems/astra.sk` | ✅ | `features/gems/astra/{AstraFeature,AstraDaggerSystem}.java` | Citizens + SkinsRestorer NPC cache, reflective NMS per-viewer purple glow + 20s astral tagging, Phantom Daggers, Spook, Astral Void, Astral Projection, Dimensional Drift, Unbounded, Phasing, Soul Orb harvest/summon, `-Disabled` timer, `/daggercooldown` — compiled |
| 12 | `Gems/NemAstra.sk` | ✅ | `features/gems/NemAstraFeature.java` | daggers/drift/unbounded/projection/void/captureplace + phasing — compiled (Citizens via reflection; dagger subsystem shared with astra.sk) |
| 13 | `Gems/fire.sk` | ✅ | `features/gems/FireGemFeature.java` | Crisp cooking and nether-zone, charging Fireball, Meteor Shower, Cozy Campfire |
| 14 | `Gems/flux.sk` | ✅ | `features/gems/flux/FluxFeature.java` | Watt Deposit GUI, charging/overcharging, 12-tier Energy Beam, Kinetic Burst/Overdrive, Ground, flow passives, 7 commands — compiled |
| 15 | `Gems/geminfo.sk` | ✅ | `features/gems/GemInfoFeature.java` | `/gemtutorial` main menu + 8 guide pages, menuGem dispatch, blanket click cancel — compiled |
| 16 | `Gems/gold.sk` | ✅ | `features/gems/GoldGemFeature.java` | harvest system, fragment passives/combat, stage GUI — compiled |
| 17 | `Gems/life.sk` | ✅ | `features/gems/LifeGemFeature.java` | Heart Drainer/Precinct/Lock, Life Circle, Vitality Vortex, layered max-health system |
| 18 | `Gems/puff.sk` | ✅ | `features/gems/PuffFeature.java` | dash + block wave, breezy bash, double jump — compiled |
| 19 | `Gems/speed.sk` | ✅ | `features/gems/speed/SpeedGemFeature.java` | thunder step |
| 20 | `Gems/strength.sk` | ✅ | `features/gems/StrengthFeature.java` | bounty hunter, frailer/nullify/chad, bloodthorns — compiled |
| 21 | `Gems/trading.sk` | ✅ | `features/gems/TradingFeature.java` | ultimate trading menu: gem grid + chance roll, energy trade button, trade/upgrader state cleanup — compiled |
| 22 | `Gems/wealth.sk` | ✅ | `features/gems/WealthGemFeature.java` | XP/ore doubling, Item Lock/Unfortunate/Rich Rush/Amplification powers, Pockets stash, WealthAmp enchant preservation |
| 23 | `Events and Lore/advancements.sk` | ✅ | `features/events/AdvancementsFeature.java` | Bliss tab via reflective UltimateAdvancementAPI bridge, progress effects, join/zip-away/dagger events — compiled |
| 24 | `Events and Lore/death_system.sk` | ✅ | `features/events/DeathSystemFeature.java` | killer/victim energy exchange, drop stripping + give-back, shattered check, skull/lightning flourish — compiled |
| 25 | `Events and Lore/dragon_games.sk` | ✅ | `features/events/DragonGamesFeature.java` | event start/end/revive, point shop, kill rewards, blood moon bars/zombies — compiled |
| 26 | `Events and Lore/energy_games.sk` | ✅ | `features/events/EnergyGamesFeature.java` | two-team event, energy set buffs, rule requests, glowing/silence/double — compiled |
| 27 | `Events and Lore/honoured_one.sk` | ✅ | `features/events/HonouredOneFeature.java` | `/Honoured-One` set/remove/check + 2h trial countdown action bar, tab completion — compiled |
| 28 | `Events and Lore/prog.sk` | ✅ | `features/events/ProgFeature.java` | progression, wither |
| 29 | `Events and Lore/progportal.sk` | ✅ | `features/events/ProgPortalFeature.java` | wand/scan/socket/light/unlight + enchobi template + glowing shulkers (GlowingEntitiesLib reflection) — compiled |
| 30 | `Events and Lore/revival.sk` | ✅ | `features/events/RevivalFeature.java` | pedestals |
| 31 | `Mythical/auratus.sk` | ✅ | `features/mythical/auratus/{AuratusFeature,AuratusState,AuratusShieldCross,AuratusChainEngine}.java` | 2-charge Primary & Double Chain (160/27b range, prog4 ItemDisplay links & prog5 `Particle.TRAIL` RGB 255,255,194), Multi-Pierce Entity Reel, Sky Cross & Block Self-Reel, Ground Slam + Leap Kinematics + 5.5b AoE remaining-budget true damage + 14t CMD 4 ring + 420 `DUST_PILLAR` + 112 `FIREWORK` blast + charge refund, Twin Shield & Parry (perfect-parry window, projectile reflection, melee knockback/effect-steal/Speed III/Weaving III/heal/armor shred, tracked WindCharge reverse-recoil), Sky Cross 3×3 barrier + 100t FX combo, Hang Sequence rising hook combo, Branched Chain pin, offhand sneak Haste II/+1 reach, shield-break cooldown extension, sneak reverse-KB, `/chain` — compiled |
| 32 | `Mythical/heretic.sk` | ✅ | `features/mythical/heretic/{HereticFeature,HereticBloodLink}.java` | 2-charge Blood Saw (4 bounces, spinning ItemDisplay, aura, 0.28s double-click charged Blood Saw), 300t Blood Fountain (core, 4-strand viewer-facing helix, 6-lobe shockwaves, inward flames, puddle, bleeding zone, arcing blood throws), Blood Crash/Blood Link (launch/glide/recovery, predictive hit sweep, droplet & BlockDisplay ground-crack shards, tether pull, damage/KB reflection, no-fall), offhand Enduring Strength/Bleeding/Ground Crit/Hardening passives — compiled |
| 33 | `Mythical/prismatic.sk` | ✅ | `features/mythical/PrismaticFeature.java` | mana + display ring, arc/long slash with carving, parry — compiled |
| 34 | `Mythical/Fire_BindingVow.sk` | ✅ | `features/mythical/FireBindingVowFeature.java` | VowGem fireball charge/launch/impact table + vowpurple show (rings, trails, totem trigger) — compiled |
| 35 | `Particles/beams.sk` | ✅ | `features/particles/BeamsFeature.java` | 66 Flux beam/wave/spiral/damage functions + 1-tick EnergyBeam100Wave slash animator — compiled |
| 36 | `Particles/domeparticles.sk` | ✅ | `features/particles/DomeParticlesFeature.java` | dome/sphere/ring dust helpers with per-player particlelvl — compiled |
| 37 | `Particles/line_particles.sk` | ✅ | `features/particles/LineParticlesFeature.java` | five gem line effects + particlelvl viewers, death/join flag cleanup — compiled |
| 38 | `Dev/Blissconfig.sk` | ✅ | `features/dev/BlissConfigFeature.java` | Admin control hub Chest GUIs (`/bmenu` tabs), native Paper 1.21.11 Dialog menus (per-gem/global/options/merged/vow/Prismatic Edge/Bliss Config hierarchy + custom click handlers), `/blissguide` (`/bguide`, `/adminguide`) 14-section Admin Guide — compiled |
| 39 | `Dev/blissdev.sk` | ✅ | `features/dev/{BlissDevFeature,HonoredControlRoom}.java` | Honored One system (title/team `BlissHO`/passenger nameplate/wing+halo+crown aura/lodestone compasses/transfer-on-death/`pEdgeAllowed`/`hoAbilityMult`), `bliss_controlroom` void world + 5 3D hologram stations (Enchants, Potions, Armor+Prismatic+Toggles+Dials, Border, Gem Abilities) + skybox CMD 731 + `controlroom.nbt` builder + kit/rule enforcement, `/blissdev` 48 subcommands + tab completion + Prophet Speech dialogue, `/holoss`, `/hofx`, `/assessment`/`/ho`, `/sethonored`, `/delhonored`, `/crspawn` — compiled |
| 40 | `Dev/blisswave.sk` | ✅ | `features/dev/BlissWaveFeature.java` | VexBot integration |
| 41 | `Dev/boss.sk` | ✅ | `features/dev/BossFeature.java` | 5 VexBot boss bots (Pika/Pinity/Puppy/Wyll/Nemvevo), spawn ceremony, melee chase AI, passives, 36 Heretic/Auratus/gem/Gold abilities, combat/lock/parry/prophecy listeners, `/bossbot` + 5 quick-spawn commands — compiled |
| 42 | `Dev/lost_souls.sk` | ✅ | `features/dev/LostSoulsFeature.java` | Story song sequence, soul carrier tracking, particle compass beacon with proximity hints |
| 43 | `Dev/menu.sk` | ✅ | `features/dev/MenuFeature.java` | `/menu`, `/Gems` gem GUI, LMB/RMB obtain handlers, SwitchTier — compiled |
| 44 | `Dev/mugm.sk` | ✅ | `features/dev/MugmBotFeature.java` | VexBot/PlayerKits |
| 45 | `Dev/sky.sk` | ✅ | `features/dev/SkyFeature.java` | skybox follower, `/sky` `/globe` `/blisspoint` `/emp` display commands — compiled |
| 46 | `Debug/mythics.sk` | ✅ | `features/debug/MythicsDebugFeature.java` | `/modeldata*` CMD gives, `/shade4` shader display summon, `/shadeoff` — compiled |
| 47 | `Debug/shader.sk` | ✅ | `features/debug/ShaderDebugFeature.java` | `/customtitle2`, `/customtitle3` overlay titles via console `title` command — compiled |
| 48 | `Debug/shake.sk` | ✅ | `features/debug/ShakeDebugFeature.java` | screen shake via reflected NMS position packet, `/screenshaketest` — compiled |

(47 `.sk` files; `options.sk` counted above as #1.)

## Migration / data-loss prevention

- All persistent Skript variables (`{name}` / `{namespace::key}`) are stored in a SQLite-backed
  key-value store (`storage/VariableDatabase`) with in-memory read cache and asynchronous
  write-behind. `{-temp}` variables remain session-only, exactly like Skript.
- `com.blissmp.storage.SkriptVariablesImporter` imports a classic Skript `variables.csv`
  export into the new store (run automatically if `plugins/Skript/variables.csv` is present,
  or manually with `/blissmp importvars`). Nothing is ever silently reset.

## Build status

- (updated at the end of conversion)

## Conversion report

- (see `CONVERSION_REPORT.md` at repository root)
