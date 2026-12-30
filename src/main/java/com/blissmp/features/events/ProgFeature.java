package com.blissmp.features.events;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager.CommandHandler;
import com.blissmp.features.gems.speed.SpeedGemFeature;
import com.blissmp.managers.ProgressionConfig;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.GlowingLib;
import com.blissmp.utils.Text;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.Orientation;
import org.bukkit.block.data.type.Jigsaw;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wither;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * {@code prog.sk} — SMP phase progression, enchanted-obsidian glow system,
 * wither-summon ritual and the three villager-soul trading NPCs.
 *
 * <p>Shared Vars keys keep their Skript names exactly: {@code Prog1..Prog5},
 * {@code SmpStarted}, {@code joined::}, {@code grace::}, {@code NoGem::},
 * {@code EnchantedObsidianPlayer/Block/GlowEntity/BreakStage::},
 * {@code {-g::}} (temp {@code g::}), {@code trading-with::},
 * {@code duke_dennis::}/{@code darren_watkins::}/{@code kaicenat::},
 * {@code orbiting::}/{@code *_orbiting::}, {@code duke_*}/{@code kai_*}/{@code darren_*} trade-used flags,
 * {@code Jigsaw}/{@code Skull} locations and the {@code -team-*} scoreboard
 * teams (registered on load; {@code RevivalFeature} keeps its own
 * {@code -team-*::*} list keys — different Vars keys, no clash).</p>
 *
 * <p>{@code getEnergyToken()} reuses {@link EnergyGamesFeature#energyTokenItem()};
 * {@code {-enchobi}} is written by {@code ProgPortalFeature}; soul item
 * templates come from {@code ItemsFeature} ({@code Villager.Soul.N}); gem
 * templates from {@code BlissGemOps} ({@code gem::name::tier::energy}); ritual
 * drops from {@code RecipesFeature} ({@code Bliss.Revive.N}/{@code Bliss.Repair.4}).</p>
 */
public class ProgFeature implements Feature {

    // ------------------------------------------------------------------
    // Helpers (mirrors RevivalFeature)
    // ------------------------------------------------------------------
    private static BlissMP plugin() {
        return BlissMP.getPlugin(BlissMP.class);
    }

    private static void later(long ticks, Runnable r) {
        if (ticks <= 0) {
            r.run();
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin(), r, ticks);
    }

    private static void broadcast(String s) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendMessage(Text.mm(s));
        }
    }

    private static void msg(Player p, String s) {
        p.sendMessage(Text.mm(s));
    }

    private static void soundAll(String key, float vol, float pitch) {
        Sound snd = Sound.sound(Bliss.soundKey(key), Sound.Source.MASTER, vol, pitch);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(snd);
        }
    }

    private static void soundAt(Location l, String key, float vol, float pitch) {
        if (l == null || l.getWorld() == null) return;
        l.getWorld().playSound(Sound.sound(Bliss.soundKey(key), Sound.Source.MASTER, vol, pitch),
                l.getX(), l.getY(), l.getZ());
    }

    private static boolean on(String key) {
        return Boolean.TRUE.equals(Vars.get(key));
    }

    private static org.bukkit.Location loc(double x, double y, double z, World w) {
        return new org.bukkit.Location(w, x, y, z);
    }

    // ------------------------------------------------------------------
    // Scoreboard teams (on load)
    // ------------------------------------------------------------------
    private final Map<String, Team> teams = new LinkedHashMap<>();

    private record TeamDef(String var, String id, NamedTextColor color) {}

    private static final List<TeamDef> TEAM_DEFS = java.util.Arrays.asList(
            new TeamDef("-team-enchanted-obsidian", "eo-yellow", NamedTextColor.YELLOW),
            new TeamDef("-team-yellow", "yellow-team", NamedTextColor.YELLOW),
            new TeamDef("-team-aqua", "aqua-team", NamedTextColor.AQUA),
            new TeamDef("-team-red", "red-team", NamedTextColor.RED),
            new TeamDef("-team-dark-red", "dark-red-team", NamedTextColor.DARK_RED),
            new TeamDef("-team-light-purple", "light-purple-team", NamedTextColor.LIGHT_PURPLE),
            new TeamDef("-team-green", "green-team", NamedTextColor.DARK_GREEN),
            new TeamDef("-team-purple", "purple-team", NamedTextColor.LIGHT_PURPLE),
            new TeamDef("-team-gold", "gold-team", NamedTextColor.GOLD),
            new TeamDef("-team-grey", "grey-team", NamedTextColor.GRAY),
            new TeamDef("-team-lime", "lime-team", NamedTextColor.GREEN),
            new TeamDef("-team-light-blue", "light-blue-team", NamedTextColor.AQUA));

    /** The eight gem teams the every-5s pass adds/removes players from. */
    private static final List<String> GEM_TEAM_VARS = List.of(
            "-team-yellow", "-team-light-blue", "-team-gold", "-team-red",
            "-team-purple", "-team-lime", "-team-grey", "-team-light-purple");

    private void initTeams() {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        for (TeamDef def : TEAM_DEFS) {
            Team t = sb.getTeam(def.id());
            if (t == null) {
                t = sb.registerNewTeam(def.id());
            }
            t.color(def.color());
            teams.put(def.var(), t);
        }
    }

    private Team team(String var) {
        return teams.get(var);
    }

    private void addToTeam(String var, Entity e) {
        Team t = team(var);
        if (t != null) {
            t.addEntity(e);
        }
    }

    private void removeFromTeam(String var, Entity e) {
        Team t = team(var);
        if (t != null) {
            t.removeEntity(e);
        }
    }

    private void removeGemTeams(Player p) {
        for (String var : GEM_TEAM_VARS) {
            removeFromTeam(var, p);
        }
    }

    private static final Map<String, String> GEM_TEAMS = Map.of(
            "speed", "-team-yellow",
            "flux", "-team-light-blue",
            "fire", "-team-gold",
            "strength", "-team-red",
            "astra", "-team-purple",
            "wealth", "-team-lime",
            "puff", "-team-grey",
            "life", "-team-light-purple");

    // ------------------------------------------------------------------
    // Feature lifecycle
    // ------------------------------------------------------------------
    private final ProgressionTabNames tabNames = new ProgressionTabNames();
    private final ProgressionGlowOwnership glowOwnership = new ProgressionGlowOwnership();
    private final EnchantedObsidianBreakStages obsidianBreakStages = new EnchantedObsidianBreakStages();
    private final EnchantedObsidianPlacements obsidianPlacements = new EnchantedObsidianPlacements();
    private final Map<BlockBreakEvent, ItemStack> obsidianSecondBreaks = new IdentityHashMap<>();
    private org.bukkit.scheduler.BukkitRunnable teamTask;
    private org.bukkit.scheduler.BukkitRunnable glowTask;
    private org.bukkit.scheduler.BukkitRunnable orbitTask;

    @Override
    public String name() {
        return "prog";
    }

    private Listener listener;

    @Override
    public void enable(BlissMP p) {
        instance = this;
        initTeams();
        listener = new Handler();
        Bukkit.getPluginManager().registerEvents(listener, p);

        p.getCommands().register(new ProgCommand(), "prog", "bliss:prog");
        p.getCommands().register(new VillagerSoulCommand(), "villagersoul");
        p.getCommands().register(new GiveObsidianCommand(), "giveobsidian",
                "blissgems:giveobsidian");
        p.getCommands().register(new SetWitherCommand(), "set-wither");
        p.getCommands().register(new WitherCommand(), "wither");
        p.getCommands().register(new ResetTradesCommand("duke"), "resetduke");
        p.getCommands().register(new ResetTradesCommand("darren"), "resetdarren");
        p.getCommands().register(new ResetTradesCommand("kai"), "resetkai");

        // every 5 seconds: team/glow pass
        teamTask = new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                teamTick();
            }
        };
        teamTask.runTaskTimer(p, 100L, 100L);

        // every 10 ticks: enchanted-obsidian glow refresh
        glowTask = new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                for (Player pl : Bukkit.getOnlinePlayers()) {
                    refreshEnchantedObsidianGlow(pl);
                }
            }
        };
        glowTask.runTaskTimer(p, 5L, 5L);

        // every 1 second: start soul-orbit chains
        orbitTask = new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                orbitTick();
                tabNames.tick(p);
            }
        };
        orbitTask.runTaskTimer(p, 20L, 20L);
    }

    @Override
    public void disable() {
        tabNames.close();
        for (Player player : Bukkit.getOnlinePlayers()) releaseProgressionGlow(player);
        glowOwnership.clear();
        obsidianBreakStages.clear();
        obsidianPlacements.clear();
        obsidianSecondBreaks.clear();
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        if (instance == this) {
            instance = null;
        }
        if (teamTask != null) {
            teamTask.cancel();
            teamTask = null;
        }
        if (glowTask != null) {
            glowTask.cancel();
            glowTask = null;
        }
        if (orbitTask != null) {
            orbitTask.cancel();
            orbitTask = null;
        }
    }

    // ------------------------------------------------------------------
    // every 5 seconds — gem teams + glowing (prog.sk:61)
    // ------------------------------------------------------------------
    private void teamTick() {
        if (on("Prog2") && ProgressionConfig.rules().prog2Tier2GemGlow()) {
            if (on("DragonGames") || on("EnergyGames")) {
                for (Player player : Bukkit.getOnlinePlayers())
                    updateProgressionGlow(player, ProgressionGlowOwnership.Reason.TIER_TWO_GEM, false);
                return;
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                boolean found = false;
                String gem = null;
                for (ItemStack it : p.getInventory().getContents()) {
                    if (it == null || it.getType() == Material.AIR) {
                        continue;
                    }
                    if (Bliss.isGem(it) && Bliss.getTier(it) == 2) {
                        gem = Bliss.getGem(it);
                        found = true;
                        break;
                    }
                }
                boolean eo = on("EnchantedObsidianPlayer::" + p.getUniqueId());
                updateProgressionGlow(p, ProgressionGlowOwnership.Reason.TIER_TWO_GEM, found);
                if (found) {
                    // Skript clears the gem teams inside the item loop before
                    // re-adding; normalise in one pass (addEntry is idempotent).
                    removeGemTeams(p);
                    if (eo) {
                        addToTeam("-team-enchanted-obsidian", p);
                    } else if (gem != null) {
                        String var = GEM_TEAMS.get(gem.toLowerCase(Locale.ROOT));
                        if (var != null) {
                            addToTeam(var, p);
                        }
                    }
                } else if (!eo) {
                    removeGemTeams(p);
                } else {
                    // EO holder without a tier-2 gem: keep them off gem teams
                    // (Skript's per-item removal quirk, normalised).
                    removeGemTeams(p);
                }
            }
        } else {
            for (Player p : Bukkit.getOnlinePlayers()) {
                updateProgressionGlow(p, ProgressionGlowOwnership.Reason.TIER_TWO_GEM, false);
                if (!on("Prog1") && !on("EnergyGames") && !on("DragonGames")) removeGemTeams(p);
            }
        }
    }

    private static boolean otherNeedsGlow() {
        // Potion effects have their own lifecycle; retaining the entity flag for
        // a potion would leave it set after the potion expires. Energy Games,
        // unlike a potion, also writes the entity flag directly.
        return Vars.isSet("eg::glow::end");
    }

    private void updateProgressionGlow(Player player, ProgressionGlowOwnership.Reason reason, boolean active) {
        var change = glowOwnership.update(player.getUniqueId(), reason, active,
                player.isGlowing(), otherNeedsGlow());
        if (change == ProgressionGlowOwnership.Change.ENABLE) player.setGlowing(true);
        else if (change == ProgressionGlowOwnership.Change.DISABLE) player.setGlowing(false);
    }

    private void releaseProgressionGlow(Player player) {
        if (glowOwnership.release(player.getUniqueId(), player.isGlowing(), otherNeedsGlow())
                == ProgressionGlowOwnership.Change.DISABLE) player.setGlowing(false);
    }

    // ------------------------------------------------------------------
    // every 1 second — start orbit chains (prog.sk:905)
    // ------------------------------------------------------------------
    private void orbitTick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!on("orbiting::" + p.getUniqueId()) && hasSoul(p)) {
                Vars.set("orbiting::" + p.getUniqueId(), true);
                orbitPlayerBody(p);
            }
        }
        boolean anyMarker = Vars.hasChildren("duke_dennis::")
                || Vars.hasChildren("darren_watkins::")
                || Vars.hasChildren("kaicenat::");
        if (!anyMarker) {
            return;
        }
        for (World w : Bukkit.getWorlds()) {
            for (Villager v : w.getEntitiesByClass(Villager.class)) {
                String u = v.getUniqueId().toString();
                if (on("duke_dennis::" + u) && !on("duke_dennis_orbiting::" + u)) {
                    Vars.set("duke_dennis_orbiting::" + u, true);
                    orbitMarker(v, "duke_dennis", "duke_dennis_orbiting", "duke");
                }
                if (on("darren_watkins::" + u) && !on("darren_watkins_orbiting::" + u)) {
                    Vars.set("darren_watkins_orbiting::" + u, true);
                    orbitMarker(v, "darren_watkins", "darren_watkins_orbiting", "darren");
                }
                if (on("kaicenat::" + u) && !on("kaicenat_orbiting::" + u)) {
                    Vars.set("kaicenat_orbiting::" + u, true);
                    orbitMarker(v, "kaicenat", "kaicenat_orbiting", "kai");
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Enchanted obsidian helpers (prog.sk:141)
    // ------------------------------------------------------------------
    private static String stripLegacy(String s) {
        return s.replaceAll("(?i)[§&][0-9A-FK-ORX]", "");
    }

    /** {@code isEnchantedObsidian(i)} — prog.sk:141. */
    static boolean isEnchantedObsidian(ItemStack i) {
        if (i == null || i.getType() != Material.OBSIDIAN) {
            return false;
        }
        ItemMeta meta = i.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) {
            return false;
        }
        String name = Text.plain(meta.displayName());
        if (name.contains("Enchanted Obsidian")) {
            return true;
        }
        return name.contains("ᴇɴᴄʜᴀɴᴛᴇᴅ ᴏʙꜱɪᴅɪᴀɴ");
    }

    /** {@code enchantedObsidianKey(l)} — prog.sk:150. */
    static String enchantedObsidianKey(org.bukkit.Location l) {
        World w = l.getWorld();
        String world = w != null ? w.getName() : "world";
        return world + ":" + (int) Math.floor(l.getX()) + ":"
                + (int) Math.floor(l.getY()) + ":" + (int) Math.floor(l.getZ());
    }

    /** {@code refreshEnchantedObsidianGlow(p)} — prog.sk:153. */
    public static void refreshEnchantedObsidianGlow(Player p) {
        if (p == null || !p.isOnline()) {
            return;
        }
        boolean hasObsidian = false;
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && isEnchantedObsidian(it)) {
                hasObsidian = true;
                break;
            }
        }
        UUID u = p.getUniqueId();
        if (hasObsidian) {
            addToTeamStatic("-team-enchanted-obsidian", p);
            if (instance != null) instance.updateProgressionGlow(p, ProgressionGlowOwnership.Reason.OBSIDIAN, true);
            Vars.set("EnchantedObsidianPlayer::" + u, true);
        } else {
            removeFromTeamStatic("-team-enchanted-obsidian", p);
            if (instance != null) instance.updateProgressionGlow(p, ProgressionGlowOwnership.Reason.OBSIDIAN, false);
            Vars.delete("EnchantedObsidianPlayer::" + u);
        }
    }

    // Static indirections so the static refresh helper can reach the
    // instance team map (teams are process-wide, registered on enable).
    private static ProgFeature instance;

    private static void addToTeamStatic(String var, Entity e) {
        if (instance != null) {
            instance.addToTeam(var, e);
        }
    }

    private static void removeFromTeamStatic(String var, Entity e) {
        if (instance != null) {
            instance.removeFromTeam(var, e);
        }
    }

    /** {@code cleanupEnchantedObsidianBlock(l)} — prog.sk:172. */
    static void cleanupEnchantedObsidianBlock(org.bukkit.Location l) {
        String key = enchantedObsidianKey(l);
        if (instance != null) instance.obsidianBreakStages.forgetBlock(key);
        if (on("EnchantedObsidianBlock::" + key)) {
            Vars.delete("EnchantedObsidianBlock::" + key);
            Object glowId = Vars.get("EnchantedObsidianGlowEntity::" + key);
            if (glowId != null) {
                Entity marker = resolveEntity(glowId);
                if (marker instanceof Shulker s && s.isValid()) {
                    s.setHealth(0.0); // Legacy markers, including those placed before the option existed.
                } else if (marker instanceof ItemDisplay display && display.isValid()
                        && display.getScoreboardTags().contains("enchobi-glow")) {
                    display.remove();
                }
                Vars.delete("EnchantedObsidianGlowEntity::" + key);
            }
        }
    }

    private static Entity resolveEntity(Object stored) {
        if (stored instanceof Entity e) {
            return e;
        }
        try {
            return Bukkit.getEntity(UUID.fromString(stored.toString()));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Soul helpers (prog.sk:827)
    // ------------------------------------------------------------------
    /** {@code hasSoul(p)} — prog.sk:827. */
    static boolean hasSoul(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && it.getType() == Material.PITCHER_POD) {
                String lore = legacyLore(it);
                if (lore.contains("&7DukeDennis") || lore.contains("&7DarrenWatkins")
                        || lore.contains("&7KaiCenat")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** {@code soulsHeld(p)} — prog.sk:847. */
    static List<String> soulsHeld(Player p) {
        boolean duke = false;
        boolean darren = false;
        boolean kai = false;
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && it.getType() == Material.PITCHER_POD) {
                String lore = legacyLore(it);
                if (lore.contains("&7DukeDennis")) {
                    duke = true;
                }
                if (lore.contains("&7DarrenWatkins")) {
                    darren = true;
                }
                if (lore.contains("&7KaiCenat")) {
                    kai = true;
                }
            }
        }
        List<String> out = new ArrayList<>(3);
        if (duke) {
            out.add("duke");
        }
        if (darren) {
            out.add("darren");
        }
        if (kai) {
            out.add("kai");
        }
        return out;
    }

    static String legacyLore(ItemStack it) {
        ItemMeta meta = it.getItemMeta();
        if (meta == null || !meta.hasLore()) {
            return "";
        }
        List<net.kyori.adventure.text.Component> lore = meta.lore();
        if (lore == null || lore.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (net.kyori.adventure.text.Component line : lore) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(net.kyori.adventure.text.serializer.legacy
                    .LegacyComponentSerializer.legacyAmpersand().serialize(line));
        }
        return sb.toString();
    }

    /** {@code soulDust(id, loc)} — prog.sk:866. */
    static void soulDust(String id, org.bukkit.Location l) {
        World w = l.getWorld();
        if (w == null) {
            return;
        }
        Particle.DustTransition dust = switch (id) {
            case "duke" -> new Particle.DustTransition(
                    Color.fromRGB(212, 9, 253), Color.fromRGB(186, 85, 211), 1f);
            case "darren" -> new Particle.DustTransition(
                    Color.fromRGB(255, 90, 90), Color.fromRGB(255, 170, 120), 1f);
            default -> new Particle.DustTransition(
                    Color.fromRGB(90, 200, 255), Color.fromRGB(150, 255, 230), 1f);
        };
        w.spawnParticle(Particle.DUST_COLOR_TRANSITION, l, 1, 0, 0, 0, 0, dust);
    }

    /** {@code soulParticle(id, e, t)} — prog.sk:876 (trig in degrees). */
    static void soulParticle(String id, Entity e, double t) {
        final double r = 1.2; // {-souls::orbitRadius}
        double ang = t * 360;
        double d15 = Math.cos(Math.toRadians(ang)) * r;
        double d16 = 1.05 + (Math.sin(Math.toRadians(ang - 90)) * 0.95);
        double d17 = Math.sin(Math.toRadians(ang)) * r;
        org.bukkit.Location l = e.getLocation();
        double yaw = l.getYaw();
        double s = Math.sin(Math.toRadians(yaw));
        double c = Math.cos(Math.toRadians(yaw));
        double x = l.getX() + ((0 - c) * d15) + ((0 - s) * d17);
        double z = l.getZ() + ((0 - s) * d15) + (c * d17);
        double y = l.getY() + d16;
        soulDust(id, loc(x, y, z, l.getWorld()));
    }

    /** {@code orbitPlayerBody(p)} — prog.sk:889 (while+wait chain). */
    private static void orbitPlayerBody(Player p) {
        double[] phase = {0};
        Runnable[] self = {null};
        self[0] = () -> {
            if (!p.isOnline()) {
                Vars.delete("orbiting::" + p.getUniqueId());
                return;
            }
            List<String> souls = soulsHeld(p);
            int n = souls.size();
            if (n == 0) {
                Vars.delete("orbiting::" + p.getUniqueId());
                return;
            }
            int i = 0;
            for (String s : souls) {
                soulParticle(s, p, phase[0] + ((double) i / n));
                i++;
            }
            phase[0] += 0.009;
            if (phase[0] >= 1) {
                phase[0] -= 1;
            }
            later(1, self[0]);
        };
        self[0].run();
    }

    /** orbitDuke/orbitDaren/orbitKaicenat — prog.sk:909 (shared shape). */
    private static void orbitMarker(Entity e, String markerKey,
                                    String orbitKey, String soulId) {
        double[] phase = {0};
        Runnable[] self = {null};
        self[0] = () -> {
            UUID u = e.getUniqueId();
            if (!e.isValid()) {
                Vars.delete(orbitKey + "::" + u);
                return;
            }
            if (!on(markerKey + "::" + u)) {
                Vars.delete(orbitKey + "::" + u);
                return;
            }
            soulParticle(soulId, e, phase[0]);
            phase[0] += 0.009;
            if (phase[0] >= 1) {
                phase[0] -= 1;
            }
            later(1, self[0]);
        };
        self[0].run();
    }

    // ------------------------------------------------------------------
    // Soul item builders (prog.sk:636)
    // ------------------------------------------------------------------
    private static final String SOUL_NAME =
            "&x&F&A&E&D&C&BV&x&F&A&E&B&C&2i&x&F&A&E&8&B&9l&x&F&B&E&6&A&Fl"
            + "&x&F&B&E&3&A&6a&x&F&B&E&1&9&Dg&x&F&B&D&F&9&4e&x&F&B&D&C&8&Ar "
            + "&x&F&C&D&7&7&8S&x&F&C&D&5&6&Fo&x&F&C&D&2&6&5u&x&F&C&D&0&5&Cl";
    private static final String SOUL_LORE =
            "&x&9&A&8&5&C&9ѕ&x&9&A&8&B&C&7ᴏ&x&9&B&9&0&C&6ᴜ&x&9&B&9&6&C&4ʟ "
            + "&x&9&C&A&1&C&1ᴏ&x&9&D&A&7&C&0ᴡ&x&9&D&A&D&B&Eɴ&x&9&E&B&2&B&Dᴇ"
            + "&x&9&E&B&8&B&Bʀ";

    private static ItemStack soulItem(String tag) {
        ItemStack soul = new ItemStack(Material.PITCHER_POD);
        ItemMeta meta = soul.getItemMeta();
        meta.displayName(Text.parse(SOUL_NAME));
        meta.lore(List.of(Text.parse(SOUL_LORE), Text.parse("&7" + tag)));
        meta.addEnchant(org.bukkit.enchantments.Enchantment.MENDING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        soul.setItemMeta(meta);
        return soul;
    }

    static ItemStack dukeSoul() {
        return soulItem("DukeDennis");
    }

    static ItemStack darrenSoul() {
        return soulItem("DarrenWatkins");
    }

    static ItemStack kaicenatSoul() {
        return soulItem("KaiCenat");
    }

    // ------------------------------------------------------------------
    // Merchant trades — prog.sk:413
    // ------------------------------------------------------------------
    private static ItemStack splashSpeed() {
        ItemStack item = new ItemStack(Material.SPLASH_POTION);
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        meta.addCustomEffect(new PotionEffect(PotionEffectType.SPEED, 9600, 0), true);
        meta.displayName(Text.parse("&bSplash Speed I &7(8 Minutes)"));
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack splashStrength() {
        ItemStack item = new ItemStack(Material.SPLASH_POTION);
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        meta.addCustomEffect(new PotionEffect(PotionEffectType.STRENGTH, 1800, 1), true);
        meta.displayName(Text.parse("&cSplash Strength II &7(1:30)"));
        item.setItemMeta(meta);
        return item;
    }

    private static MerchantRecipe emeraldTrade(ItemStack result, Material ing, int amount) {
        MerchantRecipe trade = new MerchantRecipe(result, 999999);
        trade.addIngredient(new ItemStack(ing, amount));
        return trade;
    }

    private static MerchantRecipe tokenTrade(ItemStack result, int tokens, boolean used) {
        MerchantRecipe trade = new MerchantRecipe(result, used ? 0 : 1);
        ItemStack token = EnergyGamesFeature.energyTokenItem();
        token.setAmount(tokens);
        trade.addIngredient(token);
        return trade;
    }

    /** {@code setupDukeTrades(v)} — prog.sk:413. */
    static void setupDukeTrades(Villager v) {
        List<MerchantRecipe> recipes = new ArrayList<>();
        recipes.add(emeraldTrade(splashSpeed(), Material.EMERALD, 6));
        recipes.add(emeraldTrade(splashStrength(), Material.EMERALD, 6));
        recipes.add(emeraldTrade(new ItemStack(Material.ENCHANTED_GOLDEN_APPLE),
                Material.NETHERITE_INGOT, 1));
        recipes.add(emeraldTrade(new ItemStack(Material.BREEZE_ROD),
                Material.EMERALD, 4));
        recipes.add(tokenTrade(new ItemStack(Material.NETHERITE_HELMET), 4,
                on("duke_helmet_used")));
        recipes.add(tokenTrade(new ItemStack(Material.NETHERITE_LEGGINGS), 4,
                on("duke_leggings_used")));
        recipes.add(tokenTrade(new ItemStack(Material.MACE), 8,
                on("duke_mace_used")));
        recipes.add(emeraldTrade(new ItemStack(Material.EXPERIENCE_BOTTLE, 64),
                Material.EMERALD, 16));
        recipes.add(emeraldTrade(new ItemStack(Material.COBWEB, 64),
                Material.EMERALD, 12));
        recipes.add(emeraldTrade(new ItemStack(Material.GOLDEN_APPLE),
                Material.EMERALD, 3));
        recipes.add(emeraldTrade(new ItemStack(Material.EMERALD),
                Material.PUMPKIN, 4));
        recipes.add(emeraldTrade(new ItemStack(Material.EMERALD),
                Material.POTATO, 16));
        recipes.add(emeraldTrade(new ItemStack(Material.EMERALD),
                Material.STICK, 32));
        recipes.add(emeraldTrade(new ItemStack(Material.EMERALD),
                Material.CARROT, 16));
        v.setRecipes(recipes);
    }

    /** {@code setupKaicenatTrades(v)} — prog.sk:495. */
    static void setupKaicenatTrades(Villager v) {
        List<MerchantRecipe> recipes = new ArrayList<>();
        recipes.add(emeraldTrade(splashStrength(), Material.EMERALD, 6));
        recipes.add(emeraldTrade(splashSpeed(), Material.EMERALD, 6));
        recipes.add(emeraldTrade(new ItemStack(Material.ENCHANTED_GOLDEN_APPLE),
                Material.NETHERITE_INGOT, 1));
        recipes.add(tokenTrade(new ItemStack(Material.NETHERITE_SWORD), 4,
                on("kai_sword_used")));
        recipes.add(tokenTrade(new ItemStack(Material.NETHERITE_AXE), 4,
                on("kai_axe_used")));
        recipes.add(tokenTrade(new ItemStack(Material.MACE), 8,
                on("kai_mace_used")));
        recipes.add(emeraldTrade(new ItemStack(Material.EXPERIENCE_BOTTLE, 64),
                Material.EMERALD, 16));
        recipes.add(emeraldTrade(new ItemStack(Material.COBWEB, 64),
                Material.EMERALD, 12));
        recipes.add(emeraldTrade(new ItemStack(Material.GOLDEN_APPLE),
                Material.EMERALD, 3));
        recipes.add(emeraldTrade(new ItemStack(Material.EMERALD),
                Material.PUMPKIN, 4));
        recipes.add(emeraldTrade(new ItemStack(Material.EMERALD),
                Material.POTATO, 16));
        recipes.add(emeraldTrade(new ItemStack(Material.EMERALD),
                Material.STICK, 32));
        recipes.add(emeraldTrade(new ItemStack(Material.EMERALD),
                Material.CARROT, 16));
        v.setRecipes(recipes);
    }

    /** {@code setupDarrenTrades(v)} — prog.sk:566. */
    static void setupDarrenTrades(Villager v) {
        List<MerchantRecipe> recipes = new ArrayList<>();
        recipes.add(emeraldTrade(splashStrength(), Material.EMERALD, 6));
        recipes.add(emeraldTrade(splashSpeed(), Material.EMERALD, 6));
        recipes.add(emeraldTrade(new ItemStack(Material.BREEZE_ROD),
                Material.EMERALD, 4));
        recipes.add(emeraldTrade(new ItemStack(Material.ENCHANTED_GOLDEN_APPLE),
                Material.NETHERITE_INGOT, 1));
        recipes.add(tokenTrade(new ItemStack(Material.NETHERITE_CHESTPLATE), 4,
                on("darren_chest_used")));
        recipes.add(tokenTrade(new ItemStack(Material.NETHERITE_BOOTS), 4,
                on("darren_boots_used")));
        recipes.add(tokenTrade(new ItemStack(Material.MACE), 8,
                on("darren_mace_used")));
        recipes.add(emeraldTrade(new ItemStack(Material.EXPERIENCE_BOTTLE, 64),
                Material.EMERALD, 16));
        recipes.add(emeraldTrade(new ItemStack(Material.COBWEB, 64),
                Material.EMERALD, 12));
        recipes.add(emeraldTrade(new ItemStack(Material.GOLDEN_APPLE),
                Material.EMERALD, 3));
        recipes.add(emeraldTrade(new ItemStack(Material.EMERALD),
                Material.PUMPKIN, 4));
        recipes.add(emeraldTrade(new ItemStack(Material.EMERALD),
                Material.POTATO, 16));
        recipes.add(emeraldTrade(new ItemStack(Material.EMERALD),
                Material.STICK, 32));
        recipes.add(emeraldTrade(new ItemStack(Material.EMERALD),
                Material.CARROT, 16));
        v.setRecipes(recipes);
    }

    // ------------------------------------------------------------------
    // Wither VFX + summon — prog.sk:349
    // ------------------------------------------------------------------
    /**
     * {@code witherVFX(loc, maxLightning)} — prog.sk:349. Every iteration
     * waits one tick (Skript {@code wait 1 tick} at the loop bottom); the
     * caller continues via {@code onDone} after iteration 100.
     */
    public static void witherVFX(org.bukkit.Location base, int maxLightning, Runnable onDone) {
        org.bukkit.Location rodLoc = base.clone().add(0, 0.2, 0);
        SpeedGemFeature.expandingRod(rodLoc, 1.1, 12);
        SpeedGemFeature.expandingCloud(rodLoc, 1.1, 4.5);

        int[] iteration = {1};
        int[] lightningCount = {0};
        Runnable[] step = {null};
        step[0] = () -> {
            int it = iteration[0];
            World w = base.getWorld();
            if (w != null) {
                if (it <= 5) {
                    org.bukkit.Location from = base.clone().add(0, (it - 1) * 2, 0);
                    org.bukkit.Location to = base.clone().add(0, it * 2, 0);
                    SpeedGemFeature.lightningLine(from, to, 1);
                } else {
                    org.bukkit.Location above = base.clone().add(0, 10, 0);
                    w.spawnParticle(Particle.DUST_COLOR_TRANSITION, above, 8,
                            1.42, 0.57, 1.42, 0,
                            new Particle.DustTransition(Color.fromRGB(102, 19, 19),
                                    Color.fromRGB(94, 6, 6), 6f));
                    w.spawnParticle(Particle.DUST_COLOR_TRANSITION, above, 8,
                            1.42, 0.57, 1.42, 0,
                            new Particle.DustTransition(Color.fromRGB(99, 51, 51),
                                    Color.fromRGB(138, 84, 35), 7f));
                    w.spawnParticle(Particle.ELECTRIC_SPARK, above, 15,
                            1.7, 0.68, 1.7, 0);
                    w.spawnParticle(Particle.FALLING_LAVA, above, 10,
                            1.42, 0, 1.42, 0);

                    if (Math.floorMod(it - 6, 15) == 0 && lightningCount[0] != maxLightning) {
                        lightningCount[0] += 2;
                        soundAt(above, "entity.lightning_bolt.thunder", 3f, 1.3f);
                        soundAt(above, "entity.zombie_villager.cure", 1f, 1.1f);
                        if (maxLightning > 1) {
                            ThreadLocalRandom rnd = ThreadLocalRandom.current();
                            Vector v = new Vector(rnd.nextInt(1, 3), rnd.nextInt(1, 3),
                                    rnd.nextInt(1, 3)).normalize();
                            v.multiply(rnd.nextDouble(0, 1.66));
                            v.setY(10);
                            soundAt(above, "entity.zombie_villager.cure", 1f, 1.1f);
                            SpeedGemFeature.lightning(base.clone().add(v),
                                    new Vector(0, -1, 0), true, 12);
                            SpeedGemFeature.lightning(above,
                                    new Vector(0, -1, 0), true, 12);
                        } else {
                            SpeedGemFeature.lightning(above,
                                    new Vector(0, -1, 0), true, 12);
                            soundAt(above, "entity.zombie_villager.cure", 1f, 1.1f);
                            SpeedGemFeature.expandingCloud(rodLoc, 1.1, 4.5);
                            SpeedGemFeature.expandingRod(rodLoc, 1.1, 12);
                        }
                    }
                }
            }
            iteration[0]++;
            if (iteration[0] <= 100) {
                later(1, step[0]);
            } else if (onDone != null) {
                onDone.run();
            }
        };
        step[0].run();
    }

    /** {@code /wither} — prog.sk:383 (VFX runs to completion first, as Skript). */
    static void runWither() {
        runWither(null);
    }

    static void runWither(CommandSender sender) {
        org.bukkit.Location jigsaw = Vars.getLocation("Jigsaw");
        if (jigsaw == null || jigsaw.getWorld() == null) {
            if (sender != null) {
                Text.send(sender, "&cWither location is not set! Run &e/set-wither &cfirst.");
            }
            return;
        }
        org.bukkit.Location l = jigsaw.clone();
        witherVFX(l, 12, () -> {
            World w = l.getWorld();
            if (w == null) {
                return;
            }
            l.getBlock().setType(Material.AIR);
            Vars.delete("Jigsaw");
            w.createExplosion(l, 1.4f);
            Wither wither = w.spawn(l, Wither.class);
            var witherHp = wither.getAttribute(Attribute.MAX_HEALTH);
            if (witherHp != null) {
                witherHp.setBaseValue(800.0); // Skript 400 hearts = 800 HP
                wither.setHealth(witherHp.getValue());
            }
            wither.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING,
                    30 * 60 * 20, 0));
            broadcast("&4The Wither Appeared");
            int[] n = {0};
            Runnable[] tp = {null};
            tp[0] = () -> {
                if (!wither.isValid()) {
                    return;
                }
                wither.teleport(l);
                n[0]++;
                if (n[0] < 70) {
                    later(2, tp[0]);
                }
            };
            tp[0].run();
        });
    }

    /** Wither-death drops — prog.sk:403. */
    private static void witherDeathDrops(org.bukkit.Location victim) {
        dropSequence(victim, "upgrader", 3, () ->
                dropSequence(victim, "trader", 5, () ->
                        dropSequence(victim, "Bliss.Revive.2", 2, () ->
                                dropSequence(victim, "Bliss.Repair.4", 2, null))));
    }

    private static void dropSequence(org.bukkit.Location victim, String key,
                                     int count, Runnable next) {
        if (count <= 0) {
            if (next != null) {
                next.run();
            }
            return;
        }
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int var1 = rnd.nextInt(-5, 6);
        int var2 = rnd.nextInt(-5, 6);
        double yaw = Math.toRadians(victim.getYaw());
        // "to the left" / "infront of the victim"
        double leftX = Math.cos(yaw);
        double leftZ = Math.sin(yaw);
        double fwdX = -Math.sin(yaw);
        double fwdZ = Math.cos(yaw);
        org.bukkit.Location off = victim.clone()
                .add(leftX * var1 + fwdX * var2, 0, leftZ * var1 + fwdZ * var2);
        Object template = Vars.getTemp(key);
        if (template instanceof ItemStack item && victim.getWorld() != null) {
            victim.getWorld().dropItemNaturally(off, item.clone());
        }
        later(2, () -> dropSequence(victim, key, count - 1, next));
    }

    // ------------------------------------------------------------------
    // Listener
    // ------------------------------------------------------------------
    private class Handler implements Listener {

        // ---- entity pickup: pitcher pods + EO refresh (prog.sk:56,217) ----
        @EventHandler(ignoreCancelled = true)
        public void onPickup(EntityPickupItemEvent e) {
            ItemStack item = e.getItem().getItemStack();
            if (item.getType() == Material.PITCHER_POD && !(e.getEntity() instanceof Player)) {
                e.setCancelled(true);
                return;
            }
            if (e.getEntity() instanceof Player p && isEnchantedObsidian(item)) {
                later(1, () -> refreshEnchantedObsidianGlow(p));
            }
        }

        // ---- item spawn glow (prog.sk:224) ----
        @EventHandler
        public void onItemSpawn(ItemSpawnEvent e) {
            ItemStack item = e.getEntity().getItemStack();
            if (isEnchantedObsidian(item)) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    GlowingLib.setGlowing(e.getEntity(), p, NamedTextColor.YELLOW);
                }
            }
            String lore = legacyLore(item);
            if (lore.contains("&7DukeDennis")) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    GlowingLib.setGlowing(e.getEntity(), p, NamedTextColor.GREEN);
                }
            }
            if (lore.contains("&7DarrenWatkins")) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    GlowingLib.setGlowing(e.getEntity(), p, NamedTextColor.RED);
                }
            }
            if (lore.contains("&7KaiCenat")) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    GlowingLib.setGlowing(e.getEntity(), p, NamedTextColor.AQUA);
                }
            }
        }

        // ---- join: refresh + SmpStarted gem give (prog.sk:232,247) ----
        @EventHandler
        public void onJoin(PlayerJoinEvent e) {
            Player p = e.getPlayer();
            refreshEnchantedObsidianGlow(p);
            if (on("SmpStarted")
                    && ProgressionConfig.rules().giveGemOnJoinWhenStarted()
                    && Vars.get("NoGem::" + p.getUniqueId()) == null) {
                boolean hasGem = false;
                for (ItemStack it : p.getInventory().getContents()) {
                    if (it != null && Bliss.isGem(it)) {
                        hasGem = true;
                        break;
                    }
                }
                if (!hasGem) {
                    ProgressionConfig.giveStarterGem(p, false);
                }
            }
        }

        // ---- disconnect: remember equipped gem (prog.sk:269) ----
        @EventHandler
        public void onQuit(PlayerQuitEvent e) {
            Player p = e.getPlayer();
            tabNames.release(p);
            releaseProgressionGlow(p);
            obsidianBreakStages.forgetPlayer(p.getUniqueId());
            for (ItemStack it : p.getInventory().getContents()) {
                if (it != null && Bliss.isGem(it)) {
                    Vars.setTemp("g::" + p.getUniqueId(), Bliss.getGem(it));
                    break;
                }
            }
        }

        // ---- inventory click: delayed refresh + merchant used flags ----
        @EventHandler
        public void onClick(InventoryClickEvent e) {
            if (e.getWhoClicked() instanceof Player p) {
                later(1, () -> refreshEnchantedObsidianGlow(p));
            }
            if (e.getView().getTopInventory().getType() != InventoryType.MERCHANT) {
                return;
            }
            if (!(e.getWhoClicked() instanceof Player p)) {
                return;
            }
            String who = (String) Vars.get("trading-with::" + p.getUniqueId());
            ItemStack clicked = e.getCurrentItem();
            if (who == null || clicked == null || clicked.getType() == Material.AIR) {
                return;
            }
            Material m = clicked.getType();
            switch (who) {
                case "duke" -> {
                    if (m == Material.NETHERITE_HELMET) {
                        Vars.set("duke_helmet_used", true);
                    }
                    if (m == Material.NETHERITE_LEGGINGS) {
                        Vars.set("duke_leggings_used", true);
                    }
                    if (m == Material.MACE) {
                        Vars.set("duke_mace_used", true);
                    }
                }
                case "darren" -> {
                    if (m == Material.NETHERITE_CHESTPLATE) {
                        Vars.set("darren_chest_used", true);
                    }
                    if (m == Material.NETHERITE_BOOTS) {
                        Vars.set("darren_boots_used", true);
                    }
                    if (m == Material.MACE) {
                        Vars.set("darren_mace_used", true);
                    }
                }
                case "kai" -> {
                    if (m == Material.NETHERITE_SWORD) {
                        Vars.set("kai_sword_used", true);
                    }
                    if (m == Material.NETHERITE_AXE) {
                        Vars.set("kai_axe_used", true);
                    }
                    if (m == Material.MACE) {
                        Vars.set("kai_mace_used", true);
                    }
                }
                default -> { }
            }
        }

        // ---- inventory drag: delayed refresh (prog.sk:239) ----
        @EventHandler
        public void onDrag(InventoryDragEvent e) {
            if (e.getWhoClicked() instanceof Player p) {
                later(1, () -> refreshEnchantedObsidianGlow(p));
            }
        }

        // ---- drop: delayed refresh (prog.sk:243) ----
        @EventHandler
        public void onDrop(PlayerDropItemEvent e) {
            if (isEnchantedObsidian(e.getItemDrop().getItemStack())) {
                Player p = e.getPlayer();
                later(1, () -> refreshEnchantedObsidianGlow(p));
            }
        }

        // ---- death of player: EO cleanup (prog.sk:250) ----
        @EventHandler
        public void onPlayerDeath(PlayerDeathEvent e) {
            Player victim = e.getEntity();
            removeFromTeamStatic("-team-enchanted-obsidian", victim);
            releaseProgressionGlow(victim);
            obsidianBreakStages.forgetPlayer(victim.getUniqueId());
            Vars.delete("EnchantedObsidianPlayer::" + victim.getUniqueId());
        }

        // ---- block place: EO shulker + Prog1 obsidian gate + skull trigger ----
        @EventHandler(ignoreCancelled = true)
        public void onPlace(BlockPlaceEvent e) {
            Block placed = e.getBlockPlaced();
            if (placed.getType() == Material.OBSIDIAN) {
                if (on("Prog1")
                        && ProgressionConfig.rules().prog1BlockObsidianPlacement()
                        && !isEnchantedObsidian(e.getItemInHand())) {
                    e.setCancelled(true);
                }
            }
            if (placed.getType() == Material.WITHER_SKELETON_SKULL) {
                org.bukkit.Location jigsaw = Vars.getLocation("Jigsaw");
                if (Bliss.sameWorld(placed.getLocation(), jigsaw)
                        && placed.getLocation().distance(jigsaw) <= 2.5) {
                    runWither();
                }
            }
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onObsidianPlaceResult(BlockPlaceEvent e) {
            if (!e.canBuild()) return;
            Location loc = e.getBlockPlaced().getLocation();
            String key = enchantedObsidianKey(loc);
            obsidianPlacements.invalidate(key);
            if (e.getBlockPlaced().getType() != Material.OBSIDIAN
                    || !isEnchantedObsidian(e.getItemInHand())) return;
            Object token = obsidianPlacements.begin(key);
            Player player = e.getPlayer();
            later(1, () -> {
                if (!obsidianPlacements.take(key, token)) return;
                World world = loc.getWorld();
                if (world == null || !world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)
                        || loc.getBlock().getType() != Material.OBSIDIAN) return;
                // Replace a stale tracked marker only once the placement survived.
                cleanupEnchantedObsidianBlock(loc);
                Vars.set("EnchantedObsidianBlock::" + key, true);
                try {
                    Location center = loc.clone().add(0.5, 0.5, 0.5);
                    String style = plugin().getConfig().getString("progression.enchanted-obsidian.visual", "legacy");
                    Entity marker;
                    if (EnchantedObsidianVisualStyle.useItemDisplay(style)) {
                        marker = world.spawn(center, ItemDisplay.class, display -> {
                            display.setItemStack(new ItemStack(Material.OBSIDIAN));
                            display.setGravity(false);
                            display.setInvulnerable(true);
                            display.setPersistent(true);
                            display.addScoreboardTag("enchobi-glow");
                            display.setGlowColorOverride(Color.YELLOW);
                            display.setGlowing(true);
                        });
                    } else {
                        marker = world.spawn(center, Shulker.class, sh -> {
                            sh.setAI(false);
                            sh.setPeek(0f);
                            sh.setGravity(false);
                            sh.setInvulnerable(true);
                            sh.addScoreboardTag("enchobi-glow");
                            sh.setGlowing(true);
                        });
                    }
                    if (marker.isValid()) {
                        if (marker instanceof Shulker) addToTeamStatic("-team-enchanted-obsidian", marker);
                        Vars.set("EnchantedObsidianGlowEntity::" + key, marker.getUniqueId().toString());
                    }
                } catch (RuntimeException ex) {
                    plugin().getLogger().warning("Could not create enchanted obsidian glow: " + ex.getMessage());
                }
                refreshEnchantedObsidianGlow(player);
            });
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onObsidianBreakResult(BlockBreakEvent e) {
            ItemStack stagedDrop = obsidianSecondBreaks.remove(e);
            if (e.isCancelled()) return;
            Location loc = e.getBlock().getLocation();
            String key = enchantedObsidianKey(loc);
            obsidianPlacements.invalidate(key);
            if (e.getBlock().getType() != Material.OBSIDIAN) return;
            if (!on("EnchantedObsidianBlock::" + key)) return;
            Object marker = Vars.get("EnchantedObsidianGlowEntity::" + key);
            // If another listener restored vanilla drops, do not also issue ours.
            ItemStack drop = EnchantedObsidianDropRules.customDrop(stagedDrop != null, e.isCancelled(), e.isDropItems())
                    ? stagedDrop : null;
            // Vanilla removes the block after the event. Do not remove it ourselves:
            // a later protection listener may still cancel the break.
            later(1, () -> {
                World world = loc.getWorld();
                if (world == null || !world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)
                        || !loc.getBlock().getType().isAir()
                        || !on("EnchantedObsidianBlock::" + key)
                        || !Objects.equals(marker, Vars.get("EnchantedObsidianGlowEntity::" + key))) return;
                cleanupEnchantedObsidianBlock(loc);
                if (drop != null) world.dropItemNaturally(loc, drop);
            });
        }

        // ---- block break: two-stage EO break + wither-structure protection ----
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onBreak(BlockBreakEvent e) {
            Block block = e.getBlock();
            Player player = e.getPlayer();
            if (block.getType() == Material.OBSIDIAN) {
                org.bukkit.Location loc = block.getLocation();
                String key = enchantedObsidianKey(loc);
                if (on("EnchantedObsidianBlock::" + key)) {
                    if (player.getGameMode() == org.bukkit.GameMode.CREATIVE) {
                        return; // Cleanup only after other listeners allow the break.
                    }
                    if (obsidianBreakStages.secondHit(player.getUniqueId(), key)) {
                        Object value = Vars.getTemp("enchobi");
                        ItemStack template = value instanceof ItemStack item ? item : null;
                        if (!EnchantedObsidianDropRules.usable(template != null,
                                template == null || template.getType().isAir(),
                                template == null ? 0 : template.getAmount())) {
                            e.setCancelled(true);
                            msg(player, "&cEnchanted obsidian is unavailable; please contact an administrator.");
                            return;
                        }
                        e.setDropItems(false);
                        e.setExpToDrop(0);
                        obsidianSecondBreaks.put(e, template.clone());
                        return;
                    }
                    e.setCancelled(true);
                    return;
                }
            }
            if (block.getType() == Material.SOUL_SAND
                    || block.getType() == Material.WITHER_SKELETON_SKULL) {
                org.bukkit.Location skull = Vars.getLocation("Skull");
                if (Bliss.sameWorld(block.getLocation(), skull)
                        && block.getLocation().distance(skull) <= 5) {
                    e.setCancelled(true);
                }
            }
        }

        // ---- on form of obsidian (prog.sk:258) ----
        @EventHandler(ignoreCancelled = true)
        public void onForm(BlockFormEvent e) {
            if (on("Prog1")
                    && ProgressionConfig.rules().prog1BlockObsidianFormation()
                    && e.getNewState().getType() == Material.OBSIDIAN) {
                e.setCancelled(true);
                e.getBlock().setType(Material.STONE);
            }
        }

        // ---- death of shulker: no shells during Prog1 (prog.sk:207) ----
        // ---- death of wither: phase 2 + ritual drops (prog.sk:403) ----
        // ---- death of villager: soul drops (prog.sk:785) ----
        @EventHandler(ignoreCancelled = true)
        public void onEntityDeath(EntityDeathEvent e) {
            Entity entity = e.getEntity();
            if (entity instanceof Shulker
                    && on("Prog1")
                    && ProgressionConfig.rules().prog1BlockShulkerShells()) {
                e.getDrops().removeIf(i -> i.getType() == Material.SHULKER_SHELL);
                return;
            }
            if (entity instanceof Wither) {
                if (on("Prog1") && ProgressionConfig.rules().autoAdvanceOnWitherKill()) {
                    // Skript: execute console command "prog 2"
                    ProgressionConfig.activatePhase(2, false);
                    witherDeathDrops(entity.getLocation());
                }
                return;
            }
            if (entity instanceof Villager v) {
                String u = v.getUniqueId().toString();
                if (on("duke_dennis::" + u)) {
                    e.getDrops().clear();
                    e.getDrops().add(dukeSoul());
                    Vars.delete("duke_dennis::" + u);
                } else if (on("darren_watkins::" + u)) {
                    e.getDrops().clear();
                    e.getDrops().add(darrenSoul());
                    Vars.delete("darren_watkins::" + u);
                } else if (on("kaicenat::" + u)) {
                    e.getDrops().clear();
                    e.getDrops().add(kaicenatSoul());
                    Vars.delete("kaicenat::" + u);
                }
            }
        }

        // ---- right click: summon trading villagers from souls (prog.sk:655) ----
        @EventHandler
        public void onRightClick(PlayerInteractEvent e) {
            if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
                return;
            }
            if (e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                    && e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            Player p = e.getPlayer();
            ItemStack tool = p.getInventory().getItemInMainHand();
            if (tool == null || tool.getType() == Material.AIR) {
                return;
            }
            String lore = legacyLore(tool);
            String who = null;
            if (lore.contains("&7DukeDennis")) {
                who = "duke";
            } else if (lore.contains("&7DarrenWatkins")) {
                who = "darren";
            } else if (lore.contains("&7KaiCenat")) {
                who = "kai";
            }
            if (who == null) {
                return;
            }
            e.setCancelled(true);
            if (tool.getAmount() > 1) {
                tool.setAmount(tool.getAmount() - 1);
            } else {
                p.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
            }

            Villager.Profession profession = switch (who) {
                case "duke" -> Villager.Profession.TOOLSMITH;
                case "darren" -> Villager.Profession.WEAPONSMITH;
                default -> Villager.Profession.ARMORER;
            };
            World w = p.getWorld();
            org.bukkit.Location spawnLoc = p.getLocation();
            final String soulWho = who;
            Villager v = w.spawn(spawnLoc, Villager.class, vil -> {
                vil.customName(Text.mm("&f" + switch (soulWho) {
                    case "duke" -> "DukeDennis";
                    case "darren" -> "DarrenWatkins";
                    default -> "KaiCenat";
                }));
                vil.setCustomNameVisible(true);
                vil.setProfession(profession);
                vil.setVillagerLevel(5);
                if ("kai".equals(soulWho)) {
                    vil.setAI(true);
                    vil.setPersistent(true);
                }
            });
            org.bukkit.Location loc = p.getLocation();
            Vector dir = loc.getDirection();
            Vector flat = new Vector(dir.getX(), 0, dir.getZ());
            if (flat.lengthSquared() > 0) {
                flat.normalize();
            }
            flat.multiply(0.4);
            v.setVelocity(flat);

            String marker = switch (who) {
                case "duke" -> "duke_dennis";
                case "darren" -> "darren_watkins";
                default -> "kaicenat";
            };
            Vars.set(marker + "::" + v.getUniqueId(), true);
            Vars.set("trading-with::" + p.getUniqueId(), who);

            later(5, () -> {
                if (!v.isValid()) {
                    return;
                }
                switch (soulWho) {
                    case "duke" -> {
                        setupDukeTrades(v);
                        Bliss.openMerchant(p, v);
                    }
                    case "darren" -> {
                        setupDarrenTrades(v);
                        Bliss.openMerchant(p, v);
                    }
                    default -> {
                        setupKaicenatTrades(v);
                        Bliss.openMerchant(p, v);
                    }
                }
            });
        }
    }

    // ------------------------------------------------------------------
    // Random gem give — prog.sk:251 / /prog phases
    // ------------------------------------------------------------------
    private static void giveRandomGem(Player p, boolean joinedGrace) {
        String gem = switch (ThreadLocalRandom.current().nextInt(1, 9)) {
            case 1 -> "strength";
            case 2 -> "speed";
            case 3 -> "fire";
            case 4 -> "life";
            case 5 -> "puff";
            case 6 -> "wealth";
            case 7 -> "astra";
            default -> "flux";
        };
        Object template = Vars.getTemp("gem::" + gem + "::1::5");
        if (template instanceof ItemStack item) {
            p.getInventory().addItem(item.clone());
        }
        if (joinedGrace) {
            Vars.set("joined::" + p.getUniqueId(), true);
            Vars.set("grace::" + p.getUniqueId(), 300);
        }
    }

    private static boolean playerHasGem(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && Bliss.isGem(it)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Commands
    // ------------------------------------------------------------------
    /** {@code /prog <1|2|3|4|5|reset|status|border|reload>} — prog.sk:276. */
    private class ProgCommand implements CommandHandler {

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (args.length == 0) {
                ProgressionConfig.sendStatus(sender);
                return true;
            }
            String a = args[0].toLowerCase(Locale.ROOT);
            switch (a) {
                case "reset" -> {
                    ProgressionConfig.resetProgression();
                    Text.send(sender, "<##FFD773>🔮 &eProgression has been reset.");
                    return true;
                }
                case "status", "info" -> {
                    ProgressionConfig.sendStatus(sender);
                    return true;
                }
                case "reload" -> {
                    ProgressionConfig.reloadAll(sender);
                    return true;
                }
                case "border" -> {
                    return ProgressionConfig.handleBorderCommand(sender, args, 1);
                }
                default -> {
                    int phase = ProgressionConfig.parsePhaseNumber(a);
                    if (phase < 0) {
                        return false;
                    }
                    ProgressionConfig.activatePhase(phase, false);
                    return true;
                }
            }
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            if (args.length <= 1) {
                return List.of("1", "2", "3", "4", "5", "reset", "status", "border", "reload");
            }
            if ("border".equalsIgnoreCase(args[0])) {
                return ProgressionConfig.tabCompleteBorder(args, 1);
            }
            return List.of();
        }
    }

    /** {@code /villagersoul [<text>]} — prog.sk:130. */
    private class VillagerSoulCommand implements CommandHandler {

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use /villagersoul.");
                return true;
            }
            if (!(sender instanceof Player p)) {
                Text.send(sender, "&cRun /villagersoul in game.");
                return true;
            }
            if (args.length == 0) {
                giveSoul(p, 1);
                giveSoul(p, 2);
                giveSoul(p, 3);
                Text.send(p, "&aGave all 3 Villager Soul items.");
                return true;
            }
            String low = args[0].toLowerCase(Locale.ROOT);
            boolean gave = false;
            if (low.contains("dukedennis") || low.contains("duke") || low.equals("1")) {
                giveSoul(p, 1);
                gave = true;
            }
            if (low.contains("darrenwatkins") || low.contains("darren") || low.equals("2")) {
                giveSoul(p, 2);
                gave = true;
            }
            if (low.contains("kaicenat") || low.contains("kai") || low.equals("3")) {
                giveSoul(p, 3);
                gave = true;
            }
            if (gave) {
                Text.send(p, "&aGave Villager Soul (&f" + args[0] + "&a).");
            } else {
                Text.send(p, "&cUnknown soul &f" + args[0]
                        + "&c. Use: DukeDennis, DarrenWatkins, or KaiCenat");
            }
            return true;
        }

        private void giveSoul(Player p, int index) {
            Object soul = Vars.get("Villager.Soul." + index);
            if (soul instanceof ItemStack item) {
                p.getInventory().addItem(item.clone());
            }
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            if (args.length <= 1) {
                return com.blissmp.commands.CommandManager.filter(
                        List.of("DukeDennis", "DarrenWatkins", "KaiCenat"),
                        args.length == 1 ? args[0] : "");
            }
            return List.of();
        }
    }

    /** {@code /giveobsidian} — prog.sk:211. */
    private class GiveObsidianCommand implements CommandHandler {

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use /giveobsidian.");
                return true;
            }
            if (!(sender instanceof Player p)) {
                Text.send(sender, "&cRun /giveobsidian in game.");
                return true;
            }
            Object enchobi = Vars.getTemp("enchobi");
            if (enchobi instanceof ItemStack item) {
                p.getInventory().addItem(item.clone());
                Text.send(p, "&aGave Enchanted Obsidian.");
            } else {
                Text.send(p, "&cEnchanted Obsidian item template is not loaded.");
            }
            refreshEnchantedObsidianGlow(p);
            return true;
        }
    }

    /** {@code /set-wither} — prog.sk:320. */
    private class SetWitherCommand implements CommandHandler {

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!(sender instanceof Player p)) {
                return true;
            }
            org.bukkit.Location soul1 = p.getLocation().clone();
            org.bukkit.Location jigsaw = soul1.clone().add(0, 1, 0);
            org.bukkit.Location soul2 = jigsaw.clone().add(0, 0, -1); // north
            org.bukkit.Location skull = jigsaw.clone().add(0, 1, 0);
            org.bukkit.Location soul3 = jigsaw.clone().add(0, 0, 1);  // south
            org.bukkit.Location skull1 = soul2.clone().add(0, 1, 0);
            org.bukkit.Location skull2 = soul3.clone().add(0, 1, 0);

            Vars.set("Jigsaw", jigsaw);
            Vars.set("Skull", skull);
            later(5, () -> {
                soul1.getBlock().setType(Material.SOUL_SAND);
                soul2.getBlock().setType(Material.SOUL_SAND);
                soul3.getBlock().setType(Material.SOUL_SAND);
                later(10, () -> {
                    skull1.getBlock().setType(Material.WITHER_SKELETON_SKULL);
                    skull2.getBlock().setType(Material.WITHER_SKELETON_SKULL);
                    Block jigsawBlock = jigsaw.getBlock();
                    jigsawBlock.setType(Material.JIGSAW, false);
                    if (jigsawBlock.getBlockData() instanceof Jigsaw jigsawData) {
                        jigsawData.setOrientation(Orientation.UP_SOUTH);
                        jigsawBlock.setBlockData(jigsawData, false);
                    }
                    Text.send(p, "&aWither shrine set! Place a Wither Skeleton Skull on top or run &e/wither&a.");
                });
            });
            return true;
        }
    }

    /** {@code /wither} — prog.sk:383. */
    private class WitherCommand implements CommandHandler {

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            runWither(sender);
            return true;
        }
    }

    /** {@code /resetduke|resetdarren|resetkai} — prog.sk:800. */
    private class ResetTradesCommand implements CommandHandler {

        private final String who;

        ResetTradesCommand(String who) {
            this.who = who;
        }

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            String marker;
            String message;
            switch (who) {
                case "duke" -> {
                    Vars.delete("duke_helmet_used");
                    Vars.delete("duke_leggings_used");
                    Vars.delete("duke_mace_used");
                    marker = "duke_dennis";
                    message = "&aDukeDennis trades reseted????";
                }
                case "darren" -> {
                    Vars.delete("darren_chest_used");
                    Vars.delete("darren_boots_used");
                    Vars.delete("darren_mace_used");
                    marker = "darren_watkins";
                    message = "&aDarrenWatkins trades reset!";
                }
                default -> {
                    Vars.delete("kai_sword_used");
                    Vars.delete("kai_axe_used");
                    Vars.delete("kai_mace_used");
                    marker = "kaicenat";
                    message = "&aKaiCenat trades reset!";
                }
            }
            for (World w : Bukkit.getWorlds()) {
                for (Entity e : w.getEntities()) {
                    if (e instanceof Villager v && on(marker + "::" + v.getUniqueId())) {
                        v.remove();
                        Vars.delete(marker + "::" + v.getUniqueId());
                    }
                }
            }
            if (sender instanceof Player p) {
                msg(p, message);
            } else {
                sender.sendMessage(Text.mm(message));
            }
            return true;
        }
    }
}
