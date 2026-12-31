package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.ItemBuilder;
import com.blissmp.utils.Text;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.command.CommandSender;

import java.util.List;

/**
 * Conversion of {@code Main system/items.sk} — every on-load item template,
 * the trade-gem builder, the soul items and /givemythicstest.
 * Template strings are reproduced verbatim from the original script.
 */
public final class ItemsFeature implements Feature {

    private BlissMP plugin;

    @Override
    public String name() {
        return "items.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        loadTemplates();
        plugin.getCommands().register(new GiveMythicsTest(), "givemythicstest");
    }

    @Override
    public void disable() {
        // Templates are temporary variables; cleared with the session.
    }

    private void loadTemplates() {
        Vars.setTemp("menu",         ItemBuilder.of(Material.GLOBE_BANNER_PATTERN).name("&7[&e&l⭐&7] <##75FDFF>Remote <##FFCF75>Control")
        .customModelData(310).build());
        Vars.setTemp("Bliss.Fire.Vow",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʏᴏᴜ ꜰᴇᴇʟ ᴛʜᴇ ᴀɪʀ ɢᴇᴛᴛɪɴɢ", "&f&lᴡᴀʀᴍᴇʀ ᴀʀᴏᴜɴᴅ ʏᴏᴜ", "&f(<##57FFC7>Pristine&f)", " ", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🧨 <##FF5F33>ғɪʀᴇʙᴀʟʟ").build());
        applyCmdString("Bliss.Fire.Vow", "qfire");
        Vars.setTemp("Bliss.Auratus.Gem",         ItemBuilder.of(Material.COMMAND_BLOCK).name("&x&F&A&F&9&C&6&lᴀᴜʀᴀᴛᴜѕ &x&F&F&D&7&7&3ɢᴇᴍ")
        .lore("&f&lᴍᴀʏ ᴛʜᴇ ᴍᴀʀᴛʏʀᴇᴅ ʙᴇ ɴᴏᴛ ᴀꜰʀᴀɪᴅ", "&f(&x&8&B&6&5&D&DMythic&f)", "", "&x&F&A&F&9&C&6🔮 &x&F&F&E&4&A&Bᴘᴀѕѕɪᴠᴇѕ", "&7- Divine Purity", "&7- Angels Grasp", "&7- Feathered Fall", "&7- Hauling Strike", "", "&x&F&A&F&9&C&6🔮 &x&B&8&F&F&F&Bᴘᴏᴡᴇʀѕ", "&7- &f&x&C&5&A&E&3&0 ᴠᴇɴᴇʀᴀᴛᴇᴅ ᴘᴇʀꜰᴏʀᴀᴛᴏʀѕ", "", "&7- &f&x&D&F&E&2&5&1 ᴇᴄʜᴏɪɴɢ ᴀᴇɢɪѕ")
        .customModelData(1).build());
        Vars.setTemp("Bliss.Heretic.Gem",         ItemBuilder.of(Material.REPEATING_COMMAND_BLOCK).name("&x&8&7&1&6&1&B&lʜᴇʀᴇᴛɪᴄ &x&F&F&D&7&7&3ɢᴇᴍ")
        .lore("&f&lꜰᴇᴀʀ ɪѕ ᴛʜᴇ ᴏɴʟʏ ѕᴀʟᴠᴀᴛɪᴏɴ", "&f(&x&8&B&6&5&D&DMythic&f)", "", "&x&6&F&0&B&0&B🔮 &x&F&F&E&4&A&Bᴘᴀѕѕɪᴠᴇѕ", "&7- Hemorrhage", "&7- Enduring Strength", "&7- Auto Crit", "&7- Blood Hardening", "", "&x&6&F&0&B&0&B🔮 &x&B&8&F&F&F&Bᴘᴏᴡᴇʀѕ", "&7- &x&5&6&0&E&0&F ʙʟᴏᴏᴅѕᴀᴡѕ", "", "&7- &x&7&E&0&8&0&D ʙʟᴏᴏᴅʟɪɴᴋɪɴɢ").build());
        applyCmdString("Bliss.Heretic.Gem", "hereticGem");
        Integer hereticModel = HereticItemModel.numericModel(
                plugin.getConfig().getString("items.heretic-model-style", "updated"));
        if (hereticModel != null) {
            ItemStack item = (ItemStack) Vars.getTemp("Bliss.Heretic.Gem");
            // ItemBuilder edits only the float list and preserves the legacy string model.
            Vars.setTemp("Bliss.Heretic.Gem", ItemBuilder.of(item).customModelData(hereticModel).build());
        }
        Vars.setTemp("Bliss.Gold.Gem",         ItemBuilder.of(Material.PRISMARINE_CRYSTALS).name("&x&F&D&B&1&3&0&lɢᴏʟᴅ &x&F&F&D&7&7&3ɢᴇᴍ")
        .lore("&f&lᴡᴀᴛᴄʜ ᴛʜᴇ ʟɪɴᴇs ᴏғ ʀᴇᴀʟɪᴛʏ ғʀᴀʏ ᴀs ᴇɪɢʜᴛ sᴏᴜʟs ʙᴇᴄᴏᴍᴇ ᴏɴᴇ", "&f(&x&B&9&9&A&6&4Dormant&f)", "", "&x&F&D&B&1&3&0🔮 &x&F&F&E&4&A&Bᴘᴀѕѕɪᴠᴇѕ", "&7- &x&B&C&B&C&B&C&keeeeeeee eeee", "&7- &x&B&C&B&C&B&C&keeeeee!eeee", "&7- &x&B&C&B&C&B&C&kee!eeee eeeee", "&7- &x&B&C&B&C&B&C&keee!!e eeeeeee", "", "&x&F&D&B&1&3&0🔮 &x&F&B&7&2&4&4&lᴀʙɪʟɪᴛʏ", "&7- &x&F&6&9&8&1&8&keeeeee eeee", "", "&x&F&D&B&1&3&0🔮 &x&F&D&B&1&3&0&lᴘᴏᴡᴇʀѕ", "&7- &x&F&C&E&4&7&B&keeeeeeee", "&7- &x&F&C&E&4&7&B&keeeeeee eeeeeeee", "", "&7- &x&F&9&A&9&4&B&keeeeeeeeeeeee", "&7- &x&F&9&A&9&4&B&keeeeeeeeeeee!eeeee")
        .customModelData(10).build());
        Vars.setTemp("Bliss.Gold.Full.Gem",         ItemBuilder.of(Material.PRISMARINE_CRYSTALS).name("&x&F&D&B&1&3&0&lɢᴏʟᴅ &x&F&F&D&7&7&3ɢᴇᴍ")
        .lore("&f&lᴛʜᴇ ᴘɪɴɴᴀᴄʟᴇ ᴏғ ʙʟɪss", "&f(&x&F&F&D&7&7&3Awakened&f)", "", "&x&F&D&B&1&3&0🔮 &x&F&F&E&4&A&Bᴘᴀѕѕɪᴠᴇѕ", "&7- &x&F&F&E&4&A&Bɪᴄʜᴏʀ", "&7- &x&F&F&E&4&A&Bᴍɪᴅᴀs ᴛᴏᴜᴄʜ", "&7- &x&F&F&E&4&A&Bᴘʀᴏᴘʜᴇᴄʏ", "", "&x&F&D&B&1&3&0🔮 &x&F&B&7&2&4&4&lᴀʙɪʟɪᴛʏ", "&7- &x&F&6&9&8&1&8ɢɪʟᴅᴇᴅ ᴡʀᴀᴛʜ", "", "&x&F&D&B&1&3&0🔮 &x&F&D&B&1&3&0&lᴘᴏᴡᴇʀѕ", "&7- &f &x&F&C&E&4&7&Bsɴᴀᴘ", "&7- &x&F&C&E&4&7&Bɢᴏʟᴅᴇɴ ᴅʀɪʟʟ", "&7- &f &x&F&C&E&4&7&Bᴘʀᴏᴘʜᴇᴛ's ʟᴀᴅᴅᴇʀ", "", "&7- &x&F&9&A&9&4&Bɢɪʟᴅᴇᴅ ʙʟɪᴛᴢ", "&7- &f &x&F&9&A&9&4&Bʀᴀʏʟᴀʀ", "&7- &x&F&9&A&9&4&Bɢɪʟᴅᴇᴅ ᴠɪᴏʟᴀ", "&7- &f &x&F&9&A&9&4&Bᴍᴀʀᴋ ᴏғ ᴛʜᴇ ʙᴇᴀsᴛ")
        .customModelData(11).build());
        Vars.setTemp("energytoken",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("§6§lᴇɴᴇʀɢʏ §6ᴛᴏᴋᴇɴ")
        .lore("§8[Left Click] energy bottle to obtain", "§7Can be traded with special villagers.")
        .customModelData(301).build());
        Vars.setTemp("gem::fire::name", "<##FE8120>&lғɪʀᴇ");
        Vars.setTemp("gem::fire::cmd", 2);
        Vars.setTemp("gem::fire::cmd_broken", 102);
        Vars.setTemp("gem::speed::name", "<##FEFD17>&lsᴘᴇᴇᴅ");
        Vars.setTemp("gem::speed::cmd", 8);
        Vars.setTemp("gem::speed::cmd_broken", 108);
        Vars.setTemp("gem::strength::name", "<##F10103>&lsᴛʀᴇɴɢᴛʜ");
        Vars.setTemp("gem::strength::cmd", 10);
        Vars.setTemp("gem::strength::cmd_broken", 110);
        Vars.setTemp("gem::wealth::name", "<##0EC912>&lᴡᴇᴀʟᴛʜ");
        Vars.setTemp("gem::wealth::cmd", 12);
        Vars.setTemp("gem::wealth::cmd_broken", 112);
        Vars.setTemp("gem::flux::name", "<##5ED7FF>&lғʟᴜx");
        Vars.setTemp("gem::flux::cmd", 16);
        Vars.setTemp("gem::flux::cmd_broken", 116);
        Vars.setTemp("gem::astra::name", "<##A01FFF>&lᴀsᴛʀᴀ");
        Vars.setTemp("gem::astra::cmd", 14);
        Vars.setTemp("gem::astra::cmd_broken", 114);
        Vars.setTemp("gem::life::name", "<##FE04B4>&lʟɪғᴇ");
        Vars.setTemp("gem::life::cmd", 4);
        Vars.setTemp("gem::life::cmd_broken", 104);
        Vars.setTemp("gem::puff::name", "<##EFEFEF>&lᴘᴜғғ");
        Vars.setTemp("gem::puff::cmd", 6);
        Vars.setTemp("gem::puff::cmd_broken", 106);
        Vars.setTemp("energyitem::broken",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("&8&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
        .lore("&fLeft Click to trade!")
        .customModelData(302).build());
        Vars.setTemp("energyitem::broken::expired",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("&8&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
        .lore("&fExpired")
        .customModelData(302).build());
        Vars.setTemp("energyitem::trade::0",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
        .lore("&fLeft Click to trade!", "&fThis will leave you on the &7Broken &fstate")
        .customModelData(300).build());
        Vars.setTemp("energyitem::trade::1",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
        .lore("&fLeft Click to trade!", "&fThis will leave you on the <##FF1111>Ruined &fstate")
        .customModelData(300).build());
        Vars.setTemp("energyitem::trade::2",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
        .lore("&fLeft Click to trade!", "&fThis will leave you on the <##FFC929>Damaged &fstate")
        .customModelData(300).build());
        Vars.setTemp("energyitem::trade::3",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
        .lore("&fLeft Click to trade!", "&fThis will leave you on the <##7958DB>Cracked &fstate")
        .customModelData(300).build());
        Vars.setTemp("energyitem::trade::4",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
        .lore("&fLeft Click to trade!", "&fThis will leave you on the <##57FF8F>Scratched &fstate")
        .customModelData(300).build());
        Vars.setTemp("energyitem::trade::5",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
        .lore("&fLeft Click to trade!", "&fThis will leave you on the <##57FFC7>Pristine &fstate")
        .customModelData(300).build());
        Vars.setTemp("energyitem::trade::6",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
        .lore("&fLeft Click to trade!", "&fThis will leave you on the <##57FFC7>Pristine &f+ <##96FFD9>1 &fstate")
        .customModelData(300).build());
        Vars.setTemp("energyitem::trade::7",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
        .lore("&fLeft Click to trade!", "&fThis will leave you on the <##57FFC7>Pristine &f+ <##96FFD9>2 &fstate")
        .customModelData(300).build());
        Vars.setTemp("energyitem::trade::8",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
        .lore("&fLeft Click to trade!", "&fThis will leave you on the <##57FFC7>Pristine &f+ <##96FFD9>3 &fstate")
        .customModelData(300).build());
        Vars.setTemp("energyitem::trade::9",         ItemBuilder.of(Material.NAUTILUS_SHELL).name("<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
        .lore("&fLeft Click to trade!", "&fThis will leave you on the <##57FFC7>Pristine &f+ <##96FFD9>4 &fstate")
        .customModelData(300).build());
        Vars.setTemp("gem::fire::2::10",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "<##FE8120>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Autosmelt", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🧨 <##FF5F33>ғɪʀᴇʙᴀʟʟ &4🧑🏻", "&7-&f🧨<##FF5F33> ᴍᴇᴛᴇᴏʀ ꜱʜᴏᴡᴇʀ &4🤼", "&f", "&7-&f🥾<##248FD1> ᴄᴏᴢʏ Cᴀᴍᴘғɪʀᴇ")
        .customModelData(2)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::flux::2::10",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "<##03EAFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Tireless", "&7- Conduction", "&7- Charged", "&f", "<##03EAFF>🔮 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- ☄ <##03EAFF>ᴇɴᴇʀɢʏ ʙᴇᴀᴍ &4🧑🏻", "&7- ☄ <##03EAFF>ɢʀᴏᴜɴᴅ &7 &4🤼", "&f", "&7- 🌀 <##03EAFF>Kinetic Overdrive &a🤼")
        .customModelData(16)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::strength::2::10",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "<##F10303>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🤺 <##B5B5B5>ғʀᴀɪʟᴇʀ &4🧑🏻", "&7- &f🤺 <##B5B5B5>ɴᴜʟʟɪғʏ &4🤼", "&f", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🧑🏻", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🤼")
        .customModelData(10)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::life::2::10",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "<##FE04B4>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Radiant Fist", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛ ᴅʀᴀɪɴᴇʀ &4🧑🏻", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛʟᴏᴄᴋ &4🤼", "&f", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🧑🏻", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🤼")
        .customModelData(4)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::speed::2::10",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "&7<##FEFD17>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🎯 <##FFE86E>ʙʟᴜʀ", "&f", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🧑🏻", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🤼")
        .customModelData(8)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::puff::2::10",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "&f🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Sculk Silence", "&7- Crop Tramp-Less", "&f", "&f🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🧑🏻", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🤼", "&f", "&7- &f⏫ ᴅᴀsʜ")
        .customModelData(6)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::wealth::2::10",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "<##0EC912>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Luck", "&7- Enchants Mending", "&7- Enchants Fortune", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Extra EXP", "&7- Durability Chip", "&7- Double Debris", "&f", "<##0EC912>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🍀 &cᴜɴғᴏʀᴛᴜɴᴇ &4🧑🏻", "&7-&f🍀 &cɪᴛᴇᴍ ʟᴏᴄᴋ &4🤼", "&f", "&7-&f💸 <##FFC642>ʀɪᴄʜ ʀᴜsʜ &a🧑🏻", "&7-&f💸 <##FFC642>ᴀᴍʟɪꜰɪᴄᴀᴛɪᴏɴ &a🤼          ")
        .customModelData(12)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::astra::2::10",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "<##A01FFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🔪 <##BFB8B8>ᴅᴀɢɢᴇʀs &4🧑🏻", "&7- &f🔪 &7ᴜɴʙᴏᴜɴᴅᴇᴅ &4🤼", "&f", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴘʀᴏᴊᴇᴄᴛɪᴏɴ &a🧑🏻", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴠᴏɪᴅ &a🤼")
        .customModelData(14)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::fire::1::10",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE8120>&lғɪʀᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "<##FE8120>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Autosmelt", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(1)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::flux::1::10",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##5ED7FF>&lғʟᴜx <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "<##03EAFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Tireless", "&7- Conduction", "&f", "<##03EAFF>🔺 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(15)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::strength::1::10",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "<##F10303>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f&lUnknown")
        .customModelData(9)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::life::1::10",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE04B4>&lʟɪғᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "<##FE04B4>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Radiant Fist", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(3)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::speed::1::10",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "&7 <##FEFD17>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(7)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::puff::1::10",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "&f🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Sculk Silence", "&7- Crop Tramp-Less", "&f", "&f🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lunkown")
        .customModelData(5)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::wealth::1::10",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "<##0EC912>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Luck", "&7- Enchants Mending", "&7- Enchants Fortune", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Extra EXP", "&7- Durability Chip", "&f", "<##0EC912>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(11)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::astra::1::10",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)", "&f", "<##A01FFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(14)
        .flags(ItemFlag.HIDE_ENCHANTS)
        .enchant(Enchantment.MENDING, 1).build());
        Vars.setTemp("gem::fire::2::9",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "<##FE8120>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Autosmelt", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🧨 <##FF5F33>ғɪʀᴇʙᴀʟʟ &4🧑🏻", "&7-&f🧨<##FF5F33> ᴍᴇᴛᴇᴏʀ ꜱʜᴏᴡᴇʀ &4🤼", "&f", "&7-&f🥾<##248FD1> ᴄᴏᴢʏ Cᴀᴍᴘғɪʀᴇ")
        .customModelData(2)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::2::9",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "<##03EAFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Tireless", "&7- Conduction", "&7- Charged", "&f", "<##03EAFF>🔮 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- ☄ <##03EAFF>ᴇɴᴇʀɢʏ ʙᴇᴀᴍ &4🧑🏻", "&7- ☄ <##03EAFF>ɢʀᴏᴜɴᴅ &7 &4🤼", "&f", "&7- 🌀 <##03EAFF>Kinetic Overdrive &a🤼")
        .customModelData(16)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::2::9",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "<##F10303>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🤺 <##B5B5B5>ғʀᴀɪʟᴇʀ &4🧑🏻", "&7- &f🤺 <##B5B5B5>ɴᴜʟʟɪғʏ &4🤼", "&f", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🧑🏻", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🤼")
        .customModelData(10)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::2::9",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "<##FE04B4>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Radiant Fist", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛ ᴅʀᴀɪɴᴇʀ &4🧑🏻", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛʟᴏᴄᴋ &4🤼", "&f", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🧑🏻", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🤼")
        .customModelData(4)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::2::9",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "&7<##FEFD17>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🎯 <##FFE86E>ʙʟᴜʀ", "&f", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🧑🏻", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🤼")
        .customModelData(8)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::2::9",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "&f🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Sculk Silence", "&7- Crop Tramp-Less", "&f", "&f🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🧑🏻", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🤼", "&f", "&7- &f⏫ ᴅᴀsʜ")
        .customModelData(6)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::2::9",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "<##0EC912>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Luck", "&7- Enchants Mending", "&7- Enchants Fortune", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Extra EXP", "&7- Durability Chip", "&7- Double Debris", "&f", "<##0EC912>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🍀 &cᴜɴғᴏʀᴛᴜɴᴇ &4🧑🏻", "&7-&f🍀 &cɪᴛᴇᴍ ʟᴏᴄᴋ &4🤼", "&f", "&7-&f💸 <##FFC642>ʀɪᴄʜ ʀᴜsʜ &a🧑🏻", "&7-&f💸 <##FFC642>ᴀᴍʟɪꜰɪᴄᴀᴛɪᴏɴ &a🤼          ")
        .customModelData(12)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::2::9",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "<##A01FFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🔪 <##BFB8B8>ᴅᴀɢɢᴇʀs &4🧑🏻", "&7- &f🔪 &7ᴜɴʙᴏᴜɴᴅᴇᴅ &4🤼", "&f", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴘʀᴏᴊᴇᴄᴛɪᴏɴ &a🧑🏻", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴠᴏɪᴅ &a🤼")
        .customModelData(14)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::1::9",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE8120>&lғɪʀᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "<##FE8120>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Autosmelt", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(1)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::1::9",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##5ED7FF>&lғʟᴜx <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "<##03EAFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Tireless", "&7- Conduction", "&f", "<##03EAFF>🔺 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(15)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::1::9",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "<##F10303>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f&lUnknown")
        .customModelData(9)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::1::9",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE04B4>&lʟɪғᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "<##FE04B4>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Radiant Fist", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(3)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::1::9",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "&7 <##FEFD17>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(7)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::1::9",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "&f🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Sculk Silence", "&7- Crop Tramp-Less", "&f", "&f🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lunkown")
        .customModelData(5)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::1::9",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "<##0EC912>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Luck", "&7- Enchants Mending", "&7- Enchants Fortune", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Extra EXP", "&7- Durability Chip", "&f", "<##0EC912>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(11)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::1::9",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FFC7>Pristine&f + <##96FFD9>4&f)", "&f", "<##A01FFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(14)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::2::8",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "<##FE8120>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Autosmelt", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🧨 <##FF5F33>ғɪʀᴇʙᴀʟʟ &4🧑🏻", "&7-&f🧨<##FF5F33> ᴍᴇᴛᴇᴏʀ ꜱʜᴏᴡᴇʀ &4🤼", "&f", "&7-&f🥾<##248FD1> ᴄᴏᴢʏ Cᴀᴍᴘғɪʀᴇ")
        .customModelData(2)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::2::8",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "<##03EAFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Tireless", "&7- Conduction", "&7- Charged", "&f", "<##03EAFF>🔮 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- ☄ <##03EAFF>ᴇɴᴇʀɢʏ ʙᴇᴀᴍ &4🧑🏻", "&7- ☄ <##03EAFF>ɢʀᴏᴜɴᴅ &7 &4🤼", "&f", "&7- 🌀 <##03EAFF>Kinetic Overdrive &a🤼")
        .customModelData(16)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::2::8",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "<##F10303>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🤺 <##B5B5B5>ғʀᴀɪʟᴇʀ &4🧑🏻", "&7- &f🤺 <##B5B5B5>ɴᴜʟʟɪғʏ &4🤼", "&f", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🧑🏻", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🤼")
        .customModelData(10)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::2::8",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "<##FE04B4>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Radiant Fist", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛ ᴅʀᴀɪɴᴇʀ &4🧑🏻", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛʟᴏᴄᴋ &4🤼", "&f", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🧑🏻", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🤼")
        .customModelData(4)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::2::8",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "&7<##FEFD17>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🎯 <##FFE86E>ʙʟᴜʀ", "&f", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🧑🏻", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🤼")
        .customModelData(8)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::2::8",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "&f🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Sculk Silence", "&7- Crop Tramp-Less", "&f", "&f🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🧑🏻", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🤼", "&f", "&7- &f⏫ ᴅᴀsʜ")
        .customModelData(6)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::2::8",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "<##0EC912>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Luck", "&7- Enchants Mending", "&7- Enchants Fortune", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Extra EXP", "&7- Durability Chip", "&7- Double Debris", "&f", "<##0EC912>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🍀 &cᴜɴғᴏʀᴛᴜɴᴇ &4🧑🏻", "&7-&f🍀 &cɪᴛᴇᴍ ʟᴏᴄᴋ &4🤼", "&f", "&7-&f💸 <##FFC642>ʀɪᴄʜ ʀᴜsʜ &a🧑🏻", "&7-&f💸 <##FFC642>ᴀᴍʟɪꜰɪᴄᴀᴛɪᴏɴ &a🤼          ")
        .customModelData(12)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::2::8",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "<##A01FFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🔪 <##BFB8B8>ᴅᴀɢɢᴇʀs &4🧑🏻", "&7- &f🔪 &7ᴜɴʙᴏᴜɴᴅᴇᴅ &4🤼", "&f", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴘʀᴏᴊᴇᴄᴛɪᴏɴ &a🧑🏻", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴠᴏɪᴅ &a🤼")
        .customModelData(14)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::1::8",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE8120>&lғɪʀᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "<##FE8120>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Autosmelt", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(1)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::1::8",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##5ED7FF>&lғʟᴜx <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "<##03EAFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Tireless", "&7- Conduction", "&f", "<##03EAFF>🔺 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(15)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::1::8",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "<##F10303>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f&lUnknown")
        .customModelData(9)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::1::8",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE04B4>&lʟɪғᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "<##FE04B4>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Radiant Fist", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(3)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::1::8",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "&7 <##FEFD17>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(7)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::1::8",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "&f🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Sculk Silence", "&7- Crop Tramp-Less", "&f", "&f🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lunkown")
        .customModelData(5)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::1::8",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "<##0EC912>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Luck", "&7- Enchants Mending", "&7- Enchants Fortune", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Extra EXP", "&7- Durability Chip", "&f", "<##0EC912>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(11)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::1::8",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FFC7>Pristine&f + <##96FFD9>3&f)", "&f", "<##A01FFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(14)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::2::7",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "<##FE8120>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Autosmelt", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🧨 <##FF5F33>ғɪʀᴇʙᴀʟʟ &4🧑🏻", "&7-&f🧨<##FF5F33> ᴍᴇᴛᴇᴏʀ ꜱʜᴏᴡᴇʀ &4🤼", "&f", "&7-&f🥾<##248FD1> ᴄᴏᴢʏ Cᴀᴍᴘғɪʀᴇ")
        .customModelData(2)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::2::7",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "<##03EAFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Tireless", "&7- Conduction", "&7- Charged", "&f", "<##03EAFF>🔮 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- ☄ <##03EAFF>ᴇɴᴇʀɢʏ ʙᴇᴀᴍ &4🧑🏻", "&7- ☄ <##03EAFF>ɢʀᴏᴜɴᴅ &7 &4🤼", "&f", "&7- 🌀 <##03EAFF>Kinetic Overdrive &a🤼")
        .customModelData(16)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::2::7",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "<##F10303>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🤺 <##B5B5B5>ғʀᴀɪʟᴇʀ &4🧑🏻", "&7- &f🤺 <##B5B5B5>ɴᴜʟʟɪғʏ &4🤼", "&f", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🧑🏻", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🤼")
        .customModelData(10)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::2::7",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "<##FE04B4>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Radiant Fist", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛ ᴅʀᴀɪɴᴇʀ &4🧑🏻", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛʟᴏᴄᴋ &4🤼", "&f", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🧑🏻", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🤼")
        .customModelData(4)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::2::7",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "&7<##FEFD17>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🎯 <##FFE86E>ʙʟᴜʀ", "&f", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🧑🏻", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🤼")
        .customModelData(8)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::2::7",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "&f🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Sculk Silence", "&7- Crop Tramp-Less", "&f", "&f🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🧑🏻", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🤼", "&f", "&7- &f⏫ ᴅᴀsʜ")
        .customModelData(6)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::2::7",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "<##0EC912>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Luck", "&7- Enchants Mending", "&7- Enchants Fortune", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Extra EXP", "&7- Durability Chip", "&7- Double Debris", "&f", "<##0EC912>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🍀 &cᴜɴғᴏʀᴛᴜɴᴇ &4🧑🏻", "&7-&f🍀 &cɪᴛᴇᴍ ʟᴏᴄᴋ &4🤼", "&f", "&7-&f💸 <##FFC642>ʀɪᴄʜ ʀᴜsʜ &a🧑🏻", "&7-&f💸 <##FFC642>ᴀᴍʟɪꜰɪᴄᴀᴛɪᴏɴ &a🤼          ")
        .customModelData(12)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::2::7",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "<##A01FFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🔪 <##BFB8B8>ᴅᴀɢɢᴇʀs &4🧑🏻", "&7- &f🔪 &7ᴜɴʙᴏᴜɴᴅᴇᴅ &4🤼", "&f", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴘʀᴏᴊᴇᴄᴛɪᴏɴ &a🧑🏻", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴠᴏɪᴅ &a🤼")
        .customModelData(14)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::1::7",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE8120>&lғɪʀᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "<##FE8120>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Autosmelt", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(1)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::1::7",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##5ED7FF>&lғʟᴜx <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "<##03EAFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Tireless", "&7- Conduction", "&f", "<##03EAFF>🔺 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(15)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::1::7",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "<##F10303>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f&lUnknown")
        .customModelData(9)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::1::7",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE04B4>&lʟɪғᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "<##FE04B4>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Radiant Fist", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(3)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::1::7",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "&7 <##FEFD17>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(7)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::1::7",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "&f🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Sculk Silence", "&7- Crop Tramp-Less", "&f", "&f🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lunkown")
        .customModelData(5)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::1::7",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "<##0EC912>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Luck", "&7- Enchants Mending", "&7- Enchants Fortune", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Extra EXP", "&7- Durability Chip", "&f", "<##0EC912>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(11)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::1::7",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FFC7>Pristine&f + <##96FFD9>2&f)", "&f", "<##A01FFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(14)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::2::6",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "<##FE8120>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Autosmelt", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🧨 <##FF5F33>ғɪʀᴇʙᴀʟʟ &4🧑🏻", "&7-&f🧨<##FF5F33> ᴍᴇᴛᴇᴏʀ ꜱʜᴏᴡᴇʀ &4🤼", "&f", "&7-&f🥾<##248FD1> ᴄᴏᴢʏ Cᴀᴍᴘғɪʀᴇ")
        .customModelData(2)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::2::6",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "<##03EAFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Tireless", "&7- Conduction", "&7- Charged", "&f", "<##03EAFF>🔮 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- ☄ <##03EAFF>ᴇɴᴇʀɢʏ ʙᴇᴀᴍ &4🧑🏻", "&7- ☄ <##03EAFF>ɢʀᴏᴜɴᴅ &7 &4🤼", "&f", "&7- 🌀 <##03EAFF>Kinetic Overdrive &a🤼")
        .customModelData(16)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::2::6",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "<##F10303>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🤺 <##B5B5B5>ғʀᴀɪʟᴇʀ &4🧑🏻", "&7- &f🤺 <##B5B5B5>ɴᴜʟʟɪғʏ &4🤼", "&f", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🧑🏻", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🤼")
        .customModelData(10)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::2::6",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "<##FE04B4>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Radiant Fist", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛ ᴅʀᴀɪɴᴇʀ &4🧑🏻", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛʟᴏᴄᴋ &4🤼", "&f", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🧑🏻", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🤼")
        .customModelData(4)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::2::6",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "&7<##FEFD17>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🎯 <##FFE86E>ʙʟᴜʀ", "&f", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🧑🏻", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🤼")
        .customModelData(8)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::2::6",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "&f🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Sculk Silence", "&7- Crop Tramp-Less", "&f", "&f🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🧑🏻", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🤼", "&f", "&7- &f⏫ ᴅᴀsʜ")
        .customModelData(6)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::2::6",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "<##0EC912>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Luck", "&7- Enchants Mending", "&7- Enchants Fortune", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Extra EXP", "&7- Durability Chip", "&7- Double Debris", "&f", "<##0EC912>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🍀 &cᴜɴғᴏʀᴛᴜɴᴇ &4🧑🏻", "&7-&f🍀 &cɪᴛᴇᴍ ʟᴏᴄᴋ &4🤼", "&f", "&7-&f💸 <##FFC642>ʀɪᴄʜ ʀᴜsʜ &a🧑🏻", "&7-&f💸 <##FFC642>ᴀᴍʟɪꜰɪᴄᴀᴛɪᴏɴ &a🤼          ")
        .customModelData(12)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::2::6",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "<##A01FFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🔪 <##BFB8B8>ᴅᴀɢɢᴇʀs &4🧑🏻", "&7- &f🔪 &7ᴜɴʙᴏᴜɴᴅᴇᴅ &4🤼", "&f", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴘʀᴏᴊᴇᴄᴛɪᴏɴ &a🧑🏻", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴠᴏɪᴅ &a🤼")
        .customModelData(14)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::1::6",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE8120>&lғɪʀᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "<##FE8120>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Autosmelt", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(1)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::1::6",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##5ED7FF>&lғʟᴜx <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "<##03EAFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Tireless", "&7- Conduction", "&f", "<##03EAFF>🔺 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(15)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::1::6",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "<##F10303>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f&lUnknown")
        .customModelData(9)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::1::6",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE04B4>&lʟɪғᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "<##FE04B4>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Radiant Fist", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(3)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::1::6",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "&7 <##FEFD17>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(7)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::1::6",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "&f🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Sculk Silence", "&7- Crop Tramp-Less", "&f", "&f🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lunkown")
        .customModelData(5)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::1::6",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "<##0EC912>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Luck", "&7- Enchants Mending", "&7- Enchants Fortune", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Extra EXP", "&7- Durability Chip", "&f", "<##0EC912>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(11)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::1::6",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FFC7>Pristine&f + <##96FFD9>1&f)", "&f", "<##A01FFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(14)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::2::5",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f)", "&f", "<##FE8120>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Autosmelt", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🧨 <##FF5F33>ғɪʀᴇʙᴀʟʟ &4🧑🏻", "&7-&f🧨<##FF5F33> ᴍᴇᴛᴇᴏʀ ꜱʜᴏᴡᴇʀ &4🤼", "&f", "&7-&f🥾<##248FD1> ᴄᴏᴢʏ Cᴀᴍᴘғɪʀᴇ")
        .customModelData(2)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::2::5",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&7)", "<##03EAFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Tireless", "&7- Conduction", "&7- Charged", "&f", "<##03EAFF>🔮 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- ☄ <##03EAFF>ᴇɴᴇʀɢʏ ʙᴇᴀᴍ &4🧑🏻", "&7- ☄ <##03EAFF>ɢʀᴏᴜɴᴅ &7 &4🤼", "&f", "&7- 🌀 <##03EAFF>Kinetic Overdrive &a🤼")
        .customModelData(16)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::2::5",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FFC7>Pristine&f)", "&f", "<##F10303>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🤺 <##B5B5B5>ғʀᴀɪʟᴇʀ &4🧑🏻", "&7- &f🤺 <##B5B5B5>ɴᴜʟʟɪғʏ &4🤼", "&f", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🧑🏻", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🤼")
        .customModelData(10)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::2::5",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FFC7>Pristine&f)", "&f", "<##FE04B4>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Radiant Fist", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛ ᴅʀᴀɪɴᴇʀ &4🧑🏻", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛʟᴏᴄᴋ &4🤼", "&f", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🧑🏻", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🤼")
        .customModelData(4)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::2::5",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FFC7>Pristine&f)", "&f", "&7<##FEFD17>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🎯 <##FFE86E>ʙʟᴜʀ", "&f", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🧑🏻", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🤼")
        .customModelData(8)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::2::5",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FFC7>Pristine&f)", "&f", "&f🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Sculk Silence", "&7- Crop Tramp-Less", "&f", "&f🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🧑🏻", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🤼", "&f", "&7- &f⏫ ᴅᴀsʜ")
        .customModelData(6)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::2::5",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FFC7>Pristine&f)", "&f", "<##0EC912>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Luck", "&7- Enchants Mending", "&7- Enchants Fortune", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Extra EXP", "&7- Durability Chip", "&7- Double Debris", "&f", "<##0EC912>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🍀 &cᴜɴғᴏʀᴛᴜɴᴇ &4🧑🏻", "&7-&f🍀 &cɪᴛᴇᴍ ʟᴏᴄᴋ &4🤼", "&f", "&7-&f💸 <##FFC642>ʀɪᴄʜ ʀᴜsʜ &a🧑🏻", "&7-&f💸 <##FFC642>ᴀᴍʟɪꜰɪᴄᴀᴛɪᴏɴ &a🤼          ")
        .customModelData(12)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::2::5",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FFC7>Pristine&7)", "<##A01FFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🔪 <##BFB8B8>ᴅᴀɢɢᴇʀs &4🧑🏻", "&7- &f🔪 &7ᴜɴʙᴏᴜɴᴅᴇᴅ &4🤼", "&f", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴘʀᴏᴊᴇᴄᴛɪᴏɴ &a🧑🏻", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴠᴏɪᴅ &a🤼")
        .customModelData(14)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::1::5",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE8120>&lғɪʀᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&f)", "&f", "<##FE8120>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Autosmelt", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(1)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::1::5",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##5ED7FF>&lғʟᴜx <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FFC7>Pristine&7)", "<##03EAFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Tireless", "&7- Conduction", "&f", "<##03EAFF>🔺 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(15)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::1::5",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FFC7>Pristine&f)", "&f", "<##F10303>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f&lUnknown")
        .customModelData(9)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::1::5",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE04B4>&lʟɪғᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FFC7>Pristine&f)", "&f", "<##FE04B4>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Radiant Fist", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(3)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::1::5",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FFC7>Pristine&f)", "&f", "&7 <##FEFD17>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(7)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::1::5",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FFC7>Pristine&f)", "&f", "&f🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Sculk Silence", "&7- Crop Tramp-Less", "&f", "&f🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lunkown")
        .customModelData(5)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::1::5",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FFC7>Pristine&f)", "&f", "<##0EC912>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Luck", "&7- Enchants Mending", "&7- Enchants Fortune", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Extra EXP", "&7- Durability Chip", "&f", "<##0EC912>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(11)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::1::5",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FFC7>Pristine&7)", "&f", "<##A01FFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(14)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::1::4",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE8120>&lғɪʀᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FF8F>Scratched&f)", "&f", "<##FE8120>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(21)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::1::4",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##5ED7FF>&lғʟᴜx <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FF8F>Scratched&7)", "<##03EAFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Conduction", "&f", "<##03EAFF>🔺 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(35)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::1::4",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FF8F>Scratched&f)", "&f", "<##F10303>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f&lUnknown")
        .customModelData(29)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::1::4",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE04B4>&lʟɪғᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FF8F>Scratched&f)", "&f", "<##FE04B4>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(23)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::1::4",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FF8F>Scratched&f)", "&f", "&7 <##FEFD17>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(27)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::1::4",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FF8F>Scratched&f)", "&f", "&f🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Crop Tramp-Less", "&f", "&f🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lrequired")
        .customModelData(25)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::1::4",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FF8F>Scratched&f)", "&f", "<##0EC912>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Enchants Mending", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Durability Chip", "&f", "<##0EC912>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(31)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::1::4",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FF8F>Scratched&7)", "<##A01FFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(33)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::2::4",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##57FF8F>Scratched&f)", "&f", "<##FE8120>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Flamestrike", "&7- Fireshot", "&f ", "<##FE8120>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🧨 <##FF5F33>ғɪʀᴇʙᴀʟʟ &4🧑🏻", "&7-&f🧨<##FF5F33> ᴍᴇᴛᴇᴏʀ ꜱʜᴏᴡᴇʀ &4🤼", "&f", "&7-&f🥾<##248FD1> ᴄᴏᴢʏ Cᴀᴍᴘғɪʀᴇ")
        .customModelData(22)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::2::4",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##57FF8F>Scratched&f)", "<##03EAFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&7- Conduction", "&f", "<##03EAFF>🔮 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- ☄ <##03EAFF>ᴇɴᴇʀɢʏ ʙᴇᴀᴍ &4🧑🏻", "&7- ☄ <##03EAFF>ɢʀᴏᴜɴᴅ &7 &4🤼", "&f", "&7- 🌀 <##03EAFF>Kinetic Overdrive &a🤼")
        .customModelData(36)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::2::4",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##57FF8F>Scratched&f)", "&f", "<##F10303>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🤺 <##B5B5B5>ғʀᴀɪʟᴇʀ &4🧑🏻", "&7- &f🤺 <##B5B5B5>ɴᴜʟʟɪғʏ &4🤼", "&f", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🧑🏻", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🤼")
        .customModelData(30)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::2::4",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##57FF8F>Scratched&f)", "&f", "<##FE04B4>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Bonus Saturation", "&7- Bonus Absorption", "&7- Wither Immune", "&f", "<##FE04B4>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛ ᴅʀᴀɪɴᴇʀ &4🧑🏻", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛʟᴏᴄᴋ &4🤼", "&f", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🧑🏻", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🤼")
        .customModelData(24)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::2::4",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##57FF8F>Scratched&f)", "&f", "&7<##FEFD17>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Dolphins grace", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🎯 <##FFE86E>ʙʟᴜʀ", "&f", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🧑🏻", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🤼")
        .customModelData(28)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::2::4",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##57FF8F>Scratched&f)", "&f", "&f🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Power", "&7- Enchants Punch", "&7- Crop Tramp-Less", "&f", "&f🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🧑🏻", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🤼", "&f", "&7- &f⏫ ᴅᴀsʜ")
        .customModelData(26)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::2::4",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##57FF8F>Scratched&f)", "&f", "<##0EC912>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Hero of the Village", "&7- Enchants Mending", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Durability Chip", "&f", "<##0EC912>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🍀 &cᴜɴғᴏʀᴛᴜɴᴇ &4🧑🏻", "&7-&f🍀 &cɪᴛᴇᴍ ʟᴏᴄᴋ &4🤼", "&f", "&7-&f💸 <##FFC642>ʀɪᴄʜ ʀᴜsʜ &a🧑🏻", "&7-&f💸 <##FFC642>ᴀᴍʟɪꜰɪᴄᴀᴛɪᴏɴ &a🤼          ")
        .customModelData(32)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::2::4",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##57FF8F>Scratched&7)", "<##A01FFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Phasing", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🔪 <##BFB8B8>ᴅᴀɢɢᴇʀs &4🧑🏻", "&7- &f🔪 &7ᴜɴʙᴏᴜɴᴅᴇᴅ &4🤼", "&f", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴘʀᴏᴊᴇᴄᴛɪᴏɴ &a🧑🏻", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴠᴏɪᴅ &a🤼")
        .customModelData(34)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::2::3",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##7958db>Cracked&f)", "&f", "<##FE8120>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Flamestrike", "&f ", "<##FE8120>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🧨 <##FF5F33>ғɪʀᴇʙᴀʟʟ &4🧑🏻", "&7-&f🧨<##FF5F33> ᴍᴇᴛᴇᴏʀ ꜱʜᴏᴡᴇʀ &4🤼", "&f", "&7-&f🥾<##248FD1> ᴄᴏᴢʏ Cᴀᴍᴘғɪʀᴇ")
        .customModelData(42)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::2::3",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##7958db>Cracked&f)", "<##03EAFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&f", "<##03EAFF>🔮 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- ☄ <##03EAFF>ᴇɴᴇʀɢʏ ʙᴇᴀᴍ &4🧑🏻", "&7- ☄ <##03EAFF>ɢʀᴏᴜɴᴅ &7 &4🤼", "&f", "&7- 🌀 <##03EAFF>Kinetic Overdrive &a🤼")
        .customModelData(56)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::2::3",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##7958db>Cracked&f)", "&f", "<##F10303>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🤺 <##B5B5B5>ғʀᴀɪʟᴇʀ &4🧑🏻", "&7- &f🤺 <##B5B5B5>ɴᴜʟʟɪғʏ &4🤼", "&f", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🧑🏻", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🤼")
        .customModelData(50)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::2::3",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##7958db>Cracked&f)", "&f", "<##FE04B4>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Bonus Saturation", "&7- Bonus Absorption", "&f", "<##FE04B4>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛ ᴅʀᴀɪɴᴇʀ &4🧑🏻", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛʟᴏᴄᴋ &4🤼", "&f", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🧑🏻", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🤼")
        .customModelData(44)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::2::3",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##7958db>Cracked&f)", "&f", "&7<##FEFD17>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🎯 <##FFE86E>ʙʟᴜʀ", "&f", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🧑🏻", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🤼")
        .customModelData(48)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::2::3",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##7958db>Cracked&f)", "&f", "&f🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Punch", "&7- Crop Tramp-Less", "&f", "&f🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🧑🏻", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🤼", "&f", "&7- &f⏫ ᴅᴀsʜ")
        .customModelData(46)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::2::3",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##7958db>Cracked&f)", "&f", "<##0EC912>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Durability Chip", "&f", "<##0EC912>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🍀 &cᴜɴғᴏʀᴛᴜɴᴇ &4🧑🏻", "&7-&f🍀 &cɪᴛᴇᴍ ʟᴏᴄᴋ &4🤼", "&f", "&7-&f💸 <##FFC642>ʀɪᴄʜ ʀᴜsʜ &a🧑🏻", "&7-&f💸 <##FFC642>ᴀᴍʟɪꜰɪᴄᴀᴛɪᴏɴ &a🤼          ")
        .customModelData(52)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::2::3",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##7958db>Cracked&f)", "<##A01FFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🔪 <##BFB8B8>ᴅᴀɢɢᴇʀs &4🧑🏻", "&7- &f🔪 &7ᴜɴʙᴏᴜɴᴅᴇᴅ &4🤼", "&f", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴘʀᴏᴊᴇᴄᴛɪᴏɴ &a🧑🏻", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴠᴏɪᴅ &a🤼")
        .customModelData(54)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::1::3",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE8120>&lғɪʀᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##7958db>Cracked&f)", "&f", "<##FE8120>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&7- Flamestrike", "&f ", "<##FE8120>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(41)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::1::3",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##5ED7FF>&lғʟᴜx <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##7958db>Cracked&7)", "<##03EAFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&7- Shocking Chance", "&f", "<##03EAFF>🔺 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(55)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::1::3",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##7958db>Cracked&f)", "&f", "<##F10303>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&7- Enchants Sharpness", "&f", "<##F10303>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f&lUnknown")
        .customModelData(49)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::1::3",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE04B4>&lʟɪғᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##7958db>Cracked&f)", "&f", "<##FE04B4>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&7- Bonus Saturation", "&7- Bonus Absorption", "&f", "<##FE04B4>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(43)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::1::3",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##7958db>Cracked&f)", "&f", "&7 <##FEFD17>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Enchants Efficiency", "&7- Enchants Soul Speed", "&f", "<##FEFD17>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(47)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::1::3",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##7958db>Cracked&f)", "&f", "&f🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- Enchants Punch", "&7- Crop Tramp-Less", "&f", "&f🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lrequired")
        .customModelData(45)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::1::3",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##7958db>Cracked&f)", "&f", "<##0EC912>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Enchants Looting", "&7- Bonus Ores", "&7- Durability Chip", "&f", "<##0EC912>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(51)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::1::3",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##7958db>Cracked&7)", "<##A01FFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(53)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::2::2",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f(<##FFC929>Damaged&f)", "&f", "<##FE8120>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&f ", "<##FE8120>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🧨 <##FF5F33>ғɪʀᴇʙᴀʟʟ &4🧑🏻", "&7-&f🧨<##FF5F33> ᴍᴇᴛᴇᴏʀ ꜱʜᴏᴡᴇʀ &4🤼", "&f", "&7-&f🥾<##248FD1> ᴄᴏᴢʏ Cᴀᴍᴘғɪʀᴇ")
        .customModelData(62)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::2::2",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##FFC929>Damaged&f)", "<##03EAFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&f", "<##03EAFF>🔮 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- ☄ <##03EAFF>ᴇɴᴇʀɢʏ ʙᴇᴀᴍ &4🧑🏻", "&7- ☄ <##03EAFF>ɢʀᴏᴜɴᴅ &7 &4🤼", "&f", "&7- 🌀 <##03EAFF>Kinetic Overdrive &a🤼")
        .customModelData(76)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::2::2",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##FFC929>Damaged&f)", "&f", "<##F10303>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&f", "<##F10303>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🤺 <##B5B5B5>ғʀᴀɪʟᴇʀ &4🧑🏻", "&7- &f🤺 <##B5B5B5>ɴᴜʟʟɪғʏ &4🤼", "&f", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🧑🏻", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🤼")
        .customModelData(70)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::2::2",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##FFC929>Damaged&f)", "&f", "<##FE04B4>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&f", "<##FE04B4>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛ ᴅʀᴀɪɴᴇʀ &4🧑🏻", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛʟᴏᴄᴋ &4🤼", "&f", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🧑🏻", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🤼")
        .customModelData(64)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::2::2",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##FFC929>Damaged&f)", "&f", "&7<##FEFD17>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Enchants Efficiency", "&f", "<##FEFD17>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🎯 <##FFE86E>ʙʟᴜʀ", "&f", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🧑🏻", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🤼")
        .customModelData(68)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::2::2",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##FFC929>Damaged&f)", "&f", "&f🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fall Damage immunity", "&7- (Not Dripstone Immune)", "&7- Crop Tramp-Less", "&f", "&f🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🧑🏻", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🤼", "&f", "&7- &f⏫ ᴅᴀsʜ")
        .customModelData(66)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::2::2",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##FFC929>Damaged&f)", "&f", "<##0EC912>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Durability Chip", "&f", "<##0EC912>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🍀 &cᴜɴғᴏʀᴛᴜɴᴇ &4🧑🏻", "&7-&f🍀 &cɪᴛᴇᴍ ʟᴏᴄᴋ &4🤼", "&f", "&7-&f💸 <##FFC642>ʀɪᴄʜ ʀᴜsʜ &a🧑🏻", "&7-&f💸 <##FFC642>ᴀᴍʟɪꜰɪᴄᴀᴛɪᴏɴ &a🤼          ")
        .customModelData(72)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::2::2",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##FFC929>Damaged&f)", "<##A01FFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Soul Healing", "&7- Soul Capture", "<##A01FFF>", "&7", "<##A01FFF>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🔪 <##BFB8B8>ᴅᴀɢɢᴇʀs &4🧑🏻", "&7- &f🔪 &7ᴜɴʙᴏᴜɴᴅᴇᴅ &4🤼", "&f", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴘʀᴏᴊᴇᴄᴛɪᴏɴ &a🧑🏻", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴠᴏɪᴅ &a🤼")
        .customModelData(74)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::1::2",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE8120>&lғɪʀᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f&lᴡᴀʀᴍᴇʀ ᴀʀᴏᴜɴᴅ ʏᴏᴜ", "&f(<##FFC929>Damaged&f)", "&f", "<##FE8120>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Fire Resistance", "&f ", "<##FE8120>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(61)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::1::2",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##5ED7FF>&lғʟᴜx <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##FFC929>Damaged&7)", "<##03EAFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Flow State", "&f", "<##03EAFF>🔺 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(75)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::1::2",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##FFC929>Damaged&f)", "&f", "<##F10303>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- &7Strength", "&f", "<##F10303>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f&lUnknown")
        .customModelData(69)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::1::2",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE04B4>&lʟɪғᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##FFC929>Damaged&f)", "&f", "<##FE04B4>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Green Thumb", "&f", "<##FE04B4>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(63)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::1::2",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##FFC929>Damaged&f)", "&f", "&7 <##FEFD17>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Speed", "&7- Enchants Efficiency", "&f", "<##FEFD17>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(67)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::1::2",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##FFC929>Damaged&f)", "&f", "&f🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Crop Tramp-Less", "&f", "&f🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lrequired")
        .customModelData(65)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::1::2",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##FFC929>Damaged&f)", "&f", "<##0EC912>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Durability Chip", "&f", "<##0EC912>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(71)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::1::2",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##FFC929>Damaged&7)", "<##A01FFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7- Soul Healing", "<##A01FFF>", "<##A01FFF>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(73)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::2::1",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f&lᴡᴀʀᴍᴇʀ ᴀʀᴏᴜɴᴅ ʏᴏᴜ", "&f(<##FF1111>Ruined&f)", "&f", "<##FE8120>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f ", "<##FE8120>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🧨 <##FF5F33>ғɪʀᴇʙᴀʟʟ &4🧑🏻", "&7-&f🧨<##FF5F33> ᴍᴇᴛᴇᴏʀ ꜱʜᴏᴡᴇʀ &4🤼", "&f", "&7-&f🥾<##248FD1> ᴄᴏᴢʏ Cᴀᴍᴘғɪʀᴇ")
        .customModelData(82)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::2::1",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##FF1111>Ruined&f)", "<##03EAFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f", "<##03EAFF>🔮 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- ☄ <##03EAFF>ᴇɴᴇʀɢʏ ʙᴇᴀᴍ &4🧑🏻", "&7- ☄ <##03EAFF>ɢʀᴏᴜɴᴅ &7 &4🤼", "&f", "&7- 🌀 <##03EAFF>Kinetic Overdrive &a🤼")
        .customModelData(96)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::2::1",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##FF1111>Ruined&f)", "&f", "<##F10303>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f", "<##F10303>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🤺 <##B5B5B5>ғʀᴀɪʟᴇʀ &4🧑🏻", "&7- &f🤺 <##B5B5B5>ɴᴜʟʟɪғʏ &4🤼", "&f", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🧑🏻", "&7- &f⚔<##910D0D> ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ &a🤼")
        .customModelData(90)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::2::1",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##FF1111>Ruined&f)", "&f", "<##FE04B4>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f", "<##FE04B4>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛ ᴅʀᴀɪɴᴇʀ &4🧑🏻", "&7- &f💘<##FF429A> ʜᴇᴀʀᴛʟᴏᴄᴋ &4🤼", "&f", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🧑🏻", "&7- &f💖<##B8FFFA> ᴄɪʀᴄʟᴇ ᴏғ ʟɪғᴇ &a🤼")
        .customModelData(84)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::2::1",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##FF1111>Ruined&f)", "&f", "&7<##FEFD17>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f", "<##FEFD17>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🎯 <##FFE86E>ʙʟᴜʀ", "&f", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🧑🏻", "&7- 🌩 <##61FFEA>sᴘᴇᴇᴅʏ sᴛᴏʀᴍ &4🤼")
        .customModelData(88)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::2::1",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##FF1111>Ruined&f)", "&f", "&f🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f", "&f🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🧑🏻", "&7- &f☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ &4🤼", "&f", "&7- &f⏫ ᴅᴀsʜ")
        .customModelData(86)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::2::1",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##FF1111>Ruined&f)", "&f", "<##0EC912>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f", "<##0EC912>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7-&f🍀 &cᴜɴғᴏʀᴛᴜɴᴇ &4🧑🏻", "&7-&f🍀 &cɪᴛᴇᴍ ʟᴏᴄᴋ &4🤼", "&f", "&7-&f💸 <##FFC642>ʀɪᴄʜ ʀᴜsʜ &a🧑🏻", "&7-&f💸 <##FFC642>ᴀᴍʟɪꜰɪᴄᴀᴛɪᴏɴ &a🤼          ")
        .customModelData(92)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::2::1",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##FF1111>Ruined&f)", "<##A01FFF>🔮 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "<##A01FFF>", "&7", "<##A01FFF>🔮 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f🔪 <##BFB8B8>ᴅᴀɢɢᴇʀs &4🧑🏻", "&7- &f🔪 &7ᴜɴʙᴏᴜɴᴅᴇᴅ &4🤼", "&f", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴘʀᴏᴊᴇᴄᴛɪᴏɴ &a🧑🏻", "&7- &f👻 <##AABBBF>ᴀsᴛʀᴀʟ ᴠᴏɪᴅ &a🤼")
        .customModelData(94)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::1::1",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE8120>&lғɪʀᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғɪʀᴇ ᴍᴀɴɪᴘᴜʟᴀᴛɪᴏɴ", "&f&lᴡᴀʀᴍᴇʀ ᴀʀᴏᴜɴᴅ ʏᴏᴜ", "&f(<##FF1111>Ruined&f)", "&f", "<##FE8120>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f ", "<##FE8120>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE8120>Crisp", "&f", "<##FE8120>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(81)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::1::1",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##5ED7FF>&lғʟᴜx <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴇᴠᴇʀʏᴛʜɪɴɢ ɪs ᴀ ғʟᴜᴄᴛᴜᴀᴛɪᴏɴ", "&f(<##FF1111>Ruined&7)", "<##03EAFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f", "<##03EAFF>🔺 <##82F3FF>&l ᴀʙɪʟɪᴛʏ", "&7- <##03EAFF>Kinetic Burst", "&f", "<##03EAFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(95)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::1::1",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʜᴀᴠᴇ ᴛʜᴇ sᴛʀᴇɴɢᴛʜ ᴏғ ᴀ ᴀʀᴍʏ", "&f(<##FF1111>Ruined&f)", "&f", "<##F10303>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f", "<##F10303>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##F10303>Bounty Hunter", "&f", "<##F10303>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&7- &f&lUnknown")
        .customModelData(89)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::1::1",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE04B4>&lʟɪғᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴄᴏɴᴛʀᴏʟ ᴛʜᴇ ʙᴀʟᴀɴᴄᴇ ᴏғ ʟɪғᴇ", "&f(<##FF1111>Ruined&f)", "&f", "<##FE04B4>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f", "<##FE04B4>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FE04B4>Vitalaty Vortex", "&f", "<##FE04B4>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(83)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::1::1",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇᴄᴏᴍᴇ ᴀ ʙʟᴜʀ ", "&f(<##FF1111>Ruined&f)", "&f", "&7 <##FEFD17>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f", "<##FEFD17>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##FEFD17> Thunder Step", "&f", "<##FEFD17>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(87)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::1::1",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lʙᴇ ᴛʜᴇ ʙɪɢɢᴇsᴛ ʙɪʀᴅ", "&f(<##FF1111>Ruined&f)", "&f", "&f🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f", "&f🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- &fDouble Jump", "&f", "&f🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lrequired")
        .customModelData(85)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::1::1",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lғᴜᴇʟ ᴀ ᴇᴍᴘɪʀᴇ", "&f(<##FF1111>Ruined&f)", "&f", "<##0EC912>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "&f", "<##0EC912>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##0EC912>Pockets", "&f", "<##0EC912>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(91)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::1::1",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴍᴀɴᴀɢᴇ ᴛʜᴇ ᴛɪᴅᴇs ᴏғ ᴛʜᴇ ᴄᴏsᴍᴏs ", "&f(<##FF1111>Ruined&7)", "<##A01FFF>🔺 <##FFE4AB>ᴘᴀssɪᴠᴇs", "&7No passives", "<##A01FFF>", "<##A01FFF>🔺 <##82F3FF>&lᴀʙɪʟɪᴛʏ", "&7- <##A01FFF>Dimensional Drift", "&f", "<##A01FFF>🔮 <##B8FFFB>&lᴘᴏᴡᴇʀs", "&f&lUnknown")
        .customModelData(93)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::2::0",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE8120>&lғɪʀᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(100)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::2::0",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##5ED7FF>&lғʟᴜx <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(100)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::2::0",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(100)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::2::0",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FE04B4>&lʟɪғᴇ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(100)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::2::0",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(100)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::2::0",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(100)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::2::0",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(100)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::2::0",         ItemBuilder.of(Material.PRISMARINE_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##FFD773>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(100)
        .hideAllFlags().build());
        Vars.setTemp("gem::fire::1::0",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE8120>&lғɪʀᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(99)
        .hideAllFlags().build());
        Vars.setTemp("gem::flux::1::0",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##5ED7FF>&lғʟᴜx <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(99)
        .hideAllFlags().build());
        Vars.setTemp("gem::strength::1::0",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##F10103>&lsᴛʀᴇɴɢᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(99)
        .hideAllFlags().build());
        Vars.setTemp("gem::life::1::0",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FE04B4>&lʟɪғᴇ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(99)
        .hideAllFlags().build());
        Vars.setTemp("gem::speed::1::0",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##FEFD17>&lsᴘᴇᴇᴅ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(99)
        .hideAllFlags().build());
        Vars.setTemp("gem::puff::1::0",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##EFEFEF>&lᴘᴜғғ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(99)
        .hideAllFlags().build());
        Vars.setTemp("gem::wealth::1::0",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##0EC912>&lᴡᴇᴀʟᴛʜ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(99)
        .hideAllFlags().build());
        Vars.setTemp("gem::astra::1::0",         ItemBuilder.of(Material.AMETHYST_SHARD).name("<##A01FFF>&lᴀsᴛʀᴀ <##C7c7c7>ɢᴇᴍ")
        .lore("&f&lᴜsᴇʟᴇss")
        .customModelData(99)
        .hideAllFlags().build());

        // --- buildTradeGemItem trade GUI grid (original double loop) ---
        for (String gem : new String[]{"fire", "speed", "strength", "wealth",
                "flux", "astra", "life", "puff"}) {
            for (int chance : new int[]{100, 50, 33, 25, 20, 16, 14, 12}) {
                Vars.setTemp("tradegui::" + gem + "2::" + chance,
                        buildTradeGemItem(gem, chance, "normal"));
            }
            Vars.setTemp("tradegui::" + gem + "2::0",
                    buildTradeGemItem(gem, 0, "broken"));
            Vars.setTemp("tradegui::" + gem + "2::02",
                    buildTradeGemItem(gem, 0, "current"));
        }

        // --- energy bottles: 0..60 minute variants ---
        for (int idx = 0; idx <= 60; idx++) {
            Vars.setTemp("energyitem::none::" + idx, ItemBuilder.of(Material.NAUTILUS_SHELL)
                    .customModelData(300)
                    .name("<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")
                    .lore("<##96FFD9>&lFrom: <##FFE4AB>None",
                            "&7Expires in: &f&l" + idx + " <##FFE4AB>minutes")
                    .build());
        }

        // --- villager soul items (original loop over three usernames) ---
        String soulBase = "&x&F&A&E&D&C&BV&x&F&A&E&B&C&2i&x&F&A&E&8&B&9l&x&F&B&E&6&A&Fl&x&F&B&E&3&A&6a&x&F&B&E&1&9&Dg&x&F&B&D&F&9&4e&x&F&B&D&C&8&Ar &x&F&C&D&7&7&8S&x&F&C&D&5&6&Fo&x&F&C&D&2&6&5u&x&F&C&D&0&5&Cl";
        String soulLore = "&x&9&A&8&5&C&9ѕ&x&9&A&8&B&C&7ᴏ&x&9&B&9&0&C&6ᴜ&x&9&B&9&6&C&4ʟ &x&9&C&A&1&C&1ᴏ&x&9&D&A&7&C&0ᴡ&x&9&D&A&D&B&Eɴ&x&9&E&B&2&B&Dᴇ&x&9&E&B&8&B&Bʀ";
        int soulIndex = 1;
        for (String soulName : new String[]{"DukeDennis", "DarrenWatkins", "KaiCenat"}) {
            ItemStack soul = ItemBuilder.of(Material.PITCHER_POD)
                    .name(soulBase)
                    .lore(soulLore, "&7" + soulName)
                    .enchant(Enchantment.MENDING, 1)
                    .flags(ItemFlag.HIDE_ENCHANTS)
                    .build();
            Vars.set("Villager.Soul." + soulIndex, soul);
            soulIndex++;
        }
    }

    /** Skript: {@code buildTradeGemItem(gem, chance, mode)}. */
    static ItemStack buildTradeGemItem(String gem, int chance, String mode) {
        Object nameValue = Vars.getTemp("gem::" + gem + "::name");
        if (nameValue == null) {
            return new ItemStack(Material.AIR);
        }
        String name = Vars.string(nameValue);
        int cmd = Vars.getTempInt("gem::" + gem + "::cmd", 0);
        int cmdBroken = Vars.getTempInt("gem::" + gem + "::cmd_broken", 0);
        ItemBuilder builder = ItemBuilder.of(Material.PRISMARINE_SHARD)
                .name(name + " <##FFD773>ɢᴇᴍ");
        if ("current".equals(mode)) {
            builder.customModelData(cmdBroken)
                    .lore("&fChance: 0%")
                    .enchant(Enchantment.UNBREAKING, 1)
                    .flags(ItemFlag.HIDE_ENCHANTS);
        } else if ("broken".equals(mode)) {
            builder.customModelData(cmdBroken)
                    .lore("&fChance: 0%");
        } else {
            builder.customModelData(cmd)
                    .lore("&fChance: " + chance + "%");
        }
        return builder.build();
    }

    /** Attaches custom-model-data strings to an already-built template. */
    private static void applyCmdString(String key, String value) {
        Object existing = Vars.getTemp(key);
        if (existing instanceof ItemStack item) {
            Vars.setTemp(key, ItemBuilder.of(item).customModelDataString(value).build());
        }
    }

    private final class GiveMythicsTest implements CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!(sender instanceof Player player)) {
                return true;
            }
            giveTemplate(player, "Bliss.Fire.Vow");
            giveTemplate(player, "Bliss.Auratus.Gem");
            giveTemplate(player, "Bliss.Heretic.Gem");
            giveTemplate(player, "Bliss.Gold.Gem");
            giveTemplate(player, "Bliss.Gold.Full.Gem");
            for (int cmd : new int[]{1, 2, 3, 4, 5, 6, 7, 8, 10, 11}) {
                player.getInventory().addItem(ItemBuilder.of(Material.PRISMARINE_CRYSTALS)
                        .customModelData(cmd).build());
            }
            return true;
        }

        private void giveTemplate(Player player, String key) {
            Object value = Vars.getTemp(key);
            if (value instanceof ItemStack item) {
                player.getInventory().addItem(item.clone());
            }
        }
    }
}
