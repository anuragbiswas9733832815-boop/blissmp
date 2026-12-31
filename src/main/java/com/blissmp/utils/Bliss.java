package com.blissmp.utils;

import com.blissmp.hooks.ActionBars;
import com.blissmp.hooks.ConfigTuning;
import com.blissmp.managers.Vars;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Shared function library converted 1:1 from {@code Main system/functions.sk}.
 * Every method documents the original Skript function it implements. Skript
 * {@code options:} became constants ({@link #ARMOR_DURA_MULT},
 * {@link #IFRAME_TICKS}).
 */
public final class Bliss {

    private static final NamespacedKey AWAKENED_GOLD_MARKER = new NamespacedKey("bliss", "awakened_gold_gem");

    /** Skript option {@code armor_dura_mult: 4}. */
    public static final int ARMOR_DURA_MULT = 4;
    /** Skript option {@code iframe_ticks: 0}. */
    public static final int IFRAME_TICKS = 0;

    private static final Set<Material> AXES = Set.of(
            Material.DIAMOND_AXE, Material.IRON_AXE, Material.NETHERITE_AXE,
            Material.GOLDEN_AXE, Material.STONE_AXE, Material.WOODEN_AXE,
            Material.COPPER_AXE);
    private static final Set<Material> PICKAXES = Set.of(
            Material.DIAMOND_PICKAXE, Material.IRON_PICKAXE, Material.NETHERITE_PICKAXE,
            Material.GOLDEN_PICKAXE, Material.STONE_PICKAXE, Material.WOODEN_PICKAXE,
            Material.COPPER_PICKAXE);
    private static final Set<Material> SHOVELS = Set.of(
            Material.DIAMOND_SHOVEL, Material.IRON_SHOVEL, Material.NETHERITE_SHOVEL,
            Material.GOLDEN_SHOVEL, Material.STONE_SHOVEL, Material.WOODEN_SHOVEL,
            Material.COPPER_SHOVEL);
    private static final Set<Material> HOES = Set.of(
            Material.DIAMOND_HOE, Material.IRON_HOE, Material.NETHERITE_HOE,
            Material.GOLDEN_HOE, Material.STONE_HOE, Material.WOODEN_HOE,
            Material.COPPER_HOE);
    private static final Set<Material> SWORDS = Set.of(
            Material.DIAMOND_SWORD, Material.IRON_SWORD, Material.NETHERITE_SWORD,
            Material.GOLDEN_SWORD, Material.STONE_SWORD, Material.WOODEN_SWORD,
            Material.COPPER_SWORD);
    private static final Set<Material> BOOTS = Set.of(
            Material.DIAMOND_BOOTS, Material.IRON_BOOTS, Material.NETHERITE_BOOTS,
            Material.GOLDEN_BOOTS, Material.LEATHER_BOOTS, Material.CHAINMAIL_BOOTS,
            Material.COPPER_BOOTS);
    private static final Set<Material> CHESTPLATES = Set.of(
            Material.DIAMOND_CHESTPLATE, Material.IRON_CHESTPLATE,
            Material.NETHERITE_CHESTPLATE, Material.GOLDEN_CHESTPLATE,
            Material.LEATHER_CHESTPLATE, Material.CHAINMAIL_CHESTPLATE,
            Material.COPPER_CHESTPLATE);
    private static final Set<Material> LEGGINGS = Set.of(
            Material.DIAMOND_LEGGINGS, Material.IRON_LEGGINGS, Material.NETHERITE_LEGGINGS,
            Material.GOLDEN_LEGGINGS, Material.LEATHER_LEGGINGS,
            Material.CHAINMAIL_LEGGINGS, Material.COPPER_LEGGINGS);
    private static final Set<Material> HELMETS = Set.of(
            Material.DIAMOND_HELMET, Material.IRON_HELMET, Material.NETHERITE_HELMET,
            Material.GOLDEN_HELMET, Material.LEATHER_HELMET, Material.CHAINMAIL_HELMET,
            Material.COPPER_HELMET);

    private Bliss() {
    }

    // ==================================================================
    // Gem / mythical detection
    // ==================================================================

    private static String getGemFromMeta(ItemMeta meta) {
        if (meta == null || !meta.hasDisplayName()) {
            return "";
        }
        Component name = meta.displayName();
        if (name == null) {
            return "";
        }
        String s = Text.serialize(name);
        if (s.contains(Text.canonicalNeedle("<##FE8120>&lғɪʀᴇ"))) {
            if (loreContainsMeta(meta, "&f&lʏᴏᴜ ꜰᴇᴇʟ ᴛʜᴇ ᴀɪʀ ɢᴇᴛᴛɪɴɢ")) {
                return "VowGem";
            }
            return "fire";
        }
        if (s.contains(Text.canonicalNeedle("<##5ED7FF>&lғʟᴜx"))) {
            return "flux";
        }
        if (s.contains(Text.canonicalNeedle("<##F10103>&lsᴛʀᴇɴɢᴛʜ"))) {
            return "strength";
        }
        if (s.contains(Text.canonicalNeedle("<##FE04B4>&lʟɪғᴇ"))) {
            return "life";
        }
        if (s.contains(Text.canonicalNeedle("<##FEFD17>&lsᴘᴇᴇᴅ"))) {
            return "speed";
        }
        if (s.contains(Text.canonicalNeedle("<##EFEFEF>&lᴘᴜғғ"))) {
            return "puff";
        }
        if (s.contains(Text.canonicalNeedle("<##0EC912>&lᴡᴇᴀʟᴛʜ"))) {
            return "wealth";
        }
        if (s.contains(Text.canonicalNeedle("<##A01FFF>&lᴀsᴛʀᴀ"))) {
            return "astra";
        }
        // Fallback when display name matches isGem() small-caps keywords but hex/formatting changed
        if (s.contains("ғɪʀᴇ")) {
            if (loreContainsMeta(meta, "&f&lʏᴏᴜ ꜰᴇᴇʟ ᴛʜᴇ ᴀɪʀ ɢᴇᴛᴛɪɴɢ")) {
                return "VowGem";
            }
            if (s.contains("ɢᴇᴍ")) {
                return "fire";
            }
        }
        if (s.contains("ɢᴇᴍ")) {
            if (s.contains("ғʟᴜx")) return "flux";
            if (s.contains("sᴛʀᴇɴɢᴛʜ")) return "strength";
            if (s.contains("ʟɪғᴇ")) return "life";
            if (s.contains("sᴘᴇᴇᴅ")) return "speed";
            if (s.contains("ᴘᴜғғ")) return "puff";
            if (s.contains("ᴡᴇᴀʟᴛʜ")) return "wealth";
            if (s.contains("ᴀsᴛʀᴀ")) return "astra";
        }
        return "";
    }

    private static boolean loreContainsMeta(ItemMeta meta, String needle) {
        if (meta == null || !meta.hasLore()) {
            return false;
        }
        List<Component> lore = meta.lore();
        if (lore == null || lore.isEmpty()) {
            return false;
        }
        return Text.loreLinesContain(Text.serializeLines(lore), needle);
    }

    private static boolean isGoldMeta(ItemMeta meta) {
        if (meta == null) {
            return false;
        }
        if (meta.hasDisplayName()) {
            Component name = meta.displayName();
            if (name != null) {
                String s = Text.serialize(name);
                if (s.contains(Text.canonicalNeedle("&x&8&7&1&6&1&B&lʜᴇʀᴇᴛɪᴄ &x&F&F&D&7&7&3ɢᴇᴍ"))
                        || s.contains(Text.canonicalNeedle("&x&F&A&F&9&C&6&lᴀᴜʀᴀᴛᴜѕ &x&F&F&D&7&7&3ɢᴇᴍ"))
                        || s.contains(Text.canonicalNeedle("&x&F&A&F&9&C&6&lᴀᴜʀᴀᴛᴜꜱ &x&F&F&D&7&7&3ɢᴇᴍ"))) {
                    return false;
                }
            }
        }
        if (!meta.hasLore()) {
            return false;
        }
        List<Component> lore = meta.lore();
        return lore != null && !lore.isEmpty() && isGoldLore(Text.serializeLines(lore));
    }

    private static String goldGemFieldMeta(ItemMeta meta, String key) {
        if (meta == null || !meta.hasLore()) {
            return "";
        }
        List<Component> lore = meta.lore();
        if (lore == null || lore.isEmpty()) {
            return "";
        }
        String needle = key + ":";
        for (Component line : lore) {
            if (Text.contains(line, needle)) {
                return Text.plain(line).replace(needle, "").trim();
            }
        }
        for (int i = 0; i + 1 < lore.size(); i++) {
            String joined = Text.plain(lore.get(i)) + " " + Text.plain(lore.get(i + 1));
            if (joined.contains(needle)) {
                return joined.replace(needle, "").trim();
            }
        }
        return "";
    }

    /** Skript: {@code IsGem(i)}. */
    public static boolean isGem(ItemStack item) {
        if (isAwakenedGoldGem(item)) return true;
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) {
            return false;
        }
        Component name = meta.displayName();
        if (name == null) {
            return false;
        }
        String s = Text.serialize(name);
        boolean hasGem = s.contains("ɢᴇᴍ");
        if (!hasGem) {
            return s.contains("ғɪʀᴇ")
                    && loreContainsMeta(meta, "&f&lʏᴏᴜ ꜰᴇᴇʟ ᴛʜᴇ ᴀɪʀ ɢᴇᴛᴛɪɴɢ ᴡᴀʀᴍᴇʀ ᴀʀᴏᴜɴᴅ ʏᴏᴜ");
        }
        if (s.contains("ғɪʀᴇ") || s.contains("ғʟᴜx") || s.contains("sᴛʀᴇɴɢᴛʜ")
                || s.contains("ʟɪғᴇ") || s.contains("sᴘᴇᴇᴅ") || s.contains("ᴘᴜғғ")
                || s.contains("ᴡᴇᴀʟᴛʜ") || s.contains("ᴀsᴛʀᴀ")) {
            return true;
        }
        return s.contains("ɢᴏʟᴅ") && isGoldMeta(meta);
    }

    /** Skript: {@code getGem(i)} — returns "" where Skript returned an unset value. */
    public static String getGem(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return "";
        }
        return getGemFromMeta(item.getItemMeta());
    }

    /** Skript: {@code getGemTier(i)}. */
    public static int getGemTier(ItemStack item) {
        if (item != null && item.getType() == Material.AMETHYST_SHARD) {
            return 1;
        }
        return 2;
    }

    /** Skript: {@code getTier(i)}. */
    public static int getTier(ItemStack item) {
        if (item != null && item.getType() == Material.AMETHYST_SHARD) {
            return 1;
        }
        return 2;
    }

    /**
     * Skript: {@code getEnergy(i)} — returns the energy 0..10, or {@code null}
     * where Skript's function fell through without a return (unset), which
     * matters for {@code gemNotBroken}'s {@code is not 0} test.
     */
    public static Integer getEnergy(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return 0;
        }
        if (!item.hasItemMeta()) {
            return null;
        }
        String[] lines = Text.serializeLines(loreOf(item));
        if (lines.length == 0) {
            return null;
        }
        if (Text.loreLinesContainAny(lines,
                "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>5&7) ",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>5&7)",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>5)")) {
            return 10;
        }
        if (Text.loreLinesContainAny(lines,
                "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>4&7) ",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>4&7)",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>4)")) {
            return 9;
        }
        if (Text.loreLinesContainAny(lines,
                "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>3&7) ",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>3&7)",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>3)")) {
            return 8;
        }
        if (Text.loreLinesContainAny(lines,
                "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>2&7) ",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>2&7)",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>2)")) {
            return 7;
        }
        if (Text.loreLinesContainAny(lines,
                "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>1&7) ",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>1&7)",
                "&f(<##57FFC7>Pristine&f + <##96FFD9>1)")) {
            return 6;
        }
        if (Text.loreLinesContainAny(lines,
                "&f(<##57FFC7>Pristine&f)",
                "&f(<##57FFC7>Pristine&7) ",
                "&f(<##57FFC7>Pristine&7)")) {
            return 5;
        }
        if (Text.loreLinesContainAny(lines,
                "&f(<##57FF8F>Scratched&f)",
                "&f(<##57FF8F>Scratched&7) ",
                "&f(<##57FF8F>Scratched&7)")) {
            return 4;
        }
        if (Text.loreLinesContainAny(lines,
                "&f(<##7958DB>Cracked&f)",
                "&f(<##7958DB>Cracked&7) ",
                "&f(<##7958DB>Cracked&7)")) {
            return 3;
        }
        if (Text.loreLinesContainAny(lines,
                "&f(<##FFC929>Damaged&f)",
                "&f(<##FFC929>Damaged&7) ",
                "&f(<##FFC929>Damaged&7)")) {
            return 2;
        }
        if (Text.loreLinesContainAny(lines,
                "&f(<##FF1111>Ruined&f)",
                "&f(<##FF1111>Ruined&7) ",
                "&f(\"<##FF1111>Ruined&f\")",
                "&f(<##FF1111>Ruined&f) ",
                "&f(<##FF1111>Ruined&7)")) {
            return 1;
        }
        if (Text.loreLinesContain(lines, "&f&lᴜsᴇʟᴇss")) {
            return 0;
        }
        if (isGoldLore(lines)) {
            return 10;
        }
        // Fallback for gems whose lore formatting changed slightly (e.g. NMS round-trip
        // or updated color codes) — strictly gated on isGem(item) so non-gems never match.
        if (isGem(item)) {
            return parseEnergyFromPlainLore(loreOf(item));
        }
        return null;
    }

    /**
     * Parses energy 0..10 from plain-text gem lore lines (used as a safe fallback
     * for verified gems if legacy color serialization differs slightly).
     */
    public static Integer parseEnergyFromPlainLore(List<Component> lore) {
        if (lore == null || lore.isEmpty()) {
            return null;
        }
        for (Component line : lore) {
            if (line == null) {
                continue;
            }
            String plain = Text.plain(line);
            if (plain.isEmpty()) {
                continue;
            }
            if (plain.contains("(Pristine + 5)")) return 10;
            if (plain.contains("(Pristine + 4)")) return 9;
            if (plain.contains("(Pristine + 3)")) return 8;
            if (plain.contains("(Pristine + 2)")) return 7;
            if (plain.contains("(Pristine + 1)")) return 6;
            if (plain.contains("(Pristine)")) return 5;
            if (plain.contains("(Scratched)")) return 4;
            if (plain.contains("(Cracked)")) return 3;
            if (plain.contains("(Damaged)")) return 2;
            if (plain.contains("(Ruined)") || plain.contains("(\"Ruined\")")) return 1;
            if (plain.contains("ᴜsᴇʟᴇss")) return 0;
            if (plain.contains("(Awakened)")) return 10;
        }
        return null;
    }

    /**
     * Returns {@code true} iff {@code item} is one of the 8 standard energy-bearing
     * Bliss gems (fire, flux, strength, life, speed, puff, wealth, astra) — excluding
     * Gold Gems, Mythical Gems, and Fire Binding Vow gems.
     */
    public static boolean isStandardEnergyGem(ItemStack item) {
        if (item == null || item.getType().isAir() || !isGem(item)) {
            return false;
        }
        if (isGoldGem(item) || isMythical(item)) {
            return false;
        }
        String gem = getGem(item);
        return gem != null && !gem.isEmpty() && !"VowGem".equals(gem);
    }

    /** Skript: {@code actualGem(i)}. */
    public static boolean actualGem(ItemStack item) {
        Integer energy = getEnergy(item);
        return energy != null && energy >= 1;
    }

    private static boolean isGoldLore(String[] lines) {
        return Text.loreLinesContainAny(lines,
                "&f&lᴡᴀᴛᴄʜ ᴛʜᴇ ʟɪɴᴇs ᴏғ ʀᴇᴀʟɪᴛʏ ғʀᴀʏ ᴀs ᴇɪɢʜᴛ sᴏᴜʟs ʙᴇᴄᴏᴍᴇ ᴏɴᴇ",
                "&f&lᴛʜᴇ ᴘɪɴɴᴀᴄʟᴇ ᴏғ ʙʟɪss",
                "&f(&x&F&F&D&7&7&3Awakened&f)");
    }

    /** Skript: {@code isMythical(item)}. */
    public static boolean isMythical(ItemStack item) {
        return getMythical(item) != null;
    }

    /**
     * Skript: {@code getMythical(item)} — returns {@code null} where Skript
     * returned unset (no branch matched).
     */
    public static String getMythical(ItemStack item) {
        if (isAwakenedGoldGem(item)) return "gold";
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        if (meta.hasDisplayName()) {
            Component name = meta.displayName();
            if (name != null) {
                String s = Text.serialize(name);
                if (s.contains(Text.canonicalNeedle("&x&8&7&1&6&1&B&lʜᴇʀᴇᴛɪᴄ &x&F&F&D&7&7&3ɢᴇᴍ"))) {
                    return "heretic";
                }
                if (s.contains(Text.canonicalNeedle("&x&F&A&F&9&C&6&lᴀᴜʀᴀᴛᴜѕ &x&F&F&D&7&7&3ɢᴇᴍ"))
                        || s.contains(Text.canonicalNeedle("&x&F&A&F&9&C&6&lᴀᴜʀᴀᴛᴜꜱ &x&F&F&D&7&7&3ɢᴇᴍ"))) {
                    return "auratus";
                }
            }
        }
        List<Component> lore = meta.lore();
        if (lore == null || lore.isEmpty()) {
            return null;
        }
        if (isGoldLore(Text.serializeLines(lore))) {
            return "gold";
        }
        return null;
    }

    /** Skript: {@code isGoldGem(i)}. */
    public static boolean isGoldGem(ItemStack item) {
        return "gold".equals(getMythical(item));
    }

    /** Updated Awakened Gold uses a distinct model and must not be rebuilt as normal Gold. */
    public static boolean isAwakenedGoldGem(ItemStack item) {
        if (item == null || item.getType() != Material.PRISMARINE_CRYSTALS || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        List<Component> lore = meta.lore();
        return AwakenedGoldIdentity.matches(true, getCustomModelData(meta), plainLore(lore), hasAwakeningMarker(meta));
    }

    private static boolean hasAwakeningMarker(ItemMeta meta) {
        return Byte.valueOf((byte) 1).equals(meta.getPersistentDataContainer().get(AWAKENED_GOLD_MARKER, PersistentDataType.BYTE));
    }

    private static List<String> plainLore(List<Component> lore) {
        return lore == null ? null : lore.stream().map(line -> line == null ? "" : Text.plain(line)).toList();
    }

    /** Read original ritual rewards without changing their item metadata. */
    public static String awakenedGoldHarvests(ItemStack item) {
        if (!isAwakenedGoldGem(item)) return "";
        ItemMeta meta = item.getItemMeta();
        return AwakenedGoldIdentity.harvests(plainLore(meta.lore()), hasAwakeningMarker(meta));
    }

    /** First ordinary Gold Gem; Awakened Gold has its own separate mechanics. */
    public static ItemStack goldGemOf(Player p) {
        for (ItemStack item : p.getInventory().getContents()) {
            if (item != null && isGoldGem(item) && !isAwakenedGoldGem(item)) {
                return item;
            }
        }
        return null;
    }

    /**
     * Skript: {@code goldGemField(i, key)} — extracts {@code key: value} from a
     * lore line. Formatting (&8/§8 in the original) is stripped, matching the
     * original's "replace &8 with empty" intent.
     */
    public static String goldGemField(ItemStack item, String key) {
        String needle = key + ":";
        List<Component> lore = loreOf(item);
        for (Component line : lore) {
            if (Text.contains(line, needle)) {
                String plain = Text.plain(line);
                return plain.replace(needle, "").trim();
            }
        }
        for (int i = 0; i + 1 < lore.size(); i++) {
            String joined = Text.plain(lore.get(i)) + " " + Text.plain(lore.get(i + 1));
            if (joined.contains(needle)) {
                return joined.replace(needle, "").trim();
            }
        }
        return "";
    }

    /** Skript: {@code GoldGemHasGem(p, gem)}. */
    public static boolean goldGemHasGem(Player p, String gem) {
        ItemStack i = goldGemOf(p);
        if (i == null) {
            return false;
        }
        String hf = goldGemField(i, "harvested");
        if (hf != null && !hf.isEmpty()) {
            for (String part : hf.split(",")) {
                if (part.equals(gem)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Skript: {@code isGemorGold(i, gem)}. */
    public static boolean isGemOrGold(ItemStack item, String gem) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        if (getGemFromMeta(meta).equals(gem)) {
            return true;
        }
        if (isGoldMeta(meta)) {
            String hf = goldGemFieldMeta(meta, "harvested");
            if (!hf.isEmpty()) {
                for (String part : hf.split(",")) {
                    if (part.equals(gem)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Skript: {@code isWieldingGemOrGold(i, gem)}. */
    public static boolean isWieldingGemOrGold(ItemStack item, String gem) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        if (getGemFromMeta(meta).equals(gem)) {
            return true;
        }
        if (isAwakenedGoldGem(item)) {
            String selected = goldGemFieldMeta(meta, "selected");
            String harvested = awakenedGoldHarvests(item);
            return selected.equals(gem) && java.util.Arrays.asList(harvested.split(",")).contains(gem);
        }
        return isGoldMeta(meta) && goldGemFieldMeta(meta, "selected").equals(gem);
    }

    /** Skript: {@code gemNotBroken(i)}. */
    public static boolean gemNotBroken(ItemStack item) {
        if (isGoldGem(item)) {
            return true;
        }
        Integer energy = getEnergy(item);
        return energy == null || energy != 0;
    }

    /** Skript: {@code isBindingGem(i)}. */
    public static boolean isBindingGem(ItemStack item) {
        return loreContains(item,
                "&f&lʏᴏᴜ ꜰᴇᴇʟ ᴛʜᴇ ᴀɪʀ ɢᴇᴛᴛɪɴɢ ᴡᴀʀᴍᴇʀ ᴀʀᴏᴜɴᴅ ʏᴏᴜ");
    }

    /** Skript: {@code handCheck(item)}. */
    public static boolean handCheck(ItemStack item) {
        if (item == null || item.getType().isAir() || isSword(item) || isAxe(item)) {
            return true;
        }
        return false;
    }

    /**
     * Returns {@code true} for the single primary right-click event fired per
     * user right-click. In Minecraft 1.21, right-clicking air with an empty
     * main hand and a non-empty offhand only sends an {@code OFF_HAND} packet
     * (never {@code HAND}), whereas block clicks and non-empty main-hand clicks
     * always send {@code HAND}. Accepting {@code OFF_HAND} solely on
     * {@code RIGHT_CLICK_AIR} with an empty main hand ensures offhand gem
     * abilities trigger reliably without firing twice.
     */
    public static boolean isPrimaryRightClick(PlayerInteractEvent e) {
        Action action = e.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return false;
        }
        if (e.getHand() == EquipmentSlot.HAND) {
            return true;
        }
        if (e.getHand() == EquipmentSlot.OFF_HAND && action == Action.RIGHT_CLICK_AIR) {
            ItemStack main = e.getPlayer().getInventory().getItemInMainHand();
            return main == null || main.getType().isAir();
        }
        return false;
    }

    // ==================================================================
    // Energy mutators
    // ==================================================================

    /** Maximum gem energy level ({@code 10 = Pristine +5}). */
    public static final int MAX_ENERGY = 10;

    /**
     * Resolves a player's current gem energy from their actual inventory gem first,
     * falling back to {@code Energy::<uuid>} when no gem is present.
     */
    public static double currentEnergy(Player p) {
        if (p == null) {
            return 0;
        }
        for (ItemStack item : p.getInventory().getContents()) {
            if (item != null && isGem(item)) {
                Integer en = getEnergy(item);
                if (en != null) {
                    return en;
                }
            }
        }
        return Vars.getDouble("Energy::" + p.getUniqueId(), 0);
    }

    /** Skript: {@code AddEnergy(p, n)} — adds/subtracts energy clamped to {@code 0..10} (Pristine +5). */
    public static void addEnergy(Player p, double n) {
        if (p == null || n == 0 || !Double.isFinite(n)) {
            return;
        }
        double current = currentEnergy(p);
        if (n > 0 && current >= MAX_ENERGY) {
            p.sendMessage(Text.parse(
                    "&cYou already have the maximum energy of &ePristine +5&c!"));
            return;
        }
        int updated = Math.max(0, Math.min(MAX_ENERGY, (int) Math.round(current + n)));
        Vars.set("Energy::" + p.getUniqueId(), updated);
        replaceInventoryGems(p, updated, -1);
        ActionBars.refreshPlayer(p);
    }

    /**
     * Repairs every damaged (energy {@code 1..4}, non-broken) gem in {@code p}'s
     * inventory by {@code delta} up to {@code 5} (Pristine), keeping {@code Energy::uuid}
     * synchronized. Returns the new energy level of the repaired gem, or {@code -1}
     * if the player had no damaged gem needing repair.
     */
    public static int repairDamagedGems(Player p, int delta) {
        if (p == null || delta <= 0) {
            return -1;
        }
        var contents = p.getInventory().getContents();
        int healedTo = -1;
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (item == null || !isGem(item)) {
                continue;
            }
            Integer en = getEnergy(item);
            if (en == null || en <= 0 || en >= 5) {
                continue;
            }
            String gem = getGem(item);
            int tier = getTier(item);
            int next = Math.min(5, en + delta);
            ItemStack template = gemTemplate(gem, tier, next);
            if (template != null) {
                contents[slot] = template;
                healedTo = Math.max(healedTo, next);
            }
        }
        if (healedTo >= 0) {
            p.getInventory().setContents(contents);
            Vars.set("Energy::" + p.getUniqueId(), healedTo);
            ActionBars.refreshPlayer(p);
        }
        return healedTo;
    }

    /** Skript: {@code SetEnergy(p, n)} — clamps to {@code 0..10}. */
    public static void setEnergy(Player p, double n) {
        if (p == null) {
            return;
        }
        int clamped = Math.max(0, Math.min(MAX_ENERGY, (int) Math.round(n)));
        Vars.set("Energy::" + p.getUniqueId(), clamped);
        replaceInventoryGems(p, clamped, -1);
        ActionBars.refreshPlayer(p);
    }

    /** Skript: {@code setTier(p, n)}. */
    public static void setTier(Player p, int n) {
        if (p == null) {
            return;
        }
        int clamped = (n == 2) ? 2 : 1;
        replaceInventoryGems(p, -1, clamped);
        ActionBars.refreshPlayer(p);
    }

    /**
     * Shared body of AddEnergy/SetEnergy/setTier: swap every gem in the
     * inventory for its {@code {-gem::name::tier::energy}} template.
     *
     * @param energy new energy ({@code -1} keeps each item's own energy)
     * @param tier   new tier ({@code -1} keeps each item's own tier)
     */
    private static void replaceInventoryGems(Player p, double energy, int tier) {
        var contents = p.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (item == null || !isGem(item)) {
                continue;
            }
            String gem = getGem(item);
            int t = tier >= 0 ? tier : getTier(item);
            double e = energy >= 0 ? energy : (getEnergy(item) != null ? getEnergy(item) : 0);
            int eInt = (int) e;
            ItemStack template = gemTemplate(gem, t, eInt);
            if (template != null) {
                contents[slot] = template;
            }
        }
        p.getInventory().setContents(contents);
    }

    /**
     * Looks up {@code {-gem::name::tier::energy}} (populated by
     * {@code Main system/items.sk}). Skript stored the raw template without the
     * amount, so the amount is normalised to 1 here.
     */
    public static ItemStack gemTemplate(String gem, int tier, int energy) {
        Object value = Vars.getTemp("gem::" + gem + "::" + tier + "::" + energy);
        if (value instanceof ItemStack item) {
            ItemStack copy = item.clone();
            copy.setAmount(1);
            return copy;
        }
        return null;
    }

    // ==================================================================
    // Combat
    // ==================================================================

    /**
     * Skript: {@code isShielding(victim, attacker, angle = 60)}. Cosine uses
     * degrees, exactly like Skript's {@code cos()} function.
     */
    public static boolean isShielding(Entity victim, Entity attacker, double angle) {
        if (!(victim instanceof LivingEntity living)) {
            return false;
        }
        ItemStack active = activeItem(living);
        if (active == null || active.getType() != Material.SHIELD) {
            return false;
        }
        Location victimLoc = victim.getLocation();
        Location attackerLoc = attacker.getLocation();
        if (victimLoc.getWorld() == null
                || !victimLoc.getWorld().equals(attackerLoc.getWorld())) {
            return false;
        }
        Vector look = victimLoc.getDirection();
        if (look.lengthSquared() < 1e-9) {
            return false;
        }
        Vector diff = attackerLoc.toVector().subtract(victimLoc.toVector());
        double dot = diff.lengthSquared() < 1e-9
                ? 1.0
                : look.normalize().dot(diff.normalize());
        if (dot >= Math.cos(Math.toRadians(angle))) {
            victim.playSound(net.kyori.adventure.sound.Sound.sound(
                    net.kyori.adventure.key.Key.key("item.shield.block"),
                    net.kyori.adventure.sound.Sound.Source.PLAYER, 1.8f, 1.2f));
            return true;
        }
        return false;
    }

    /**
     * Skript: {@code TDamage(a, v, d, shield_mode = "normal", angle = 60)}.
     */
    public static void tDamage(Player a, Entity v, double d,
                               String shieldMode, double angle) {
        double t;
        if ("bypass".equals(shieldMode)) {
            t = d;
        } else {
            if (isShielding(v, a, angle)) {
                LivingEntity living = (LivingEntity) v;
                ItemStack active = activeItem(living);
                int unbreaking = active != null
                        ? active.getEnchantmentLevel(Enchantment.UNBREAKING) : 0;
                if (ThreadLocalRandom.current().nextDouble()
                        < 1.0 / (unbreaking + 1)) {
                    damageItem(active, (int) Math.floor(d) + 1);
                }
                if ("disable".equals(shieldMode)) {
                    if (v instanceof Player player) {
                        player.setCooldown(Material.SHIELD, 5 * 20);
                        living.clearActiveItem();
                    }
                    v.playSound(net.kyori.adventure.sound.Sound.sound(
                            net.kyori.adventure.key.Key.key("item.shield.break"),
                            net.kyori.adventure.sound.Sound.Source.PLAYER, 1f, 1f));
                }
                return;
            }
            t = d;
        }

        String iframeKey = "iframeDmg::" + v.getUniqueId();
        if (v instanceof LivingEntity living && living.getNoDamageTicks() > 0) {
            Object prev = Vars.getTemp(iframeKey);
            if (prev instanceof Number number && t <= number.doubleValue()) {
                return;
            }
        }
        Vars.setTemp(iframeKey, t);
        if (v instanceof LivingEntity living) {
            living.setNoDamageTicks(IFRAME_TICKS);
        }

        if (!(v instanceof LivingEntity victim)) {
            return;
        }
        double absHearts = victim.getAbsorptionAmount() / 2.0;
        double hpHearts = victim.getHealth() / 2.0;
        if (t >= hpHearts + absHearts) {
            ((org.bukkit.entity.Damageable) v).damage(100.0, a); // Skript 50 hearts = 100 HP
            return;
        }
        victim.playHurtAnimation((float) t);
        v.getWorld().playSound(v.getLocation(), Sound.ENTITY_GENERIC_HURT, 1f, 1f);
        double left = t - absHearts;
        victim.setAbsorptionAmount(
                (float) Math.max(0.0, victim.getAbsorptionAmount() - (t * 2.0)));
        if (left > 0.0) {
            victim.setHealth(Math.max(0.0, victim.getHealth() - (left * 2.0)));
        }

        Vector kbRaw = v.getLocation().toVector()
                .subtract(a.getLocation().toVector());
        if (kbRaw.lengthSquared() > 1e-6) {
            Vector kbDir = kbRaw.normalize();
            Vector velocity = v.getVelocity().add(kbDir.multiply(0.4));
            v.setVelocity(velocity);
        }

        if (v instanceof Player player) {
            player.setSaturation((float) Math.max(0,
                    player.getSaturation() - (t * 0.75)));
            player.setFoodLevel((int) Math.max(0,
                    player.getFoodLevel() - (t * 0.375)));
        }

        int duraDmg = (int) Math.floor(t * ARMOR_DURA_MULT);
        if (duraDmg > 0 && v instanceof Player player) {
            org.bukkit.inventory.PlayerInventory equipment = player.getInventory();
            for (ItemStack piece : new ItemStack[]{
                    equipment.getHelmet(), equipment.getChestplate(),
                    equipment.getLeggings(), equipment.getBoots()}) {
                if (piece == null || piece.getType().isAir()) {
                    continue;
                }
                int unbreaking = piece.getEnchantmentLevel(Enchantment.UNBREAKING);
                if (ThreadLocalRandom.current().nextDouble()
                        < 1.0 / (unbreaking + 1)) {
                    damageItem(piece, duraDmg);
                }
            }
        }
    }

    /** Skript: {@code subtract N from durability / damage item by N}. */
    private static void damageItem(ItemStack item, int amount) {
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof Damageable damageable) {
            damageable.setDamage(damageable.getDamage() + amount);
            item.setItemMeta(meta);
        }
    }

    // ==================================================================
    // Tool predicates
    // ==================================================================

    public static boolean isAxe(ItemStack item) {
        return item != null && AXES.contains(item.getType());
    }

    public static boolean isPickaxe(ItemStack item) {
        return item != null && PICKAXES.contains(item.getType());
    }

    public static boolean isShovel(ItemStack item) {
        return item != null && SHOVELS.contains(item.getType());
    }

    public static boolean isHoe(ItemStack item) {
        return item != null && HOES.contains(item.getType());
    }

    public static boolean isSword(ItemStack item) {
        return item != null && SWORDS.contains(item.getType());
    }

    public static boolean isTool(ItemStack item) {
        return isAxe(item) || isPickaxe(item) || isShovel(item) || isHoe(item);
    }

    public static boolean isShield(ItemStack item) {
        return item != null && item.getType() == Material.SHIELD;
    }

    public static boolean isElytra(ItemStack item) {
        return item != null && item.getType() == Material.ELYTRA;
    }

    public static boolean isBoots(ItemStack item) {
        return item != null && BOOTS.contains(item.getType());
    }

    public static boolean isChestplate(ItemStack item) {
        return item != null && CHESTPLATES.contains(item.getType());
    }

    public static boolean isLeggings(ItemStack item) {
        return item != null && LEGGINGS.contains(item.getType());
    }

    public static boolean isHelmet(ItemStack item) {
        return item != null && HELMETS.contains(item.getType());
    }

    public static boolean isArmor(ItemStack item) {
        return isBoots(item) || isChestplate(item) || isLeggings(item) || isHelmet(item);
    }

    // ==================================================================
    // API-change conditions
    // ==================================================================

    /**
     * Skript: {@code isAtAPIChange()} — true on 1.21+ because the version list
     * stops at 1.20.4.
     */
    public static boolean isAtApiChange() {
        String version = Bukkit.getBukkitVersion();
        String[] oldVersions = {
                "1.8", "1.9", "1.10", "1.11", "1.12", "1.13", "1.14", "1.15",
                "1.16", "1.17", "1.18", "1.19", "1.20.1", "1.20.2", "1.20.3", "1.20.4"};
        for (String old : oldVersions) {
            if (version.contains(old)) {
                return false;
            }
        }
        return true;
    }

    // ==================================================================
    // Numbers
    // ==================================================================

    /** Skript: {@code formatDouble(num)}. */
    public static String formatDouble(double num) {
        if (num % 1 == 0) {
            return num + ".0";
        }
        return String.valueOf(num);
    }

    /** Skript: {@code toMilliseconds(minutes, seconds)}. */
    public static long toMilliseconds(int minutes, int seconds) {
        return (minutes * 60000L) + (seconds * 1000L);
    }

    // ==================================================================
    // Cooldowns
    // ==================================================================

    /** Skript: {@code getCooldown(cooldown)} — 64-bit epoch-ms deadline. */
    public static long getCooldown(String cooldown) {
        Object v = Vars.getTemp("Cooldown::" + cooldown);
        return v instanceof Number n ? n.longValue() : 0L;
    }

    /** Remaining whole seconds component (0..59) of a cooldown (0 when expired/unset). */
    public static int getCooldownSeconds(String cooldown) {
        long remaining = getCooldown(cooldown) - nowMs();
        if (remaining <= 0L) {
            return 0;
        }
        long totalSeconds = (long) Math.ceil(remaining / 1000.0);
        return (int) (totalSeconds % 60L);
    }

    /** Skript: {@code getCooldownMinutes(cooldown)}. */
    public static int getCooldownMinutes(String cooldown) {
        long remaining = getCooldown(cooldown) - nowMs();
        if (remaining <= 0L) {
            return 0;
        }
        long totalSeconds = (long) Math.ceil(remaining / 1000.0);
        return (int) (totalSeconds / 60L);
    }

    /**
     * Skript: {@code blissSetcooldown(cooldown, value, p, raw = false)}.
     */
    public static void blissSetCooldown(String cooldown, long value, Player p, boolean raw) {
        double scaled = value;
        if (!raw) {
            scaled = ConfigTuning.scale(cooldown, scaled);
        }
        if (p != null && p.getInventory().contains(Material.DRAGON_EGG)) {
            Object dragonEgg = Vars.get("bliss::cfg::dragonegg");
            if (!(Boolean.FALSE.equals(dragonEgg))
                    && !"false".equalsIgnoreCase(String.valueOf(dragonEgg))) {
                scaled = Math.floor(scaled / 2);
            }
        }
        if (p != null) {
            scaled = ConfigTuning.hotbarCooldownScale(cooldown, p, scaled);
        }
        long deadline = nowMs() + Math.max(0L, (long) scaled);
        Vars.setTemp("Cooldown::" + cooldown, deadline);
        if (p != null && !Boolean.TRUE.equals(Vars.getTemp("CooldownBatch::" + p.getUniqueId()))) {
            ActionBars.refreshPlayer(p);
        }
    }

    /** Overload matching the common Skript call shape (raw = false). */
    public static void blissSetCooldown(String cooldown, long value, Player p) {
        blissSetCooldown(cooldown, value, p, false);
    }

    /** Skript: {@code doesCooldownExist(cooldown)}. */
    public static boolean doesCooldownExist(String cooldown) {
        return Vars.isTempSet("Cooldown::" + cooldown);
    }

    /** Skript: {@code isCooldownReady(cooldown)}. */
    public static boolean isCooldownReady(String cooldown) {
        return (getCooldown(cooldown) - nowMs()) <= 0L;
    }

    /** Skript: {@code setDCooldown(cooldown, value)}. */
    public static void setDCooldown(String cooldown, long value) {
        double scaled = ConfigTuning.scale(cooldown, value);
        String[] parts = cooldown.split("::");
        String uuidText = parts[parts.length - 1];
        Player p = ConfigTuning.resolve(uuidText);
        if (p != null) {
            scaled = ConfigTuning.hotbarCooldownScale(cooldown, p, scaled);
        }
        long deadline = nowMs() + Math.max(0L, (long) scaled);
        Vars.setTemp("Cooldown::" + cooldown, deadline);
        if (p != null && !Boolean.TRUE.equals(Vars.getTemp("CooldownBatch::" + p.getUniqueId()))) {
            ActionBars.refreshPlayer(p);
        }
    }

    private static final List<String> RESET_COOLDOWNS = List.of(
            "Unfortunate", "RichRush", "Blur", "Thunder", "SpeedStorm",
            "DoubleJump", "Dash", "BreezyBash", "Puff::Enchanting", "Autoenchanting",
            "Vitality", "HeartLock", "LifeCircle", "HeartPrecinct", "Frailer", "Bounty",
            "ChadStrength", "EnergyBeam", "KineticBurst", "KineticOverdrive",
            "Fireball", "Crisp", "Campfire", "CampfireActive", "Daggers",
            "Drift", "Astral", "Unbounded", "Void", "BloodRitual", "BloodLinking");

    /** Skript: {@code resetcooldown(p)}. */
    public static void resetCooldown(Player p) {
        String uuid = p.getUniqueId().toString();
        String pname = p.getName();
        Vars.setTemp("CooldownBatch::" + uuid, true);
        Vars.setTemp("-Clouds::" + uuid, 3);
        Vars.deleteTemp("-CloudRecharge::" + uuid);
        for (String name : RESET_COOLDOWNS) {
            blissSetCooldown(name + "::" + uuid, 0, p);
        }
        Vars.setTemp("HereticCharges::" + uuid, 2);
        Vars.set("AuratusCharges::" + uuid, 2);
        Vars.set("AuratusSec3." + uuid, 0);
        Vars.set("AuratusMin3." + uuid, 0);
        Vars.set("AuratusSec1." + uuid, 0);
        Vars.set("AuratusMin1." + uuid, 0);
        Vars.delete("AuratusExpiry2." + uuid);
        Vars.set("AuratusSec2." + uuid, -1);
        Vars.set("AuratusMin2." + uuid, -1);
        Vars.set("AuratusMax2." + uuid, -1);
        Vars.set("Auratus.cooldown2::" + uuid, false);
        Vars.setTemp("Disabled::" + uuid, 0);
        Vars.set("HereticCharges::" + uuid, 2);
        Vars.set("HereticMin1." + uuid, 0);
        Vars.set("HereticSec1." + uuid, 0);
        Vars.set("HereticMin2." + uuid, 0);
        Vars.set("HereticSec2." + uuid, 0);
        Vars.set("HereticMin3." + uuid, 0);
        Vars.set("HereticSec3." + uuid, 0);
        Vars.set("HereticMin4." + uuid, 0);
        Vars.set("HereticSec4." + uuid, 0);
        // Also clear name-keyed Auratus/Heretic HUD & ability cooldowns (Skript %{_p}%)
        Vars.set("AuratusCharges::" + pname, 2);
        Vars.set("HereticCharges::" + pname, 2);
        for (int s = 1; s <= 4; s++) {
            Vars.delete("AuratusExpiry" + s + "." + pname);
            Vars.set("AuratusSec" + s + "." + pname, 0);
            Vars.set("AuratusMin" + s + "." + pname, 0);
            Vars.set("AuratusMax" + s + "." + pname, -1);
            Vars.set("Auratus.cooldown" + s + "::" + pname, false);
            Vars.delete("HereticExpiry" + s + "." + pname);
            Vars.set("HereticSec" + s + "." + pname, 0);
            Vars.set("HereticMin" + s + "." + pname, 0);
            Vars.set("Heretic.cooldown" + s + "::" + pname, false);
            Vars.deleteTemp("-ActionBarAuratusExpiry::" + uuid + "::" + s);
            Vars.deleteTemp("-ActionBarHereticExpiry::" + uuid + "::" + s);
            Vars.deleteTemp("-ActionBarHereticLastSec::" + uuid + "::" + s);
            Vars.deleteTemp("-ActionBarHereticMaxSec::" + uuid + "::" + s);
        }
        Vars.deleteTemp("CooldownBatch::" + uuid);
        ActionBars.refreshPlayer(p);
    }

    private static final List<String> ENSURE_COOLDOWNS = List.of(
            "Unfortunate", "RichRush", "DoubleJump", "Fireball", "Crisp",
            "Campfire", "CampfireActive", "CampfireActive1", "CampfireActive2",
            "CampfireActive3", "Blur", "Thunder", "SpeedStorm", "KineticBurst",
            "EnergyBeam", "KineticOverdrive", "Dash", "BreezyBash",
            "Autoenchanting", "Daggers", "Drift", "Astral", "Disabled",
            "BloodLinking", "BloodRitual");

    /** Skript: {@code ensureBlissCooldowns(p)}. */
    public static void ensureBlissCooldowns(Player p) {
        String uuid = p.getUniqueId().toString();
        Vars.setTemp("CooldownBatch::" + uuid, true);
        for (String name : ENSURE_COOLDOWNS) {
            String key = name + "::" + uuid;
            if (!doesCooldownExist(key)) {
                setDCooldown(key, 0);
            }
        }
        if (!Vars.isTempSet("-Disabled::" + uuid)) {
            Vars.setTemp("-Disabled::" + uuid, 0);
        }
        if (!Vars.isTempSet("HereticMin1::" + uuid)) {
            Vars.setTemp("HereticMin1::" + uuid, 1);
        }
        if (!Vars.isTempSet("HereticSec1::" + uuid)) {
            Vars.setTemp("HereticSec1::" + uuid, 10);
        }
        Vars.deleteTemp("CooldownBatch::" + uuid);
        ActionBars.refreshPlayer(p);
    }

    /** Skript: {@code getActionBarCooldown(cooldow, show_decimal = false)}. */
    public static String getActionBarCooldown(String cooldown) {
        if (ConfigTuning.blocked(cooldown)) {
            return "&cDisabled";
        }
        long remaining = getCooldown(cooldown) - nowMs();
        if (remaining <= 0L) {
            return "&aReady!";
        }
        long totalSeconds = (long) Math.ceil(remaining / 1000.0);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        if (minutes > 0L) {
            if (seconds < 1L) {
                return "&b" + minutes + "m";
            }
            return "&b" + minutes + "m " + seconds + "s";
        }
        return "&b" + seconds + "s";
    }

    /** Skript: {@code getActionBarCd(cooldow, show_decimal = false)}. */
    public static String getActionBarCd(String cooldown) {
        if (ConfigTuning.blocked(cooldown)) {
            return "&cDisabled";
        }
        long remaining = getCooldown(cooldown) - nowMs();
        if (remaining <= 0L) {
            return "&cReady!";
        }
        long totalSeconds = (long) Math.ceil(remaining / 1000.0);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        if (minutes > 0L) {
            if (seconds < 1L) {
                return "&7" + minutes + "m";
            }
            return "&7" + minutes + "m " + seconds + "s";
        }
        return "&7" + seconds + "s";
    }

    /** Skript: {@code cdPlain(cooldown)} — "1m 30s" / "45s", no colour codes. */
    public static String cdPlain(String cooldown) {
        long remaining = getCooldown(cooldown) - nowMs();
        if (remaining <= 0L) {
            return "0s";
        }
        long t = (long) Math.ceil(remaining / 1000.0);
        long m = t / 60L;
        long s = t % 60L;
        if (m > 0L) {
            if (s < 1L) {
                return m + "m";
            }
            return m + "m " + s + "s";
        }
        return s + "s";
    }

    private static long nowMs() {
        return System.currentTimeMillis();
    }

    // ==================================================================
    // Trust / restore / trims / unremovable items
    // ==================================================================

    /** Skript: {@code IsTrusted(attacker, victim)}. */
    public static boolean isTrusted(Player attacker, Player victim) {
        List<Object> trusted = Vars.getTempList(
                "Trusted::" + attacker.getUniqueId() + "::*");
        if (trusted == null) {
            return false;
        }
        for (Object entry : trusted) {
            if (String.valueOf(entry).equals(victim.getUniqueId().toString())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Skript: {@code restoreGem(p)} — replaces every gem with a random tier-1
     * energy-5 template, plays {@code entity.player.levelup} and clears
     * {@code {-energyrequired}}. (The original's second loop only computed an
     * unused local, so it is not reproduced — it has no observable effect.)
     */
    public static void restoreGem(Player p) {
        List<String> gemNames = List.of("strength", "fire", "speed", "wealth",
                "flux", "astra", "puff", "life");
        if (!Vars.isSet("gemnames::list::*")) {
            Vars.set("gemnames::list::*", new ArrayList<>(gemNames));
        }
        var contents = p.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (item == null || !isGem(item)) {
                continue;
            }
            String randomGem = gemNames.get(
                    ThreadLocalRandom.current().nextInt(gemNames.size()));
            ItemStack template = gemTemplate(randomGem, 1, 5);
            if (template != null) {
                contents[slot] = template;
            }
        }
        p.getInventory().setContents(contents);
        Vars.set("Energy::" + p.getUniqueId(), 5);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        Vars.setTemp("energyrequired::" + p.getUniqueId(), 0);
        ActionBars.refreshPlayer(p);
    }

    /**
     * Skript: {@code setTrim(p)} — re-trims all four armour pieces with the
     * material stored in {@code {-TrimItem}} while keeping each piece's
     * existing pattern. Pieces without an existing trim are skipped (the
     * original's unset-pattern call was a no-op).
     */
    public static void setTrim(Player p) {
        Object trimItem = Vars.getTemp("TrimItem");
        if (trimItem == null) {
            return;
        }
        TrimMaterial material = trimMaterial(Vars.string(trimItem));
        if (material == null) {
            return;
        }
        var inventory = p.getInventory();
        ItemStack[] pieces = {inventory.getHelmet(), inventory.getChestplate(),
                inventory.getLeggings(), inventory.getBoots()};
        ItemStack[] updated = new ItemStack[pieces.length];
        for (int i = 0; i < pieces.length; i++) {
            updated[i] = applyTrim(pieces[i], material);
        }
        inventory.setHelmet(updated[0]);
        inventory.setChestplate(updated[1]);
        inventory.setLeggings(updated[2]);
        inventory.setBoots(updated[3]);
    }

    private static ItemStack applyTrim(ItemStack piece, TrimMaterial material) {
        if (piece == null || piece.getType().isAir()) {
            return piece;
        }
        ArmorTrim existing = trimOf(piece);
        if (existing == null) {
            return piece;
        }
        ArmorTrim updated = new ArmorTrim(material, existing.getPattern());
        ItemStack copy = piece.clone();
        copy.setData(io.papermc.paper.datacomponent.DataComponentTypes.TRIM,
                io.papermc.paper.datacomponent.item.ItemArmorTrim
                        .itemArmorTrim(updated).build());
        return copy;
    }

    /** Reads the current armour trim of an item, or {@code null}. */
    public static ArmorTrim trimOf(ItemStack piece) {
        if (piece == null || piece.getType().isAir()
                || !piece.hasData(io.papermc.paper.datacomponent.DataComponentTypes.TRIM)) {
            return null;
        }
        Object value = piece.getData(io.papermc.paper.datacomponent.DataComponentTypes.TRIM);
        if (value instanceof io.papermc.paper.datacomponent.item.ItemArmorTrim trim) {
            return trim.armorTrim();
        }
        return null;
    }

    /** Resolves a {@code minecraft:xxx} trim-material key through the registry. */
    private static TrimMaterial trimMaterial(String identifier) {
        try {
            var registry = io.papermc.paper.registry.RegistryAccess.registryAccess()
                    .getRegistry(io.papermc.paper.registry.RegistryKey.TRIM_MATERIAL);
            return registry.get(net.kyori.adventure.key.Key.key(identifier));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Unremovable items {-UnremovableItems::*}
    // ------------------------------------------------------------------

    /** Skript: {@code addUnremovableItem(i, checkName = true, checkLore = true)}. */
    public static void addUnremovableItem(ItemStack i, boolean checkName, boolean checkLore) {
        int size;
        if (Vars.isTempSet("UnremovableItems::*")) {
            size = tempListSize("UnremovableItems::*") + 1;
        } else {
            size = 1;
        }
        Vars.setTemp("UnremovableItems::" + size, i);
        Vars.setTemp("UnremovableItems::checkNames::" + size, checkName);
        Vars.setTemp("UnremovableItems::checkLore::" + size, checkLore);
    }

    private static int tempListSize(String path) {
        int size = 0;
        while (Vars.isTempSet(path.replace("::*", "::" + (size + 1)))) {
            size++;
        }
        return size;
    }

    /** Skript: {@code isUnremovable(i)}. */
    public static boolean isUnremovable(ItemStack i) {
        int index = 1;
        while (Vars.isTempSet("UnremovableItems::" + index)) {
            Object entry = Vars.getTemp("UnremovableItems::" + index);
            if (entry instanceof ItemStack registered) {
                if (registered.isSimilar(i)) {
                    return true;
                }
                if (Vars.getTempBool("UnremovableItems::checkNames::" + index, true)
                        && Text.serialize(itemName(registered))
                                .equals(Text.serialize(itemName(i)))) {
                    return true;
                }
                if (Vars.getTempBool("UnremovableItems::checkLore::" + index, true)
                        && sameLore(registered, i)) {
                    return true;
                }
            }
            index++;
        }
        return false;
    }

    private static boolean sameLore(ItemStack a, ItemStack b) {
        List<Component> loreA = loreOf(a);
        List<Component> loreB = loreOf(b);
        if (loreA.size() != loreB.size()) {
            return false;
        }
        for (int i = 0; i < loreA.size(); i++) {
            if (!Text.serialize(loreA.get(i)).equals(Text.serialize(loreB.get(i)))) {
                return false;
            }
        }
        return true;
    }

    // ==================================================================
    // Item helpers
    // ==================================================================

    /**
     * The entity's active item ({@code active tool} in Skript —
     * {@code LivingEntity#getActiveItem()}), or {@code null} when none.
     */
    public static ItemStack activeItem(LivingEntity entity) {
        ItemStack active = entity.getActiveItem();
        if (active == null || active.getType() == Material.AIR) {
            return null;
        }
        return active;
    }

    /**
     * Skript's {@code player can hold X} — simulates adding the item to a copy
     * of the storage contents without mutating the real inventory (mirrors
     * {@code CondCanHold}'s {@code ItemType#addTo} on storage contents).
     */
    public static boolean canHold(Player player, ItemStack toAdd) {
        ItemStack[] storage = player.getInventory().getStorageContents();
        ItemStack[] work = new ItemStack[storage.length];
        for (int i = 0; i < storage.length; i++) {
            work[i] = storage[i] == null ? null : storage[i].clone();
        }
        int remaining = toAdd.getAmount();
        int max = toAdd.getType().getMaxStackSize();
        for (int i = 0; i < work.length && remaining > 0; i++) {
            ItemStack stack = work[i];
            if (stack != null && stack.getType() == toAdd.getType()
                    && stack.getAmount() < max && stack.isSimilar(toAdd)) {
                int moved = Math.min(max - stack.getAmount(), remaining);
                stack.setAmount(stack.getAmount() + moved);
                remaining -= moved;
            }
        }
        for (int i = 0; i < work.length && remaining > 0; i++) {
            if (work[i] == null || work[i].getType() == Material.AIR) {
                int moved = Math.min(max, remaining);
                ItemStack placed = toAdd.clone();
                placed.setAmount(moved);
                work[i] = placed;
                remaining -= moved;
            }
        }
        return remaining <= 0;
    }

    /** Display name of an item ({@code name of i}), or {@code null}. */
    public static Component itemName(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) {
            return null;
        }
        return meta.displayName();
    }

    /** Lore lines of an item ({@code lore of i}). */
    public static List<Component> loreOf(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return List.of();
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return List.of();
        }
        List<Component> lore = meta.lore();
        return lore != null ? lore : List.of();
    }

    private static boolean loreContains(ItemStack item, String needle) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        return Text.loreLinesContain(Text.serializeLines(loreOf(item)), needle);
    }

    private static boolean loreContainsAny(ItemStack item, String... needles) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        return Text.loreLinesContainAny(Text.serializeLines(loreOf(item)), needles);
    }

    /** Convenience: the hook used by every cooldown/energy mutation. */
    public static void actionbarRefreshPlayer(Player p) {
        ActionBars.refreshPlayer(p);
    }

    /** Location helper used by several particle/teleport conversions. */
    public static Location above(Entity entity, double meters) {
        Location loc = entity.getLocation().clone();
        loc.setY(loc.getY() + meters);
        return loc;
    }

    // ------------------------------------------------------------------
    // Helpers from bliss.sk / Mythical/auratus.sk needed by actionbars.sk
    // ------------------------------------------------------------------

    /** Skript: {@code Format(num)} — whole numbers get a {@code .0} suffix. */
    public static String Format(Object num) {
        if (!(num instanceof Number)) {
            // Skript: mod(unset, 1) = 0 fails → else-branch interpolates unset → ""
            return "";
        }
        double value = ((Number) num).doubleValue();
        if (value % 1 == 0) {
            return ((long) value) + ".0";
        }
        return String.valueOf(value);
    }

    /** Skript: {@code canUsePower(cooldown)} — deadline already passed and not config-disabled. */
    public static boolean canUsePower(String cooldown) {
        if (ConfigTuning.blocked(cooldown)) {
            return false;
        }
        long remaining = getCooldown(cooldown) - nowMs();
        return remaining <= 0L;
    }

    /** Skript: {@code isDisabled(p)} — {@code {-Disabled::uuid} > 0}. */
    public static boolean isDisabled(Player p) {
        Object v = Vars.getTemp("-Disabled::" + p.getUniqueId());
        return v instanceof Number n && n.doubleValue() > 0;
    }

    /** Skript: {@code isDisabledTimer(p)}. */
    public static boolean isDisabledTimer(Player p) {
        Object v = Vars.getTemp("-disabledTimer::" + p.getUniqueId());
        return v instanceof Number n && n.doubleValue() > 0;
    }

    /** Skript: {@code isAuratusGem(i)} (from {@code Mythical/auratus.sk}). */
    public static boolean isAuratusGem(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        Component name = itemName(item);
        if (name == null) {
            return false;
        }
        if (Text.contains(name, "&x&F&A&F&9&C&6&lᴀᴜʀᴀᴛᴜѕ &x&F&F&D&7&7&3ɢᴇᴍ")) {
            return true;
        }
        if (Text.contains(name, "&x&F&A&F&9&C&6&lᴀᴜʀᴀᴛᴜꜱ &x&F&F&D&7&7&3ɢᴇᴍ")) {
            return true;
        }
        String plain = Text.plain(name);
        return plain.contains("ᴀᴜʀᴀᴛᴜѕ ɢᴇᴍ") || plain.contains("ᴀᴜʀᴀᴛᴜꜱ ɢᴇᴍ");
    }

    /** Skript: {@code mythicIsGem(i, gem)} (from {@code Mythical/auratus.sk}). */
    public static boolean mythicIsGem(ItemStack item, String gem) {
        if ("auratus".equalsIgnoreCase(gem)) {
            return isAuratusGem(item);
        }
        if (item == null || item.getType().isAir()) {
            return false;
        }
        Component name = itemName(item);
        if (name == null) {
            return false;
        }
        if ("heretic".equalsIgnoreCase(gem)) {
            return Text.contains(name, "ʜᴇʀᴇᴛɪᴄ");
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Shared defensive helpers (world, vector, sound keys, energy, cooldowns)
    // ------------------------------------------------------------------

    /** Parses a sound key safely whether or not it already includes a namespace. */
    public static net.kyori.adventure.key.Key soundKey(String key) {
        if (key == null || key.isBlank()) {
            return net.kyori.adventure.key.Key.key("minecraft", "block.note_block.pling");
        }
        String clean = key.trim().toLowerCase(Locale.ROOT);
        if (clean.indexOf(':') >= 0) {
            return net.kyori.adventure.key.Key.key(clean);
        }
        return net.kyori.adventure.key.Key.key("minecraft", clean);
    }

    /** Null-safe same-world check required before {@link Location#distance(Location)}. */
    public static boolean sameWorld(Location a, Location b) {
        return a != null && b != null && a.getWorld() != null && a.getWorld().equals(b.getWorld());
    }

    /** Normalizes {@code v} in place, returning a zero vector instead of {@code NaN} if degenerate. */
    public static Vector safeNormalize(Vector v) {
        if (v == null) {
            return new Vector(0, 0, 0);
        }
        double lenSq = v.lengthSquared();
        if (lenSq <= 1.0e-12 || !Double.isFinite(lenSq)) {
            return v.zero();
        }
        return v.normalize();
    }

    /** Returns a unit vector from {@code from} toward {@code to}, or zero vector if coincident. */
    public static Vector safeUnit(Location from, Location to) {
        if (!sameWorld(from, to)) {
            return new Vector(0, 0, 0);
        }
        return safeNormalize(to.toVector().subtract(from.toVector()));
    }

    /** Returns a normalized copy of {@code v}, or a normalized copy of {@code fallback} if degenerate. */
    public static Vector safeUnit(Vector v, Vector fallback) {
        if (v != null) {
            double lenSq = v.lengthSquared();
            if (lenSq > 1.0e-12 && Double.isFinite(lenSq)) {
                return v.clone().normalize();
            }
        }
        if (fallback != null && fallback.lengthSquared() > 1.0e-12) {
            return fallback.clone().normalize();
        }
        return new Vector(0, 0, 1);
    }

    /** Null-safe primitive energy getter (returns {@code 0} when unset/non-gem). */
    public static int energyOrZero(ItemStack item) {
        Integer energy = getEnergy(item);
        return energy != null ? energy : 0;
    }

    /** Paper 1.21-safe item cooldown check (never passes AIR or non-item materials). */
    public static boolean hasItemCooldown(Player player, Material material) {
        if (player == null || material == null || material.isAir() || !material.isItem()) {
            return false;
        }
        return player.getCooldown(material) > 0;
    }

    /** Paper 1.21-safe item cooldown setter (never passes AIR or non-item materials). */
    public static void setItemCooldown(Player player, Material material, int ticks) {
        if (player == null || material == null || material.isAir() || !material.isItem()) {
            return;
        }
        player.setCooldown(material, Math.max(0, ticks));
    }

    /** Gives an item stack of arbitrary total count split cleanly into max-stack-sized stacks. */
    public static void giveStacks(Player player, ItemStack template, int totalAmount) {
        if (player == null || template == null || template.getType().isAir() || totalAmount <= 0) {
            return;
        }
        int maxStack = Math.max(1, template.getMaxStackSize());
        int remaining = totalAmount;
        while (remaining > 0) {
            int batch = Math.min(remaining, maxStack);
            ItemStack part = template.clone();
            part.setAmount(batch);
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(part);
            if (!overflow.isEmpty() && player.getWorld() != null) {
                for (ItemStack drop : overflow.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), drop);
                }
            }
            remaining -= batch;
        }
    }

    /**
     * Paper 1.21.5+ CustomModelData writer: sets the integer CMD via the modern
     * {@code CustomModelDataComponent} floats list (or clears it when {@code cmd == null}).
     */
    public static void setCustomModelData(ItemMeta meta, Integer cmd) {
        if (meta == null) {
            return;
        }
        if (cmd == null) {
            meta.setCustomModelDataComponent(null);
            return;
        }
        var component = meta.getCustomModelDataComponent();
        component.setFloats(java.util.List.of(cmd.floatValue()));
        meta.setCustomModelDataComponent(component);
    }

    /**
     * Paper 1.21.5+ CustomModelData reader: returns the first float entry as an integer
     * (matching legacy integer custom model data), or {@code null} when absent.
     */
    public static Integer getCustomModelData(ItemMeta meta) {
        if (meta == null || !meta.hasCustomModelDataComponent()) {
            return null;
        }
        var floats = meta.getCustomModelDataComponent().getFloats();
        if (floats.isEmpty()) {
            return null;
        }
        return Math.round(floats.get(0));
    }

    /** Exact integer model for identity-sensitive operations; does not round fractional floats. */
    public static Integer getExactCustomModelData(ItemMeta meta) {
        if (meta == null || !meta.hasCustomModelDataComponent()) return null;
        var floats = meta.getCustomModelDataComponent().getFloats();
        return floats.isEmpty() ? null : ExactModelData.integer(floats.get(0));
    }

    /** Returns {@code true} when {@code meta} carries an integer CustomModelData equal to {@code expected}. */
    public static boolean hasCustomModelData(ItemMeta meta, int expected) {
        Integer cmd = getCustomModelData(meta);
        return cmd != null && cmd == expected;
    }

    /**
     * Non-deprecated ground check delegating to {@link Entity#isOnGround()} so callers
     * holding a {@link Player} reference avoid the deprecated {@code Player#isOnGround()} override.
     */
    public static boolean isOnGround(Entity entity) {
        return entity != null && entity.isOnGround();
    }

    /**
     * Unified operator/admin check: allows console, server operators ({@link CommandSender#isOp()}),
     * and players granted the {@code op} permission node.
     */
    public static boolean isOpOrAdmin(CommandSender sender) {
        if (sender == null) {
            return false;
        }
        return !(sender instanceof Player p) || p.isOp() || p.hasPermission("op");
    }

    /** Resolves an online player by exact name first, then case-insensitive prefix match. */
    public static Player resolveOnlinePlayer(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        Player exact = Bukkit.getPlayerExact(name);
        return exact != null ? exact : Bukkit.getPlayer(name);
    }

    /**
     * Paper 1.21.4+ merchant opening helper replacing deprecated
     * {@code HumanEntity#openMerchant(Villager, boolean)}.
     */
    public static void openMerchant(Player player, org.bukkit.inventory.Merchant merchant) {
        if (player == null || merchant == null) {
            return;
        }
        var view = org.bukkit.inventory.MenuType.MERCHANT.builder()
                .merchant(merchant)
                .checkReachable(false)
                .build(player);
        player.openInventory(view);
    }
}
