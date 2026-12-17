package com.blissmp.features;

import com.blissmp.hooks.ConfigTuning;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.advancement.Advancement;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Static gameplay functions converted from {@code Main system/bliss.sk}
 * (gem trading, random gems, curse cleanup, per-tick potion effects and the
 * auto-enchanting pipeline). Skript quirks — including the original's
 * held/offhand mix-ups in {@code AutoEnchanting} — are preserved verbatim.
 */
public final class BlissGemOps {

    private BlissGemOps() {
    }

    /** The eight normal gem keys, in the order the random roll uses them. */
    private static final String[] RANDOM_GEMS = {
            "strength", "speed", "fire", "life", "puff", "wealth", "astra", "flux"
    };

    /** The full gem-name pool {@code gemnames::*} is reset to on every trade. */
    private static final List<Object> GEM_NAME_POOL = List.of(
            "strength", "fire", "speed", "wealth", "flux", "astra", "puff", "life");

    // ------------------------------------------------------------------
    // small helpers
    // ------------------------------------------------------------------

    /** Skript {@code %number%} interpolation: integral doubles render without decimals. */
    static String fmt(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Number n) {
            double d = n.doubleValue();
            if (d % 1 == 0) {
                return String.valueOf((long) d);
            }
            return String.valueOf(d);
        }
        return String.valueOf(value);
    }

    private static Enchantment ench(String key) {
        return RegistryAccess.registryAccess()
                .getRegistry(RegistryKey.ENCHANTMENT)
                .get(NamespacedKey.minecraft(key));
    }

    /** Skript {@code loop-item is not enchanted with a1 or b2 ...} — exact levels. */
    private static boolean notEnchantedWith(ItemStack item, Object... keyLevelPairs) {
        for (int i = 0; i < keyLevelPairs.length; i += 2) {
            Enchantment e = ench(String.valueOf(keyLevelPairs[i]));
            int level = ((Number) keyLevelPairs[i + 1]).intValue();
            if (e != null && item.getEnchantmentLevel(e) == level) {
                return false;
            }
        }
        return true;
    }

    /** Skript {@code enchant loop-item with X <level>}. */
    private static void enchant(ItemStack item, String key, int level) {
        Enchantment e = ench(key);
        if (e != null) {
            item.addUnsafeEnchantment(e, level);
        }
    }

    /** Skript {@code remove1 of X from player's inventory} — decrement first match. */
    private static void removeOne(Player p, ItemStack template) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && !it.getType().isAir() && it.isSimilar(template)) {
                if (it.getAmount() <= 1) {
                    inv.setItem(i, new ItemStack(Material.AIR));
                } else {
                    it.setAmount(it.getAmount() - 1);
                    inv.setItem(i, it);
                }
                return;
            }
        }
    }

    /** Skript {@code give player 1 of X} — add one or drop at the player's feet. */
    private static void giveOne(Player p, ItemStack template) {
        ItemStack one = template.clone();
        one.setAmount(1);
        if (!Bliss.canHold(p, one)) {
            p.getWorld().dropItemNaturally(p.getLocation(), one);
        } else {
            p.getInventory().addItem(one);
        }
    }

    /** Skript {@code add1 to progress of the custom advancement "x" for player}. */
    public static void advance(Player p, String key) {
        // UltimateAdvancementAPI path when the plugin is installed…
        if (com.blissmp.features.events.AdvancementsFeature.addProgress(p, key, 1)) {
            return;
        }
        // …otherwise the vanilla advancement (the Skript effect replaces "/" with ":").
        String normalized = key.replace('/', ':');
        NamespacedKey nk = NamespacedKey.fromString(normalized);
        if (nk == null) {
            return;
        }
        Advancement adv = Bukkit.getAdvancement(nk);
        if (adv == null) {
            return;
        }
        AdvancementProgress progress = p.getAdvancementProgress(adv);
        for (String criteria : progress.getRemainingCriteria()) {
            progress.awardCriteria(criteria);
            break;
        }
    }

    private static void sound(Player p, String key, float volume, float pitch) {
        p.playSound(net.kyori.adventure.sound.Sound.sound(
                net.kyori.adventure.key.Key.key(key),
                net.kyori.adventure.sound.Sound.Source.MASTER, volume, pitch));
    }

    private static Integer energyOf(ItemStack item) {
        return Bliss.getEnergy(item);
    }

    // ------------------------------------------------------------------
    // blissHasRestrictedMythic / gemText / trading functions
    // ------------------------------------------------------------------

    /** Skript: {@code blissHasRestrictedMythic(p)} — inventory scan + mythic flag. */
    public static boolean blissHasRestrictedMythic(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && Bliss.isMythical(it)) {
                return true;
            }
        }
        String uuid = p.getUniqueId().toString();
        return Boolean.TRUE.equals(Vars.get("Mythical::" + uuid))
                && Vars.isSet("Gem::" + uuid)
                && Bliss.isMythical(Vars.getItem("Gem::" + uuid));
    }

    /**
     * Skript: {@code gemText(p, i)} — small-caps colour tag for a gem's type
     * (the {@code {_p}} parameter is unused in the original).
     */
    public static String gemText(Player p, ItemStack i) {
        String gem = Bliss.getGem(i);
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
            default -> "";
        };
    }

    /** Skript: {@code TradingGem(p)} — re-roll every carried gem (shrinking pool). */
    public static void tradingGem(Player p) {
        String uuid = p.getUniqueId().toString();
        List<Integer> gemSlots = new ArrayList<>();
        List<ItemStack> gems = new ArrayList<>();
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && Bliss.isGem(it)) {
                gemSlots.add(i);
                gems.add(it.clone());
            }
        }
        int energyRequired = Math.max(0, Vars.getTempInt("-energyrequired::" + uuid, 0));
        for (int g = 0; g < gems.size(); g++) {
            ItemStack stack = gems.get(g);
            String ggg = Bliss.getGem(stack);
            int tier = Bliss.getGemTier(stack);
            Integer energy = energyOf(stack);
            // remove {_ggg} from {gemnames::uuid::*}
            String poolKey = "gemnames::" + uuid + "::*";
            List<Object> stored = Vars.getList(poolKey);
            List<Object> pool = (stored == null || stored.isEmpty())
                    ? new ArrayList<>(GEM_NAME_POOL) : new ArrayList<>(stored);
            pool.removeIf(v -> String.valueOf(v).equals(ggg));
            Vars.set(poolKey, pool);
            if (pool.isEmpty()) {
                continue;
            }
            Object pick = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
            if (energy == null) {
                continue;
            }
            int finalEnergy = Math.max(1, Math.min(10, energy - energyRequired));
            ItemStack template = (ItemStack) Vars.getTemp(
                    "gem::" + pick + "::" + tier + "::" + finalEnergy);
            if (template != null) {
                inv.setItem(gemSlots.get(g), template.clone());
                Vars.set("Energy::" + uuid, finalEnergy);
            }
        }
        sound(p, "entity.player.levelup", 1f, 1f);
        // Second pass: report the display name of the last gem found.
        String display = null;
        for (ItemStack it : inv.getContents()) {
            if (it == null) {
                continue;
            }
            String current = Bliss.getGem(it);
            if (current == null || current.isEmpty()) {
                continue;
            }
            switch (current) {
                case "auratus":
                    display = "&x&F&A&F&9&C&6&lᴀᴜʀᴀᴛᴜꜱ &x&F&F&D&7&7&3ɢᴇᴍ";
                    break;
                case "energy":
                    display = "<##FFE4AB>ᴇɴᴇʀɢʏ";
                    break;
                case "wealth":
                    display = "<##E9C2FF>ᴡᴇᴀʟᴛʜ";
                    break;
                case "speed":
                    display = "<##8888FF>ꜱᴘᴇᴇᴅ";
                    break;
                case "life":
                    display = "<#FF9696>ʟɪꜰᴇ";
                    break;
                case "strength":
                    display = "<#FF7C7C>ꜱᴛʀᴇɴɢᴛʜ";
                    break;
                case "fire":
                    display = "<#FFA535>ꜰɪʀᴇ";
                    break;
                case "astra":
                    display = "<#E5CBFF>ᴀꜱᴛʀᴀ";
                    break;
                case "flux":
                    display = "<##5ED7FF>ꜰʟᴜx";
                    break;
                case "blood":
                    display = "<#FF6969>ʙʟᴏᴏᴅ";
                    break;
                case "puff":
                    display = "<#B7FFB9>ᴘᴜꜰꜰ";
                    break;
                case "fall":
                    display = "<#EAD0DA>ꜰᴀʟʟ";
                    break;
                case "void":
                    display = "<#B5A9F5>ᴠᴏɪᴅ";
                    break;
                case "crystal":
                    display = "<#58E1FF>ᴄʀʏꜱᴛᴀʟ";
                    break;
                default:
                    display = "<#C7C7C7>ɢᴇᴍ";
                    break;
            }
        }
        Text.send(p, "<#B8FFFB>You have received " + fmt(display)
                + " <##97FF8E>for giving a trader " + fmt(energyRequired) + " energy");
        Vars.setTemp("-energyrequired::" + uuid, 0);
        Vars.set("gemnames::" + uuid + "::*", new ArrayList<>(GEM_NAME_POOL));
    }

    private static Object castInt(Object v) {
        return v;
    }

    /** Skript: {@code RandomGem(p) :: int} — re-roll with a full pool each time. */
    public static void randomGem(Player p) {
        String uuid = p.getUniqueId().toString();
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || !Bliss.isGem(it)) {
                continue;
            }
            String ggg = Bliss.getGem(it);
            int tier = Bliss.getGemTier(it);
            Integer energy = energyOf(it);
            String poolKey = "gemnames::" + uuid + "::*";
            Vars.set(poolKey, new ArrayList<>(GEM_NAME_POOL));
            List<Object> pool = new ArrayList<>(Vars.getList(poolKey));
            pool.removeIf(v -> String.valueOf(v).equals(ggg));
            if (pool.isEmpty() || energy == null) {
                continue;
            }
            Object pick = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
            ItemStack template = (ItemStack) Vars.getTemp(
                    "gem::" + pick + "::" + tier + "::" + energy);
            if (template != null) {
                inv.setItem(i, template.clone());
            }
        }
        sound(p, "entity.player.levelup", 1f, 1f);
        String display = null;
        for (ItemStack it : inv.getContents()) {
            if (it == null) {
                continue;
            }
            String current = Bliss.getGem(it);
            if (current == null) {
                continue;
            }
            switch (current) {
                case "astra":
                    display = "<##A01FFF>&lᴀsᴛʀᴀ";
                    break;
                case "wealth":
                    display = "<##0EC912>&lᴡᴇᴀʟᴛʜ";
                    break;
                case "puff":
                    display = "<##EFEFEF>&lᴘᴜғғ";
                    break;
                case "speed":
                    display = "<##FEFD17>&lsᴘᴇᴇᴅ";
                    break;
                case "life":
                    display = "<##FE04B4>&lʟɪғᴇ";
                    break;
                case "strength":
                    display = "<##F10103>&lsᴛʀᴇɴɢᴛʜ";
                    break;
                case "flux":
                    display = "<##5ED7FF>&lғʟᴜx";
                    break;
                case "fire":
                    display = "<##FE8120>&lғɪʀᴇ";
                    break;
                default:
                    break;
            }
        }
        Text.send(p, "<##FFD773>🔮 <##A4FEF1>You have traded your current gem to "
                + fmt(display));
        Vars.setTemp("-energyrequired::" + uuid, 0);
    }

    /** Skript: {@code givegem(p)} — grants a random tier-1 energy-5 gem when gemless. */
    public static void giveGem(Player p) {
        if (hasGem(p)) {
            return;
        }
        String gem = RANDOM_GEMS[ThreadLocalRandom.current().nextInt(8)];
        ItemStack template = (ItemStack) Vars.getTemp("gem::" + gem + "::1::5");
        if (template != null) {
            p.getInventory().addItem(template.clone());
        }
    }

    /** Skript: {@code tradeGem(p, t, en)} — same roll with caller-chosen tier/energy. */
    public static void tradeGem(Player p, int tier, int energy) {
        if (hasGem(p)) {
            return;
        }
        String gem = RANDOM_GEMS[ThreadLocalRandom.current().nextInt(8)];
        ItemStack template = (ItemStack) Vars.getTemp(
                "gem::" + gem + "::" + tier + "::" + energy);
        if (template != null) {
            p.getInventory().addItem(template.clone());
        }
    }

    private static boolean hasGem(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && Bliss.isGem(it)) {
                return true;
            }
        }
        return false;
    }

    /** Skript: {@code ClearGems(p)}. */
    public static void clearGems(Player p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && Bliss.isGem(it)) {
                removeOne(p, it);
            }
        }
    }

    /** Skript: {@code astraCurseFree(p)}. */
    public static void astraCurseFree(Player p) {
        String uuid = p.getUniqueId().toString();
        Vars.set("AstraNemGem::" + uuid, false);
        Vars.setTemp("-Unbounded::" + uuid, false);
        Vars.setTemp("-UnboundedArmed::" + uuid, false);
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
    }

    // ------------------------------------------------------------------
    // cooldown helpers
    // ------------------------------------------------------------------

    /** Skript: {@code getCampfireCooldown(cooldown) :: text}. */
    public static String getCampfireCooldown(String cooldown) {
        if (ConfigTuning.blocked(cooldown)) {
            return "&cDisabled";
        }
        if (Bliss.canUsePower(cooldown)) {
            return "&aReady!";
        }
        int cs = Bliss.getCooldownSeconds(cooldown);
        int cm = Bliss.getCooldownMinutes(cooldown);
        String c = null;
        if (cm > 0) {
            c = cs < 1 ? "&a" + cm + "m" : "&a" + cm + "m " + cs + "s";
        }
        if (cm < 1 && cs > 0) {
            c = "&a" + cs + "s";
        }
        if (c == null) {
            c = "&aReady!";
        }
        return c;
    }

    private static final String[] HEAL_COOLDOWNS = {
            "Unfortunate", "RichRush", "DoubleJump", "Fireball", "Crisp",
            "Campfire", "CampfireActive", "CampfireActive1", "CampfireActive2",
            "CampfireActive3", "Blur", "Thunder", "SpeedStorm", "KineticBurst",
            "EnergyBeam", "KineticOverdrive", "Dash", "BreezyBash",
            "Autoenchanting", "Daggers", "Drift", "Astral", "Disabled",
            "BloodLinking", "BloodRitual"
    };

    /** Skript: {@code SpeedStormRecharge(p)} — cloud charge ticker (1 s loop). */
    public static void speedStormRecharge(Player p) {
        String uuid = p.getUniqueId().toString();
        if (!Vars.isTempSet("-Clouds::" + uuid)) {
            Vars.setTemp("-Clouds::" + uuid, 3);
        }
        int clouds = Vars.getTempInt("-Clouds::" + uuid, 3);
        if (clouds < 3) {
            if (!Vars.isTempSet("-CloudRecharge::" + uuid)) {
                Vars.setTemp("-CloudRecharge::" + uuid, 20);
            }
            int recharge = Vars.getTempInt("-CloudRecharge::" + uuid, 20) - 1;
            if (recharge <= 0) {
                clouds += 1;
                recharge = 20;
                Vars.setTemp("-Clouds::" + uuid, clouds);
                Text.send(p, "<#FF8A8A>☁ You recharged a cloud! &7(" + clouds + "/3)");
            }
            Vars.setTemp("-CloudRecharge::" + uuid, recharge);
        } else {
            Vars.deleteTemp("-CloudRecharge::" + uuid);
        }
    }

    /** Skript: {@code fixCooldowns(p)} — normalise cooldown/temp state (1 s loop). */
    public static void fixCooldowns(Player p) {
        String uuid = p.getUniqueId().toString();
        Object kinetic = Vars.get("fluxKinetic::" + uuid);
        if (!(kinetic instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > 200) {
            Vars.set("fluxKinetic::" + uuid, 0);
        }
        for (String cd : HEAL_COOLDOWNS) {
            String key = cd + "::" + uuid;
            if (!Bliss.doesCooldownExist(key)) {
                Bliss.setDCooldown(key, 0);
            }
        }
        if (!Vars.isTempSet("-HereticMin1::" + uuid)) {
            Vars.setTemp("-HereticMin1::" + uuid, 1);
        }
        if (!Vars.isTempSet("-HereticSec1::" + uuid)) {
            Vars.setTemp("-HereticSec1::" + uuid, 10);
        }
    }

    // ------------------------------------------------------------------
    // AutoEffects — per-tick potion effect application
    // ------------------------------------------------------------------

    private static void applyEffect(Player p, PotionEffectType type, int ticks, int amp) {
        PotionEffect existing = p.getPotionEffect(type);
        if (existing != null && existing.getAmplifier() == amp && existing.getDuration() > 10) {
            return;
        }
        p.addPotionEffect(new PotionEffect(type, ticks, amp, true, false, true));
    }

    private static void dolphinGrace(Player p, int seconds) {
        int ticks = seconds * 20;
        PotionEffect existing = p.getPotionEffect(PotionEffectType.DOLPHINS_GRACE);
        if (existing != null && existing.getAmplifier() == 0 && existing.getDuration() > ticks / 2) {
            return;
        }
        p.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, ticks, 0));
    }

    /** Skript: {@code AutoEffects(p)} — invoked every tick from the join loop. */
    public static void autoEffects(Player p) {
        if (Bliss.isDisabled(p) || !p.isOnline()) {
            return;
        }
        ItemStack gem = null;
        if (Bliss.isGem(p.getInventory().getItemInMainHand())) {
            gem = p.getInventory().getItemInMainHand();
        }
        if (Bliss.isGem(p.getInventory().getItemInOffHand())) {
            gem = p.getInventory().getItemInOffHand();
        }
        if (gem == null) {
            return;
        }
        int tier = Bliss.getGemTier(gem);
        Integer energy = energyOf(gem);
        if (energy == null) {
            return;
        }
        ItemStack boots = p.getInventory().getBoots();
        boolean swimming = p.isSwimming();

        if (tier == 1) {
            if (Bliss.isGemOrGold(gem, "speed")) {
                if (energy > 1) {
                    applyEffect(p, PotionEffectType.SPEED, 20, 0);
                }
                if (energy > 3 && Boolean.TRUE.equals(Vars.getTemp("-speed::dolphingrace")) && swimming) {
                    if (boots == null || boots.getType().isAir()) {
                        dolphinGrace(p, 3);
                    } else if (boots.getEnchantmentLevel(ench("depth_strider")) == 0) {
                        dolphinGrace(p, 3);
                    }
                }
            }
            if (Bliss.isGemOrGold(gem, "strength")) {
                if (energy > 1) {
                    if (Boolean.FALSE.equals(Vars.get("Prog1"))) {
                        applyEffect(p, PotionEffectType.STRENGTH, 20, 0);
                    } else {
                        var attr = p.getAttribute(org.bukkit.attribute.Attribute.ATTACK_DAMAGE);
                        if (attr != null && attr.getBaseValue() != 2.0) {
                            attr.setBaseValue(2);
                        }
                    }
                }
            }
            if (Bliss.isGemOrGold(gem, "wealth")) {
                if (energy > 3) {
                    applyEffect(p, PotionEffectType.HERO_OF_THE_VILLAGE, 20, 0);
                }
                if (energy > 4) {
                    applyEffect(p, PotionEffectType.LUCK, 20, 0);
                }
            }
            if (Bliss.isGemOrGold(gem, "fire")) {
                applyEffect(p, PotionEffectType.FIRE_RESISTANCE, 20, 0);
            }
        } else if (tier == 2) {
            if (Bliss.isGemOrGold(gem, "speed")) {
                if (energy > 1) {
                    int amp = Boolean.TRUE.equals(Vars.get("Prog4")) ? 1 : 0;
                    applyEffect(p, PotionEffectType.SPEED, 20, amp);
                }
                if (energy > 3 && Boolean.TRUE.equals(Vars.getTemp("-speed::dolphingrace")) && swimming) {
                    if (boots == null || boots.getType().isAir()) {
                        dolphinGrace(p, 1);
                    } else if (boots.getEnchantmentLevel(ench("depth_strider")) == 0) {
                        dolphinGrace(p, 1);
                    }
                }
            }
            if (Bliss.isGemOrGold(gem, "strength")) {
                if (energy > 1) {
                    if (Boolean.FALSE.equals(Vars.get("Prog1"))) {
                        int amp = Boolean.TRUE.equals(Vars.get("Prog4")) ? 1 : 0;
                        applyEffect(p, PotionEffectType.STRENGTH, 20, amp);
                    } else {
                        var attr = p.getAttribute(org.bukkit.attribute.Attribute.ATTACK_DAMAGE);
                        if (attr != null && attr.getBaseValue() != 2.0) {
                            attr.setBaseValue(2);
                        }
                    }
                }
            }
            if (Bliss.isGemOrGold(gem, "wealth")) {
                if (energy > 3) {
                    applyEffect(p, PotionEffectType.HERO_OF_THE_VILLAGE, 20, 0);
                }
                if (energy > 4) {
                    applyEffect(p, PotionEffectType.LUCK, 20, 0);
                }
            }
            if (Bliss.isGemOrGold(gem, "fire")) {
                applyEffect(p, PotionEffectType.FIRE_RESISTANCE, 20, 0);
            }
            if (Bliss.isBindingGem(gem)) {
                applyEffect(p, PotionEffectType.FIRE_RESISTANCE, 20, 0);
            }
        }
    }

    // ------------------------------------------------------------------
    // AutoEnchanting — runs every 5 seconds from the join loop
    // ------------------------------------------------------------------

    private interface ItemTest {
        boolean test(ItemStack it);
    }

    private static void enchantPass(Player p, ItemStack source, int tier, ItemTest filter,
                                    EnchantRule... rules) {
        PlayerInventory inv = p.getInventory();
        Integer energy = energyOf(source);
        if (energy == null) {
            return;
        }
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType().isAir() || !filter.test(it)) {
                continue;
            }
            for (EnchantRule rule : rules) {
                rule.apply(it, energy);
            }
            inv.setItem(i, it);
        }
    }

    private interface EnchantRule {
        void apply(ItemStack it, int energy);
    }

    /** Skript: {@code AutoEnchanting(p)} — mirrors the original block-for-block. */
    public static void autoEnchanting(Player p) {
        if ((Boolean.TRUE.equals(Vars.get("Prog1"))
                && com.blissmp.managers.ProgressionConfig.rules().prog1DisableAutoEnchanting())
                || Bliss.isDisabled(p)) {
            return;
        }
        ItemStack held = p.getInventory().getItemInMainHand();
        ItemStack off = p.getInventory().getItemInOffHand();

        // --- puff tier 1 (held, then offhand) ---
        if ("puff".equals(Bliss.getGem(held)) && Bliss.getTier(held) == 1) {
            enchantPass(p, held, 1, it -> it.getType() == Material.BOW, (it, e) -> {
                if (e > 4 && notEnchantedWith(it, "power", 6, "power", 5, "power", 4)) {
                    enchant(it, "power", 3);
                }
                if (e > 3 && notEnchantedWith(it, "power", 6, "power", 5, "power", 4, "power", 3)) {
                    enchant(it, "power", 2);
                }
                if (e > 2 && notEnchantedWith(it, "punch", 3, "punch", 2)) {
                    enchant(it, "punch", 1);
                }
            });
        }
        if ("puff".equals(Bliss.getGem(off)) && Bliss.getTier(off) == 1) {
            enchantPass(p, off, 1, it -> it.getType() == Material.BOW, (it, e) -> {
                if (e > 4 && notEnchantedWith(it, "power", 6, "power", 5, "power", 4)) {
                    enchant(it, "power", 3);
                }
                if (e > 3 && notEnchantedWith(it, "power", 6, "power", 5, "power", 4, "power", 3)) {
                    enchant(it, "power", 2);
                }
                if (e > 2 && notEnchantedWith(it, "punch", 3, "punch", 2)) {
                    enchant(it, "punch", 1);
                }
            });
        }

        // --- puff tier 2 (held, then offhand) ---
        if (Bliss.isWieldingGemOrGold(held, "puff") && Bliss.getTier(held) == 2) {
            enchantPass(p, held, 2, it -> it.getType() == Material.BOW, (it, e) -> {
                if (e > 4 && notEnchantedWith(it, "power", 6)) {
                    enchant(it, "power", 5);
                }
                if (e > 3) {
                    if (notEnchantedWith(it, "power", 6, "power", 5)) {
                        enchant(it, "power", 4);
                    }
                    enchant(it, "punch", 2);
                }
                if (e > 2 && notEnchantedWith(it, "punch", 3, "punch", 2)) {
                    enchant(it, "punch", 1);
                }
            });
        }
        if (Bliss.isWieldingGemOrGold(off, "puff") && Bliss.getTier(off) == 2) {
            enchantPass(p, off, 2, it -> it.getType() == Material.BOW, (it, e) -> {
                if (e > 4 && notEnchantedWith(it, "power", 6)) {
                    enchant(it, "power", 5);
                }
                if (e > 3) {
                    if (notEnchantedWith(it, "power", 6, "power", 5)) {
                        enchant(it, "power", 4);
                    }
                    enchant(it, "punch", 2);
                }
                if (e > 2 && notEnchantedWith(it, "punch", 3, "punch", 2)) {
                    enchant(it, "punch", 1);
                }
            });
        }

        // --- speed tier 1 (offhand only; boots rule reads HELD energy in the original) ---
        if ("speed".equals(Bliss.getGem(off)) && Bliss.getTier(off) == 1) {
            enchantPass(p, off, 1, Bliss::isTool, (it, e) -> {
                if (e > 2 && notEnchantedWith(it, "efficiency", 6, "efficiency", 5,
                        "efficiency", 4, "efficiency", 3)) {
                    enchant(it, "efficiency", 2);
                } else if (e == 2 && notEnchantedWith(it, "efficiency", 6, "efficiency", 5,
                        "efficiency", 4, "efficiency", 3, "efficiency", 2)) {
                    enchant(it, "efficiency", 1);
                }
            });
            enchantPass(p, off, 1, Bliss::isBoots, (it, e) -> {
                Integer heldEnergy = energyOf(p.getInventory().getItemInMainHand());
                if (heldEnergy != null && heldEnergy > 2 && notEnchantedWith(it,
                        "soul_speed", 4, "soul_speed", 3, "soul_speed", 2)) {
                    enchant(it, "soul_speed", 1);
                }
            });
        }

        // --- speed tier 2 (held, then offhand) ---
        if (Bliss.isWieldingGemOrGold(held, "speed") && Bliss.getTier(held) == 2) {
            enchantPass(p, held, 2, Bliss::isTool, (it, e) -> {
                if (e > 4 && notEnchantedWith(it, "efficiency", 6)) {
                    enchant(it, "efficiency", 5);
                }
                if (e == 4 && notEnchantedWith(it, "efficiency", 6, "efficiency", 5)) {
                    enchant(it, "efficiency", 4);
                }
                if (e == 3 && notEnchantedWith(it, "efficiency", 6, "efficiency", 5,
                        "efficiency", 4)) {
                    enchant(it, "efficiency", 3);
                }
                if (e == 2 && notEnchantedWith(it, "efficiency", 6, "efficiency", 5,
                        "efficiency", 4, "efficiency", 3)) {
                    enchant(it, "efficiency", 2);
                }
            });
            enchantPass(p, held, 2, Bliss::isBoots, (it, e) -> {
                if (e > 4 && notEnchantedWith(it, "soul_speed", 4)) {
                    enchant(it, "soul_speed", 3);
                }
                if (e == 4 && notEnchantedWith(it, "soul_speed", 4, "soul_speed", 3)) {
                    enchant(it, "soul_speed", 2);
                }
                if (e == 3 && notEnchantedWith(it, "soul_speed", 4, "soul_speed", 3,
                        "soul_speed", 2)) {
                    enchant(it, "soul_speed", 1);
                }
            });
        }
        if (Bliss.isWieldingGemOrGold(off, "speed") && Bliss.getTier(off) == 2) {
            enchantPass(p, off, 2, Bliss::isTool, (it, e) -> {
                if (e > 4 && notEnchantedWith(it, "efficiency", 6)) {
                    enchant(it, "efficiency", 5);
                }
                if (e == 4 && notEnchantedWith(it, "efficiency", 6, "efficiency", 5)) {
                    enchant(it, "efficiency", 4);
                }
                if (e == 3 && notEnchantedWith(it, "efficiency", 6, "efficiency", 5,
                        "efficiency", 4)) {
                    enchant(it, "efficiency", 3);
                }
                if (e == 2 && notEnchantedWith(it, "efficiency", 6, "efficiency", 5,
                        "efficiency", 4, "efficiency", 3)) {
                    enchant(it, "efficiency", 2);
                }
            });
            enchantPass(p, off, 2, Bliss::isBoots, (it, e) -> {
                if (e > 4 && notEnchantedWith(it, "soul_speed", 4)) {
                    enchant(it, "soul_speed", 3);
                }
                if (e == 4 && notEnchantedWith(it, "soul_speed", 4, "soul_speed", 3)) {
                    enchant(it, "soul_speed", 2);
                }
                if (e == 3 && notEnchantedWith(it, "soul_speed", 4, "soul_speed", 3,
                        "soul_speed", 2)) {
                    enchant(it, "soul_speed", 1);
                }
            });
        }

        // --- wealth (t2 wields + t1 gems, held & offhand) ---
        EnchantRule wealthRule = (it, e) -> {
            if (e > 2) {
                if (notEnchantedWith(it, "mending", 2)) {
                    enchant(it, "mending", 1);
                }
                if (Bliss.isSword(it) && notEnchantedWith(it, "looting", 4)) {
                    enchant(it, "looting", 3);
                }
                if ((Bliss.isPickaxe(it) || Bliss.isAxe(it))
                        && notEnchantedWith(it, "silk_touch", 1, "fortune", 4)) {
                    enchant(it, "fortune", 3);
                }
            }
        };
        ItemTest wealthFilter = it -> Bliss.isTool(it) || Bliss.isArmor(it)
                || Bliss.isShield(it) || Bliss.isElytra(it) || Bliss.isSword(it);
        if (Bliss.isWieldingGemOrGold(held, "wealth") && Bliss.getTier(held) == 2) {
            enchantPass(p, held, 2, wealthFilter, wealthRule);
        }
        if (Bliss.isWieldingGemOrGold(off, "wealth") && Bliss.getTier(off) == 2) {
            enchantPass(p, off, 2, wealthFilter, wealthRule);
        }
        if ("wealth".equals(Bliss.getGem(held)) && Bliss.getTier(held) == 1) {
            enchantPass(p, held, 1, wealthFilter, wealthRule);
        }
        if ("wealth".equals(Bliss.getGem(off)) && Bliss.getTier(off) == 1) {
            enchantPass(p, off, 1, wealthFilter, wealthRule);
        }

        // --- strength (original's tier checks read the opposite hand) ---
        ItemTest weaponFilter = it -> Bliss.isSword(it) || Bliss.isAxe(it);
        if ("strength".equals(Bliss.getGem(held)) && Bliss.getTier(held) == 1) {
            enchantPass(p, held, 1, weaponFilter, (it, e) -> {
                if (notEnchantedWith(it, "sharpness", 3, "sharpness", 4,
                        "sharpness", 5, "sharpness", 6)) {
                    enchant(it, "sharpness", e > 3 ? 2 : 1);
                }
            });
        }
        if ("strength".equals(Bliss.getGem(off)) && Bliss.getTier(off) == 1) {
            enchantPass(p, off, 1, weaponFilter, (it, e) -> {
                if (notEnchantedWith(it, "sharpness", 3, "sharpness", 4,
                        "sharpness", 5, "sharpness", 6)) {
                    enchant(it, "sharpness", e > 3 ? 2 : 1);
                }
            });
        }
        if (Bliss.isWieldingGemOrGold(off, "strength") && Bliss.getTier(held) == 2) {
            enchantPass(p, held, 2, weaponFilter, (it, e) -> {
                if (e > 4 && notEnchantedWith(it, "sharpness", 6)) {
                    enchant(it, "sharpness", 5);
                } else if (e == 4 && notEnchantedWith(it, "sharpness", 6, "sharpness", 5)) {
                    enchant(it, "sharpness", 4);
                } else if (e == 3 && notEnchantedWith(it, "sharpness", 6, "sharpness", 5,
                        "sharpness", 4)) {
                    enchant(it, "sharpness", 3);
                }
            });
        }
        if (Bliss.isWieldingGemOrGold(held, "strength") && Bliss.getTier(off) == 2) {
            enchantPass(p, off, 2, weaponFilter, (it, e) -> {
                if (e > 4 && notEnchantedWith(it, "sharpness", 6)) {
                    enchant(it, "sharpness", 5);
                } else if (e == 4 && notEnchantedWith(it, "sharpness", 6, "sharpness", 5)) {
                    enchant(it, "sharpness", 4);
                } else if (e == 3 && notEnchantedWith(it, "sharpness", 6, "sharpness", 5,
                        "sharpness", 4)) {
                    enchant(it, "sharpness", 3);
                }
            });
        }

        // --- life ---
        ItemTest armourPiece = it -> Bliss.isHelmet(it) || Bliss.isChestplate(it)
                || Bliss.isLeggings(it) || Bliss.isBoots(it);
        if (Bliss.isWieldingGemOrGold(held, "life") && Bliss.getTier(held) == 2) {
            enchantPass(p, held, 2, armourPiece, (it, e) -> {
                if (e > 2 && notEnchantedWith(it, "unbreaking", 4)) {
                    enchant(it, "unbreaking", 3);
                }
            });
        }
        if (Bliss.isWieldingGemOrGold(off, "life") && Bliss.getTier(off) == 2) {
            enchantPass(p, off, 2, armourPiece, (it, e) -> {
                if (e > 2 && notEnchantedWith(it, "unbreaking", 4)) {
                    enchant(it, "unbreaking", 3);
                }
            });
        }
        if ("life".equals(Bliss.getGem(off)) && Bliss.getTier(off) == 1) {
            enchantPass(p, off, 1, armourPiece, (it, e) -> {
                if (e > 2 && notEnchantedWith(it, "unbreaking", 4, "unbreaking", 3,
                        "unbreaking", 2, "unbreaking", 1)) {
                    enchant(it, "unbreaking", 1);
                }
            });
        }
        if ("life".equals(Bliss.getGem(held)) && Bliss.getTier(held) == 1) {
            enchantPass(p, held, 1, it -> true, (it, e) -> {
                if (e > 2 && notEnchantedWith(it, "unbreaking", 4, "unbreaking", 3,
                        "unbreaking", 2, "unbreaking", 1)) {
                    enchant(it, "unbreaking", 1);
                }
            });
        }
    }

    // ------------------------------------------------------------------
    // LifeBlocks / dustparticlering1
    // ------------------------------------------------------------------

    /**
     * Skript: {@code dustparticlering1(pl, r, g, b, h, radius)} — the body
     * references undeclared {@code {_p}} / {@code {_s}}, so every expression
     * evaluates unset and the particle loop runs zero times. The original is a
     * no-op and is preserved as one.
     */
    public static void dustParticleRing1(Object loc, int r, int g, int b, double h, double radius) {
        // no-op — see javadoc
    }

    /**
     * Skript: {@code LifeBlocks(p)} — dead code in the original (never called);
     * ported for completeness. Bare {@code chance of35%} lines are honoured as
     * per-block random guards.
     */
    public static void lifeBlocks(Player p) {
        int radius = 3;
        var center = p.getLocation();
        List<Object> blocks = new ArrayList<>();
        var record = new java.util.LinkedHashMap<String, Material>();
        Material[] roll = {
                Material.DEAD_TUBE_CORAL_BLOCK,
                Material.DEAD_FIRE_CORAL_BLOCK,
                Material.DEAD_BUBBLE_CORAL_BLOCK,
                Material.DEAD_BRAIN_CORAL_BLOCK,
                Material.TUFF
        };
        int cx = center.getBlockX();
        int cy = center.getBlockY();
        int cz = center.getBlockZ();
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int y = cy - radius; y <= cy + radius; y++) {
                for (int z = cz - radius; z <= cz + radius; z++) {
                    var loc = new org.bukkit.Location(center.getWorld(), x, y, z);
                    if (loc.distanceSquared(center) > radius * radius) {
                        continue;
                    }
                    var block = loc.getBlock();
                    if (block.getType() == Material.AIR) {
                        continue;
                    }
                    // wait 1 tick — executed inline (see note in class javadoc)
                    Material original = block.getType();
                    blocks.add(loc);
                    record.put(x + "," + y + "," + z + "," + center.getWorld().getName(), original);
                    Material chosen = Material.DEAD_TUBE_CORAL_BLOCK;
                    ThreadLocalRandom rnd = ThreadLocalRandom.current();
                    if (rnd.nextFloat() < 0.35f) {
                        chosen = Material.DEAD_FIRE_CORAL_BLOCK;
                    }
                    if (rnd.nextFloat() < 0.35f) {
                        chosen = Material.DEAD_BUBBLE_CORAL_BLOCK;
                    }
                    if (rnd.nextFloat() < 0.35f) {
                        chosen = Material.DEAD_BRAIN_CORAL_BLOCK;
                    }
                    if (rnd.nextFloat() < 0.35f) {
                        chosen = Material.TUFF;
                    }
                    block.setType(chosen);
                    Material now = block.getType();
                    if (now == Material.SHORT_GRASS || now == Material.TALL_GRASS) {
                        block.setType(Material.DEAD_BRAIN_CORAL);
                    }
                }
            }
        }
        // wait 5 seconds — restore immediately afterwards in the sync port
        for (Object o : blocks) {
            var loc = (org.bukkit.Location) o;
            String key = loc.getBlockX() + "," + loc.getBlockY() + ","
                    + loc.getBlockZ() + "," + loc.getWorld().getName();
            Material original = record.get(key);
            if (original != null && original != Material.AIR) {
                loc.getBlock().setType(original);
            }
        }
    }
}
