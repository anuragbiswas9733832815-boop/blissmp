package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Conversion of {@code Gems/geminfo.sk} — the {@code /gemtutorial} guide book:
 * a main gem list plus eight per-gem ability pages, and the click handlers
 * that navigate and protect them. Inventories use dedicated holders and
 * defer navigation until after the inventory event. {@code menuGem} remains
 * available to the separate admin menu, including its VowGem lore branch.
 */
public final class GemInfoFeature implements Feature {

    private static final String MAIN_TITLE = "<##FFD773>&lGem Tutorial";
    private static final String BACK_LORE = "&7return to gem list";

    private static final class TutorialMenu implements InventoryHolder {
        final boolean main;
        final Inventory inventory;
        final GoldMenuActionGate gate = new GoldMenuActionGate();
        TutorialMenu(boolean main, String title) {
            this.main = main;
            inventory = Bukkit.createInventory(this, main ? 36 : 45, Text.mm(title));
        }
        @Override public Inventory getInventory() { return inventory; }
    }

    /** One item placement inside a guide inventory. */
    private record Entry(int slot, Material material, String name, String... lore) {
    }

    private Listener listener;
    private BlissMP plugin;

    @Override
    public String name() {
        return "Gems/geminfo.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        plugin.getCommands().register(new GemTutorialCommand(), "gemtutorial");
        listener = new GemInfoListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        plugin = null;
    }

    // ------------------------------------------------------------------
    // item / inventory helpers
    // ------------------------------------------------------------------

    private static ItemStack item(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm(name));
            if (lore.length > 0) {
                meta.lore(java.util.Arrays.stream(lore)
                        .map(Text::mm).toList());
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static void fillPanes(Inventory inv, Material pane, int count) {
        ItemStack p = item(pane, " ");
        for (int i = 0; i < count; i++) {
            inv.setItem(i, p.clone());
        }
    }

    private static Inventory openGuide(Player p, String title, Material pane,
                                       Entry... entries) {
        Inventory inv = new TutorialMenu(false, title).inventory;
        fillPanes(inv, pane, 45);
        for (Entry e : entries) {
            inv.setItem(e.slot(), item(e.material(), e.name(), e.lore()));
        }
        p.openInventory(inv);
        return inv;
    }

    private static Entry back() {
        return new Entry(40, Material.FLOWER_BANNER_PATTERN,
                "&c&lBack↩", BACK_LORE);
    }

    // ------------------------------------------------------------------
    // main menu + page dispatch (openGemTutorialMain / openGemTutorialPage)
    // ------------------------------------------------------------------

    private static void openMain(Player p) {
        Inventory inv = new TutorialMenu(true, MAIN_TITLE).inventory;
        fillPanes(inv, Material.GRAY_STAINED_GLASS_PANE, 36);

        inv.setItem(13, shard(14, "<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ",
                "&7Click to view the", "<##A01FFF>Astra Gem&7's ability guide"));
        inv.setItem(19, shard(2, "<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ",
                "&7Click to view the", "<##FE8120>Fire Gem&7's ability guide"));
        inv.setItem(20, shard(16, "<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ",
                "&7Click to view the", "<##5ED7FF>Flux Gem&7's ability guide"));
        inv.setItem(21, shard(10, "<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ",
                "&7Click to view the", "<##F10103>Strength Gem&7's ability guide"));
        inv.setItem(22, shard(4, "<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ",
                "&7Click to view the", "<##FE04B4>Life Gem&7's ability guide"));
        inv.setItem(23, shard(8, "<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ",
                "&7Click to view the", "<##FEFD17>Speed Gem&7's ability guide"));
        inv.setItem(24, shard(6, "<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ",
                "&7Click to view the", "<##EFEFEF>Puff Gem&7's ability guide"));
        inv.setItem(25, shard(12, "<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ",
                "&7Click to view the", "<##0EC912>Wealth Gem&7's ability guide"));

        inv.setItem(29, item(Material.BOOK,
                "<##FFD773>&lHow To Read This Guide",
                "&7Each gem page lists its",
                "&7&lAbility&7 and &lPowers&7, the",
                "&7exact input to use them,",
                "&7and what they actually do.",
                "&f",
                "&7⌨ &fMain Hand Hit &7= hit a",
                "&7 person with the gem out",
                "&7⌨ &fRight Click &7= use while",
                "&7 holding the gem",
                "&7⌨ &f⇧ &7= hold Sneak first",
                "&7⌨ &fOffhand &7= gem must be in",
                "&7 your offhand slot"));
        inv.setItem(33, item(Material.FLOWER_BANNER_PATTERN,
                "&c&lClose ❌", "&7close this guide"));

        p.openInventory(inv);
    }

    private static ItemStack shard(int cmd, String name, String... lore) {
        ItemStack stack = item(Material.PRISMARINE_SHARD, name, lore);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            com.blissmp.utils.Bliss.setCustomModelData(meta, cmd);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static void openPage(Player p, String gem) {
        if (gem == null) {
            return;
        }
        switch (gem) {
            case "fire" -> openFireGuide(p);
            case "flux" -> openFluxGuide(p);
            case "strength" -> openStrengthGuide(p);
            case "life" -> openLifeGuide(p);
            case "speed" -> openSpeedGuide(p);
            case "puff" -> openPuffGuide(p);
            case "wealth" -> openWealthGuide(p);
            case "astra" -> openAstraGuide(p);
            default -> {
                // Skript if/else-if chain with no match (e.g. "VowGem") → no-op.
            }
        }
    }

    // ------------------------------------------------------------------
    // the eight guide pages
    // ------------------------------------------------------------------

    private static void openFireGuide(Player p) {
        openGuide(p, "<##FE8120>&lFire &7Guide", Material.ORANGE_STAINED_GLASS_PANE,
                new Entry(13, Material.PRISMARINE_SHARD,
                        "<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ",
                        "&f&lᴍᴀɴɪᴘᴜʟᴀᴛᴇ ғɪʀᴇ", "&f",
                        "<##FE8120>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs",
                        "&7- Fire Resistance",
                        "&7- 15% chance to ignite on hit",
                        "&7- 15% chance of flaming arrows", "&f",
                        "<##FE8120>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ",
                        "&7- <##FE8120>Crisp", "&f",
                        "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs",
                        "&7- 🧨 Fireball",
                        "&7- 🧨 Meteor Shower",
                        "&7- 🥾 Cozy Campfire"),
                new Entry(22, Material.BLAZE_POWDER,
                        "<##FE8120>&l🥾 Crisp &7- Ability",
                        "&7Offhand double &f⇧+Right Click",
                        "&7(main hand empty, sword or axe)", "&f",
                        "&7➤ Scorches the ground within 5",
                        "&7blocks into Nether terrain. The fire",
                        "&7ring sweeps out, holds, then closes in.",
                        "&7Enemies inside burn for &c0.5&7 hearts",
                        "&7every second and slowly starve", "&f",
                        "&7➤ Items dropped in the zone are",
                        "&7auto-smelted, water is boiled away", "&f",
                        "&7◆ Target: &fSelf &7(AoE zone)"),
                new Entry(29, Material.FIRE_CHARGE,
                        "<##FE8120>&l🧨 Fireball",
                        "&7Main Hand &fHit &7to charge,",
                        "&7Hit &fagain &7to throw", "&f",
                        "&7➤ Standing on Nether blocks",
                        "&7(netherrack, lava, magma...)",
                        "&7charges faster. A fuller charge",
                        "&7means a bigger blast & more damage", "&f",
                        "&7◆ Target: &fSingle Player",
                        "&7⚠ Shares cooldown with &fMeteor Shower"),
                new Entry(31, Material.BLAZE_ROD,
                        "<##FE8120>&l🧨 Meteor Shower",
                        "&7Main Hand &fHit &7a person", "&f",
                        "&7➤ Rains fireballs onto the",
                        "&7location of your target for a while", "&f",
                        "&7◆ Target: &fSingle Player",
                        "&7⚠ Shares cooldown with &fFireball"),
                new Entry(33, Material.CAMPFIRE,
                        "<##FE8120>&l🥾 Cozy Campfire",
                        "&7Main Hand &fRight Click &7a block", "&f",
                        "&7➤ Plants a soul campfire ringed by",
                        "&7embers. Every other second a warm",
                        "&7ring sweeps out - healing you and",
                        "&7trusted players inside and mending",
                        "&7your armor as it passes", "&f",
                        "&7➤ Water cannot put it out and it",
                        "&7takes &f3 &7hits to break", "&f",
                        "&7◆ Target: &fSelf & allies &7(zone)"),
                back());
    }

    private static void openFluxGuide(Player p) {
        openGuide(p, "<##5ED7FF>&lFlux &7Guide", Material.LIGHT_BLUE_STAINED_GLASS_PANE,
                new Entry(13, Material.PRISMARINE_SHARD,
                        "<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ",
                        "&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f",
                        "<##03EAFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs",
                        "&7- Flow State &8(consecutive hits",
                        "&8  stack up to +1.5 bonus damage)",
                        "&7- Cleansed &8(slowness, hunger &",
                        "&8  weakness purge themselves)",
                        "&7- Shock arrows &8(chance to strike",
                        "&8  lightning & stun)",
                        "&7- Charged creeper immunity", "&f",
                        "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs",
                        "&7- ☄ ᴇɴᴇʀɢʏ ʙᴇᴀᴍ",
                        "&7- ☄ ɢʀᴏᴜɴᴅ",
                        "&7- 🌀 Kinetic Burst",
                        "&7- 🌀 Kinetic Overdrive"),
                new Entry(22, Material.LIGHTNING_ROD,
                        "<##5ED7FF>&l🌀 Kinetic Overdrive &7- Ability",
                        "&7Main Hand &fRight Click &7on a person", "&f",
                        "&7➤ Marks the target and nearby",
                        "&7untrusted players for 30s. Every",
                        "&7hit landed on a marked target",
                        "&7charges your next attack for up",
                        "&7to +50% damage and extra knockback", "&f",
                        "&7◆ Target: &fMarked Players"),
                new Entry(29, Material.ANVIL,
                        "<##5ED7FF>&l☄ Ground",
                        "&7Main Hand &fHit &7a person", "&f",
                        "&7➤ Slams the target into the",
                        "&7ground, stunning them and",
                        "&7damaging nearby untrusted",
                        "&7players as well", "&f",
                        "&7◆ Target: &fSingle Player &7+ Splash",
                        "&7⚠ Shares cooldown with &fEnergy Beam"),
                new Entry(31, Material.PRISMARINE_CRYSTALS,
                        "<##5ED7FF>&l☄ Energy Beam",
                        "&7Main Hand &fHit &7to release", "&f",
                        "&7➤ The gem charges by itself -",
                        "&7&f+1% &7per second while you carry",
                        "&7it, up to a cap of &f50%", "&f",
                        "&7➤ Releasing fires a beam scaled",
                        "&7to your charge - it strips up to",
                        "&7half the health of anyone caught,",
                        "&7then the charge resets", "&f",
                        "&7◆ Target: &fAnyone in the beam",
                        "&7⚠ Shares cooldown with &fGround"),
                new Entry(33, Material.WIND_CHARGE,
                        "<##5ED7FF>&l🌀 Kinetic Burst",
                        "&7Offhand double &f⇧+Right Click", "&f",
                        "&7➤ Knocks back and damages every",
                        "&7untrusted player within 5 blocks",
                        "&7of you", "&f",
                        "&7◆ Target: &fSelf &7(AoE burst)"),
                back());
    }

    private static void openStrengthGuide(Player p) {
        openGuide(p, "<##F10103>&lStrength &7Guide", Material.RED_STAINED_GLASS_PANE,
                new Entry(13, Material.PRISMARINE_SHARD,
                        "<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ",
                        "&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f",
                        "<##F10303>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs",
                        "&7- Permanent Strength", "&f",
                        "<##F10303>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ",
                        "&7- 🎯 Bounty Hunter", "&f",
                        "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs",
                        "&7- 🤺 Frailer",
                        "&7- 🤺 Nullify",
                        "&7- ⚔ Chad Strength"),
                new Entry(22, Material.COMPASS,
                        "<##F10103>&l🎯 Bounty Hunter &7- Ability",
                        "&7Offhand double &f⇧+Right Click",
                        "&7while &f⇧Sneaking", "&f",
                        "&7➤ Pick a target player, deposit",
                        "&7their items into a bounty, then",
                        "&7track them with a homing effect", "&f",
                        "&7◆ Target: &fChosen Player"),
                new Entry(29, Material.POTION,
                        "<##F10103>&l🤺 Frailer",
                        "&7Main Hand &fHit &7a person", "&f",
                        "&7➤ Strips their potion effects",
                        "&7and applies Weakness for",
                        "&720 seconds", "&f",
                        "&7◆ Target: &fSingle Player",
                        "&7⚠ Shares cooldown with &fNullify"),
                new Entry(31, Material.MILK_BUCKET,
                        "<##F10103>&l🤺 Nullify",
                        "&7Main Hand &fHit &7(Left Click)", "&f",
                        "&7➤ AoE that strips potion effects",
                        "&7from nearby untrusted players and",
                        "&7blocks them from drinking potions", "&f",
                        "&7◆ Target: &fSelf &7(AoE zone)",
                        "&7⚠ Shares cooldown with &fFrailer"),
                new Entry(33, Material.NETHERITE_INGOT,
                        "<##F10103>&l⚔ Chad Strength",
                        "&7Main Hand &fRight Click",
                        "&7(no target)", "&f",
                        "&7➤ Flex into a burst of raw power -",
                        "&7a heavy short-lived combat buff", "&f",
                        "&7◆ Target: &fSelf"),
                back());
    }

    private static void openLifeGuide(Player p) {
        openGuide(p, "<##FE04B4>&lLife &7Guide", Material.MAGENTA_STAINED_GLASS_PANE,
                new Entry(13, Material.PRISMARINE_SHARD,
                        "<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ",
                        "&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ",
                        "&7- Undead Bane &8(bonus damage to",
                        "&8  undead)",
                        "&7- Wither immunity", "&f",
                        "<##FE04B4>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ",
                        "&7- 💖 Vitality Vortex", "&f",
                        "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs",
                        "&7- 💘 Heart Drainer",
                        "&7- 💘 Heartlock",
                        "&7- 💖 Circle of Life"),
                new Entry(22, Material.GOLDEN_APPLE,
                        "<##FE04B4>&l💖 Vitality Vortex &7- Ability",
                        "&7Offhand double &f⇧+Right Click", "&f",
                        "&7➤ Turns nearby ground into life-",
                        "&7themed blocks, fully restores your",
                        "&7food, and grants Absorption,",
                        "&7Saturation, Resistance & Regen", "&f",
                        "&7➤ A pink ring blooms out to the",
                        "&7edge, holds while the vortex",
                        "&7lives, then closes back in", "&f",
                        "&7◆ Target: &fSelf &7(AoE zone)"),
                new Entry(29, Material.POTION,
                        "<##FE04B4>&l💘 Heart Drainer",
                        "&7Main Hand &fHit &7(Left Click)", "&f",
                        "&7➤ AoE that lowers nearby untrusted",
                        "&7players' max health by a heart",
                        "&7for 60 seconds", "&f",
                        "&7◆ Target: &fSelf &7(AoE zone)",
                        "&7⚠ Shares cooldown with &fHeartlock"),
                new Entry(31, Material.LEAD,
                        "<##FE04B4>&l💘 Heartlock",
                        "&7Main Hand &fHit &7a person", "&f",
                        "&7➤ Locks the target's max health",
                        "&7at their current health for 20",
                        "&7seconds, so they can't heal higher", "&f",
                        "&7➤ Never locks anyone below",
                        "&c6 hearts", "&f",
                        "&7◆ Target: &fSingle Player",
                        "&7⚠ Shares cooldown with &fHeart Drainer"),
                new Entry(33, Material.GLISTERING_MELON_SLICE,
                        "<##FE04B4>&l💖 Circle of Life",
                        "&7Main Hand &fRight Click", "&f",
                        "&7➤ Grows a garden ring around you.",
                        "&7A green wave rolls outward through",
                        "&7it - each wave mends the armor of",
                        "&7everyone you trust inside", "&f",
                        "&7➤ Allies in the circle gain bonus",
                        "&7hearts, enemies lose theirs", "&f",
                        "&7◆ Target: &fSelf & allies &7(zone)"),
                back());
    }

    private static void openSpeedGuide(Player p) {
        openGuide(p, "<##FEFD17>&lSpeed &7Guide", Material.YELLOW_STAINED_GLASS_PANE,
                new Entry(13, Material.PRISMARINE_SHARD,
                        "<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ",
                        "&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f",
                        "&7<##FEFD17>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs",
                        "&7- Permanent Speed",
                        "&7- Dolphins Grace &8(boots off)", "&f",
                        "<##FEFD17>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ",
                        "&7- 🌩 Thunder Step", "&f",
                        "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs",
                        "&7- 🎯 Blur",
                        "&7- 🌩 Speedy Storm"),
                new Entry(22, Material.TRIDENT,
                        "<##FEFD17>&l🌩 Thunder Step &7- Ability",
                        "&7&lModule 1: Thunder Step",
                        "&7Use &f/thundersteprightclick &7to enable",
                        "&7Thunder Step with double right-click.", "&f",
                        "&7➤ Hold the gem in your &foffhand",
                        "&7and &fdouble right-click &7to activate.",
                        "&7➤ No target: &fdash forward &7by a few blocks",
                        "&7with a lightning trail.",
                        "&7➤ Looking at an entity: &fswap places",
                        "&7with them instantly.", "&f",
                        "&7&lModule 2: Movement Step",
                        "&7Use &f/thunderstepkeys &7to enable.",
                        "&7➤ Double-tap any &fmovement key &7to activate.",
                        "&7➤ Teleports you in the direction",
                        "&7of the movement key you double-tapped.",
                        "&7➤ Works with &fW &7, &fA &7, &fS &7and &fD.", "&f",
                        "&7◆ Target: &fSelf &7or Swap w/ Player"),
                new Entry(30, Material.FEATHER,
                        "<##FEFD17>&l🎯 Blur",
                        "&7Main Hand &fHit &7to prime (5s window),",
                        "&7then land a hit while primed", "&f",
                        "&7➤ Summons illusion clones that",
                        "&7chase your target and land",
                        "&7several rapid true-damage strikes", "&f",
                        "&7◆ Target: &fSingle Player"),
                new Entry(32, Material.SUGAR,
                        "<##FEFD17>&l🌩 Speedy Storm",
                        "&7Main Hand &fRight Click", "&f",
                        "&7➤ No target: summon a lightning",
                        "&7storm at your feet — you get",
                        "&7Speed while inside it, others get",
                        "&7struck & stunned. Target a player:",
                        "&7buff nearby trusted allies'",
                        "&7attack speed instead", "&f",
                        "&7◆ Target: &fSelf &7or Allies"),
                back());
    }

    private static void openPuffGuide(Player p) {
        openGuide(p, "<##EFEFEF>&lPuff &7Guide", Material.WHITE_STAINED_GLASS_PANE,
                new Entry(13, Material.PRISMARINE_SHARD,
                        "<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ",
                        "&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f",
                        "&f🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs",
                        "&7- Fall damage immunity",
                        "&7- Silent footsteps &8(no sculk)",
                        "&7- No crop trampling", "&f",
                        "&f🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ",
                        "&7- ⏫ Double Jump", "&f",
                        "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs",
                        "&7- ☁ Breezy Bash",
                        "&7- ⏫ Dash"),
                new Entry(22, Material.PHANTOM_MEMBRANE,
                        "<##EFEFEF>&l⏫ Double Jump &7- Ability",
                        "&7Double-tap &fSpace &7while airborne",
                        "&7(works with the gem in either hand)", "&f",
                        "&7➤ Launches you forward and",
                        "&7upward with a cloud trail", "&f",
                        "&7◆ Target: &fSelf"),
                new Entry(30, Material.WIND_CHARGE,
                        "<##EFEFEF>&l☁ Breezy Bash",
                        "&7Main Hand &fHit &7a person, or",
                        "&7Left Click &7for an AoE version", "&f",
                        "&7➤ Launches the target(s) straight",
                        "&7up — they take fall damage when",
                        "&7they land", "&f",
                        "&7◆ Target: &fSingle Player &7or AoE"),
                new Entry(32, Material.FEATHER,
                        "<##EFEFEF>&l⏫ Dash",
                        "&7Main Hand &fRight Click", "&f",
                        "&7➤ Rocket forward in a spiral of",
                        "&7cloud. Enemies you clip mid-flight",
                        "&7take true damage", "&f",
                        "&7➤ Landing bursts into an impact -",
                        "&7everyone nearby is thrown back",
                        "&7and takes true damage", "&f",
                        "&7◆ Target: &fSelf &7(damages on contact)"),
                back());
    }

    private static void openWealthGuide(Player p) {
        openGuide(p, "<##0EC912>&lWealth &7Guide", Material.LIME_STAINED_GLASS_PANE,
                new Entry(13, Material.PRISMARINE_SHARD,
                        "<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ",
                        "&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f",
                        "<##0EC912>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs",
                        "&7- Permanent Luck",
                        "&7- Hero of the Village", "&f",
                        "<##0EC912>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ",
                        "&7- 💸 Pockets", "&f",
                        "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs",
                        "&7- 🍀 Unfortune",
                        "&7- 🍀 Item Lock",
                        "&7- 💸 Rich Rush",
                        "&7- 💸 Amplification"),
                new Entry(22, Material.BUNDLE,
                        "<##0EC912>&l💸 Pockets &7- Ability",
                        "&7Offhand double &f⇧+Right Click",
                        "&7while &f⇧Sneaking", "&f",
                        "&7➤ Opens your personal 9-slot",
                        "&7storage that saves between uses", "&f",
                        "&7◆ Target: &fSelf &7(utility)"),
                new Entry(28, Material.WITHER_ROSE,
                        "<##0EC912>&l🍀 Unfortune",
                        "&7Main Hand &fHit &7a person", "&f",
                        "&7➤ Saps the power from the target",
                        "&7for 10 seconds - their blows land",
                        "&c40% weaker &7and their arrows fly",
                        "&c35% slower", "&f",
                        "&7◆ Target: &fSingle Player",
                        "&7⚠ Shares cooldown with &fItem Lock"),
                new Entry(30, Material.TRIPWIRE_HOOK,
                        "<##0EC912>&l🍀 Item Lock",
                        "&7Main Hand &fHit &7(Left Click)", "&f",
                        "&7➤ AoE that locks the held item of",
                        "&7nearby untrusted players for 10",
                        "&7seconds - and dulls their golden",
                        "&7apples: gaps only fill hunger,",
                        "&7no absorption or effects", "&f",
                        "&7◆ Target: &fSelf &7(AoE zone)",
                        "&7⚠ Shares cooldown with &fUnfortune"),
                new Entry(32, Material.GOLD_INGOT,
                        "<##0EC912>&l💸 Rich Rush",
                        "&7Main Hand &fRight Click", "&f",
                        "&7➤ Cash in on a golden surge of",
                        "&7buffs for a short while", "&f",
                        "&7◆ Target: &fSelf"),
                new Entry(34, Material.EMERALD,
                        "<##0EC912>&l💸 Amplification",
                        "&7Main Hand &fRight Click &7on a person", "&f",
                        "&7➤ Overloads your gear - pushes",
                        "&7its enchantments past the vanilla",
                        "&7limits for a while", "&f",
                        "&7◆ Target: &fSelf"),
                back());
    }

    private static void openAstraGuide(Player p) {
        openGuide(p, "<##A01FFF>&lAstra &7Guide", Material.PURPLE_STAINED_GLASS_PANE,
                new Entry(13, Material.PRISMARINE_SHARD,
                        "<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ",
                        "&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f",
                        "<##A01FFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs",
                        "&7- Phasing &8(chance to slip",
                        "&8  through an attack unharmed)", "&f",
                        "<##A01FFF>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ",
                        "&7- 👻 Dimensional Drift", "&f",
                        "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs",
                        "&7- 🔪 Phantom Daggers",
                        "&7- 🔪 Unbounded",
                        "&7- 👻 Astral Void",
                        "&7- 👻 Astral Projection"),
                new Entry(22, Material.SADDLE,
                        "<##A01FFF>&l👻 Dimensional Drift &7- Ability",
                        "&7Offhand double &fRight Click", "&f",
                        "&7➤ Summons a fast, invisible ghost",
                        "&7horse that boosts you forward —",
                        "&7jump while riding for an extra",
                        "&7boost. Shift to cancel early", "&f",
                        "&7◆ Target: &fSelf"),
                new Entry(28, Material.IRON_SWORD,
                        "<##A01FFF>&l🔪 Phantom Daggers",
                        "&7Main Hand &fHit &7to summon daggers,",
                        "&7Hit &fagain &7to throw one", "&f",
                        "&7➤ Summons 5 orbiting daggers —",
                        "&7each extra hit throws one at",
                        "&7your target for true damage", "&f",
                        "&7◆ Target: &fSingle Player",
                        "&7⚠ Shares cooldown with &fUnbounded"),
                new Entry(30, Material.ENDER_EYE,
                        "<##A01FFF>&l🔪 Unbounded",
                        "&7Main Hand &fHit &7a person", "&f",
                        "&7➤ Cancels your damage and puts",
                        "&7you into a spirit watching the",
                        "&7target for up to 15 seconds", "&f",
                        "&7➤ The spirit is bound to its mark",
                        "&7and cannot cross the border",
                        "&7or enter spawn", "&f",
                        "&7◆ Target: &fSingle Player &7(scouting)",
                        "&7⚠ Shares cooldown with &fPhantom Daggers"),
                new Entry(32, Material.NAUTILUS_SHELL,
                        "<##A01FFF>&l👻 Astral Void",
                        "&7Main Hand &fRight Click &7on a person", "&f",
                        "&7➤ Traps the area in a purple",
                        "&7dome laced with orbiting light.",
                        "&7Untrusted players caught inside",
                        "&7are silenced while it stands", "&f",
                        "&7◆ Target: &fArea around your target"),
                new Entry(34, Material.ENDER_PEARL,
                        "<##A01FFF>&l👻 Astral Projection",
                        "&7Main Hand &fRight Click",
                        "&7(no target)", "&f",
                        "&7➤ Step out of your body for up to",
                        "&715 seconds. Your body stays behind",
                        "&7and can be attacked - if it dies",
                        "&7or is found, the projection ends", "&f",
                        "&7➤ The spirit is leashed to 20",
                        "&7blocks of your body and cannot",
                        "&7cross the border or enter spawn", "&f",
                        "&7◆ Target: &fSelf &7(recon)"),
                back());
    }

    // ------------------------------------------------------------------
    // menuGem (from Dev/menu.sk)
    // ------------------------------------------------------------------

    public static String menuGem(ItemStack i) {
        if (i == null) {
            return null;
        }
        String name = Text.plain(Bliss.itemName(i));
        if (name.contains(Text.plain(Text.mm("<##FE8120>&lғɪʀᴇ")))) {
            for (var line : Bliss.loreOf(i)) {
                if (Text.plain(line).contains(Text.plain(Text.mm(
                        "&f&lʏᴏᴜ ꜰᴇᴇʟ ᴛʜᴇ ᴀɪʀ ɢᴇᴛᴛɪɴɢ")))) {
                    return "VowGem";
                }
            }
            return "fire";
        }
        if (name.contains(Text.plain(Text.mm("<##5ED7FF>&lғʟᴜx")))) {
            return "flux";
        }
        if (name.contains(Text.plain(Text.mm("<##F10103>&lsᴛʀᴇɴɢᴛʜ")))) {
            return "strength";
        }
        if (name.contains(Text.plain(Text.mm("<##FE04B4>&lʟɪғᴇ")))) {
            return "life";
        }
        if (name.contains(Text.plain(Text.mm("<##FEFD17>&lsᴘᴇᴇᴅ")))) {
            return "speed";
        }
        if (name.contains(Text.plain(Text.mm("<##EFEFEF>&lᴘᴜғғ")))) {
            return "puff";
        }
        if (name.contains(Text.plain(Text.mm("<##0EC912>&lᴡᴇᴀʟᴛʜ")))) {
            return "wealth";
        }
        if (name.contains(Text.plain(Text.mm("<##A01FFF>&lᴀsᴛʀᴀ")))) {
            return "astra";
        }
        return null;
    }

    // ------------------------------------------------------------------
    // command + listeners
    // ------------------------------------------------------------------

    private static final class GemTutorialCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(org.bukkit.command.CommandSender sender, String label,
                               String[] args) {
            if (sender instanceof Player p) {
                openMain(p);
            }
            return true;
        }
    }

    private final class GemInfoListener implements Listener {
        @EventHandler(priority = EventPriority.NORMAL)
        public void onClick(InventoryClickEvent event) {
            Inventory top = event.getView().getTopInventory();
            if (!(top.getHolder() instanceof TutorialMenu menu)) return;
            boolean previouslyCancelled = event.isCancelled();
            event.setCancelled(true);
            if (previouslyCancelled || !(event.getWhoClicked() instanceof Player player)
                    || event.getClickedInventory() != top
                    || (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT)) return;
            String action = GemTutorialNavigation.action(menu.main, event.getRawSlot());
            if (action == null) return;
            Object token = menu.gate.begin();
            if (token == null) return;
            BlissMP owner = plugin;
            Bukkit.getScheduler().runTask(owner, () -> {
                boolean valid = plugin == owner && owner.isEnabled() && player.isOnline()
                        && Bukkit.getPlayer(player.getUniqueId()) == player
                        && player.getOpenInventory().getTopInventory() == top;
                if (!menu.gate.finish(token, valid)) return;
                switch (action) {
                    case "close" -> player.closeInventory();
                    case "back" -> openMain(player);
                    default -> openPage(player, action);
                }
            });
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onDrag(InventoryDragEvent event) {
            if (event.getView().getTopInventory().getHolder() instanceof TutorialMenu)
                event.setCancelled(true);
        }

        @EventHandler
        public void onClose(InventoryCloseEvent event) {
            if (event.getInventory().getHolder() instanceof TutorialMenu menu) menu.gate.cancel();
        }
    }
}
