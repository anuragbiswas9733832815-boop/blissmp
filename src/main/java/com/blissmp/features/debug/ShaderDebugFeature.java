package com.blissmp.features.debug;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Conversion of {@code Debug/shader.sk} — two operator commands that push a
 * full-screen overlay title (custom font {@code overlays:fullscreen_title})
 * to the player by dispatching the vanilla {@code title} console command with
 * the original JSON payload, exactly as the Skript scripts did
 * ({@code execute console command "title %player% title {...}"}).
 *
 * <p>The script's {@code import java.time.Duration / adventure.title.Title}
 * lines were unused leftovers and are intentionally not ported.</p>
 */
public final class ShaderDebugFeature implements Feature {

    private static final String TITLE_JSON_2 =
            "{\"font\":\"overlays:fullscreen_title\",\"translate\":\"g.vignette\","
                    + "\"color\":\"#A01FFF\"}";
    private static final String TITLE_JSON_3 =
            "{\"text\":\"ue001\",\"font\":\"overlays:fullscreen_title\","
                    + "\"color\":\"#A01FFF\"}";

    @Override
    public String name() {
        return "Debug/shader.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        plugin.getCommands().register(new CustomTitleCommand(TITLE_JSON_2), "customtitle2");
        plugin.getCommands().register(new CustomTitleCommand(TITLE_JSON_3), "customtitle3");
    }

    @Override
    public void disable() {
        // commands only
    }

    private static final class CustomTitleCommand implements CommandManager.CommandHandler {
        private final String json;

        private CustomTitleCommand(String json) {
            this.json = json;
        }

        @Override
        public boolean execute(org.bukkit.command.CommandSender sender, String label,
                               String[] args) {
            if (sender instanceof Player p) {
                // Faithful: the original runs the console `title` command with
                // this exact JSON component.
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                        "title " + p.getName() + " title " + json);
            }
            return true;
        }
    }
}
