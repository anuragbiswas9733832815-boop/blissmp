package com.blissmp.features.vows;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.features.gems.speed.SpeedGemFeature;
import com.blissmp.features.gems.flux.FluxFeature;
import com.blissmp.features.gems.StrengthFeature;
import com.blissmp.features.gems.FireGemFeature;
import com.blissmp.features.gems.PuffFeature;
import com.blissmp.features.gems.WealthGemFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.entity.Entity;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Gem-vow assignment and binding core; unported abilities are never silently activated. */
public final class GemVowFeature implements Feature, Listener {
    private final StrengthFeature strength;
    private final PuffFeature puff;
    private final PuffVowPassives puffPassives = new PuffVowPassives();
    private final LifeVowPassives lifePassives = new LifeVowPassives();
    private final FireFluxVowPassives fireFluxPassives = new FireFluxVowPassives();
    private final FireVowPickup firePickup = new FireVowPickup();
    private final WealthVowPassives wealthPassives = new WealthVowPassives();
    public GemVowFeature(StrengthFeature strength, PuffFeature puff) { this.strength = strength; this.puff = puff; }
    private final Map<UUID, Integer> lastBindTick = new HashMap<>();
    private BukkitTask dolphinTask;
    @Override public String name() { return "Binding Vows/-vowcore.sk"; }
    @Override public void enable(BlissMP plugin) {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getPluginManager().registerEvents(wealthPassives, plugin);
        Bukkit.getPluginManager().registerEvents(puffPassives, plugin);
        Bukkit.getPluginManager().registerEvents(lifePassives, plugin);
        Bukkit.getPluginManager().registerEvents(fireFluxPassives, plugin);
        Bukkit.getPluginManager().registerEvents(firePickup, plugin);
        plugin.getCommands().register(vowCommand(), "vow", "gemvows", "vowbinds");
        plugin.getCommands().register(assignCommand(), "gemvow");
        dolphinTask = Bukkit.getScheduler().runTaskTimer(plugin, GemVowFeature::dolphinPulse, 2L, 2L);
    }
    @Override public void disable() {
        if (dolphinTask != null) dolphinTask.cancel();
        dolphinTask = null;
        HandlerList.unregisterAll(this);
        HandlerList.unregisterAll(wealthPassives);
        HandlerList.unregisterAll(puffPassives);
        HandlerList.unregisterAll(lifePassives);
        HandlerList.unregisterAll(fireFluxPassives);
        HandlerList.unregisterAll(firePickup);
        firePickup.clear();
        puffPassives.clear();
        wealthPassives.clear();
        lastBindTick.clear();
    }
    private static void dolphinPulse() {
        if (!Boolean.TRUE.equals(Vars.getTemp("-speed::dolphingrace"))) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!"speed".equals(vow(player)) || Bliss.isDisabled(player) || !player.isSwimming()) continue;
            ItemStack boots = player.getInventory().getBoots();
            if (boots != null && boots.containsEnchantment(Enchantment.DEPTH_STRIDER)) continue;
            Location at = player.getLocation().add(0, 0.2, 0)
                    .subtract(player.getLocation().getDirection().multiply(0.5));
            player.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0,
                    new Particle.DustOptions(Color.fromRGB(254, 253, 23), 1));
            PotionEffect current = player.getPotionEffect(PotionEffectType.DOLPHINS_GRACE);
            if (current == null || current.getDuration() <= 15)
                player.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, 40, 0));
        }
    }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBloodthorns(EntityDamageByEntityEvent event) {
        if (!Boolean.TRUE.equals(Vars.getTemp("-strength::bloodthorns"))) return;
        if (!(event.getDamager() instanceof Player attacker) || !(event.getEntity() instanceof Player victim)
                || attacker.equals(victim) || !"strength".equals(vow(attacker)) || Bliss.isDisabled(attacker)) return;
        event.setDamage(event.getDamage() + GemVowRules.bloodthornsDamage(attacker.getHealth()));
    }
    private static String vow(Player player) {
        String gem = GemVowRules.normalized(Vars.getString("vow::of::" + player.getUniqueId(), ""));
        return GemVowRules.gem(gem) ? gem : "";
    }
    private static String bindKey(UUID player, String gem, String ability) { return "VowBind::" + player + "::" + gem + "::" + ability; }
    private static String bind(Player player, String gem, String ability) {
        return GemVowRules.normalized(Vars.getString(bindKey(player.getUniqueId(), gem, ability), "command"));
    }
    private static boolean eligible(Player player) { return !Bliss.isDisabled(player) && player.getGameMode() != GameMode.SPECTATOR; }
    private boolean cast(Player player, String gem, String ability) {
        return cast(player, gem, ability, player.getTargetEntity(5));
    }
    private boolean cast(Player player, String gem, String ability, Entity target) {
        if (!GemVowRules.ability(gem, ability)) { Text.send(player, "&cThat is not an ability of your vow."); return false; }
        if (!GemVowRules.implemented(gem, ability)) { Text.send(player, "&cThat vow ability has not been ported yet."); return false; }
        if (!eligible(player)) { Text.send(player, "&cYou cannot use vow abilities right now."); return false; }
        if (gem.equals("strength")) {
            switch (ability) {
                case "bounty" -> strength.castVowBounty(player);
                case "frailer" -> strength.castVowFrailer(player, target);
                case "nullify" -> strength.castVowNullify(player);
                case "chad" -> strength.castVowChad(player);
                default -> { return false; }
            }
            return true;
        }
        if (gem.equals("puff")) {
            switch (ability) {
                case "dash" -> puff.castVowDash(player);
                case "bash" -> puff.castVowBash(player, target);
                case "groupbash" -> puff.castVowGroupBash(player);
                default -> { return false; }
            }
            return true;
        }
        if (gem.equals("fire")) {
            if (!ability.equals("fireball")) return false;
            FireGemFeature.castVowFireball(player);
            return true;
        }
        if (gem.equals("flux")) {
            switch (ability) {
                case "burst" -> FluxFeature.castVowBurst(player);
                case "overdrive" -> FluxFeature.castVowOverdrive(player, target);
                case "ground" -> FluxFeature.castVowGround(player, target);
                case "charge" -> FluxFeature.toggleVowCharging(player);
                case "watts" -> FluxFeature.openVowWattDeposit(player);
                default -> { return false; }
            }
            return true;
        }
        if (gem.equals("wealth")) {
            switch (ability) {
                case "pockets" -> WealthGemFeature.openPockets(player);
                case "itemlock" -> WealthGemFeature.castVowItemLock(player);
                case "unfortunate" -> WealthGemFeature.castVowUnfortunate(player, target);
                case "amplify" -> WealthGemFeature.castVowAmplify(player);
                case "richrush" -> WealthGemFeature.castVowRichRush(player);
                default -> { return false; }
            }
            return true;
        }
        if (!gem.equals("speed")) return false;
        switch (ability) {
            case "terminal" -> SpeedGemFeature.castVowTerminal(player);
            case "blur" -> SpeedGemFeature.castVowBlur(player);
            case "storm" -> SpeedGemFeature.castVowStorm(player);
            case "maxstorm" -> SpeedGemFeature.castVowMaxStorm(player);
            default -> { return false; }
        }
        return true;
    }
    private boolean fire(Player player, String trigger) {
        return fire(player, trigger, player.getTargetEntity(5));
    }
    private boolean fire(Player player, String trigger, Entity target) {
        String gem = vow(player);
        if (gem.isEmpty() || !eligible(player)) return false;
        int tick = Bukkit.getCurrentTick();
        Integer last = lastBindTick.get(player.getUniqueId());
        if (last != null && tick - last < 4) return false;
        for (String ability : GemVowRules.abilities(gem)) {
            if (GemVowRules.implemented(gem, ability) && trigger.equals(bind(player, gem, ability))) {
                lastBindTick.put(player.getUniqueId(), tick);
                return cast(player, gem, ability, target);
            }
        }
        return false;
    }
    private boolean hit(Player player, Entity target) {
        if (player.isSneaking() && fire(player, "shift_hit", target)) return true;
        Material material = player.getInventory().getItemInMainHand().getType();
        if (material.isAir()) return fire(player, "fist", target);
        if (Bliss.isSword(player.getInventory().getItemInMainHand())) return fire(player, "sword", target);
        return false;
    }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && !player.equals(event.getEntity())
                && event.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK) hit(player, event.getEntity());
    }
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action == Action.LEFT_CLICK_AIR) { hit(event.getPlayer(), event.getPlayer().getTargetEntity(5)); return; }
        if ((action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) || !event.getPlayer().isSneaking()) return;
        // Paper may mark right-click-air as denied because vanilla predicts no action.
        // A denied block interaction, however, must still respect protection plugins.
        if (action == Action.RIGHT_CLICK_BLOCK && (event.useItemInHand() == Event.Result.DENY
                || event.useInteractedBlock() == Event.Result.DENY)) return;
        if (fire(event.getPlayer(), "shift_right")) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (player.isSneaking() && fire(player, "shift_offhand") || fire(player, "offhand")) event.setCancelled(true);
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { lastBindTick.remove(event.getPlayer().getUniqueId()); }
    private static void list(Player player, String gem) {
        Text.send(player, "&6" + gem + " vow abilities &7(click a ported ability to choose its trigger):");
        for (String ability : GemVowRules.abilities(gem)) {
            boolean available = GemVowRules.implemented(gem, ability);
            Component line = Component.text((available ? "[" + ability + "]" : ability + " (not ported)") + " -> " + bind(player, gem, ability));
            if (available) line = line.clickEvent(ClickEvent.runCommand("/vow pick " + ability));
            player.sendMessage(line);
        }
        Text.send(player, "&7/vow cast <ability> | /vow set <ability> <trigger> | /vow reset");
    }
    private CommandManager.CommandHandler vowCommand() {
        return new CommandManager.CommandHandler() {
            @Override public boolean execute(CommandSender sender, String label, String[] args) {
                if (!(sender instanceof Player player)) { Text.send(sender, "&cOnly players can use gem vow bindings."); return true; }
                String gem = vow(player);
                if (gem.isEmpty()) { Text.send(player, "&cYou don't have a gem vow."); return true; }
                if (args.length == 0) { list(player, gem); return true; }
                String action = GemVowRules.normalized(args[0]);
                if (action.equals("reset") && args.length == 1) {
                    Vars.deletePrefix("VowBind::" + player.getUniqueId() + "::" + gem + "::");
                    Text.send(player, "&aVow bindings reset to command only."); return true;
                }
                if (action.equals("pick") && args.length == 2) {
                    String ability = GemVowRules.normalized(args[1]);
                    if (!GemVowRules.ability(gem, ability) || !GemVowRules.implemented(gem, ability)) { Text.send(player, "&cThat ability is unavailable."); return true; }
                    Text.send(player, "&eChoose a trigger for " + ability + ":");
                    for (String trigger : GemVowRules.TRIGGERS)
                        player.sendMessage(Component.text("[" + trigger + "]").clickEvent(ClickEvent.runCommand("/vow set " + ability + " " + trigger)));
                    return true;
                }
                if (action.equals("set") && args.length == 3) {
                    String ability = GemVowRules.normalized(args[1]), trigger = GemVowRules.normalized(args[2]);
                    if (!GemVowRules.ability(gem, ability) || !GemVowRules.trigger(trigger)) { Text.send(player, "&cUnknown ability or trigger."); return true; }
                    if (!GemVowRules.implemented(gem, ability) && !trigger.equals("command")) { Text.send(player, "&cThat ability has not been ported; it cannot be bound yet."); return true; }
                    if (!trigger.equals("command")) for (String other : GemVowRules.abilities(gem))
                        if (!other.equals(ability) && trigger.equals(bind(player, gem, other))) Vars.set(bindKey(player.getUniqueId(), gem, other), "command");
                    Vars.set(bindKey(player.getUniqueId(), gem, ability), trigger);
                    Text.send(player, "&a" + ability + " bound to " + trigger + "."); return true;
                }
                if (action.equals("cast") && args.length == 2) { cast(player, gem, GemVowRules.normalized(args[1])); return true; }
                if (args.length == 1 && GemVowRules.ability(gem, action)) { cast(player, gem, action); return true; }
                Text.send(player, "&eUsage: /vow [cast|pick|set|reset] [ability] [trigger]"); return true;
            }
            @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                if (!(sender instanceof Player player)) return List.of();
                String gem = vow(player);
                if (args.length == 1) { List<String> options = new ArrayList<>(List.of("cast", "pick", "set", "reset")); options.addAll(GemVowRules.abilities(gem)); return CommandManager.filter(options, args[0]); }
                if (args.length == 2 && List.of("cast", "pick", "set").contains(GemVowRules.normalized(args[0]))) return CommandManager.filter(GemVowRules.abilities(gem), args[1]);
                if (args.length == 3 && args[0].equalsIgnoreCase("set")) return CommandManager.filter(GemVowRules.TRIGGERS, args[2]);
                return List.of();
            }
        };
    }
    private static CommandManager.CommandHandler assignCommand() {
        return new CommandManager.CommandHandler() {
            @Override public boolean execute(CommandSender sender, String label, String[] args) {
                if (!sender.isOp() && !sender.hasPermission("op")) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (args.length != 2) { Text.send(sender, "&cUsage: /gemvow <online-player> <gem|none>"); return true; }
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null) { Text.send(sender, "&cThat player is not online."); return true; }
                String selected = GemVowRules.normalized(args[1]);
                String key = "vow::of::" + target.getUniqueId();
                String existing = GemVowRules.normalized(Vars.getString(key, ""));
                if (selected.equals("none") || selected.equals("remove")) {
                    if (!GemVowRules.gem(existing)) { Text.send(sender, "&cThat player has no gem vow; other vows are not changed."); return true; }
                    Vars.delete(key); Vars.delete("vow::name::" + target.getUniqueId());
                    Text.send(target, "&7Your gem vow was lifted."); Text.send(sender, "&aGem vow removed."); return true;
                }
                if (!GemVowRules.gem(selected)) { Text.send(sender, "&cUnknown gem vow."); return true; }
                if (!existing.isEmpty() && !existing.equals(selected)) { Text.send(sender, "&cRemove the existing vow first; linked and custom vows will not be overwritten."); return true; }
                Vars.set(key, selected); Vars.set("vow::name::" + target.getUniqueId(), target.getName());
                Text.send(sender, "&aAssigned " + selected + " vow to " + target.getName() + ".");
                Text.send(target, "&eYour " + selected + " vow is assigned. Use /vow; most abilities are not ported yet."); return true;
            }
            @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                if (!sender.isOp() && !sender.hasPermission("op")) return List.of();
                if (args.length == 1) return CommandManager.filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[0]);
                if (args.length == 2) { List<String> gems = new ArrayList<>(GemVowRules.GEMS); gems.add("none"); gems.add("remove"); return CommandManager.filter(gems, args[1]); }
                return List.of();
            }
        };
    }
}
