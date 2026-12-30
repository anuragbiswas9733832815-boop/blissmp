package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.features.prophet.ProphetFeature;
import com.blissmp.features.vows.PinityVowFeature;
import com.blissmp.features.vows.LinkVowFeature;
import com.blissmp.features.vows.TrackVowFeature;
import com.blissmp.features.vows.TradeVowFeature;
import com.blissmp.features.vows.GemVowFeature;
import com.blissmp.features.server.GemSkyFeature;
import com.blissmp.features.server.MaceCapFeature;
import com.blissmp.features.server.ServerUtilityFeature;
import com.blissmp.features.server.SpawnFeature;
import com.blissmp.features.server.RitualCreatorFeature;
import com.blissmp.features.debug.PrismaticBarFeature;
import com.blissmp.features.debug.MythicsDebugFeature;
import com.blissmp.features.debug.ShakeDebugFeature;
import com.blissmp.features.events.HonouredOneFeature;
import com.blissmp.features.events.ProgPortalFeature;
import com.blissmp.features.dev.MenuFeature;
import com.blissmp.features.dev.SkyFeature;
import com.blissmp.features.events.AdvancementsFeature;
import com.blissmp.features.events.DeathSystemFeature;
import com.blissmp.features.events.DragonGamesFeature;
import com.blissmp.features.events.EnergyGamesFeature;
import com.blissmp.features.particles.BeamsFeature;
import com.blissmp.features.particles.HourglassPreviewFeature;
import com.blissmp.features.particles.DomeParticlesFeature;
import com.blissmp.features.particles.LineParticlesFeature;
import com.blissmp.features.debug.ShaderDebugFeature;
import com.blissmp.features.gems.GemInfoFeature;
import com.blissmp.features.gems.NemAstraFeature;
import com.blissmp.features.gems.GoldGemFeature;
import com.blissmp.features.dev.LostSoulsFeature;
import com.blissmp.features.gems.WealthGemFeature;
import com.blissmp.features.gems.FireGemFeature;
import com.blissmp.features.gems.LifeGemFeature;
import com.blissmp.features.dev.MugmBotFeature;
import com.blissmp.features.dev.BossFeature;
import com.blissmp.features.dev.BlissConfigFeature;
import com.blissmp.features.dev.BlissDevFeature;
import com.blissmp.features.mythical.auratus.AuratusFeature;
import com.blissmp.features.mythical.heretic.HereticFeature;
import com.blissmp.features.dev.BlissWaveFeature;
import com.blissmp.features.gems.speed.SpeedGemFeature;
import com.blissmp.features.gems.flux.FluxFeature;
import com.blissmp.features.events.RevivalFeature;
import com.blissmp.features.events.ProgFeature;
import com.blissmp.features.gems.PuffFeature;
import com.blissmp.features.gems.StrengthFeature;
import com.blissmp.features.gems.TradingFeature;
import com.blissmp.features.gems.astra.AstraDaggerSystem;
import com.blissmp.features.gems.astra.AstraFeature;
import com.blissmp.features.mythical.FireBindingVowFeature;
import com.blissmp.features.mythical.PrismaticFeature;
import com.blissmp.Feature;

import java.util.List;

/**
 * Central feature registry. Every converted Skript file is added here exactly once.
 * Registration order defines enable order (options/functions first, gameplay after)
 * and reverse disable order.
 */
public final class FeatureRegistration {

    private FeatureRegistration() {
    }

    public static void registerAll(BlissMP plugin, List<Feature> features) {
        StrengthFeature strength = new StrengthFeature();
        PuffFeature puff = new PuffFeature();
        // === Core / shared ===
        features.add(new OptionsFeature());          // options.sk
        features.add(new FunctionsFeature());        // functions.sk
        features.add(new ItemsFeature());            // items.sk
        features.add(new EmbedFeature());            // embed.sk
        features.add(new EnergyBottleFeature());    // energy-bottle.sk
        features.add(new RecipesFeature());         // Recipes.sk
        features.add(new NoDupeFeature());          // nodupe.sk
        features.add(new MaceCapFeature());        // updated/Server Stuff/Macecap.sk
        features.add(new ServerUtilityFeature());  // updated/Server Stuff/Join.sk + broadcast.sk
        features.add(new SpawnFeature());          // updated/Server Stuff/Spawn.sk
        features.add(new RitualCreatorFeature());  // updated/Server Stuff/Ritual.sk (non-escrow)
        features.add(new ActionBarsFeature());      // actionbars.sk
        features.add(new BlissCoreFeature());       // bliss.sk
        features.add(new AstraDaggerSystem());      // Gems/astra.sk (dagger subsystem)
        features.add(new AstraFeature());           // Gems/astra.sk
        features.add(new PrismaticFeature());      // Mythical/prismatic.sk
        features.add(new FireBindingVowFeature());  // Mythical/Fire_BindingVow.sk
        features.add(new PinityVowFeature());       // updated/Binding Vows/-pinityvow.sk
        features.add(new LinkVowFeature());         // updated/Binding Vows/-linkvow.sk
        features.add(new TrackVowFeature());        // updated/Binding Vows/-trackvow.sk
        features.add(new GemVowFeature(strength, puff));          // updated/Binding Vows/-vowcore.sk (partial)
        features.add(new TradeVowFeature());        // updated/Binding Vows/-tradevow.sk
        features.add(new ProphetFeature());          // updated/Prophet/prophett.sk
        features.add(strength);         // Gems/strength.sk
        features.add(new GoldGemFeature());          // Gems/gold.sk
        features.add(new LostSoulsFeature());        // Dev/lost_souls.sk
        features.add(new WealthGemFeature());        // Gems/wealth.sk
        features.add(new FireGemFeature());          // Gems/fire.sk
        features.add(new LifeGemFeature());          // Gems/life.sk
        features.add(new MugmBotFeature());        // Dev/mugm.sk
        features.add(new BossFeature());           // Dev/boss.sk
        features.add(new SpeedGemFeature());        // Gems/speed.sk
        features.add(new FluxFeature());            // Gems/flux.sk
        features.add(new RevivalFeature());         // Events and Lore/revival.sk
        features.add(new ProgFeature());             // Events and Lore/prog.sk
        features.add(new BlissWaveFeature());        // Dev/blisswave.sk
        features.add(puff);             // Gems/puff.sk
        features.add(new NemAstraFeature());         // Gems/NemAstra.sk
        features.add(new TradingFeature());         // Gems/trading.sk
        features.add(new GemInfoFeature());         // Gems/geminfo.sk
        features.add(new ShaderDebugFeature());     // Debug/shader.sk
        features.add(new MythicsDebugFeature());    // Debug/mythics.sk
        features.add(new PrismaticBarFeature());    // updated/Debug/prismaticbar.sk
        features.add(new ProgPortalFeature());     // Events and Lore/progportal.sk
        features.add(new HonouredOneFeature());     // Events and Lore/honoured_one.sk
        features.add(new AdvancementsFeature());    // Events and Lore/advancements.sk
        features.add(new EnergyGamesFeature());     // Events and Lore/energy_games.sk
        features.add(new DragonGamesFeature());     // Events and Lore/dragon_games.sk
        features.add(new DeathSystemFeature());     // Events and Lore/death_system.sk
        features.add(new ShakeDebugFeature());      // Debug/shake.sk
        features.add(new HourglassPreviewFeature()); // updated/Particles/Hourglass.sk preview
        features.add(new DomeParticlesFeature());    // Particles/domeparticles.sk
        features.add(new LineParticlesFeature());    // Particles/line_particles.sk
        features.add(new BeamsFeature());            // Particles/beams.sk
        features.add(new SkyFeature());              // Dev/sky.sk
        features.add(new GemSkyFeature());           // updated/gemsky.sk
        features.add(new MenuFeature());             // Dev/menu.sk
        features.add(new BlissConfigFeature());      // Dev/Blissconfig.sk
        features.add(new BlissDevFeature());         // Dev/blissdev.sk
        features.add(new HereticFeature());          // Mythical/heretic.sk
        features.add(new AuratusFeature());          // Mythical/auratus.sk
    }
}
