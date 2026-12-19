package com.blissmp.features.debug;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Conversion of {@code Debug/mythics.sk} — six debug commands:
 * {@code /modeldata|modeldata2|modeldata3 <n>} give one item with the given
 * custom model data, {@code /shade4} summons the skybox shader display via the
 * console {@code minecraft:summon} command (exact NBT, including the {@code -92} scale
 * and {@code skyboxengine:model_shader_1} item model), and {@code /shadeoff}
 * removes all {@link ItemDisplay} entities natively without dispatching {@code /kill}.
 */
public final class MythicsDebugFeature implements Feature {

    private static final String SHADE4_COMMAND =
            "minecraft:summon item_display ~ ~ ~ {transformation:"
                    + "{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],"
                    + "translation:[0f,0f,0f],scale:[-92f,-92f,-92f]},"
                    + "item:{id:\"minecraft:leather_horse_armor\",count:1,"
                    + "components:{\"minecraft:item_model\":"
                    + "\"skyboxengine:model_shader_1\"}}}";

    @Override
    public String name() {
        return "Debug/mythics.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        plugin.getCommands().register(
                new ModelDataCommand(Material.PRISMARINE_SHARD), "modeldata");
        plugin.getCommands().register(
                new ModelDataCommand(Material.REPEATING_COMMAND_BLOCK), "modeldata2");
        plugin.getCommands().register(
                new ModelDataCommand(Material.ECHO_SHARD), "modeldata3");
        plugin.getCommands().register(new ConsoleCommand(SHADE4_COMMAND), "shade4");
        plugin.getCommands().register(new ShadeOffCommand(), "shadeoff");
    }

    @Override
    public void disable() {
        // commands only
    }

    private static final class ShadeOffCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(org.bukkit.command.CommandSender sender, String label,
                               String[] args) {
            for (World world : Bukkit.getWorlds()) {
                for (ItemDisplay display : world.getEntitiesByClass(ItemDisplay.class)) {
                    display.remove();
                }
            }
            return true;
        }
    }

    private static final class ModelDataCommand implements CommandManager.CommandHandler {
        private final Material material;

        private ModelDataCommand(Material material) {
            this.material = material;
        }

        @Override
        public boolean execute(org.bukkit.command.CommandSender sender, String label,
                               String[] args) {
            if (!(sender instanceof Player p)) {
                return true;
            }
            // Skript: `[<number>]` optional — without a valid arg-1 the give
            // fails at runtime, so nothing is handed out.
            if (args.length < 1) {
                return true;
            }
            int cmd;
            try {
                cmd = (int) Double.parseDouble(args[0]);
            } catch (NumberFormatException ex) {
                return true;
            }
            ItemStack stack = new ItemStack(material);
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                com.blissmp.utils.Bliss.setCustomModelData(meta, cmd);
                stack.setItemMeta(meta);
            }
            p.getInventory().addItem(stack);
            return true;
        }
    }

    private static final class ConsoleCommand implements CommandManager.CommandHandler {
        private final String command;

        private ConsoleCommand(String command) {
            this.command = command;
        }

        @Override
        public boolean execute(org.bukkit.command.CommandSender sender, String label,
                               String[] args) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
            return true;
        }
    }
}
