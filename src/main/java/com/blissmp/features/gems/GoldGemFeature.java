package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.features.OptionsFeature;
import com.blissmp.features.events.AdvancementsFeature;
import com.blissmp.hooks.ActionBars;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.joml.AxisAngle4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Gems/gold.sk} — the Gold Gem: harvesting enemy gems
 * on lethal hits (whitelist-gated via {@code /victim}), the absorbing
 * gem item (prismarine crystals, CMD4000+bitmask, {@code harvested:} /
 * {@code selected:} lore fields), passive buffs every3 seconds, the
 * per-fragment combat bonuses (fire ignite, puff immunities, life undead
 * bonus + wither cancel, astra phase, flux conduction/creeper guard),
 * {@code /changeselected}, {@code /mugmswitch}, the Gold builder and stage
 * preview GUI ({@code /goldgemgui}), shard guide, and {@code /testSky}.
 *
 * <p>Skript quirks kept: the absorption {@code {_absHearts}} local is
 * computed but never used; {@code BCSecs} is undefined in the source (the
 * affected lines would parse-error) and is ported as seconds→ticks when
 * the config value exists, skipped otherwise; the custom {@code add
 * velocity/rotation} NMS effect at the file's end has no callers here and
 * lives in {@code ShakeDebugFeature} (made public); the flux shot flags
 * key projectiles by {@code String.valueOf(entity)}, matching how flux.sk
 * will read them.</p>
 */
public final class GoldGemFeature implements Feature {

    private static final String[] TAB_GEMS = {
            "strength", "fire", "speed", "wealth", "flux", "astra",
            "life", "puff"};
    private static final int BASE_CMD = 4000;

    private GoldListener listener;
    private GoldGemMenus menus;
    private GoldHarvestVisuals harvestVisuals;
    private GoldRitualCrown ritualCrown;
    private GoldRitualDrops ritualDrops;
    private GoldRitualWheelPreview ritualWheelPreview;
    private GoldGemShrines shrines;
    private GoldTestSky testSky;
    private AwakeningRitual awakeningRitual;
    private AwakeningSky awakeningSky;
    private AwakenedGoldPassive awakenedPassive;
    private AwakenedGoldCombat awakenedCombat;
    private GoldPhase goldPhase;
    private AwakenedGoldIchor awakenedIchor;
    private AwakenedGoldSnap awakenedSnap;
    private BukkitTask passiveTask;

    @Override
    public String name() {
        return "Gems/gold.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        goldPhase = new GoldPhase(plugin);
        goldPhase.enable();
        listener = new GoldListener(plugin);
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        menus = new GoldGemMenus(plugin);
        menus.register();
        new GoldRitualItems(plugin).register();
        ritualWheelPreview = new GoldRitualWheelPreview(plugin);
        ritualWheelPreview.enable();
        ritualDrops = new GoldRitualDrops(plugin, ritualWheelPreview);
        ritualDrops.enable();
        new GoldRitualCommands(plugin, ritualWheelPreview, ritualDrops);
        ritualCrown = new GoldRitualCrown(plugin, ritualWheelPreview, ritualDrops);
        ritualCrown.enable();
        shrines = new GoldGemShrines(plugin);
        shrines.enable();
        new AwakeningShrines(plugin).register();
        awakeningSky = new AwakeningSky(plugin);
        awakeningSky.enable();
        awakeningRitual = new AwakeningRitual(plugin);
        awakeningRitual.enable();
        new AwakenedGoldItems(plugin).register();
        harvestVisuals = new GoldHarvestVisuals(plugin);
        harvestVisuals.enable();
        awakenedPassive = new AwakenedGoldPassive(plugin);
        awakenedPassive.enable();
        awakenedCombat = new AwakenedGoldCombat(plugin, goldPhase);
        awakenedCombat.enable();
        awakenedIchor = new AwakenedGoldIchor(plugin);
        awakenedIchor.enable();
        awakenedSnap = new AwakenedGoldSnap(plugin);
        awakenedSnap.enable();
        CommandManager commands = plugin.getCommands();
        commands.register(victimHandler(), "victim", "blissgems:victim");
        commands.register(changeSelectedHandler(), "changeselected",
                "changegemselected", "goldengem:changeselected");
        commands.register(mugmSwitchHandler(), "mugmswitch");
        commands.register(goldGuiHandler(), "goldgemgui");
        commands.register(goldHarvestHandler(), "goldharvest");
        commands.register(restoreGemHandler(), "restoregem", "goldgem_ritual:restoregem");
        testSky = new GoldTestSky(plugin);
        testSky.enable();

        // every3 seconds — passive buffs from harvested fragments
        passiveTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, this::tickPassives, 60L, 60L);
        com.blissmp.features.dev.MenuFeature.goldGuiHook = GoldGemFeature::openGoldGemGUI;
    }

    private static final Map<Inventory, GoldStageView> OPEN_GOLD_GUIS = new WeakHashMap<>();

    private static final class GoldStageView {
        final int page;
        final GoldMenuActionGate gate = new GoldMenuActionGate();
        GoldStageView(int page) { this.page = page; }
    }

    @Override
    public void disable() {
        com.blissmp.features.dev.MenuFeature.goldGuiHook = null;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (OPEN_GOLD_GUIS.containsKey(player.getOpenInventory().getTopInventory())) player.closeInventory();
        }
        OPEN_GOLD_GUIS.clear();
        if (menus != null) {
            menus.closeAll();
            HandlerList.unregisterAll(menus);
            menus = null;
        }
        if (awakenedSnap != null) {
            awakenedSnap.disable();
            awakenedSnap = null;
        }
        if (awakenedIchor != null) {
            awakenedIchor.disable();
            awakenedIchor = null;
        }
        if (awakenedCombat != null) {
            awakenedCombat.disable();
            awakenedCombat = null;
        }
        if (goldPhase != null) {
            goldPhase.disable();
            goldPhase = null;
        }
        if (awakenedPassive != null) {
            awakenedPassive.disable();
            awakenedPassive = null;
        }
        if (awakeningSky != null) {
            awakeningSky.disable();
            awakeningSky = null;
        }
        if (awakeningRitual != null) {
            awakeningRitual.disable();
            awakeningRitual = null;
        }
        if (testSky != null) {
            testSky.disable();
            testSky = null;
        }
        if (shrines != null) {
            shrines.disable();
            shrines = null;
        }
        if (ritualDrops != null) {
            ritualDrops.disable();
            ritualDrops = null;
        }
        if (ritualWheelPreview != null) {
            ritualWheelPreview.disable();
            ritualWheelPreview = null;
        }
        if (ritualCrown != null) {
            ritualCrown.disable();
            ritualCrown = null;
        }
        if (harvestVisuals != null) {
            harvestVisuals.disable();
            harvestVisuals = null;
        }
        if (passiveTask != null) {
            passiveTask.cancel();
            passiveTask = null;
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener.fluxArrows.clear();
            listener.fireArrows.clear();
            listener = null;
        }
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private static void send(Player player, String legacy) {
        player.sendMessage(Text.mm(legacy));
    }

    private static void broadcast(String legacy) {
        Component component = Text.mm(legacy);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendMessage(component);
        }
    }

    private static boolean isTrue(Object v) {
        return Boolean.TRUE.equals(v);
    }

    /** {@code goldGemDisplayName(gem)} */
    static String goldGemDisplayName(String gem) {
        if (gem == null) {
            return "";
        }
        return switch (gem) {
            case "astra" -> "<##A01FFF>&lᴀsᴛʀᴀ";
            case "wealth" -> "<##0EC912>&lᴡᴇᴀʟᴛʜ";
            case "puff" -> "<##EFEFEF>&lᴘᴜғғ";
            case "speed" -> "<##FEFD17>&lsᴘᴇᴇᴅ";
            case "life" -> "<##FE04B4>&lʟɪғᴇ";
            case "strength" -> "<##F10103>&lsᴛʀᴇɴɢᴛʜ";
            case "flux" -> "<##5ED7FF>&lғʟᴜx";
            case "fire" -> "<##FE8120>&lғɪʀᴇ";
            default -> gem;
        };
    }

    /** {@code gemOrGold(i)} */
    static String gemOrGold(ItemStack item) {
        if (Bliss.isGoldGem(item)) {
            String sel = Bliss.goldGemField(item, "selected");
            return sel.isEmpty() ? "" : sel;
        }
        return Bliss.getGem(item);
    }

    /** {@code tierOrGold(i)} */
    static int tierOrGold(ItemStack item) {
        if (Bliss.isGoldGem(item)) {
            return 2;
        }
        return Bliss.getTier(item);
    }

    /** {@code energyOrGold(i)} — config default0 when unset. */
    static int energyOrGold(ItemStack item) {
        if (Bliss.isGoldGem(item)) {
            Object cfg = Vars.get("bcfg::goldgem::goldgem-energy");
            return cfg instanceof Number n ? n.intValue() : 0;
        }
        Integer energy = Bliss.getEnergy(item);
        return energy == null ? 0 : energy;
    }

    /** {@code isGoldLocked(p)} */
    static boolean isGoldLocked(Player player) {
        return isTrue(Vars.getTemp(
                "-GoldLocked::" + player.getUniqueId()));
    }

    /** {@code goldGemIndex(list)} — bit mask. */
    static int goldGemIndex(List<String> list) {
        int n = 0;
        if (list.contains("strength")) {
            n += 1;
        }
        if (list.contains("fire")) {
            n += 2;
        }
        if (list.contains("speed")) {
            n += 4;
        }
        if (list.contains("wealth")) {
            n += 8;
        }
        if (list.contains("flux")) {
            n += 16;
        }
        if (list.contains("astra")) {
            n += 32;
        }
        if (list.contains("life")) {
            n += 64;
        }
        if (list.contains("puff")) {
            n += 128;
        }
        return n;
    }

    /** {@code nextGoldGem(list, current)} — circular next. */
    static String nextGoldGem(List<String> list, String current) {
        if (list.isEmpty()) {
            return "";
        }
        boolean found = false;
        for (String value : list) {
            if (found) {
                return value;
            }
            if (value.equals(current)) {
                found = true;
            }
        }
        return list.get(0);
    }

    /** {@code buildGoldGem(harvested, selected)} */
    static ItemStack buildGoldGem(List<String> harvested,
                                  String selected) {
        int index = goldGemIndex(harvested);
        int cmd = BASE_CMD + index;
        ItemStack item = new ItemStack(Material.PRISMARINE_CRYSTALS);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm(
                    "&x&F&6&C&5&0&0&lɢᴏʟᴅ &x&F&F&D&7&7&3ɢᴇᴍ"));
            List<net.kyori.adventure.text.Component> lore =
                    new ArrayList<>();
            String[] lines = {
                    "&f&lᴡᴀᴛᴄʜ ᴛʜᴇ ʟɪɴᴇs ᴏғ ʀᴇᴀʟɪᴛʏ ғʀᴀʏ ᴀs ᴇɪɢʜᴛ "
                            + "sᴏᴜʟs ʙᴇᴄᴏᴍᴇ ᴏɴᴇ",
                    "&8(Dormant)",
                    "&f(&x&8&B&6&5&D&DMythic&f)",
                    "",
                    "&x&F&6&C&5&0&0🔮 &x&F&F&D&7&7&3ᴘᴀssɪᴠᴇs",
                    "&7- &x&B&C&B&C&B&C&keeeeeee21ff",
                    "&7- &x&B&C&B&C&B&C&ke214gfkff",
                    "&7- &x&B&C&B&C&B&C&keskibidf",
                    "&7- &x&B&C&B&C&B&C&keadsdkoesf",
                    "",
                    "&x&F&6&C&5&0&0🔮 &x&F&F&7&C&0&0&lᴀʙɪʟɪᴛʏ",
                    "&7- &x&F&F&7&C&0&0&keeeeeee21fa",
                    "",
                    "&x&F&6&C&5&0&0🔮 &x&F&F&B&B&0&2&lᴘᴏᴡᴇʀѕ",
                    "&7- &x&F&F&D&A&7&6&keedsqa",
                    "&7- &x&F&F&D&A&7&6&keedsqaad",
                    "",
                    "&7- &x&F&F&7&C&0&0&keeeeeee",
                    "&7- &F&F&9&9&9&keedsqa"};
            for (String line : lines) {
                lore.add(Text.mm(line));
            }
            StringBuilder joined = new StringBuilder();
            for (int i = 0; i < harvested.size(); i++) {
                if (i > 0) {
                    joined.append(',');
                }
                joined.append(harvested.get(i));
            }
            lore.add(Text.mm("&8harvested:" + joined));
            lore.add(Text.mm("&8selected:" + selected));
            meta.lore(lore);
            Bliss.setCustomModelData(meta, cmd);
            meta.addItemFlags(org.bukkit.inventory.ItemFlag
                    .HIDE_ENCHANTS);
            meta.addEnchant(Enchantment.MENDING, 1, true);
            item.setItemMeta(meta);
        }
        return item;
    }

    /** {@code goldGemHarvestList(index)} — bitmask → fragment list. */
    static List<String> goldGemHarvestList(int index) {
        List<String> h = new ArrayList<>();
        int n = index;
        String[] order = {"strength", "fire", "speed", "wealth", "flux",
                "astra", "life", "puff"};
        for (String gem : order) {
            if (n % 2 == 1) {
                h.add(gem);
            }
            n = n / 2;
        }
        return h;
    }

    /** {@code GiveGoldGem(p)} — absorbs the first standard gem in the inventory. */
    public static void giveGoldGem(Player p) {
        List<String> harvested = new ArrayList<>();
        String selected = "";
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item == null || !Bliss.isStandardEnergyGem(item)) {
                continue;
            }
            String absorbed = normalizeHarvestedFragment(Bliss.getGem(item));
            if (!absorbed.isEmpty()) {
                harvested.add(absorbed);
                selected = absorbed;
                p.getInventory().setItem(i, null);
                break;
            }
        }
        Map<Integer, ItemStack> overflow = p.getInventory().addItem(buildGoldGem(harvested, selected));
        for (ItemStack rem : overflow.values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), rem);
        }
        ActionBars.refreshPlayer(p);
        send(p, "<##F6C500>🔮 &aYou have been granted the "
                + "&6&lGOLD GEM&a!");
        if (!selected.isEmpty()) {
            send(p, "<##F6C500>🔮 &7Your "
                    + goldGemDisplayName(selected)
                    + "&7 gem was absorbed into it.");
        }
    }

    /** Standard 8 Bliss gem types that map to Gold Gem bitmask slots. */
    private static final Set<String> STANDARD_FRAGMENTS = Set.of(
            "strength", "fire", "speed", "wealth", "flux", "astra", "life", "puff");

    private static final int DEFAULT_HARVEST_PROTECT_TICKS = 40;

    /**
     * Snapshot of all configurable {@code gold-gem.harvest.*} settings.
     *
     * @param removeVictimGem              {@code true} = steal/remove victim's gem on harvest;
     *                                     {@code false} = Copy/Harvest power without deleting victim's gem.
     * @param killVictimInCopyMode         when {@code removeVictimGem} is {@code false}, whether the
     *                                     lethal blow still kills the victim normally (keeping their gem).
     * @param drainVictimEnergyInCopyMode  when in non-lethal copy mode, drain 1 energy from victim's gem.
     * @param returnGemOnHarvesterDeath    when {@code removeVictimGem} is {@code true}, save and return
     *                                     removed gems automatically when the harvester dies.
     * @param lockVictimGem                when {@code removeVictimGem} is {@code true}, block victim
     *                                     from picking up replacement gems until harvester dies.
     * @param resetGoldGemOnDeath          whether a Gold Gem holder loses harvested fragments on death.
     * @param allowHarvestVowGem           whether Fire Binding Vow gems can be harvested (as Fire).
     * @param broadcastHarvest             whether to broadcast harvest announcements server-wide.
     */
    public record HarvestSettings(
            boolean removeVictimGem,
            boolean killVictimInCopyMode,
            boolean drainVictimEnergyInCopyMode,
            boolean returnGemOnHarvesterDeath,
            boolean lockVictimGem,
            boolean resetGoldGemOnDeath,
            boolean allowHarvestVowGem,
            boolean broadcastHarvest) {

        public static HarvestSettings defaults() {
            return new HarvestSettings(false, false, false, true, false, true, false, true);
        }
    }

    /** Deterministic action plan computed from {@link HarvestSettings}. */
    public record HarvestOutcome(
            boolean removeVictimGem,
            boolean cancelLethalDamage,
            boolean drainVictimEnergy,
            boolean storeGemForReturn,
            boolean lockVictim,
            boolean markHarvestKillMessage) {
    }

    /** Reads {@link HarvestSettings} directly from a {@link FileConfiguration} ({@code config.yml}). */
    public static HarvestSettings loadHarvestSettings(FileConfiguration cfg) {
        if (cfg == null) {
            return HarvestSettings.defaults();
        }
        return new HarvestSettings(
                cfg.getBoolean("gold-gem.harvest.remove-victim-gem", false),
                cfg.getBoolean("gold-gem.harvest.kill-victim-in-copy-mode", false),
                cfg.getBoolean("gold-gem.harvest.drain-victim-energy-in-copy-mode", false),
                cfg.getBoolean("gold-gem.harvest.return-gem-on-harvester-death", true),
                cfg.getBoolean("gold-gem.harvest.lock-victim-gem", false),
                cfg.getBoolean("gold-gem.harvest.reset-gold-gem-on-death", true),
                cfg.getBoolean("gold-gem.harvest.allow-harvest-vow-gem", false),
                cfg.getBoolean("gold-gem.harvest.broadcast-harvest", true));
    }

    /** Reads the live {@link HarvestSettings} (runtime {@code -Options::GoldGem::*} vars with safe defaults). */
    public static HarvestSettings currentHarvestSettings() {
        return new HarvestSettings(
                readBoolOpt("-Options::GoldGem::RemoveVictimGem", false),
                readBoolOpt("-Options::GoldGem::KillVictimInCopyMode", false),
                readBoolOpt("-Options::GoldGem::DrainVictimEnergyInCopyMode", false),
                readBoolOpt("-Options::GoldGem::ReturnGemOnHarvesterDeath", true),
                readBoolOpt("-Options::GoldGem::LockVictimGem", false),
                readBoolOpt("-Options::GoldGem::ResetGoldGemOnDeath", true),
                readBoolOpt("-Options::GoldGem::AllowHarvestVowGem", false),
                readBoolOpt("-Options::GoldGem::BroadcastHarvest", true));
    }

    private static boolean readBoolOpt(String key, boolean fallback) {
        Object v = Vars.getTemp(key);
        return v instanceof Boolean b ? b : fallback;
    }

    /**
     * Resolves the exact gameplay actions for a Gold Gem harvest under {@code settings}.
     * Pure static helper so both Copy/Harvest and Remove/Steal modes can be unit-tested.
     */
    public static HarvestOutcome resolveHarvestOutcome(HarvestSettings s) {
        HarvestSettings cfg = s == null ? HarvestSettings.defaults() : s;
        if (cfg.removeVictimGem()) {
            return new HarvestOutcome(
                    true,
                    true,
                    false,
                    cfg.returnGemOnHarvesterDeath(),
                    cfg.lockVictimGem(),
                    false);
        }
        boolean killVictim = cfg.killVictimInCopyMode();
        return new HarvestOutcome(
                false,
                !killVictim,
                !killVictim && cfg.drainVictimEnergyInCopyMode(),
                false,
                false,
                killVictim);
    }

    /** Returns {@code true} only for the 8 standard gem types (or {@code VowGem} when enabled). */
    public static boolean isHarvestableGemType(String gemType, boolean allowVow) {
        if (gemType == null || gemType.isEmpty()) {
            return false;
        }
        if (STANDARD_FRAGMENTS.contains(gemType)) {
            return true;
        }
        return allowVow && "VowGem".equals(gemType);
    }

    /** Maps a harvestable gem type to its canonical Gold Gem fragment slot ({@code VowGem -> fire}). */
    public static String normalizeHarvestedFragment(String gemType) {
        if (gemType == null || gemType.isEmpty()) {
            return "";
        }
        if (STANDARD_FRAGMENTS.contains(gemType)) {
            return gemType;
        }
        if ("VowGem".equals(gemType)) {
            return "fire";
        }
        return "";
    }

    /**
     * Returns {@code true} iff {@code finalDamage} would kill a player with
     * {@code currentHealth} + {@code absorptionAmount} effective HP.
     */
    public static boolean isLethalHit(double finalDamage, double currentHealth,
                                      double absorptionAmount) {
        double effectiveHealth = Math.max(0.0, currentHealth)
                + Math.max(0.0, absorptionAmount);
        return finalDamage >= effectiveHealth && finalDamage > 0.0;
    }

    /** Computes safe invulnerability ticks after a non-lethal harvest. */
    public static int computeSafeHoldTicks(double holdTicks, double finalDelayTicks) {
        if (!Double.isNaN(holdTicks) && !Double.isNaN(finalDelayTicks)) {
            return Math.max(20, (int) Math.round(holdTicks + finalDelayTicks + 10.0));
        }
        return DEFAULT_HARVEST_PROTECT_TICKS;
    }

    /** {@code victimGoldTarget(victim, gg)} — unharvested standard gem to harvest. */
    static ItemStack victimGoldTarget(Player victim, ItemStack gg) {
        boolean allowVow = currentHarvestSettings().allowHarvestVowGem();
        String hf = Bliss.isAwakenedGoldGem(gg) ? Bliss.awakenedGoldHarvests(gg) : Bliss.goldGemField(gg, "harvested");
        List<String> list = new ArrayList<>();
        if (hf != null && !hf.isEmpty()) {
            for (String part : hf.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    list.add(trimmed);
                }
            }
        }
        for (ItemStack item : victim.getInventory().getContents()) {
            if (item == null || item.getType().isAir() || !Bliss.isGem(item)
                    || Bliss.isGoldGem(item) || Bliss.isMythical(item)) {
                continue;
            }
            String rawType = Bliss.getGem(item);
            if (!isHarvestableGemType(rawType, allowVow)) {
                continue;
            }
            String fragment = normalizeHarvestedFragment(rawType);
            if (!fragment.isEmpty() && !list.contains(fragment)) {
                return item;
            }
        }
        return null;
    }

    private static double cfg(String key) {
        Object cfg = Vars.get(key);
        return cfg instanceof Number n ? n.doubleValue() : Double.NaN;
    }

    private static double ordinaryFragmentSetting(String legacySuffix, String configName) {
        BlissMP plugin = BlissMP.getInstance();
        Object configured = plugin == null ? null : plugin.getConfig().get("gold-gem.ordinary-fragments." + configName);
        return GoldFragmentCombatRules.setting(Vars.get("bcfg::goldgem::goldgem-" + legacySuffix), configured);
    }

    // ------------------------------------------------------------------
    // harvest + stolen-gem persistence/return
    // ------------------------------------------------------------------

    /** {@code GoldGemHarvest(attacker, victim, victimGem)} — uses live config settings. */
    static void goldGemHarvest(Player attacker, Player victim, ItemStack victimGem) {
        HarvestSettings settings = currentHarvestSettings();
        goldGemHarvest(attacker, victim, victimGem, settings, resolveHarvestOutcome(settings), false);
    }

    private static int awakenedHarvestSlot(Player attacker) {
        if (Bliss.isAwakenedGoldGem(attacker.getInventory().getItemInOffHand())) return 40;
        ItemStack[] contents = attacker.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) if (Bliss.isAwakenedGoldGem(contents[i])) return i;
        return -1;
    }

    static void goldGemHarvest(Player attacker, Player victim, ItemStack victimGem,
                               HarvestSettings settings, HarvestOutcome outcome, boolean awakened) {
        int awakenedSlot = awakened ? awakenedHarvestSlot(attacker) : -1;
        ItemStack destination = awakened ? (awakenedSlot < 0 ? null : attacker.getInventory().getItem(awakenedSlot)) : Bliss.goldGemOf(attacker);
        if (destination == null || destination.getAmount() != 1
                || (awakened && (!Bliss.isAwakenedGoldGem(destination) || Bliss.goldGemOf(attacker) != null))
                || (!awakened && !GoldSelection.harvestDestination(Bliss.isGoldGem(destination),
                Bliss.isAwakenedGoldGem(destination), destination.getAmount()))) return;
        String rawType = Bliss.getGem(victimGem);
        if (!isHarvestableGemType(rawType, settings.allowHarvestVowGem())) {
            return;
        }
        String gtype = normalizeHarvestedFragment(rawType);
        if (gtype.isEmpty()) {
            return;
        }

        // Preflight both slots and the return record before mutating either inventory.
        int destinationSlot = awakenedSlot;
        if (!awakened) {
            ItemStack[] contents = attacker.getInventory().getContents();
            for (int i = 0; i < contents.length; i++) {
                if (contents[i] != null && contents[i].equals(destination)) { destinationSlot = i; break; }
            }
        }
        if (destinationSlot < 0 || outcome.storeGemForReturn()
                && hasUnreturnedStolenGem(attacker.getUniqueId(), victim.getUniqueId(), gtype)) return;
        boolean victimItemPresent = false;
        for (ItemStack item : victim.getInventory().getContents()) {
            if (item != null && item.getAmount() > 0 && item.isSimilar(victimGem)) {
                victimItemPresent = true; break;
            }
        }
        if (!victimItemPresent) return;

        // Prepare the replacement before touching the victim's inventory.
        String field = awakened ? Bliss.awakenedGoldHarvests(destination) : Bliss.goldGemField(destination, "harvested");
        List<String> harvested = new ArrayList<>();
        if (field != null && !field.isEmpty()) {
            for (String part : field.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty() && !harvested.contains(trimmed)) harvested.add(trimmed);
            }
        }
        if (!harvested.contains(gtype)) harvested.add(gtype);
        String selected = Bliss.goldGemField(destination, "selected");
        if (!awakened && (selected == null || selected.isEmpty())) selected = gtype;
        ItemStack updated = awakened ? GoldSelection.withAwakenedHarvests(destination, harvested)
                : GoldSelection.withHarvests(destination, harvested, selected);

        // 1) Victim gem handling: Remove/Steal mode vs Copy/Harvest mode
        if (outcome.removeVictimGem()) {
            ItemStack removedSnapshot = null;
            ItemStack[] contents = victim.getInventory().getContents();
            for (int i = 0; i < contents.length; i++) {
                if (contents[i] != null && contents[i].getAmount() > 0 && contents[i].isSimilar(victimGem)) {
                    removedSnapshot = contents[i].clone();
                    removedSnapshot.setAmount(1);
                    ItemStack remainder = contents[i].clone();
                    remainder.setAmount(remainder.getAmount() - 1);
                    victim.getInventory().setItem(i, remainder.getAmount() == 0 ? null : remainder);
                    break;
                }
            }
            if (removedSnapshot == null) return;
            if (outcome.storeGemForReturn()) {
                recordStolenGem(attacker.getUniqueId(), victim.getUniqueId(), gtype, removedSnapshot);
            }
            if (outcome.lockVictim()) {
                Vars.setTemp("-GoldLocked::" + victim.getUniqueId(), true);
                List<Object> lockedBy = Vars.getTempList(
                        "-GoldLockedBy::" + attacker.getUniqueId() + "::*");
                List<Object> copy = lockedBy == null
                        ? new ArrayList<>() : new ArrayList<>(lockedBy);
                String victimStr = victim.getUniqueId().toString();
                if (!copy.contains(victimStr)) {
                    copy.add(victimStr);
                }
                Vars.setTemp("-GoldLockedBy::" + attacker.getUniqueId() + "::*", copy);
                send(victim, "<##F6C500>🔮 &cYour gem was fully harvested! "
                        + "You can't get a new gem until your harvester dies.");
            } else if (outcome.storeGemForReturn()) {
                send(victim, "<##F6C500>🔮 &cYour " + goldGemDisplayName(gtype)
                        + " &cgem was harvested by &f" + attacker.getName()
                        + "&c! It will return to you if they die.");
            } else {
                send(victim, "<##F6C500>🔮 &cYour " + goldGemDisplayName(gtype)
                        + " &cgem was harvested by &f" + attacker.getName() + "&c!");
            }
        } else {
            // Copy/Harvest mode: victim keeps their gem!
            boolean drained = false;
            if (outcome.drainVictimEnergy() && Bliss.isStandardEnergyGem(victimGem)) {
                drained = drainSingleVictimGemEnergy(victim, victimGem, rawType);
            }
            if (drained) {
                send(victim, "<##F6C500>🔮 &e" + attacker.getName()
                        + " &7copied the power of your " + goldGemDisplayName(gtype)
                        + " &7gem! &a(Gem kept, &c-1 energy&a)");
            } else {
                send(victim, "<##F6C500>🔮 &e" + attacker.getName()
                        + " &7copied the power of your " + goldGemDisplayName(gtype)
                        + " &7gem! &a(Your gem was kept.)");
            }
        }

        // 2) Victim health & damage protection when lethal damage was cancelled
        if (outcome.cancelLethalDamage()) {
            var maxAttr = victim.getAttribute(Attribute.MAX_HEALTH);
            double maxhp = maxAttr != null ? maxAttr.getValue() : 20.0;
            victim.setHealth(Math.min(40.0, maxhp)); // Skript min(20 hearts, maxhp) = 40 HP
            int holdTicks = computeSafeHoldTicks(
                    cfg("bcfg::goldgem::goldgem-harvest-hold-ticks"),
                    cfg("bcfg::goldgem::goldgem-harvest-final-delay-ticks"));
            victim.setNoDamageTicks(holdTicks);
        }

        // 3) Absorb into the same ordinary or awakened item used to select the target.
        attacker.getInventory().setItem(destinationSlot, updated);

        ActionBars.refreshPlayer(attacker);
        ActionBars.refreshPlayer(victim);

        // 4) Harvest audio/particle flourish
        Location vLoc = victim.getLocation().clone().add(0, 1.0, 0);
        if (vLoc.getWorld() != null) {
            vLoc.getWorld().spawnParticle(Particle.DUST, vLoc, 28, 0.5, 0.6, 0.5, 0,
                    new Particle.DustOptions(Color.fromRGB(246, 197, 0), 1.4f));
            vLoc.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, vLoc, 18, 0.4, 0.5, 0.4, 0.15);
            vLoc.getWorld().playSound(vLoc, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.0f, 1.3f);
        }

        // 5) Feedback & optional server broadcast
        if (outcome.removeVictimGem()) {
            send(attacker, "<##F6C500>🔮 &6&lHARVEST! &r&7You harvested the "
                    + goldGemDisplayName(gtype) + "&7 gem from &f" + victim.getName());
            if (settings.broadcastHarvest()) {
                broadcast("<##F6C500>🔮 &6&l" + attacker.getName()
                        + " &7harvested the " + goldGemDisplayName(gtype)
                        + "&7 gem from &f" + victim.getName() + "&7!");
            }
        } else {
            send(attacker, "<##F6C500>🔮 &6&lHARVEST! &r&7You copied the "
                    + goldGemDisplayName(gtype) + "&7 power from &f" + victim.getName()
                    + " &7into your Gold Gem!");
            if (settings.broadcastHarvest()) {
                broadcast("<##F6C500>🔮 &6&l" + attacker.getName()
                        + " &7copied the " + goldGemDisplayName(gtype)
                        + "&7 power from &f" + victim.getName() + "&7!");
            }
        }

        // 6) Only tag harvest death message when the victim is actually dying from this hit
        if (outcome.markHarvestKillMessage()) {
            UUID vUuid = victim.getUniqueId();
            Vars.setTemp("-HarvestedBy::" + vUuid, attacker);
            Vars.setTemp("-GoldHarvestKill::" + vUuid, true);
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                Vars.deleteTemp("-GoldHarvestKill::" + vUuid);
                Vars.deleteTemp("-HarvestedBy::" + vUuid);
            }, 5L);
        }
    }

    /** Drain only a single exact template: never replace custom metadata or a stack. */
    private static boolean drainSingleVictimGemEnergy(Player victim, ItemStack victimGem,
                                                      String gemName) {
        ItemStack[] contents = victim.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item == null || !item.isSimilar(victimGem)) continue;
            Integer raw = Bliss.getEnergy(item);
            if (raw == null || raw <= 0 || raw > Bliss.MAX_ENERGY || item.getAmount() != 1) return false;
            int tier = Bliss.getTier(item);
            int newEnergy = raw - 1;
            ItemStack canonical = Bliss.gemTemplate(gemName, tier, raw);
            ItemStack updated = Bliss.gemTemplate(gemName, tier, newEnergy);
            boolean outputValid = updated != null && updated.getAmount() == 1
                    && Bliss.isStandardEnergyGem(updated) && gemName.equals(Bliss.getGem(updated))
                    && Bliss.getTier(updated) == tier && Integer.valueOf(newEnergy).equals(Bliss.getEnergy(updated));
            if (!GoldHarvestSafety.canDrain(item.getAmount(), raw,
                    canonical != null && item.isSimilar(canonical), outputValid)) return false;
            victim.getInventory().setItem(i, updated);
            Vars.set("Energy::" + victim.getUniqueId(), newEnergy);
            return true;
        }
        return false;
    }

    /** Existing or unresolved backups must never be overwritten by a later harvest. */
    private static boolean hasUnreturnedStolenGem(UUID harvester, UUID victim, String fragment) {
        String hKey = harvester.toString(), vKey = victim.toString();
        String itemKey = "GoldStolenItem::" + hKey + "::" + vKey + "::" + fragment;
        List<Object> index = Vars.getList("GoldStolenIndex::" + hKey + "::*");
        return GoldHarvestSafety.backupOccupied(Vars.isSet(itemKey),
                index != null && index.contains(vKey + "|" + fragment));
    }

    private static void recordStolenGem(UUID harvesterUuid, UUID victimUuid,
                                        String fragment, ItemStack gemItem) {
        String hKey = harvesterUuid.toString();
        String vKey = victimUuid.toString();
        String entry = vKey + "|" + fragment;
        Vars.set("GoldStolenItem::" + hKey + "::" + vKey + "::" + fragment, gemItem.clone());

        List<Object> idx = Vars.getList("GoldStolenIndex::" + hKey + "::*");
        List<Object> idxCopy = idx == null ? new ArrayList<>() : new ArrayList<>(idx);
        if (!idxCopy.contains(entry)) {
            idxCopy.add(entry);
            Vars.set("GoldStolenIndex::" + hKey + "::*", idxCopy);
        }

        List<Object> harvesters = Vars.getList("GoldHarvestersWithStolen::*");
        List<Object> hCopy = harvesters == null ? new ArrayList<>() : new ArrayList<>(harvesters);
        if (!hCopy.contains(hKey)) {
            hCopy.add(hKey);
            Vars.set("GoldHarvestersWithStolen::*", hCopy);
        }
    }

    /**
     * Returns every stolen gem currently held by {@code harvesterUuid} back to its
     * original owner (immediately if online &amp; alive, or queued for next join/respawn).
     *
     * @return number of gems returned or queued for return
     */
    public static int returnStolenGemsForHarvester(UUID harvesterUuid, String harvesterName) {
        String hKey = harvesterUuid.toString();
        String indexKey = "GoldStolenIndex::" + hKey + "::*";
        List<Object> index = Vars.getList(indexKey);
        if (index == null || index.isEmpty()) return 0;
        List<Object> remaining = new ArrayList<>(index);
        int count = 0;
        for (Object raw : new ArrayList<>(index)) {
            GoldRestoreRules.Entry entry = GoldRestoreRules.parse(raw);
            if (entry == null) continue;
            UUID victimUuid = entry.victim();
            String fragment = entry.fragment();
            String itemKey = "GoldStolenItem::" + hKey + "::" + victimUuid + "::" + fragment;
            ItemStack stolen = Vars.getItem(itemKey);
            Player online = Bukkit.getPlayer(victimUuid);
            GoldReturnDelivery.Result delivery = GoldReturnDelivery.place(online, stolen, itemKey);
            if (delivery == GoldReturnDelivery.Result.REVIEW || delivery == GoldReturnDelivery.Result.INVALID) {
                BlissMP.getInstance().getLogger().warning("Gold return needs review: " + itemKey);
                continue;
            }
            if (delivery == GoldReturnDelivery.Result.WAIT) {
                queuePendingReturnedGem(victimUuid, fragment, stolen);
                Vars.delete(itemKey);
            } else if (!GoldReturnDelivery.finish(itemKey)) {
                BlissMP.getInstance().getLogger().warning("Gold return record could not be cleared; review " + itemKey);
                continue;
            }
            remaining.remove(raw);
            count++;
            if (delivery == GoldReturnDelivery.Result.DELIVERED) announceReturnedGem(online, fragment, harvesterName);
        }
        if (count == 0) return 0;
        if (remaining.isEmpty()) {
            Vars.delete(indexKey);
            List<Object> harvesters = Vars.getList("GoldHarvestersWithStolen::*");
            if (harvesters != null) {
                List<Object> copy = new ArrayList<>(harvesters);
                copy.removeIf(value -> hKey.equals(String.valueOf(value)));
                if (copy.isEmpty()) Vars.delete("GoldHarvestersWithStolen::*");
                else Vars.set("GoldHarvestersWithStolen::*", copy);
            }
        } else Vars.set(indexKey, remaining);
        return count;
    }

    private record VictimRestoreResult(int restored, int skipped) { }

    /** Restores only tracked Java snapshots for one victim; invalid or missing records remain untouched. */
    private static VictimRestoreResult restoreStolenGemsForVictim(UUID victimUuid) {
        String victimKey = victimUuid.toString();
        List<Object> harvesters = Vars.getList("GoldHarvestersWithStolen::*");
        if (harvesters == null || harvesters.isEmpty()) return new VictimRestoreResult(0, 0);
        List<Object> remainingHarvesters = new ArrayList<>(harvesters);
        int restored = 0, skipped = 0;
        for (Object rawHarvester : new ArrayList<>(harvesters)) {
            String hKey = String.valueOf(rawHarvester);
            try { UUID.fromString(hKey); } catch (IllegalArgumentException ex) { continue; }
            String indexKey = "GoldStolenIndex::" + hKey + "::*";
            List<Object> entries = Vars.getList(indexKey);
            if (entries == null || entries.isEmpty()) continue;
            List<Object> remaining = new ArrayList<>(entries);
            boolean handled = false;
            for (Object rawEntry : new ArrayList<>(entries)) {
                String fragment = GoldRestoreRules.fragment(rawEntry, victimUuid);
                if (fragment == null) continue;
                String itemKey = "GoldStolenItem::" + hKey + "::" + victimKey + "::" + fragment;
                ItemStack item = Vars.getItem(itemKey);
                Player player = Bukkit.getPlayer(victimUuid);
                GoldReturnDelivery.Result delivery = GoldReturnDelivery.place(player, item, itemKey);
                if (delivery == GoldReturnDelivery.Result.REVIEW || delivery == GoldReturnDelivery.Result.INVALID) {
                    skipped++;
                    continue;
                }
                if (delivery == GoldReturnDelivery.Result.WAIT) {
                    queuePendingReturnedGem(victimUuid, fragment, item);
                    Vars.delete(itemKey);
                } else if (!GoldReturnDelivery.finish(itemKey)) {
                    skipped++;
                    continue;
                }
                remaining.remove(rawEntry);
                restored++;
                handled = true;
                if (delivery == GoldReturnDelivery.Result.DELIVERED) announceReturnedGem(player, fragment, null);
            }
            if (!handled) continue;
            if (remaining.isEmpty()) {
                Vars.delete(indexKey);
                remainingHarvesters.removeIf(value -> hKey.equals(String.valueOf(value)));
            } else Vars.set(indexKey, remaining);
            boolean stillHeldByHarvester = remaining.stream().anyMatch(entry -> GoldRestoreRules.fragment(entry, victimUuid) != null);
            if (!stillHeldByHarvester) {
                String lockKey = "-GoldLockedBy::" + hKey + "::*";
                List<Object> locked = Vars.getTempList(lockKey);
                if (locked != null) {
                    List<Object> copy = new ArrayList<>(locked);
                    copy.removeIf(value -> victimKey.equals(String.valueOf(value)));
                    if (copy.isEmpty()) Vars.deleteTemp(lockKey); else Vars.setTemp(lockKey, copy);
                }
            }
        }
        if (remainingHarvesters.isEmpty()) Vars.delete("GoldHarvestersWithStolen::*");
        else Vars.set("GoldHarvestersWithStolen::*", remainingHarvesters);
        if (restored > 0 && !Vars.hasTempDescendantValue("-GoldLockedBy::", victimKey))
            Vars.deleteTemp("-GoldLocked::" + victimKey);
        return new VictimRestoreResult(restored, skipped);
    }

    /** Claim labels are derived only from existing indexed records, never from raw command paths. */
    private static Map<String, String> returnClaims(UUID victim) {
        String victimKey = victim.toString();
        Map<String, String> claims = new java.util.LinkedHashMap<>();
        List<Object> pending = Vars.getList("GoldPendingReturnKeys::" + victimKey + "::*");
        if (pending != null) for (Object raw : pending) {
            if (GoldPendingReturnRules.fragment(raw) == null) continue;
            String itemKey = "GoldPendingReturnItem::" + victimKey + "::" + raw;
            if (Vars.getBool(GoldReturnDelivery.claimKey(itemKey), false)) claims.put("pending/" + raw, itemKey);
        }
        List<Object> harvesters = Vars.getList("GoldHarvestersWithStolen::*");
        if (harvesters != null) for (Object raw : harvesters) {
            String harvester = String.valueOf(raw);
            try { UUID.fromString(harvester); } catch (IllegalArgumentException ex) { continue; }
            List<Object> entries = Vars.getList("GoldStolenIndex::" + harvester + "::*");
            if (entries == null) continue;
            for (Object entry : entries) {
                String fragment = GoldRestoreRules.fragment(entry, victim);
                if (fragment == null) continue;
                String itemKey = "GoldStolenItem::" + harvester + "::" + victimKey + "::" + fragment;
                if (Vars.getBool(GoldReturnDelivery.claimKey(itemKey), false))
                    claims.put("stolen/" + harvester + "/" + fragment, itemKey);
            }
        }
        return claims;
    }

    private CommandManager.CommandHandler restoreGemHandler() {
        return new CommandManager.CommandHandler() {
            @Override public boolean execute(CommandSender sender, String label, String[] args) {
                if (!sender.hasPermission("ritual.admin")) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (args.length < 1) { Text.send(sender, "&cUsage: /" + label + " <username> [review|clear <id> confirm]"); return true; }
                OfflinePlayer target = Bukkit.getPlayerExact(args[0]);
                if (target == null) target = Bukkit.getOfflinePlayerIfCached(args[0]);
                if (target == null) { Text.send(sender, "&cPlayer not found in the server cache."); return true; }
                if (args.length == 2 && args[1].equalsIgnoreCase("review")) {
                    Map<String, String> claims = returnClaims(target.getUniqueId());
                    if (claims.isEmpty()) Text.send(sender, "&aNo claimed returns found for " + args[0] + ".");
                    else {
                        Text.send(sender, "&eCheck the player's inventory and nearby drops before clearing a claim:");
                        claims.keySet().forEach(id -> Text.send(sender, "&7" + id));
                        Text.send(sender, "&e/" + label + " " + args[0] + " clear <id> confirm");
                    }
                    return true;
                }
                if (args.length == 4 && args[1].equalsIgnoreCase("clear") && args[3].equalsIgnoreCase("confirm")) {
                    String itemKey = returnClaims(target.getUniqueId()).get(args[2]);
                    if (itemKey == null) { Text.send(sender, "&cClaim not found. Use /" + label + " " + args[0] + " review."); return true; }
                    Vars.delete(GoldReturnDelivery.claimKey(itemKey));
                    if (Vars.getBool(GoldReturnDelivery.claimKey(itemKey), false)) {
                        Text.send(sender, "&cClaim could not be cleared."); return true;
                    }
                    Text.send(sender, "&eClaim cleared. The return may retry; verify no copy already exists.");
                    return true;
                }
                if (args.length != 1) { Text.send(sender, "&cUsage: /" + label + " <username> [review|clear <id> confirm]"); return true; }
                VictimRestoreResult result = restoreStolenGemsForVictim(target.getUniqueId());
                if (result.restored() == 0) Text.send(sender, "&eNo tracked stolen gem was restored for " + args[0] + ".");
                else Text.send(sender, "&aRestored or queued " + result.restored() + " tracked gem(s) for " + args[0] + ".");
                if (result.skipped() > 0) Text.send(sender, "&c" + result.skipped() + " record(s) were left untouched (missing, invalid or needing review).");
                if (!returnClaims(target.getUniqueId()).isEmpty()) Text.send(sender, "&eUse /" + label + " " + args[0] + " review to inspect claimed returns.");
                return true;
            }
            @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                if (!sender.hasPermission("ritual.admin")) return List.of();
                if (args.length == 1) return CommandManager.filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[0]);
                if (args.length == 2) return CommandManager.filter(List.of("review", "clear"), args[1]);
                return List.of();
            }
        };
    }

    /** Returns stolen gems held by ALL harvesters across the server. */
    public static int returnAllStolenGems() {
        List<Object> harvesters = Vars.getList("GoldHarvestersWithStolen::*");
        if (harvesters == null || harvesters.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (Object raw : new ArrayList<>(harvesters)) {
            String hKey = String.valueOf(raw);
            try {
                UUID hUuid = UUID.fromString(hKey);
                OfflinePlayer off = Bukkit.getOfflinePlayer(hUuid);
                String hName = off.getName() != null ? off.getName() : "your harvester";
                total += returnStolenGemsForHarvester(hUuid, hName);
            } catch (IllegalArgumentException ignored) {
                // skip corrupted id
            }
        }
        return total;
    }

    private static int countAllStolenGems() {
        List<Object> harvesters = Vars.getList("GoldHarvestersWithStolen::*");
        if (harvesters == null || harvesters.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (Object raw : harvesters) {
            List<Object> idx = Vars.getList("GoldStolenIndex::" + raw + "::*");
            if (idx != null) {
                total += idx.size();
            }
        }
        return total;
    }

    private static void queuePendingReturnedGem(UUID victimUuid, String fragment,
                                                ItemStack gemItem) {
        String vKey = victimUuid.toString();
        String token;
        String itemKey;
        do {
            token = GoldPendingReturnRules.token(fragment, UUID.randomUUID());
            itemKey = "GoldPendingReturnItem::" + vKey + "::" + token;
        } while (Vars.isSet(itemKey));
        Vars.set(itemKey, gemItem.clone());
        List<Object> keys = Vars.getList("GoldPendingReturnKeys::" + vKey + "::*");
        List<Object> copy = keys == null ? new ArrayList<>() : new ArrayList<>(keys);
        copy.add(token);
        Vars.set("GoldPendingReturnKeys::" + vKey + "::*", copy);
    }

    private static void announceReturnedGem(Player victim, String fragment, String sourceName) {
        // Delivery and record cleanup are already complete; cosmetic failures must not cause a retry.
        try {
            ActionBars.refreshPlayer(victim);
            send(victim, "<##F6C500>🔮 &aYour " + goldGemDisplayName(fragment)
                    + " &agem was returned"
                    + (sourceName != null && !sourceName.isEmpty()
                            ? " &7(" + sourceName + " died/released it)" : "") + "!");
            victim.playSound(victim.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
        } catch (RuntimeException ex) {
            BlissMP.getInstance().getLogger().warning("Gold return notification failed: " + ex.getMessage());
        }
    }

    static void deliverPendingReturnedGems(Player player) {
        if (player == null || !player.isOnline() || player.isDead()) {
            return;
        }
        String vKey = player.getUniqueId().toString();
        List<Object> keys = Vars.getList("GoldPendingReturnKeys::" + vKey + "::*");
        if (keys == null || keys.isEmpty()) {
            return;
        }
        List<Object> remaining = new ArrayList<>(keys);
        for (Object raw : new ArrayList<>(keys)) {
            String fragment = GoldPendingReturnRules.fragment(raw);
            if (fragment == null) continue;
            String itemKey = "GoldPendingReturnItem::" + vKey + "::" + raw;
            ItemStack gem = Vars.getItem(itemKey);
            GoldReturnDelivery.Result result = GoldReturnDelivery.place(player, gem, itemKey);
            if (result != GoldReturnDelivery.Result.DELIVERED || !GoldReturnDelivery.finish(itemKey)) continue;
            remaining.remove(raw);
            announceReturnedGem(player, fragment, null);
        }
        if (remaining.size() != keys.size()) {
            if (remaining.isEmpty()) Vars.delete("GoldPendingReturnKeys::" + vKey + "::*");
            else Vars.set("GoldPendingReturnKeys::" + vKey + "::*", remaining);
        }
    }

    // ------------------------------------------------------------------
    // passives (every3 seconds)
    // ------------------------------------------------------------------

    private void tickPassives() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            GoldPassiveCycle.run(
                    () -> { if (Vars.isSet("GoldPendingReturnKeys::" + player.getUniqueId() + "::*")) deliverPendingReturnedGems(player); },
                    () -> tickPlayerPassives(player),
                    (stage, ex) -> BlissMP.getInstance().getLogger().warning(
                            "Gold " + stage + " failed for " + player.getUniqueId() + ": " + ex.getMessage()));
        }
    }

    private void tickPlayerPassives(Player player) {
        ItemStack gg = Bliss.goldGemOf(player);
        if (gg == null) {
            return;
        }
        if (Bliss.isDisabled(player)) {
            return;
        }
        String hf = Bliss.goldGemField(gg, "harvested");
        List<String> h = new ArrayList<>();
        if (hf != null && !hf.isEmpty()) {
            for (String part : hf.split(",")) {
                h.add(part);
            }
        }
        List<GoldPassiveCycle.Step> steps = new ArrayList<>();
        if (h.contains("fire")) steps.add(new GoldPassiveCycle.Step("fire", () -> goldBuff(player, PotionEffectType.FIRE_RESISTANCE, 0)));
        if (h.contains("speed")) {
            steps.add(new GoldPassiveCycle.Step("speed", () -> goldBuff(player, PotionEffectType.SPEED, 0)));
            steps.add(new GoldPassiveCycle.Step("dolphin", () -> tickDolphinPassive(player)));
        }
        if (h.contains("strength")) steps.add(new GoldPassiveCycle.Step("strength", () -> goldBuff(player, PotionEffectType.STRENGTH, 0)));
        if (h.contains("wealth")) {
            steps.add(new GoldPassiveCycle.Step("luck", () -> goldBuff(player, PotionEffectType.LUCK, 0)));
            steps.add(new GoldPassiveCycle.Step("hero", () -> goldBuff(player, PotionEffectType.HERO_OF_THE_VILLAGE, 1)));
        }
        if (h.contains("flux")) {
            steps.add(new GoldPassiveCycle.Step("slowness", () -> player.removePotionEffect(PotionEffectType.SLOWNESS)));
            steps.add(new GoldPassiveCycle.Step("hunger", () -> player.removePotionEffect(PotionEffectType.HUNGER)));
            steps.add(new GoldPassiveCycle.Step("weakness", () -> player.removePotionEffect(PotionEffectType.WEAKNESS)));
        }
        GoldPassiveCycle.runSteps(steps, (name, ex) -> BlissMP.getInstance().getLogger().warning(
                "Gold " + name + " passive failed for " + player.getUniqueId() + ": " + ex.getMessage()));
    }

    private static void goldBuff(Player player, PotionEffectType type, int amplifier) {
        player.addPotionEffect(new PotionEffect(type, 80, amplifier, true, false, true));
    }

    private static void tickDolphinPassive(Player player) {
        if (!isTrue(Vars.getTemp("-speed::dolphingrace")) || !player.isSwimming()) return;
        ItemStack boots = player.getInventory().getBoots();
        boolean barefoot = boots == null || boots.getType().isAir();
        if (barefoot || !boots.containsEnchantment(Enchantment.DEPTH_STRIDER)) {
            String suffix = barefoot ? "1" : "2";
            String config = barefoot ? "dolphin-barefoot-seconds" : "dolphin-boots-seconds";
            BlissMP plugin = BlissMP.getInstance();
            int ticks = GoldFragmentCombatRules.dolphinTicks(
                    Vars.get("bcfg::goldgem::dur-every02second-" + suffix),
                    plugin == null ? null : plugin.getConfig().get("gold-gem.ordinary-fragments." + config));
            if (ticks > 0) player.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, ticks, 0));
        }
    }

    // ------------------------------------------------------------------
    // preview GUI
    // ------------------------------------------------------------------

    /** {@code goldGemPreviewItem(index)} */
    static ItemStack goldGemPreviewItem(int index) {
        List<String> harvested = goldGemHarvestList(index);
        ItemStack item = buildGoldGem(harvested, "");
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            List<net.kyori.adventure.text.Component> lore =
                    new ArrayList<>(meta.lore() == null
                            ? List.of() : meta.lore());
            lore.add(Text.mm(""));
            lore.add(Text.mm("&e&l[Preview] &7Index: &f" + index
                    + " &7CMD: &f" + (BASE_CMD + index)));
            List<String> names = new ArrayList<>();
            for (String fragment : harvested) {
                names.add(goldGemDisplayName(fragment));
            }
            if (names.isEmpty()) {
                lore.add(Text.mm("&e[Preview] &7Fragments: &8none"));
            } else {
                lore.add(Text.mm("&e[Preview] &7Fragments: &f"
                        + String.join(", ", names)));
            }
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    /** {@code openGoldGemGUI(p, page)} */
    public static void openGoldGemGUI(Player p, int page) {
        int perPage = 45;
        int totalPages = 255 / perPage + 1;
        if (page < 1) {
            page = 1;
        }
        if (page > totalPages) {
            page = totalPages;
        }
        Inventory gui = Bukkit.createInventory(null, 54, Text.mm(
                "<##F6C500>&lGold Gem &7Stages &8(" + page + "/"
                        + totalPages + ")"));
        int start = (page - 1) * perPage;
        int slot = 0;
        for (int loop = 1; loop <= perPage; loop++) {
            int index = start + (loop - 1);
            if (index <= 255) {
                gui.setItem(slot, goldGemPreviewItem(index));
            }
            slot++;
        }
        for (int loop = 1; loop <= 9; loop++) {
            ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
            ItemMeta meta = pane.getItemMeta();
            if (meta != null) {
                meta.displayName(Text.mm(" "));
                pane.setItemMeta(meta);
            }
            gui.setItem(44 + loop, pane);
        }
        if (page > 1) {
            gui.setItem(45, named(new ItemStack(Material.ARROW),
                    "&a&l← Previous Page"));
        }
        ItemStack info = new ItemStack(Material.PAPER);
        ItemMeta infoMeta = info.getItemMeta();
        if (infoMeta != null) {
            infoMeta.displayName(Text.mm("&e&lPage " + page + " &7/ "
                    + totalPages));
            infoMeta.lore(List.of(Text.mm("&7256 possible gold gem "
                    + "stages"),
                    Text.mm("&7(every harvested-gem combination)")));
            info.setItemMeta(infoMeta);
        }
        gui.setItem(49, info);
        if (page < totalPages) {
            gui.setItem(53, named(new ItemStack(Material.ARROW),
                    "&a&lNext Page →"));
        }
        OPEN_GOLD_GUIS.put(gui, new GoldStageView(page));
        p.openInventory(gui);
    }

    private static ItemStack named(ItemStack base, String name) {
        ItemStack item = base.clone();
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm(name));
            item.setItemMeta(meta);
        }
        return item;
    }

    // ------------------------------------------------------------------
    // commands
    // ------------------------------------------------------------------

    private CommandManager.CommandHandler victimHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (!(sender instanceof Player player)) {
                    return true;
                }
                victimCommand(player, args);
                return true;
            }

            @Override
            public List<String> tabComplete(
                    org.bukkit.command.CommandSender sender, String label,
                    String[] args) {
                if (args.length <= 1) {
                    return List.of("add", "remove", "list");
                }
                if (args.length == 2) {
                    return playerNames();
                }
                return List.of();
            }
        };
    }

    private void victimCommand(Player player, String[] args) {
        if (Bliss.goldGemOf(player) == null) {
            send(player, "<##F6C500>🔮 &cYou need a Gold Gem to use "
                    + "this command!");
            return;
        }
        if (args.length == 0) {
            sendVictimUsage(player);
            return;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "list" -> victimList(player);
            case "add" -> {
                if (args.length < 2) {
                    send(player, "&cUsage: /victim add <player>");
                    return;
                }
                victimAdd(player, args[1]);
            }
            case "remove" -> {
                if (args.length < 2) {
                    send(player, "&cUsage: /victim remove <player>");
                    return;
                }
                victimRemove(player, args[1]);
            }
            default -> sendVictimUsage(player);
        }
    }

    private void sendVictimUsage(Player player) {
        send(player, "<##F6C500>🔮 &aVictim Whitelist Usage:");
        send(player, "&7  /victim list &8- view your whitelist");
        send(player, "&7  /victim add <player> &8- add player to "
                + "whitelist");
        send(player, "&7  /victim remove <player> &8- remove player "
                + "from whitelist");
        send(player, "&7&oNote: Leave list empty to allow harvesting "
                + "from anyone");
    }

    private void victimList(Player p) {
        String uuid = p.getUniqueId().toString();
        List<Object> victims = Vars.getTempList(
                "-VictimWhitelist::" + uuid + "::*");
        if (victims == null || victims.isEmpty()) {
            send(p, "<##F6C500>🔮 &7Your whitelist is empty. "
                    + "&aYou can harvest from anyone.");
            return;
        }
        send(p, "<##F6C500>🔮 &7Harvest Whitelist (&a"
                + victims.size() + "&7):");
        for (Object entry : victims) {
            String name = entry instanceof org.bukkit.OfflinePlayer off
                    ? off.getName() : String.valueOf(entry);
            if (name != null) {
                send(p, "&7  • &f" + name);
            }
        }
    }

    private void victimAdd(Player p, String targetName) {
        String uuid = p.getUniqueId().toString();
        org.bukkit.OfflinePlayer target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached(targetName);
        }
        if (target == null) {
            send(p, "<##F6C500>🔮 &cPlayer &f" + targetName + " &chas never joined this server.");
            return;
        }
        if (target.getUniqueId().equals(p.getUniqueId())) {
            send(p, "<##F6C500>🔮 &cYou can't add yourself to your "
                    + "whitelist!");
            return;
        }
        List<Object> list = Vars.getTempList(
                "-VictimWhitelist::" + uuid + "::*");
        List<Object> copy = list == null ? new ArrayList<>()
                : new ArrayList<>(list);
        if (!containsOffline(copy, target.getUniqueId())) {
            copy.add(target);
        }
        Vars.setTemp("-VictimWhitelist::" + uuid + "::*", copy);
        send(p, "<##F6C500>🔮 &aAdded &f" + targetName + " &ato your "
                + "harvest whitelist.");
    }

    private void victimRemove(Player p, String targetName) {
        String uuid = p.getUniqueId().toString();
        org.bukkit.OfflinePlayer target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached(targetName);
        }
        if (target == null) {
            send(p, "<##F6C500>🔮 &c" + targetName
                    + " &cis not on your whitelist.");
            return;
        }
        final UUID targetId = target.getUniqueId();
        List<Object> list = Vars.getTempList(
                "-VictimWhitelist::" + uuid + "::*");
        if (list == null
                || !containsOffline(list, targetId)) {
            send(p, "<##F6C500>🔮 &c" + targetName
                    + " &cis not on your whitelist.");
            return;
        }
        List<Object> copy = new ArrayList<>(list);
        copy.removeIf(entry -> sameOffline(entry, targetId));
        Vars.setTemp("-VictimWhitelist::" + uuid + "::*", copy);
        send(p, "<##F6C500>🔮 &aRemoved &f" + targetName
                + " &afrom your harvest whitelist.");
    }

    private static boolean sameOffline(Object entry, UUID id) {
        if (entry instanceof org.bukkit.OfflinePlayer offline) {
            return offline.getUniqueId().equals(id);
        }
        return String.valueOf(entry).equals(id.toString());
    }

    private static boolean containsOffline(List<Object> list, UUID id) {
        for (Object entry : list) {
            if (sameOffline(entry, id)) {
                return true;
            }
        }
        return false;
    }

    /** {@code isVictimWhitelisted(harvester, victim)} */
    static boolean isVictimWhitelisted(Player harvester, Player victim) {
        List<Object> victims = Vars.getTempList(
                "-VictimWhitelist::" + harvester.getUniqueId()
                        + "::*");
        if (victims == null || victims.isEmpty()) {
            return true;
        }
        return containsOffline(victims, victim.getUniqueId());
    }

    private CommandManager.CommandHandler changeSelectedHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (!(sender instanceof Player player)) {
                    return true;
                }
                changeSelected(player, args);
                return true;
            }

            @Override
            public List<String> tabComplete(
                    org.bukkit.command.CommandSender sender, String label,
                    String[] args) {
                if (args.length > 1) return List.of();
                List<String> choices = new ArrayList<>(List.of("goldgem1", "goldgem2"));
                choices.addAll(List.of(TAB_GEMS));
                return args.length == 1 ? CommandManager.filter(choices, args[0]) : choices;
            }
        };
    }

    private void changeSelected(Player player, String[] args) {
        ItemStack normal = Bliss.goldGemOf(player);
        int awakenedSlot = findAwakenedSlot(player);
        boolean holdingAwakened = Bliss.isAwakenedGoldGem(player.getInventory().getItemInMainHand())
                || Bliss.isAwakenedGoldGem(player.getInventory().getItemInOffHand());
        if (awakenedSlot >= 0 && (normal == null || holdingAwakened)) {
            changeAwakenedMoveset(player, awakenedSlot, args);
            return;
        }
        ItemStack gg = normal;
        if (gg == null) {
            send(player, "<##F6C500>🔮 &cYou need the Gold Gem "
                    + "somewhere in your inventory!");
            return;
        }
        if (args.length > 1) {
            send(player, "&cUsage: /changegemselected [fragment]");
            return;
        }
        String hf = Bliss.goldGemField(gg, "harvested");
        List<String> harvested = new ArrayList<>();
        if (hf != null && !hf.isEmpty()) {
            for (String part : hf.split(",")) {
                harvested.add(part);
            }
        }
        String target = args.length == 0 ? nextGoldGem(harvested, Bliss.goldGemField(gg, "selected"))
                : args[0].toLowerCase(Locale.ROOT);
        if (target.isEmpty()) {
            send(player, "<##F6C500>🔮 &cYou haven't harvested any gems yet!");
            return;
        }
        if (target.equals("goldgem1") || target.equals("goldgem2")) {
            send(player, "<##F6C500>🔮 &cMovesets are only for the Awakened Gold Gem.");
            return;
        }
        if (!harvested.contains(target)) {
            send(player, "<##F6C500>🔮 &cYou haven't harvested the "
                    + goldGemDisplayName(target) + "&c gem yet!");
            if (player.hasPermission("op") || player.isOp()) {
                send(player, "<##F6C500>🔮 &8[debug] raw harvested "
                        + "field: '" + hf + "'");
            }
            return;
        }
        replaceGoldGem(player, gg, GoldSelection.withSelected(gg, target));
        ActionBars.refreshPlayer(player);
        send(player, "<##F6C500>🔮 &aActive gem switched to "
                + goldGemDisplayName(target));
        player.playSound(player.getLocation(),
                "block.amethyst_block.resonate", 1.0f, 1.2f);
    }

    private static int findAwakenedSlot(Player player) {
        int main = player.getInventory().getHeldItemSlot();
        if (Bliss.isAwakenedGoldGem(player.getInventory().getItem(main))) return main;
        if (Bliss.isAwakenedGoldGem(player.getInventory().getItemInOffHand())) return 40;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) if (Bliss.isAwakenedGoldGem(contents[i])) return i;
        return -1;
    }

    private static void changeAwakenedMoveset(Player player, int slot, String[] args) {
        if (args.length > 1) {
            send(player, "&cUsage: /changegemselected [goldgem1|goldgem2|fragment]");
            return;
        }
        ItemStack existing = player.getInventory().getItem(slot);
        if (!Bliss.isAwakenedGoldGem(existing)) return;
        String key = "agg::set::" + player.getUniqueId();
        int current = Vars.getInt(key, 1);
        String harvested = Bliss.awakenedGoldHarvests(existing);
        String selected = Bliss.goldGemField(existing, "selected");
        String target = args.length == 0
                ? AwakenedGoldRules.nextSelection(harvested, selected, current)
                : args[0].toLowerCase(Locale.ROOT);
        if (!AwakenedGoldRules.canSelect(harvested, target)) {
            send(player, "<##F6C500>🔮 &cThat fragment has not been harvested.");
            return;
        }
        boolean moveset = target.equals("goldgem1") || target.equals("goldgem2");
        ItemStack replacement = GoldSelection.withSelected(existing, moveset ? "" : target);
        player.getInventory().setItem(slot, replacement);
        if (moveset) {
            Vars.set(key, target.equals("goldgem2") ? 2 : 1);
            send(player, "<##F6C500>🔮 &aMoveset: &f" + target);
            player.playSound(player.getLocation(), "block.amethyst_block.chime", 1f, 1.6f);
        } else {
            send(player, "<##F6C500>🔮 &aActive gem switched to " + goldGemDisplayName(target)
                    + " &7(existing gem abilities are partially ported)");
            player.playSound(player.getLocation(), "block.amethyst_block.resonate", 1f, 1.2f);
        }
        ActionBars.refreshPlayer(player);
    }

    /** Replace the matching gold gem item in the inventory. */
    private static void replaceGoldGem(Player player, ItemStack match,
                                       ItemStack replacement) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (contents[i] != null && contents[i].isSimilar(match)) {
                player.getInventory().setItem(i, replacement);
                return;
            }
        }
    }

    private CommandManager.CommandHandler mugmSwitchHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (sender instanceof Player player) {
                    mugmSwitch(player);
                }
                return true;
            }
        };
    }

    private void mugmSwitch(Player player) {
        ItemStack gg = Bliss.goldGemOf(player);
        if (gg == null) {
            send(player, "<##F6C500>🔮 &cYou need the Gold Gem "
                    + "somewhere in your inventory!");
            return;
        }
        String hf = Bliss.goldGemField(gg, "harvested");
        if (hf == null || hf.isEmpty()) {
            send(player, "<##F6C500>🔮 &cYou haven't harvested any "
                    + "gems yet!");
            return;
        }
        List<String> harvested = new ArrayList<>();
        for (String part : hf.split(",")) {
            harvested.add(part);
        }
        String current = Bliss.goldGemField(gg, "selected");
        String randomGem;
        if (harvested.size() == 1) {
            randomGem = harvested.get(0);
        } else {
            randomGem = harvested.get(0);
            for (int i = 0; i < 20; i++) {
                randomGem = harvested.get(
                        ThreadLocalRandom.current()
                                .nextInt(harvested.size()));
                if (!randomGem.equals(current)) {
                    break;
                }
            }
        }
        replaceGoldGem(player, gg, GoldSelection.withSelected(gg, randomGem));
        ActionBars.refreshPlayer(player);
        send(player, "<##F6C500>🔮 &aRandomly switched to "
                + goldGemDisplayName(randomGem));
        player.playSound(player.getLocation(),
                "block.amethyst_block.resonate", 1.0f, 1.2f);
    }

    private CommandManager.CommandHandler goldGuiHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (!(sender instanceof Player player)) {
                    return true;
                }
                if (args.length > 0) {
                    try {
                        openGoldGemGUI(player,
                                Integer.parseInt(args[0]));
                        return true;
                    } catch (NumberFormatException ignored) {
                        // Invalid page falls back to the builder.
                    }
                }
                menus.openBuilder(player);
                return true;
            }

            @Override
            public List<String> tabComplete(
                    org.bukkit.command.CommandSender sender, String label,
                    String[] args) {
                return args.length <= 1
                        ? List.of("1", "2", "3", "4", "5", "6")
                        : List.of();
            }
        };
    }

    private CommandManager.CommandHandler goldHarvestHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                if (!sender.isOp() && !sender.hasPermission("op")
                        && !sender.hasPermission("bliss.admin")) {
                    Text.send(sender, "<##F6C500>🔮 &cYou need operator permission to configure Gold Gem harvest settings.");
                    return true;
                }
                if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
                    sendGoldHarvestStatus(sender);
                    return true;
                }
                String sub = args[0].toLowerCase(Locale.ROOT);
                switch (sub) {
                    case "mode" -> {
                        if (args.length < 2) {
                            Text.send(sender, "<##F6C500>🔮 &cUsage: /goldharvest mode <copy|remove>");
                            return true;
                        }
                        String mode = args[1].toLowerCase(Locale.ROOT);
                        if (mode.equals("copy") || mode.equals("keep") || mode.equals("false")) {
                            updateHarvestConfigFlag("remove-victim-gem", false);
                            Text.send(sender, "<##F6C500>🔮 &aGold Gem harvest set to &fCopy/Harvest Mode "
                                    + "&7(remove-victim-gem: &cfalse&7 — victims keep their gems).");
                        } else if (mode.equals("remove") || mode.equals("steal") || mode.equals("true")) {
                            updateHarvestConfigFlag("remove-victim-gem", true);
                            Text.send(sender, "<##F6C500>🔮 &aGold Gem harvest set to &fRemove/Steal Mode "
                                    + "&7(remove-victim-gem: &atrue&7 — harvesting removes victim gems).");
                        } else {
                            Text.send(sender, "<##F6C500>🔮 &cUnknown mode '" + args[1] + "'. Use &fcopy &cor &fremove&c.");
                        }
                    }
                    case "set" -> {
                        if (args.length < 3) {
                            Text.send(sender, "<##F6C500>🔮 &cUsage: /goldharvest set <setting> <true|false>");
                            return true;
                        }
                        String key = args[1].toLowerCase(Locale.ROOT);
                        String rawVal = args[2].toLowerCase(Locale.ROOT);
                        if (!rawVal.equals("true") && !rawVal.equals("false")) {
                            Text.send(sender, "<##F6C500>🔮 &cValue must be &atrue &cor &cfalse&c.");
                            return true;
                        }
                        boolean val = Boolean.parseBoolean(rawVal);
                        if (!updateHarvestConfigFlag(key, val)) {
                            Text.send(sender, "<##F6C500>🔮 &cUnknown setting '" + args[1] + "'. "
                                    + "Valid: remove-victim-gem, kill-victim-in-copy-mode, "
                                    + "drain-victim-energy-in-copy-mode, return-gem-on-harvester-death, "
                                    + "lock-victim-gem, reset-gold-gem-on-death, allow-harvest-vow-gem, broadcast-harvest");
                            return true;
                        }
                        Text.send(sender, "<##F6C500>🔮 &aSet &fgold-gem.harvest." + key
                                + " &ato " + (val ? "&atrue" : "&cfalse") + " &7(saved to config.yml).");
                    }
                    case "return" -> {
                        if (args.length < 2 || args[1].equalsIgnoreCase("all")) {
                            int returned = returnAllStolenGems();
                            Text.send(sender, "<##F6C500>🔮 &aReturned/queued &f" + returned
                                    + " &aremoval-harvested gem(s) across all harvesters.");
                            return true;
                        }
                        OfflinePlayer target = Bukkit.getPlayerExact(args[1]);
                        if (target == null) {
                            target = Bukkit.getOfflinePlayerIfCached(args[1]);
                        }
                        if (target == null) {
                            Text.send(sender, "<##F6C500>🔮 &cPlayer &f" + args[1] + " &cnot found.");
                            return true;
                        }
                        int returned = returnStolenGemsForHarvester(target.getUniqueId(),
                                target.getName() != null ? target.getName() : args[1]);
                        Text.send(sender, "<##F6C500>🔮 &aReturned/queued &f" + returned
                                + " &agem(s) harvested by &f" + args[1] + "&a.");
                    }
                    case "reload" -> {
                        BlissMP plugin = BlissMP.getInstance();
                        if (plugin != null && plugin.getConfigManager() != null) {
                            plugin.getConfigManager().reload();
                            OptionsFeature.syncConfigOptions(plugin);
                        }
                        Text.send(sender, "<##F6C500>🔮 &aReloaded Gold Gem harvest settings from &fconfig.yml&a.");
                        sendGoldHarvestStatus(sender);
                    }
                    default -> Text.send(sender, "<##F6C500>🔮 &cUsage: /goldharvest <status|mode|set|return|reload>");
                }
                return true;
            }

            @Override
            public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                if (!sender.isOp() && !sender.hasPermission("op")
                        && !sender.hasPermission("bliss.admin")) {
                    return List.of();
                }
                if (args.length <= 1) {
                    return List.of("status", "mode", "set", "return", "reload");
                }
                String sub = args[0].toLowerCase(Locale.ROOT);
                if (args.length == 2) {
                    return switch (sub) {
                        case "mode" -> List.of("copy", "remove");
                        case "set" -> List.of(
                                "remove-victim-gem",
                                "kill-victim-in-copy-mode",
                                "drain-victim-energy-in-copy-mode",
                                "return-gem-on-harvester-death",
                                "lock-victim-gem",
                                "reset-gold-gem-on-death",
                                "allow-harvest-vow-gem",
                                "broadcast-harvest");
                        case "return" -> {
                            List<String> list = new ArrayList<>();
                            list.add("all");
                            list.addAll(playerNames());
                            yield list;
                        }
                        default -> List.of();
                    };
                }
                if (args.length == 3 && sub.equals("set")) {
                    return List.of("true", "false");
                }
                return List.of();
            }
        };
    }

    private static void sendGoldHarvestStatus(CommandSender sender) {
        HarvestSettings s = currentHarvestSettings();
        String modeLabel = s.removeVictimGem()
                ? "&cRemove/Steal Mode &7(victim gem is removed)"
                : "&aCopy/Harvest Mode &7(victim keeps their gem)";
        Text.send(sender, "<##F6C500>🔮 &6&lGold Gem Harvest Configuration");
        Text.send(sender, "&7  Mode: " + modeLabel);
        Text.send(sender, "&7  remove-victim-gem: " + fmtBool(s.removeVictimGem()));
        Text.send(sender, "&7  kill-victim-in-copy-mode: " + fmtBool(s.killVictimInCopyMode()));
        Text.send(sender, "&7  drain-victim-energy-in-copy-mode: " + fmtBool(s.drainVictimEnergyInCopyMode()));
        Text.send(sender, "&7  return-gem-on-harvester-death: " + fmtBool(s.returnGemOnHarvesterDeath()));
        Text.send(sender, "&7  lock-victim-gem: " + fmtBool(s.lockVictimGem()));
        Text.send(sender, "&7  reset-gold-gem-on-death: " + fmtBool(s.resetGoldGemOnDeath()));
        Text.send(sender, "&7  allow-harvest-vow-gem: " + fmtBool(s.allowHarvestVowGem()));
        Text.send(sender, "&7  broadcast-harvest: " + fmtBool(s.broadcastHarvest()));
        Text.send(sender, "&7  Held stolen gems awaiting return: &e" + countAllStolenGems());
        Text.send(sender, "&8  Tip: /goldharvest mode <copy|remove>  |  config.yml -> gold-gem.harvest");
    }

    private static String fmtBool(boolean v) {
        return v ? "&atrue" : "&cfalse";
    }

    private static boolean updateHarvestConfigFlag(String key, boolean val) {
        String tempKey = switch (key) {
            case "remove-victim-gem" -> "-Options::GoldGem::RemoveVictimGem";
            case "kill-victim-in-copy-mode" -> "-Options::GoldGem::KillVictimInCopyMode";
            case "drain-victim-energy-in-copy-mode" -> "-Options::GoldGem::DrainVictimEnergyInCopyMode";
            case "return-gem-on-harvester-death" -> "-Options::GoldGem::ReturnGemOnHarvesterDeath";
            case "lock-victim-gem" -> "-Options::GoldGem::LockVictimGem";
            case "reset-gold-gem-on-death" -> "-Options::GoldGem::ResetGoldGemOnDeath";
            case "allow-harvest-vow-gem" -> "-Options::GoldGem::AllowHarvestVowGem";
            case "broadcast-harvest" -> "-Options::GoldGem::BroadcastHarvest";
            default -> null;
        };
        if (tempKey == null) {
            return false;
        }
        Vars.setTemp(tempKey, val);
        BlissMP plugin = BlissMP.getInstance();
        if (plugin != null && plugin.getConfigManager() != null) {
            plugin.getConfig().set("gold-gem.harvest." + key, val);
            plugin.saveConfig();
        }
        return true;
    }

    private static Player resolvePlayerAttacker(Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            return p;
        }
        return null;
    }

    private static List<String> playerNames() {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        return names;
    }

    // ------------------------------------------------------------------
    // events
    // ------------------------------------------------------------------

    private final class GoldListener implements Listener {
        private final BlissMP plugin;
        private final GoldFluxArrow fluxArrows = new GoldFluxArrow();
        private final GoldFireArrow fireArrows = new GoldFireArrow();
        private final Map<UUID, Object> conductionRevisions = new java.util.HashMap<>();
        private GoldListener(BlissMP plugin) { this.plugin = plugin; }

        @EventHandler public void onConductionQuit(PlayerQuitEvent event) {
            conductionRevisions.remove(event.getPlayer().getUniqueId());
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void onPendingFluxHit(ProjectileHitEvent event) {
            if (event.getEntity() instanceof org.bukkit.entity.AbstractArrow arrow) {
                fluxArrows.impact(arrow.getUniqueId());
                fireArrows.impact(arrow.getUniqueId());
            }
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void onPendingFluxDamage(EntityDamageByEntityEvent event) {
            if (event.getDamager() instanceof org.bukkit.entity.AbstractArrow arrow) {
                fluxArrows.impact(arrow.getUniqueId());
                fireArrows.impact(arrow.getUniqueId());
            }
        }

        /** Lethal hit → harvest (Copy or Remove mode per config) the victim's unharvested gem. */
        @EventHandler(ignoreCancelled = true)
        public void onLethal(EntityDamageByEntityEvent event) {
            Player attacker = resolvePlayerAttacker(event.getDamager());
            if (attacker == null) {
                return;
            }
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (attacker.equals(victim)) {
                return;
            }
            if (Bliss.isDisabled(attacker)) {
                return;
            }
            if (victim.getGameMode() != GameMode.SURVIVAL
                    && victim.getGameMode() != GameMode.ADVENTURE) {
                return;
            }
            ItemStack gg = Bliss.goldGemOf(attacker);
            boolean awakened = gg == null;
            if (awakened) {
                int slot = awakenedHarvestSlot(attacker);
                gg = slot < 0 ? null : attacker.getInventory().getItem(slot);
                if (gg == null || gg.getAmount() != 1) return;
            } else {
                if (!GoldSelection.harvestDestination(Bliss.isGoldGem(gg),
                        Bliss.isAwakenedGoldGem(gg), gg.getAmount())) return;
                if (!isVictimWhitelisted(attacker, victim)) return;
            }
            if (!isLethalHit(event.getFinalDamage(), victim.getHealth(),
                    victim.getAbsorptionAmount())) {
                return;
            }
            ItemStack vgem = victimGoldTarget(victim, gg);
            if (vgem == null) {
                return;
            }
            HarvestSettings settings = currentHarvestSettings();
            HarvestOutcome outcome = resolveHarvestOutcome(settings);
            String fragment = normalizeHarvestedFragment(Bliss.getGem(vgem));
            if (outcome.storeGemForReturn() && hasUnreturnedStolenGem(attacker.getUniqueId(), victim.getUniqueId(), fragment)) {
                send(attacker, "&cA previous stolen " + fragment + " gem for this player is still awaiting return; harvest skipped.");
                return;
            }
            if (outcome.cancelLethalDamage()) {
                event.setCancelled(true);
            }
            goldGemHarvest(attacker, victim, vgem, settings, outcome, awakened);
            if (!harvestVisuals.start(attacker, victim, fragment, vgem)) {
                send(attacker, "&eThe harvest animation could not start; its shard drops were not created.");
            }
        }

        /** Harvest kill — death message (only when victim actually died from harvest). */
        @EventHandler(ignoreCancelled = true)
        public void onHarvestDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            if (!Vars.isTempSet(
                    "-GoldHarvestKill::" + victim.getUniqueId())) {
                return;
            }
            Vars.deleteTemp(
                    "-GoldHarvestKill::" + victim.getUniqueId());
            if (Vars.isTempSet(
                    "-HarvestedBy::" + victim.getUniqueId())) {
                event.deathMessage(Text.mm(
                        victim.getName() + "'s soul was repurposed"));
                Vars.deleteTemp(
                        "-HarvestedBy::" + victim.getUniqueId());
            }
        }

        /** Death — optionally reset gold gems in inv/cursor/drops, unlock victims, and return stolen gems. */
        @EventHandler(ignoreCancelled = true)
        public void onDeathReset(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            HarvestSettings settings = currentHarvestSettings();
            if (settings.resetGoldGemOnDeath()) {
                List<String> none = new ArrayList<>();
                ItemStack[] contents = victim.getInventory().getContents();
                for (int i = 0; i < contents.length; i++) {
                    if (contents[i] != null && Bliss.isGoldGem(contents[i]) && !Bliss.isAwakenedGoldGem(contents[i])) {
                        victim.getInventory().setItem(i, GoldSelection.withHarvests(contents[i], none, ""));
                    }
                }
                ItemStack cursor = victim.getItemOnCursor();
                if (cursor != null && Bliss.isGoldGem(cursor) && !Bliss.isAwakenedGoldGem(cursor)) {
                    victim.setItemOnCursor(GoldSelection.withHarvests(cursor, none, ""));
                }
                List<ItemStack> goldDrops = new ArrayList<>();
                for (ItemStack drop : event.getDrops()) {
                    if (Bliss.isGoldGem(drop) && !Bliss.isAwakenedGoldGem(drop)) {
                        goldDrops.add(drop);
                    }
                }
                for (ItemStack drop : goldDrops) {
                    event.getDrops().remove(drop);
                    event.getDrops().add(GoldSelection.withHarvests(drop, none, ""));
                }
            }
            List<Object> lockedBy = Vars.getTempList(
                    "-GoldLockedBy::" + victim.getUniqueId() + "::*");
            if (lockedBy != null) {
                for (Object entry : lockedBy) {
                    Vars.deleteTemp("-GoldLocked::" + entry);
                }
            }
            Vars.deleteTemp("-GoldLockedBy::" + victim.getUniqueId() + "::*");

            if (settings.returnGemOnHarvesterDeath()) {
                returnStolenGemsForHarvester(victim.getUniqueId(), victim.getName());
            }
        }

        /** Deliver any returned harvested gems when the victim rejoins or respawns. */
        @EventHandler
        public void onJoinReturnGems(PlayerJoinEvent event) {
            deliverPendingReturnedGems(event.getPlayer());
        }

        @EventHandler
        public void onRespawnReturnGems(PlayerRespawnEvent event) {
            UUID uuid = event.getPlayer().getUniqueId();
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                Player live = Bukkit.getPlayer(uuid);
                if (live != null && live.isOnline() && !live.isDead()) {
                    deliverPendingReturnedGems(live);
                }
            }, 1L);
        }

        /** Enforce gold-lock when {@code lock-victim-gem: true} — block picking up replacement gems. */
        @EventHandler(ignoreCancelled = true)
        public void onGoldLockedPickup(EntityPickupItemEvent event) {
            if (!(event.getEntity() instanceof Player player)) {
                return;
            }
            if (!isGoldLocked(player)) {
                return;
            }
            ItemStack item = event.getItem().getItemStack();
            if (!Bliss.isGem(item)) {
                return;
            }
            event.setCancelled(true);
            String warnKey = "-GoldLockWarn::" + player.getUniqueId();
            long now = System.currentTimeMillis();
            Object last = Vars.getTemp(warnKey);
            if (!(last instanceof Number n) || now - n.longValue() > 3000L) {
                Vars.setTemp(warnKey, now);
                send(player, "<##F6C500>🔮 &cYour gem slot is locked until your harvester dies!");
            }
        }

        /** Fire fragment — ignite a melee victim, including non-player entities (15%). */
        @EventHandler(ignoreCancelled = true)
        public void onFireMelee(EntityDamageByEntityEvent event) {
            if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
                    || !(event.getDamager() instanceof Player attacker)) return;
            Entity victim = event.getEntity();
            if (GoldFragmentCombatRules.fireMelee(attacker.equals(victim), Bliss.isDisabled(attacker),
                    Bliss.goldGemHasGem(attacker, "fire"), ThreadLocalRandom.current().nextInt(100))) {
                GoldFireIgnition.schedule(plugin, () -> listener == this, event, victim);
            }
        }

        /** Fire fragment — ignite arrows (15%). */
        @EventHandler(ignoreCancelled = true)
        public void onFireShoot(EntityShootBowEvent event) {
            if (!(event.getEntity() instanceof Player shooter)) return;
            if (GoldFragmentCombatRules.arrowProc(event.getProjectile() instanceof Arrow, Bliss.isDisabled(shooter),
                    Bliss.goldGemHasGem(shooter, "fire"), ThreadLocalRandom.current().nextInt(100), 15)) {
                fireArrows.schedule(plugin, () -> listener == this, event, (Arrow) event.getProjectile());
            }
        }

        /** Puff fragment — fall damage cancel. */
        @EventHandler
        public void onPuffFall(EntityDamageEvent event) {
            if (event.getCause()
                    != EntityDamageEvent.DamageCause.FALL) {
                return;
            }
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (Bliss.goldGemHasGem(victim, "puff")) {
                event.setCancelled(true);
            }
        }

        /** Puff fragment — sculk tendrils cancel. */
        @EventHandler
        public void onPuffSculk(GenericGameEvent event) {
            if (event.getEvent()
                    != org.bukkit.GameEvent
                    .SCULK_SENSOR_TENDRILS_CLICKING) {
                return;
            }
            if (!(event.getEntity() instanceof Player player)) {
                return;
            }
            if (Bliss.goldGemHasGem(player, "puff")) {
                event.setCancelled(true);
            }
        }

        /** Player trampling is a physical interaction; never cancel pressure plates or other blocks. */
        @EventHandler(ignoreCancelled = true)
        public void onPuffPlayerTrample(PlayerInteractEvent event) {
            Player player = event.getPlayer();
            boolean farmland = event.getClickedBlock() != null && event.getClickedBlock().getType() == Material.FARMLAND;
            if (GoldFragmentCombatRules.protectsFarmland(event.getAction() == Action.PHYSICAL, farmland,
                    Bliss.isDisabled(player), Bliss.goldGemHasGem(player, "puff"))) event.setCancelled(true);
        }

        /** Cover entity-interaction implementations as well. */
        @EventHandler(ignoreCancelled = true)
        public void onPuffTrample(EntityInteractEvent event) {
            if (!(event.getEntity() instanceof Player player)) return;
            if (GoldFragmentCombatRules.protectsFarmland(true, event.getBlock().getType() == Material.FARMLAND,
                    Bliss.isDisabled(player), Bliss.goldGemHasGem(player, "puff"))) event.setCancelled(true);
        }

        /** Life fragment — bonus vs undead (+dust), wither cancel. */
        @EventHandler(ignoreCancelled = true)
        public void onLifeDamage(EntityDamageByEntityEvent event) {
            if (event.getCause()
                    != EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
                return;
            }
            if (!(event.getDamager() instanceof Player attacker)) {
                return;
            }
            if (attacker.equals(event.getEntity())) {
                return;
            }
            if (Bliss.isDisabled(attacker)) {
                return;
            }
            if (!Bliss.goldGemHasGem(attacker, "life")) {
                return;
            }
            Entity victimEntity = event.getEntity();
            if (!isUndead(victimEntity)) {
                return;
            }
            GoldLifeParticles.schedule(plugin, () -> listener == this, event, victimEntity);
            ItemStack offhand = attacker.getInventory().getItemInOffHand();
            if (!Bliss.isWieldingGemOrGold(offhand, "life")) {
                double bonus = ordinaryFragmentSetting("life-undead-bonus", "life-undead-bonus");
                double damage = GoldFragmentCombatRules.lifeDamage(event.getDamage(), bonus);
                if (Double.isFinite(damage)) event.setDamage(damage);
            }
        }

        private boolean isUndead(Entity entity) {
            return switch (entity.getType()) {
                case WITHER_SKELETON, WITHER, ZOMBIE, STRAY, HUSK,
                        DROWNED, PHANTOM, SKELETON, ZOGLIN,
                        ZOMBIE_VILLAGER, ZOMBIFIED_PIGLIN -> true;
                default -> false;
            };
        }

        /** Life fragment — wither damage cancel. */
        @EventHandler
        public void onLifeWither(EntityDamageEvent event) {
            if (event.getCause()
                    != EntityDamageEvent.DamageCause.WITHER) {
                return;
            }
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (Bliss.goldGemHasGem(victim, "life")) {
                event.setCancelled(true);
            }
        }

        /** Astra fragment — phase at low chance. */
        @EventHandler(ignoreCancelled = true)
        public void onAstraPhase(EntityDamageByEntityEvent event) {
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            Entity damager = event.getDamager();
            boolean self = damager.equals(victim)
                    || damager instanceof Projectile projectile && victim.equals(projectile.getShooter());
            boolean alreadyPhasing = Boolean.TRUE.equals(Vars.getTemp("-phasing::" + victim.getUniqueId()));
            if (!AwakenedGoldRules.phaseTriggers(Bliss.goldGemHasGem(victim, "astra"), alreadyPhasing,
                    self, ThreadLocalRandom.current().nextInt(100))) return;
            // Source checks health at the hit and awards after the ten-tick phase.
            boolean lowHealth = GoldPhase.lowHealthAtHit(victim.getHealth());
            Runnable reward = lowHealth ? () -> AdvancementsFeature.addProgress(victim, "bliss/phase", 1) : null;
            GoldPhase.startAndCancel(() -> goldPhase.start(victim, reward), () -> event.setCancelled(true));
        }

        /** Flux fragment — charged arrow flag (20%). */
        @EventHandler(ignoreCancelled = true)
        public void onFluxShoot(EntityShootBowEvent event) {
            if (!(event.getEntity() instanceof Player shooter)) return;
            if (!GoldFragmentCombatRules.arrowProc(event.getProjectile() instanceof Arrow, Bliss.isDisabled(shooter),
                    Bliss.goldGemHasGem(shooter, "flux"), ThreadLocalRandom.current().nextInt(100), 20)) return;
            fluxArrows.schedule(plugin, () -> listener == this, event, (Arrow) event.getProjectile());
        }

        /** Flux fragment — charged creeper cancel. */
        @EventHandler
        public void onFluxCreeper(EntityDamageByEntityEvent event) {
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (!(event.getDamager() instanceof Creeper creeper)
                    || !creeper.isPowered()) {
                return;
            }
            if (Bliss.goldGemHasGem(victim, "flux")) {
                event.setCancelled(true);
            }
        }

        /** Flux fragment — conduction stack on repeat hits. */
        @EventHandler(ignoreCancelled = true)
        public void onFluxConduction(EntityDamageByEntityEvent event) {
            if (!(event.getDamager() instanceof Player attacker)) {
                return;
            }
            if (event.getCause()
                    != EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
                return;
            }
            if (!Bliss.goldGemHasGem(attacker, "flux")) {
                return;
            }
            Entity victim = event.getEntity();
            UUID uuid = attacker.getUniqueId();
            double step = ordinaryFragmentSetting("flux-conduction-step", "flux-conduction-step");
            double max = ordinaryFragmentSetting("flux-conduction-max", "flux-conduction-max");
            Object target = Vars.getTemp("-GoldFlowTarget::" + uuid);
            boolean sameTarget = victim.getUniqueId().equals(target)
                    || target instanceof Entity old && victim.getUniqueId().equals(old.getUniqueId());
            Object stackObj = Vars.getTemp("-GoldFlowStack::" + uuid);
            double previous = stackObj instanceof Number number ? number.doubleValue() : Double.NaN;
            double stack = GoldFragmentCombatRules.conduction(previous, sameTarget, step, max);
            double damage = event.getDamage() + stack * 2.0; // Skript hearts -> HP
            if (!Double.isFinite(stack) || !Double.isFinite(damage)) return;
            event.setDamage(damage);
            deferGoldConduction(event, attacker, victim, target, stackObj, stack);
        }

        private void deferGoldConduction(EntityDamageByEntityEvent event, Player attacker, Entity victim,
                                         Object oldTarget, Object oldStack, double stack) {
            UUID id = attacker.getUniqueId();
            Object revision = conductionRevisions.get(id);
            try {
                UUID world = attacker.getWorld().getUID();
                UUID victimId = victim.getUniqueId();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    try {
                        boolean sameSession = attacker.isOnline() && !attacker.isDead() && Bukkit.getPlayer(id) == attacker;
                        boolean sameWorld = world.equals(attacker.getWorld().getUID()) && world.equals(victim.getWorld().getUID());
                        String targetKey = "-GoldFlowTarget::" + id, stackKey = "-GoldFlowStack::" + id;
                        boolean unchanged = GoldFragmentCombatRules.conductionSnapshot(conductionRevisions.get(id) == revision,
                                oldTarget, Vars.getTemp(targetKey), oldStack, Vars.getTemp(stackKey));
                        if (!AwakenedGoldRules.conductionCommit(listener == this, event.isCancelled(),
                                event.getFinalDamage(), sameSession, sameWorld, unchanged)) return;
                        // Reserve the revision first; ambiguous partial writes are not retried automatically.
                        conductionRevisions.put(id, new Object());
                        Vars.setTemp(targetKey, victimId);
                        Vars.setTemp(stackKey, stack);
                    } catch (RuntimeException ex) {
                        plugin.getLogger().warning("Gold Flux stack commit failed: " + ex);
                    }
                });
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Gold Flux stack commit could not be scheduled: " + ex);
            }
        }

        /** GUI — defer view changes and grants until after the inventory transaction. */
        @EventHandler
        public void onGuiClick(InventoryClickEvent event) {
            Inventory top = event.getView().getTopInventory();
            GoldStageView view = OPEN_GOLD_GUIS.get(top);
            if (view == null) return;
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            boolean authorized = canUseGoldStageView(player);
            int slot = event.getRawSlot();
            if (authorized && !GoldStageViewRules.isAction(view.page, slot)) return;
            Object token = view.gate.begin();
            if (token == null) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                boolean valid = player.isOnline() && OPEN_GOLD_GUIS.get(top) == view
                        && player.getOpenInventory().getTopInventory() == top;
                if (!view.gate.finish(token, valid)) return;
                if (!canUseGoldStageView(player)) {
                    player.closeInventory();
                    return;
                }
                // A click made without permission may only close the view, never grant an item.
                if (!authorized) return;
                if (slot == 45 || slot == 53) {
                    openGoldGemGUI(player, view.page + (slot == 45 ? -1 : 1));
                    return;
                }
                int idx = GoldStageViewRules.stage(view.page, slot);
                List<String> fragments = goldGemHarvestList(idx);
                String selected = fragments.isEmpty() ? "" : fragments.get(0);
                if (!GoldAdminGrant.give(player, buildGoldGem(fragments, selected))) return;
                send(player, "<##F6C500>🔮 &aGold gem stage &6" + idx + "&a given.");
                player.playSound(player.getLocation(), "entity.item.pickup", 1.0f, 1.4f);
            });
        }

        private boolean canUseGoldStageView(Player player) {
            return player.isOp() || player.hasPermission("op") || player.hasPermission("bliss.menu");
        }

        /** GUI — no drags. */
        @EventHandler
        public void onGuiDrag(InventoryDragEvent event) {
            if (OPEN_GOLD_GUIS.containsKey(event.getView().getTopInventory())) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onGuiClose(InventoryCloseEvent event) {
            GoldStageView view = OPEN_GOLD_GUIS.remove(event.getInventory());
            if (view != null) view.gate.cancel();
        }
    }
}
