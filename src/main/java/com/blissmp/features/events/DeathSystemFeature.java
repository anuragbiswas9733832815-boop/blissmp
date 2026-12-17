package com.blissmp.features.events;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.BlissGemOps;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Conversion of {@code Events and Lore/death_system.sk} — the three death
 * handlers: killer/victim gem energy exchange, the shattered advancement
 * check, and the skull/lightning/wither-sound flourish.
 *
 * <p>Faithful quirks: {@code {NoGem::…}} on either side aborts the exchange;
 * the attacker's inventory is scanned item-by-item <b>without</b> an
 * {@code IsGem} filter (non-gems report energy 0 and still run the
 * {@code ≤ 10} branch); {@code {_ve}} is the last gem of the victim and — per
 * Skript's unset-comparison rules — an unset {@code {_ve}} satisfies
 * {@code is not 0}; gems are stripped from the drops, a tier-2 gem drops an
 * upgrader unless the victim carried a VowGem, and the give-back loop hands
 * the gems back one per tick with the final energy value (vow victims get
 * the VowGem instead). The second handler's 2-second inventory scan runs on
 * the (already emptied) inventory exactly as in the script.</p>
 */
public final class DeathSystemFeature implements Feature {

    private BlissMP plugin;
    private Listener listener;
    private final Map<UUID, List<ItemStack>> pendingRespawnGems = new ConcurrentHashMap<>();

    @Override
    public String name() {
        return "Events and Lore/death_system.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        listener = new DeathListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        pendingRespawnGems.clear();
    }

    // ------------------------------------------------------------------
    // shared helpers
    // ------------------------------------------------------------------

    private static String gemLabel(String gem) {
        if (gem == null) {
            return null;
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
            default -> null;
        };
    }

    /** The {@code {_energymsg}} ladder (energy → status line). */
    private static String energyMsg(int energy) {
        return switch (energy) {
            case 10 -> "<##57FFC7>Pristine &f+ <##96FFD9>5";
            case 9 -> "<##57FFC7>Pristine &f+ <##96FFD9>4";
            case 8 -> "<##57FFC7>Pristine &f+ <##96FFD9>3";
            case 7 -> "<##57FFC7>Pristine &f+ <##96FFD9>2";
            case 6 -> "<##57FFC7>Pristine &f+ <##96FFD9>1";
            case 5 -> "<##57FFC7>Pristine";
            case 4 -> "<##57FF8F>Scratched";
            case 3 -> "<##7958DB>Cracked";
            case 2 -> "<##FFC929>Damaged";
            case 1 -> "<##FF1111>Ruined";
            case 0 -> "&7Broken";
            default -> "N/A";
        };
    }

    /** {@code drop {-energyitem::victim::60} at victim}. */
    private static void dropEnergyBottle(Player victim) {
        Object bottle = Vars.getTemp(
                "energyitem::" + victim.getUniqueId() + "::60");
        if (!(bottle instanceof ItemStack)) {
            bottle = Vars.getTemp("energyitem::none::60");
        }
        if (bottle instanceof ItemStack item) {
            victim.getWorld().dropItemNaturally(victim.getLocation(), item.clone());
        }
    }

    /** Skript {@code is not 0 or 10} — energy outside {0, 10}. */
    private static boolean notZeroOrTen(int energy) {
        return energy != 0 && energy != 10;
    }

    // ------------------------------------------------------------------
    // listener — three `on death of player` handlers
    // ------------------------------------------------------------------

    private final class DeathListener implements Listener {

        // ---- handler 1: gem energy exchange + drops --------------------

        @EventHandler
        public void onDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            Player attacker = victim.getKiller();
            String victimId = victim.getUniqueId().toString();
            Integer[] energyBox = new Integer[1]; // Skript's single {_energy} local

            if (attacker != null) {
                if (Vars.isSet("NoGem::" + victimId)
                        || Vars.isSet("NoGem::" + attacker.getUniqueId())) {
                    return; // stop
                }
                String gem = null;   // {_gem} — last attacker gem name
                Integer ve = null;   // {_ve} — last victim gem energy (persists)
                // {_energy} is one local for the whole trigger (see energyBox)
                for (ItemStack item : attacker.getInventory().getContents()) {
                    if (item == null || item.getType().isAir()) {
                        continue;
                    }
                    String label = gemLabel(Bliss.getGem(item));
                    if (label != null) {
                        gem = label;
                    }
                    Integer energy = Bliss.getEnergy(item);
                    if (energy == null || energy > 10) {
                        continue; // `add 0` no-op
                    }
                    int e = energy;
                    for (ItemStack vItem : victim.getInventory().getContents()) {
                        if (vItem != null && Bliss.isGem(vItem)) {
                            ve = Bliss.getEnergy(vItem);
                            // Skript: unset {_ve} satisfies `is not 0`
                            boolean veNotZero = ve == null || ve != 0;
                            if (notZeroOrTen(e) && veNotZero) {
                                e++;
                            }
                        }
                    }
                    energyBox[0] = e; // last attacker-branch value persists
                    String msg = energyMsg(e);
                    if (notZeroOrTen(e)) {
                        boolean veNotZero = ve == null || ve != 0;
                        if (veNotZero) {
                            Text.send(attacker, "<##B8FFFB>You &agained <##B8FFFB>energy, your "
                                    + (gem == null ? "" : gem)
                                    + " <##B8FFFB>gem is now at " + msg);
                            Bliss.setEnergy(attacker, e);
                        }
                    } else if (e == 10 || e == 0) {
                        boolean veNotZero = ve == null || ve != 0;
                        if (veNotZero) {
                            dropEnergyBottle(victim);
                        }
                    }
                }
            } else {
                // no player attacker: energy bottles for gem drops
                for (ItemStack drop : new ArrayList<>(event.getDrops())) {
                    if (drop != null && Bliss.isGem(drop)) {
                        Integer energy = Bliss.getEnergy(drop);
                        if (energy != null && energy != 0) {
                            dropEnergyBottle(victim);
                        }
                    }
                }
            }

            // victim's gems (from the inventory)
            List<ItemStack> gems = new ArrayList<>();
            for (ItemStack item : victim.getInventory().getContents()) {
                if (item != null && Bliss.isGem(item)) {
                    gems.add(item);
                }
            }
            boolean vow = false;
            for (ItemStack gemItem : gems) {
                if ("VowGem".equals(Bliss.getGem(gemItem))) {
                    vow = true;
                }
            }

            // strip gems from the drops (+ upgrader / energy loss)
            for (ItemStack drop : new ArrayList<>(event.getDrops())) {
                if (drop == null) {
                    continue;
                }
                if (Bliss.isGem(drop)) {
                    event.getDrops().remove(drop); // first occurrence
                    if (Bliss.getTier(drop) == 2 && !vow) {
                        Object upgrader = Vars.getTemp("upgrader");
                        if (upgrader instanceof ItemStack u) {
                            event.getDrops().add(u.clone());
                        }
                    }
                }
                Integer energy = Bliss.getEnergy(drop);
                if (energy != null && energy != 0 && !vow) {
                    int e = energy - 1;
                    String msg = energyMsg(e);
                    if (e >= 0) {
                        Text.send(victim, "<##B8FFFB>You lost &cenergy<##B8FFFB>, your gem is now at " + msg);
                        Vars.set("Energy::" + victimId, e);
                        energyBox[0] = e;
                    }
                } else if (energy != null && energy == 0) {
                    energyBox[0] = 0;
                }
            }

            if (gems.isEmpty()) {
                if (!vow) {
                    Object stored = Vars.get("Energy::" + victimId);
                    Integer energy = stored instanceof Number n ? n.intValue() : null;
                    if (energy != null) {
                        energy = Math.max(0, energy - 1);
                        Vars.set("Energy::" + victimId, energy);
                        String msg = energyMsg(energy);
                        Text.send(victim, "<##B8FFFB>You lost &cenergy<##B8FFFB>, your N/A <##B8FFFB>gem is now at " + msg);
                    } else {
                        // Skript: remove from unset fails → ladder falls to N/A
                        Text.send(victim, "<##B8FFFB>You lost &cenergy<##B8FFFB>, your N/A <##B8FFFB>gem is now at N/A");
                    }
                }
            }

            // give-back loop: build returned gems, deliver on respawn if dead (Paper wipes dead inv on respawn)
            final Integer giveEnergy = energyBox[0];
            final boolean isVow = vow;
            List<ItemStack> toReturn = new ArrayList<>();
            for (ItemStack gemItem : gems) {
                if (!isVow) {
                    String gem = Bliss.getGem(gemItem);
                    String energyPart = giveEnergy == null ? ""
                            : String.valueOf(giveEnergy);
                    Object template = gem != null
                            ? Vars.getTemp("gem::" + gem + "::1::" + energyPart) : null;
                    if (template instanceof ItemStack t) {
                        toReturn.add(t.clone());
                    } else if (Bliss.isMythical(gemItem) || Bliss.isGem(gemItem)) {
                        // Preserve mythical/gold gems that have no gem::<name>::1::<energy> template
                        toReturn.add(gemItem.clone());
                    }
                } else {
                    Object vowItem = Vars.getTemp("Bliss.Fire.Vow");
                    if (vowItem instanceof ItemStack t) {
                        toReturn.add(t.clone());
                    } else {
                        toReturn.add(gemItem.clone());
                    }
                }
            }
            if (!toReturn.isEmpty() && !event.getKeepInventory()) {
                pendingRespawnGems.put(victim.getUniqueId(), toReturn);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (victim.isOnline() && !victim.isDead()) {
                        deliverPendingGems(victim);
                    }
                }, 1L);
            }
        }

        private void deliverPendingGems(Player player) {
            List<ItemStack> items = pendingRespawnGems.remove(player.getUniqueId());
            if (items == null || items.isEmpty()) {
                return;
            }
            for (int i = 0; i < items.size(); i++) {
                ItemStack stack = items.get(i);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline() && !player.isDead()) {
                        Map<Integer, ItemStack> overflow = player.getInventory().addItem(stack.clone());
                        for (ItemStack rem : overflow.values()) {
                            player.getWorld().dropItemNaturally(player.getLocation(), rem);
                        }
                    }
                }, i + 1L);
            }
        }

        @EventHandler
        public void onRespawn(PlayerRespawnEvent event) {
            Player player = event.getPlayer();
            if (pendingRespawnGems.containsKey(player.getUniqueId())) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline() && !player.isDead()) {
                        deliverPendingGems(player);
                    }
                }, 1L);
            }
        }

        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            if (pendingRespawnGems.containsKey(player.getUniqueId()) && !player.isDead()) {
                deliverPendingGems(player);
            }
        }

        // ---- handler 2: shattered advancement (2 seconds later) --------

        @EventHandler
        public void onDeathShattered(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!victim.isOnline()) {
                    return;
                }
                for (ItemStack item : victim.getInventory().getContents()) {
                    if (item != null && Bliss.isGem(item)) {
                        Integer energy = Bliss.getEnergy(item);
                        if (energy != null && energy == 0) {
                            BlissGemOps.advance(victim, "bliss/shattered");
                            break;
                        }
                    }
                }
            }, 40L);
        }

        // ---- handler 3: skull drop, lightning, wither sound ------------

        @EventHandler
        public void onDeathFlourish(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            Location loc = victim.getLocation();

            ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
            var profile = Bukkit.createProfile(victim.getUniqueId(), victim.getName());
            var meta = (SkullMeta) skull.getItemMeta();
            if (meta != null) {
                meta.setPlayerProfile(profile);
                skull.setItemMeta(meta);
            }
            victim.getWorld().dropItemNaturally(loc, skull);

            victim.getWorld().strikeLightningEffect(loc);

            var sound = net.kyori.adventure.sound.Sound.sound(
                    net.kyori.adventure.key.Key.key("entity.wither.spawn"),
                    net.kyori.adventure.sound.Sound.Source.MASTER, 1f, 1f);
            for (Player p : loc.getWorld().getPlayers()) {
                if (p.getLocation().distance(loc) <= 25) {
                    p.playSound(sound, (float) loc.getX(), (float) loc.getY(),
                            (float) loc.getZ());
                }
            }
        }
    }
}
