package com.blissmp;

import com.blissmp.commands.CommandManager;
import com.blissmp.features.BlissCommands;
import com.blissmp.features.BlissPedestalData;
import com.blissmp.features.FunctionsFeature;
import com.blissmp.features.dev.HonoredControlRoom;
import com.blissmp.features.dev.SkyFeature;
import com.blissmp.features.events.RevivalFeature;
import com.blissmp.features.gems.GoldGemFeature;
import com.blissmp.features.gems.StrengthFeature;
import com.blissmp.features.gems.astra.AstraFeature;
import com.blissmp.features.mythical.PrismaticFeature;
import com.blissmp.integrations.DiscordWebhook;
import com.blissmp.managers.Vars;
import com.blissmp.storage.VariableDatabase;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure unit tests covering defensive helpers, variable storage/sorting, and text
 * formatting fixes across BlissMP. Runs without requiring a live Paper server.
 */
class BlissCoreUnitTest {

    @AfterEach
    void cleanupVars() {
        Vars.clearTemporary();
    }

    // ------------------------------------------------------------------
    // Bliss.soundKey
    // ------------------------------------------------------------------

    @Test
    void soundKeyNormalizesBareAndNamespacedKeys() {
        assertEquals(Key.key("minecraft", "entity.player.levelup"),
                Bliss.soundKey("entity.player.levelup"));
        assertEquals(Key.key("minecraft", "block.anvil.land"),
                Bliss.soundKey("minecraft:block.anvil.land"));
        assertEquals(Key.key("ritualvfx", "beam_shoot"),
                Bliss.soundKey("ritualvfx:beam_shoot"));
        assertEquals(Key.key("minecraft", "block.fire.extinguish"),
                Bliss.soundKey("  BLOCK.FIRE.EXTINGUISH "));
        assertEquals(Key.key("minecraft", "block.note_block.pling"),
                Bliss.soundKey(null));
        assertEquals(Key.key("minecraft", "block.note_block.pling"),
                Bliss.soundKey("   "));
    }

    // ------------------------------------------------------------------
    // Bliss.sameWorld / safeNormalize / safeUnit / energyOrZero
    // ------------------------------------------------------------------

    @Test
    void sameWorldHandlesNullsAndNullWorlds() {
        assertFalse(Bliss.sameWorld(null, null));
        Location noWorldA = new Location(null, 0, 64, 0);
        Location noWorldB = new Location(null, 1, 64, 1);
        assertFalse(Bliss.sameWorld(noWorldA, null));
        assertFalse(Bliss.sameWorld(null, noWorldB));
        assertFalse(Bliss.sameWorld(noWorldA, noWorldB));
    }

    @Test
    void safeNormalizeNeverProducesNaN() {
        Vector zero = Bliss.safeNormalize(new Vector(0, 0, 0));
        assertEquals(0.0, zero.getX(), 1e-9);
        assertEquals(0.0, zero.getY(), 1e-9);
        assertEquals(0.0, zero.getZ(), 1e-9);
        assertTrue(Double.isFinite(zero.lengthSquared()));

        Vector fromNull = Bliss.safeNormalize(null);
        assertEquals(0.0, fromNull.lengthSquared(), 1e-9);

        Vector tiny = Bliss.safeNormalize(new Vector(1e-9, 0, 0));
        assertEquals(0.0, tiny.lengthSquared(), 1e-9);

        Vector nanVec = Bliss.safeNormalize(new Vector(Double.NaN, 1.0, 0.0));
        assertEquals(0.0, nanVec.lengthSquared(), 1e-9);

        Vector unit = Bliss.safeNormalize(new Vector(3, 4, 0));
        assertEquals(0.6, unit.getX(), 1e-9);
        assertEquals(0.8, unit.getY(), 1e-9);
        assertEquals(0.0, unit.getZ(), 1e-9);
    }

    @Test
    void safeUnitFallsBackCleanlyOnZeroVectors() {
        Vector fallback = Bliss.safeUnit(new Vector(0, 0, 0), new Vector(0, 0, 5));
        assertEquals(0.0, fallback.getX(), 1e-9);
        assertEquals(0.0, fallback.getY(), 1e-9);
        assertEquals(1.0, fallback.getZ(), 1e-9);

        Vector valid = Bliss.safeUnit(new Vector(0, 10, 0), new Vector(1, 0, 0));
        assertEquals(0.0, valid.getX(), 1e-9);
        assertEquals(1.0, valid.getY(), 1e-9);
        assertEquals(0.0, valid.getZ(), 1e-9);

        Vector defaultFallback = Bliss.safeUnit((Vector) null, null);
        assertEquals(1.0, defaultFallback.length(), 1e-9);

        Location nullWorldA = new Location(null, 0, 0, 0);
        Location nullWorldB = new Location(null, 5, 0, 0);
        assertEquals(0.0, Bliss.safeUnit(nullWorldA, nullWorldB).lengthSquared(), 1e-9);
    }

    @Test
    void energyOrZeroAndCooldownHelpersHandleNullSafely() {
        assertEquals(0, Bliss.energyOrZero(null));
        assertFalse(Bliss.hasItemCooldown(null, null));
        assertDoesNotThrow(() -> Bliss.setItemCooldown(null, null, 20));
        assertDoesNotThrow(() -> Bliss.giveStacks(null, null, 10));
    }

    // ------------------------------------------------------------------
    // VariableDatabase.compareNumericStrings
    // ------------------------------------------------------------------

    @Test
    void compareNumericStringsSortsArbitraryLengthDigitsWithoutOverflow() {
        assertTrue(VariableDatabase.compareNumericStrings("2", "10") < 0);
        assertTrue(VariableDatabase.compareNumericStrings("10", "2") > 0);
        assertEquals(0, VariableDatabase.compareNumericStrings("42", "42"));
        assertTrue(VariableDatabase.compareNumericStrings(
                "99999999999999999999999999999",
                "100000000000000000000000000000") < 0);
        assertTrue(VariableDatabase.compareNumericStrings("007", "8") < 0);
        assertEquals(0, VariableDatabase.compareNumericStrings(null, null));
        assertTrue(VariableDatabase.compareNumericStrings(null, "1") < 0);
        assertTrue(VariableDatabase.compareNumericStrings("1", null) > 0);
    }

    // ------------------------------------------------------------------
    // Vars temporary store
    // ------------------------------------------------------------------

    @Test
    void varsTempNormalizesKeysAndSortsNumericLists() {
        Vars.setTemp("-UnitTest::Value", 42);
        assertTrue(Vars.isTempSet("unittest::value"));
        assertEquals(42, Vars.getTempInt("-UNITTEST::VALUE", 0));

        Vars.setTemp("-unittest::list::10", "ten");
        Vars.setTemp("-unittest::list::2", "two");
        Vars.setTemp("-unittest::list::1", "one");
        List<Object> sorted = Vars.getTempList("-unittest::list::*");
        assertEquals(List.of("one", "two", "ten"), sorted);

        // Setting a list with a null element skips null safely instead of throwing NPE
        Vars.setTemp("-unittest::nullsafe::*", Arrays.asList("alpha", null, "gamma"));
        assertEquals(List.of("alpha", "gamma"), Vars.getTempList("-unittest::nullsafe::*"));

        Vars.deleteTemp("-unittest::value");
        assertFalse(Vars.isTempSet("unittest::value"));
    }

    // ------------------------------------------------------------------
    // Text formatting & hex tag regression checks
    // ------------------------------------------------------------------

    @Test
    void textParsesSkriptHexLegacyAndMiniMessageCleanly() {
        Component fixedUpgrader = Text.mm("<##FFE4AB>ᴛᴏ ᴜᴘɢʀᴀᴅᴇ ᴛʜᴇ ᴛɪᴇʀ ᴏꜰ ʏᴏᴜʀ ɢᴇᴍ");
        assertEquals("ᴛᴏ ᴜᴘɢʀᴀᴅᴇ ᴛʜᴇ ᴛɪᴇʀ ᴏꜰ ʏᴏᴜʀ ɢᴇᴍ", Text.plain(fixedUpgrader));

        Component fixedFlux = Text.mm("<##82F3FF>&lᴀʙɪʟɪᴛʏ ᴛɪᴍᴇ");
        assertEquals("ᴀʙɪʟɪᴛʏ ᴛɪᴍᴇ", Text.plain(fixedFlux));

        Component swapButtons = Text.mm(
                "<click:run_command:'/swapgem Steve'><hover:show_text:'&aClick to accept!'>"
                        + "<##FFE188>&aAccept</hover></click> &7| "
                        + "<click:run_command:'/swapgem decline Steve'><hover:show_text:'&cClick to decline'>"
                        + "<##FFE188>&cDecline</hover></click>");
        assertEquals("Accept | Decline", Text.plain(swapButtons));
    }

    // ------------------------------------------------------------------
    // Paper 1.21 plugin.yml command/alias legality & label normalization
    // ------------------------------------------------------------------

    @Test
    void pluginYmlHasNoIllegalCommandOrAliasCharactersOrDuplicates() {
        InputStream in = BlissCoreUnitTest.class.getResourceAsStream("/plugin.yml");
        assertNotNull(in, "plugin.yml must be on the test classpath");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(
                new InputStreamReader(in, StandardCharsets.UTF_8));
        ConfigurationSection commands = yaml.getConfigurationSection("commands");
        assertNotNull(commands, "plugin.yml must declare commands");

        Pattern legal = Pattern.compile("^[a-z0-9_-]+$");
        Set<String> seen = new HashSet<>();
        for (String name : commands.getKeys(false)) {
            assertTrue(legal.matcher(name).matches(),
                    "Illegal command name in plugin.yml: " + name);
            assertTrue(seen.add(name.toLowerCase(Locale.ROOT)),
                    "Duplicate command name in plugin.yml: " + name);
            ConfigurationSection meta = commands.getConfigurationSection(name);
            if (meta != null && meta.contains("aliases")) {
                List<String> aliases = meta.isList("aliases")
                        ? meta.getStringList("aliases")
                        : List.of(meta.getString("aliases", ""));
                for (String alias : aliases) {
                    assertTrue(legal.matcher(alias).matches(),
                            "Illegal alias in plugin.yml for /" + name + ": " + alias);
                    assertTrue(seen.add(alias.toLowerCase(Locale.ROOT)),
                            "Duplicate alias in plugin.yml for /" + name + ": " + alias);
                }
            }
        }
        assertTrue(seen.contains("astra-dagger"));
        assertTrue(seen.contains("dagger"));
        assertTrue(seen.contains("astra-drift"));
        assertTrue(seen.contains("drift"));
        assertTrue(seen.contains("astra-unbounded"));
        assertTrue(seen.contains("astra-projectandvoid"));
        assertTrue(seen.contains("astra-captureplace"));
    }

    @Test
    void blissCommandsNormalizesNamespacedAndBareLabels() {
        assertEquals("bliss", BlissCommands.normalizeLabel("bliss"));
        assertEquals("bliss", BlissCommands.normalizeLabel("blissgems:bliss"));
        assertEquals("blissgems", BlissCommands.normalizeLabel("blissgems:blissgems"));
        assertEquals("cd", BlissCommands.normalizeLabel("blissgems:cd"));
        assertEquals("cd", BlissCommands.normalizeLabel("blissmp:CD"));
        assertEquals("set-energy", BlissCommands.normalizeLabel("BLISSGEMS:SET-ENERGY"));
        assertEquals("", BlissCommands.normalizeLabel(null));
    }

    @Test
    void removeOwnedCommandsWorksWithoutIteratorRemoveAndToleratesUnmodifiableMap() {
        Command owned = new Command("dagger") {
            @Override
            public boolean execute(@NotNull CommandSender sender, @NotNull String label,
                                   @NotNull String[] args) {
                return true;
            }
        };
        Command other = new Command("other") {
            @Override
            public boolean execute(@NotNull CommandSender sender, @NotNull String label,
                                   @NotNull String[] args) {
                return true;
            }
        };

        // Simulate Paper 1.21's KnownCommandMap whose entrySet iterator does not support remove()
        Map<String, Command> backing = new HashMap<>();
        backing.put("astra:dagger", owned);
        backing.put("dagger", owned);
        backing.put("minecraft:other", other);
        Map<String, Command> paperLikeMap = new AbstractMap<>() {
            @Override
            public @NotNull Set<Entry<String, Command>> entrySet() {
                return new AbstractSet<>() {
                    @Override
                    public @NotNull Iterator<Entry<String, Command>> iterator() {
                        Iterator<Entry<String, Command>> delegate = backing.entrySet().iterator();
                        return new Iterator<>() {
                            @Override
                            public boolean hasNext() {
                                return delegate.hasNext();
                            }

                            @Override
                            public Entry<String, Command> next() {
                                return delegate.next();
                            }
                            // Intentionally omit remove() so default throws UnsupportedOperationException
                        };
                    }

                    @Override
                    public int size() {
                        return backing.size();
                    }
                };
            }

            @Override
            public Command remove(Object key) {
                return backing.remove(key);
            }
        };

        assertDoesNotThrow(() -> CommandManager.removeOwnedCommands(paperLikeMap, List.of(owned)));
        assertFalse(backing.containsKey("astra:dagger"));
        assertFalse(backing.containsKey("dagger"));
        assertSame(other, backing.get("minecraft:other"));

        // Also tolerate a completely unmodifiable map without throwing
        Map<String, Command> unmodifiable = Collections.unmodifiableMap(Map.of("astra:dagger", owned));
        assertDoesNotThrow(() -> CommandManager.removeOwnedCommands(unmodifiable, List.of(owned)));
    }

    @Test
    void paper12111ParticlesRequireExpectedDataTypes() {
        assertEquals(Float.class, Particle.DRAGON_BREATH.getDataType());
        assertEquals(Color.class, Particle.FLASH.getDataType());
        assertEquals(Void.class, Particle.FLAME.getDataType());
        assertEquals(Void.class, Particle.END_ROD.getDataType());
    }

    @Test
    void discordWebhookSkipsPlaceholderAndInvalidUrlsSafely() {
        assertNull(DiscordWebhook.parseWebhookUri(null));
        assertNull(DiscordWebhook.parseWebhookUri(""));
        assertNull(DiscordWebhook.parseWebhookUri("   "));
        assertNull(DiscordWebhook.parseWebhookUri("Your Discord Webhook Url"));
        assertNull(DiscordWebhook.parseWebhookUri("%{-webhook}%"));
        assertNull(DiscordWebhook.parseWebhookUri("ftp://discord.com/api/webhooks/1/2"));
        assertNull(DiscordWebhook.parseWebhookUri("https:///missing-host"));

        assertNotNull(DiscordWebhook.parseWebhookUri(
                "https://discord.com/api/webhooks/123456789/abcdef"));
        assertDoesNotThrow(() -> DiscordWebhook.sendAsync(
                "Your Discord Webhook Url", "@everyone", "Bot", null,
                DiscordWebhook.embed().title("Test").color("#d6008f").build()));
    }

    @Test
    void prismaticRemovePendingIdRemovesByNumericValueNotListIndex() {
        List<Object> pending = List.of(1, 2, 3, 6, 7, 11);
        List<Object> after = PrismaticFeature.removePendingId(pending, 11);
        assertEquals(List.of(1, 2, 3, 6, 7), after);

        // Removing an ID larger than list size (or absent) must never throw IndexOutOfBoundsException
        assertEquals(List.of(1, 2, 3, 6, 7),
                PrismaticFeature.removePendingId(after, 99));
        // Also handles Long/Double numeric values stored in Vars
        assertEquals(List.of(1, 3),
                PrismaticFeature.removePendingId(List.of(1, 6L, 3), 6));
    }

    // ------------------------------------------------------------------
    // Pedestal layout & ritual helper regression checks
    // ------------------------------------------------------------------

    @Test
    void pedestalLayoutCoversEverySlabStairAndOffsetCleanly() {
        assertEquals(BlissPedestalData.OFFSETS.size(), BlissPedestalData.ACTIVATE.size(),
                "Every pedestal offset must have an ACTIVATE block state");
        assertEquals(BlissPedestalData.OFFSETS.size(), BlissPedestalData.DEACTIVATE.size(),
                "Every pedestal offset must have a DEACTIVATE block state");
        for (String key : BlissPedestalData.OFFSETS.keySet()) {
            assertTrue(BlissPedestalData.ACTIVATE.containsKey(key),
                    "Missing ACTIVATE block for " + key);
            assertTrue(BlissPedestalData.DEACTIVATE.containsKey(key),
                    "Missing DEACTIVATE block for " + key);
        }
        assertEquals("smooth_quartz_slab", BlissPedestalData.ACTIVATE.get("PedestalSlabs::1"));
        assertEquals("polished_blackstone_slab", BlissPedestalData.DEACTIVATE.get("PedestalSlabs::28"));
        assertEquals("blackstone_stairs[facing=west]", BlissPedestalData.DEACTIVATE.get("stairs.east1"));
    }

    @Test
    void pedestalHelpersHandleBlockMatchingRevivingFlagAndEnergyLabels() {
        Location fractional = new Location(null, 100.99, 64.0, -50.01);
        Location centered = new Location(null, 100.5, 64.5, -50.5);
        Location adjacent = new Location(null, 101.5, 64.5, -50.5);
        assertTrue(RevivalFeature.sameBlock(fractional, centered));
        assertFalse(RevivalFeature.sameBlock(fractional, adjacent));
        assertFalse(RevivalFeature.sameBlock(fractional, null));

        // -Reviving null or Boolean.FALSE must report inactive; player name reports active
        assertFalse(RevivalFeature.isRevivingActive());
        Vars.setTemp("-Reviving", false);
        assertFalse(RevivalFeature.isRevivingActive());
        Vars.setTemp("-Reviving", "");
        assertFalse(RevivalFeature.isRevivingActive());
        Vars.setTemp("-Reviving", "ShadowGamerIND_");
        assertTrue(RevivalFeature.isRevivingActive());

        assertTrue(RevivalFeature.energyStateName(5).contains("Pristine"));
        assertTrue(RevivalFeature.energyStateName(1).contains("Ruined"));
        assertTrue(RevivalFeature.energyStateName(0).contains("Broken"));
    }

    @Test
    void disabledCountdownClearsStuckPedestalTimers() {
        UUID id = UUID.randomUUID();
        // Simulate a feature setting -Disabled::<uuid> directly without -AstraDisabledPlayers
        Vars.setTemp("-Disabled::" + id, 5);
        assertEquals(4, AstraFeature.decrementDisabled(id));
        assertEquals(3, AstraFeature.decrementDisabled(id));
        assertEquals(2, AstraFeature.decrementDisabled(id));
        assertEquals(1, AstraFeature.decrementDisabled(id));
        assertEquals(0, AstraFeature.decrementDisabled(id));
        assertEquals(0, AstraFeature.decrementDisabled(id));
        assertEquals(0, Vars.getTempInt("-Disabled::" + id, -1));

        // Immediate clear on cutscene completion
        Vars.setTemp("-Disabled::" + id, 5);
        AstraFeature.clearDisabled(id);
        assertEquals(0, Vars.getTempInt("-Disabled::" + id, -1));
    }

    @Test
    void mythicalBlockPlaceGuardHandlesNullSafelyWithoutConstructingBlockItemStacks() throws Exception {
        assertFalse(FunctionsFeature.shouldCancelMythicalPlace(null));
        // Ensure onBlockPlace no longer constructs new ItemStack(event.getBlock().getType()),
        // which threw IllegalArgumentException on Paper 1.21.11 for non-item blocks like PLAYER_WALL_HEAD.
        java.nio.file.Path src = java.nio.file.Path.of(
                "src/main/java/com/blissmp/features/FunctionsFeature.java");
        String code = java.nio.file.Files.readString(src, StandardCharsets.UTF_8);
        assertFalse(code.contains("new ItemStack(event.getBlock().getType())"),
                "FunctionsFeature must inspect event.getItemInHand() instead of new ItemStack(block.getType())");
        assertTrue(code.contains("event.getItemInHand()"));
    }

    @Test
    void strengthBountyGuiTitlesMatchRenderedPlainAdventureText() {
        String renderedTarget = Text.plain(Text.mm(StrengthFeature.GUI_TARGET));
        String renderedDeposit = Text.plain(Text.mm(StrengthFeature.GUI_DEPOSIT));
        assertTrue(StrengthFeature.matchesTargetGuiTitle(renderedTarget),
                "Rendered target GUI title '" + renderedTarget + "' must match");
        assertTrue(StrengthFeature.matchesDepositGuiTitle(renderedDeposit),
                "Rendered deposit GUI title '" + renderedDeposit + "' must match");
        assertFalse(StrengthFeature.matchesTargetGuiTitle(StrengthFeature.GUI_TARGET));
        assertFalse(StrengthFeature.matchesDepositGuiTitle(StrengthFeature.GUI_DEPOSIT));

        // item-tag bounty tracking defaults to enabled and respects toggles
        assertTrue(StrengthFeature.isItemTagTrackEnabled());
        Vars.setTemp("-strength::bountyhunter::itemtagtrack", false);
        assertFalse(StrengthFeature.isItemTagTrackEnabled());
        Vars.setTemp("-strength::bountyhunter::itemtagtrack", true);
        assertTrue(StrengthFeature.isItemTagTrackEnabled());
    }

    @Test
    void setWitherSetsJigsawBlockTypeBeforeReadingJigsawBlockData() throws Exception {
        java.nio.file.Path src = java.nio.file.Path.of(
                "src/main/java/com/blissmp/features/events/ProgFeature.java");
        String code = java.nio.file.Files.readString(src, StandardCharsets.UTF_8);
        assertFalse(code.contains("(Jigsaw) jigsawBlock.getBlockData()"),
                "SetWitherCommand must set Material.JIGSAW and use instanceof Jigsaw");
        assertTrue(code.contains("jigsawBlock.setType(Material.JIGSAW, false);"));
    }

    @Test
    void builtInControlRoomFloorCoversArrivalAndAllFiveStations() throws Exception {
        // Arrival + all 5 stations (enchants, potions, border, armor, abilities) sit on solid floor
        assertTrue(HonoredControlRoom.isControlRoomFloor(0, 0));
        assertTrue(HonoredControlRoom.isControlRoomFloor(0, -21));
        assertTrue(HonoredControlRoom.isControlRoomFloor(0, 21));
        assertTrue(HonoredControlRoom.isControlRoomFloor(21, 0));
        assertTrue(HonoredControlRoom.isControlRoomFloor(-21, 0));
        assertTrue(HonoredControlRoom.isControlRoomFloor(15, -15));
        // Outside footprint remains void
        assertFalse(HonoredControlRoom.isControlRoomFloor(28, 28));
        // Never dispatches the missing datapack console command
        java.nio.file.Path src = java.nio.file.Path.of(
                "src/main/java/com/blissmp/features/dev/HonoredControlRoom.java");
        String code = java.nio.file.Files.readString(src, StandardCharsets.UTF_8);
        assertFalse(code.contains("run place template bliss:controlroom"),
                "Control Room build must not fail via missing console place template command");
    }

    @Test
    void lazyLocationPreservesUnloadedWorldNameAcrossCloneAndHeadlessAccess() {
        VariableDatabase.LazyLocation loc = new VariableDatabase.LazyLocation(
                "bliss_controlroom", 0.5, 73.0, 0.5, 90f, 0f);
        assertEquals("bliss_controlroom", loc.getWorldName());
        assertNull(loc.getWorld()); // headless test has no Bukkit server

        Location cloned = loc.clone();
        assertTrue(cloned instanceof VariableDatabase.LazyLocation);
        assertEquals("bliss_controlroom", ((VariableDatabase.LazyLocation) cloned).getWorldName());
        assertEquals(0.5, cloned.getX(), 1e-9);
        assertEquals(73.0, cloned.getY(), 1e-9);
        assertEquals(0.5, cloned.getZ(), 1e-9);

        assertNull(HonoredControlRoom.bindWorldIfMissing(null, null));
        assertSame(loc, HonoredControlRoom.bindWorldIfMissing(loc, null));
    }

    @Test
    void textNeedleCacheAndPrefixIndexStayExactAndConsistent() {
        // Canonical needle caching matches uncached parse->serialize
        String needle = "&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)";
        assertEquals(Text.serialize(Text.parse(needle)), Text.canonicalNeedle(needle));
        assertEquals(Text.canonicalNeedle(needle), Text.canonicalNeedle(needle));
        assertEquals("plain", Text.canonicalNeedle("plain"));

        // Pre-serialized lore line matching works for single-line and adjacent lines
        String[] lines = Text.serializeLines(List.of(
                Text.parse("&f(<##57FFC7>Pristine&f + <##96FFD9>5&f)"),
                Text.parse("&7Line one"),
                Text.parse("&7Line two")));
        assertTrue(Text.loreLinesContain(lines, needle));
        assertTrue(Text.loreLinesContainAny(lines, "&cNope", needle));
        assertFalse(Text.loreLinesContain(lines, "&f(<##FF1111>Ruined&f)"));

        // Parent prefix derivation for O(1) list indexing
        assertEquals("a::b::", VariableDatabase.parentPrefix("a::b::1"));
        assertEquals("a::", VariableDatabase.parentPrefix("a::1"));
        assertNull(VariableDatabase.parentPrefix("plain"));
        assertNull(VariableDatabase.parentPrefix("a::"));

        // O(1) temp prefix index stays synced across set, delete, and clear
        Vars.clearTemporary();
        assertFalse(Vars.hasTempChildren("-perf::list::"));
        Vars.setTemp("-perf::list::10", "ten");
        Vars.setTemp("-perf::list::2", "two");
        assertTrue(Vars.hasTempChildren("-perf::list::"));
        assertEquals(List.of("2", "10"), Vars.tempChildKeys("-perf::list::*"));
        assertEquals(List.of("two", "ten"), Vars.getTempList("-perf::list::*"));
        Vars.deleteTemp("-perf::list::2");
        assertEquals(List.of("10"), Vars.tempChildKeys("-perf::list::*"));
        Vars.deleteTemp("-perf::list::*");
        assertFalse(Vars.hasTempChildren("-perf::list::"));
        assertTrue(Vars.getTempList("-perf::list::*").isEmpty());
    }

    @Test
    void deleteTempPrefixRemovesNestedSubtreesAndSyncsIndex() {
        Vars.clearTemporary();
        Vars.setTemp("-bcfg::prefix", "p");
        Vars.setTemp("-bcfg::gemname::astra", "Astra");
        Vars.setTemp("-bcfg::abils::astra::1", "Daggers");
        Vars.setTemp("-other::keep", "stay");

        assertTrue(Vars.hasTempChildren("-bcfg::"));
        assertTrue(Vars.hasTempChildren("-bcfg::gemname::"));
        assertTrue(Vars.hasTempChildren("-bcfg::abils::astra::"));

        Vars.deleteTempPrefix("-bcfg::");

        assertFalse(Vars.isTempSet("-bcfg::prefix"));
        assertFalse(Vars.isTempSet("-bcfg::gemname::astra"));
        assertFalse(Vars.isTempSet("-bcfg::abils::astra::1"));
        assertFalse(Vars.hasTempChildren("-bcfg::"));
        assertFalse(Vars.hasTempChildren("-bcfg::gemname::"));
        assertFalse(Vars.hasTempChildren("-bcfg::abils::astra::"));
        assertEquals("stay", Vars.getTemp("-other::keep"));
    }

    @Test
    void recipeCommandParsesTargetsTogglesAndVanillaSubcommands() {
        assertEquals("upgrader", com.blissmp.features.RecipesFeature.parseTarget("upgrader"));
        assertEquals("trader", com.blissmp.features.RecipesFeature.parseTarget("TRADER"));
        assertEquals("repair", com.blissmp.features.RecipesFeature.parseTarget("repair"));
        assertEquals("repair", com.blissmp.features.RecipesFeature.parseTarget("repairkit"));
        assertEquals("restoration", com.blissmp.features.RecipesFeature.parseTarget("restoration"));
        assertEquals("restoration", com.blissmp.features.RecipesFeature.parseTarget("revive"));
        assertEquals("all", com.blissmp.features.RecipesFeature.parseTarget("all"));
        assertEquals("status", com.blissmp.features.RecipesFeature.parseTarget("status"));
        assertNull(com.blissmp.features.RecipesFeature.parseTarget("unknown"));

        assertEquals(Boolean.TRUE, com.blissmp.features.RecipesFeature.parseToggle("ON"));
        assertEquals(Boolean.TRUE, com.blissmp.features.RecipesFeature.parseToggle("enable"));
        assertEquals(Boolean.FALSE, com.blissmp.features.RecipesFeature.parseToggle("off"));
        assertEquals(Boolean.FALSE, com.blissmp.features.RecipesFeature.parseToggle("false"));
        assertNull(com.blissmp.features.RecipesFeature.parseToggle("maybe"));

        assertTrue(com.blissmp.features.RecipesFeature.isVanillaRecipeSubcommand("give"));
        assertTrue(com.blissmp.features.RecipesFeature.isVanillaRecipeSubcommand("TAKE"));
        assertFalse(com.blissmp.features.RecipesFeature.isVanillaRecipeSubcommand("upgrader"));
    }

    @Test
    void privilegedCommandsAndPrismaticBladeNameAreCorrect() throws Exception {
        String rawYml = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/plugin.yml"),
                StandardCharsets.UTF_8);
        YamlConfiguration ymlCfg = new YamlConfiguration();
        ymlCfg.loadFromString(rawYml);
        assertEquals("prismaticblade.give", ymlCfg.getString("commands.prismaticblade.permission"),
                "prismaticblade command must require permission");
        assertEquals("op", ymlCfg.getString("commands.shade4.permission"),
                "shade4 debug command must require op permission");

        String bladeSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/mythical/PrismaticFeature.java"),
                StandardCharsets.UTF_8);
        assertFalse(bladeSrc.contains("&x&A&5&F&A&D&E&D"),
                "Prismatic Blade name must use small-caps ᴅ instead of &D color code");
        assertTrue(bladeSrc.contains("&x&A&5&F&A&D&Eᴅ"));
    }

    @Test
    void wealthAndFireExploitsAndCompatibilityFixesStayGuarded() throws Exception {
        String nem = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/NemAstraFeature.java"),
                StandardCharsets.UTF_8);
        assertFalse(nem.contains("horse.jump_strength"),
                "NemAstraFeature must use Attribute.JUMP_STRENGTH on Paper 1.21.11");
        assertTrue(nem.contains("Attribute.JUMP_STRENGTH"));

        String wealth = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/WealthGemFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(wealth.contains("FurnaceExtractEvent"),
                "WealthGemFeature must use FurnaceExtractEvent to prevent infinite scrap dupe");
        assertFalse(wealth.contains("\" netherite_scrap \""),
                "WealthGemFeature must not dispatch console /give for netherite scrap");
        assertTrue(wealth.contains("ClickType.NUMBER_KEY"));
        assertTrue(wealth.contains("ClickType.SWAP_OFFHAND"));

        String fire = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/FireGemFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(fire.contains("PlayerQuitEvent"),
                "FireGemFeature must clean up invulnerability and display entities on quit");
        assertTrue(fire.contains("INVULN_PLAYERS"));

        String vow = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/mythical/FireBindingVowFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(vow.contains("PlayerQuitEvent"),
                "FireBindingVowFeature must clean up invulnerability and display entities on quit");
        assertTrue(vow.contains("INVULN_PLAYERS"));

        String puff = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/PuffFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(puff.contains("PlayerQuitEvent"),
                "PuffFeature must reset double-jump flight on quit");
        assertTrue(puff.contains("isWieldingGemOrGold(offhand, \"puff\")"),
                "PuffFeature onTrample must check offhand gem when checking offhand energy");

        String opts = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/OptionsFeature.java"),
                StandardCharsets.UTF_8);
        int onDamageIdx = opts.indexOf("public void onDamage(EntityDamageEvent event)");
        assertTrue(onDamageIdx >= 0);
        String onDamageBody = opts.substring(onDamageIdx, Math.min(opts.length(), onDamageIdx + 350));
        assertFalse(onDamageBody.contains("setDamageScopeOptions();"),
                "OptionsFeature must not overwrite admin options on every EntityDamageEvent");
    }

    @Test
    void customMenusCancelInventoryDragEvents() throws Exception {
        String[] guiFiles = {
                "src/main/java/com/blissmp/features/BlissCoreFeature.java",
                "src/main/java/com/blissmp/features/dev/MenuFeature.java",
                "src/main/java/com/blissmp/features/events/DragonGamesFeature.java",
                "src/main/java/com/blissmp/features/events/EnergyGamesFeature.java",
                "src/main/java/com/blissmp/features/gems/GemInfoFeature.java",
                "src/main/java/com/blissmp/features/gems/TradingFeature.java"
        };
        for (String path : guiFiles) {
            String src = java.nio.file.Files.readString(
                    java.nio.file.Path.of(path), StandardCharsets.UTF_8);
            assertTrue(src.contains("InventoryDragEvent"),
                    path + " must handle InventoryDragEvent to prevent GUI item deletion");
        }
        String trading = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/TradingFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(trading.contains("event.getView().getTopInventory()"),
                "TradingFeature must verify top-inventory clicks before looking up GEM_SLOTS");
    }

    @Test
    void bundledConfigYmlDefinesAllProgressionPhasesAndBorderCustomization() throws Exception {
        java.io.File cfgFile = new java.io.File("src/main/resources/config.yml");
        org.bukkit.configuration.file.YamlConfiguration cfg =
                org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(cfgFile);

        var border = com.blissmp.managers.ProgressionConfig.loadBorder(cfg);
        assertTrue(border.enabled());
        assertEquals(List.of("world"), border.worlds());
        assertFalse(border.useCustomCenter());
        assertEquals(100.0, border.minSize());
        assertEquals(com.blissmp.managers.ProgressionConfig.MAX_VANILLA_BORDER, border.maxSize());
        assertFalse(border.resetEnabled());
        assertEquals(2000.0, border.resetSize());

        var rules = com.blissmp.managers.ProgressionConfig.loadRules(cfg);
        assertEquals(300, rules.graceSeconds());
        assertTrue(rules.giveGemOnJoinWhenStarted());
        assertEquals(1, rules.starterGemTier());
        assertEquals(5, rules.starterGemEnergy());
        assertTrue(rules.autoAdvanceOnWitherKill());
        assertTrue(rules.prog1BlockObsidianPlacement());
        assertTrue(rules.prog1BlockObsidianFormation());
        assertTrue(rules.prog1BlockObsidianInventoryMove());
        assertTrue(rules.prog1BlockShulkerShells());
        assertTrue(rules.prog1DisableAutoEnchanting());
        assertTrue(rules.prog2Tier2GemGlow());
        assertTrue(rules.enchantLimits());

        double[] expectedSizes = {0, 2000.0, 5000.0, 6000.0, 16000.0, 30000.0};
        long[] expectedTimes = {0, 200L, 500L, 500L, 300L, 300L};
        for (int p = 1; p <= 5; p++) {
            var pc = com.blissmp.managers.ProgressionConfig.loadPhase(cfg, p);
            assertEquals(p, pc.phase());
            assertTrue(pc.border().enabled(), "prog" + p + " border must be enabled by default");
            assertEquals(expectedSizes[p], pc.border().size());
            assertEquals(expectedTimes[p], pc.border().transitionSeconds());
        }
        assertEquals("ON", com.blissmp.managers.ProgressionConfig.parseRecipeState(
                com.blissmp.managers.ProgressionConfig.loadPhase(cfg, 3).recipes().get("upgrader")));
        assertEquals("ON", com.blissmp.managers.ProgressionConfig.parseRecipeState(
                com.blissmp.managers.ProgressionConfig.loadPhase(cfg, 5).recipes().get("restoration")));
        assertNull(com.blissmp.managers.ProgressionConfig.parseRecipeState(
                com.blissmp.managers.ProgressionConfig.loadPhase(cfg, 1).recipes().get("upgrader")));
    }

    @Test
    void progressionBorderCustomizationAllowsBiggerBordersAndClampsBounds() {
        org.bukkit.configuration.file.YamlConfiguration cfg =
                new org.bukkit.configuration.file.YamlConfiguration();

        // Users can make any phase border much bigger right out of the box (up to ~60M)
        assertEquals(50000.0, com.blissmp.managers.ProgressionConfig.setPhaseBorder(cfg, 1, 50000.0, 120L));
        assertEquals(250000.0, com.blissmp.managers.ProgressionConfig.setPhaseBorder(cfg, 4, 250000.0, 0L));
        assertEquals(1_000_000.0, com.blissmp.managers.ProgressionConfig.setPhaseBorder(cfg, 5, 1_000_000.0, 600L));

        var p1 = com.blissmp.managers.ProgressionConfig.loadPhase(cfg, 1);
        assertEquals(50000.0, p1.border().size());
        assertEquals(120L, p1.border().transitionSeconds());
        assertEquals(250000.0, com.blissmp.managers.ProgressionConfig.loadPhase(cfg, 4).border().size());
        assertEquals(1_000_000.0, com.blissmp.managers.ProgressionConfig.loadPhase(cfg, 5).border().size());

        // Custom global min/max limits are respected
        assertEquals(25000.0, com.blissmp.managers.ProgressionConfig.setGlobalMaxBorder(cfg, 25000.0));
        assertEquals(500.0, com.blissmp.managers.ProgressionConfig.setGlobalMinBorder(cfg, 500.0));
        assertEquals(25000.0, com.blissmp.managers.ProgressionConfig.setPhaseBorder(cfg, 3, 99999.0, null));
        assertEquals(500.0, com.blissmp.managers.ProgressionConfig.setPhaseBorder(cfg, 2, 10.0, null));

        // Phase parser supports 1-5 and prog1-prog5
        assertEquals(1, com.blissmp.managers.ProgressionConfig.parsePhaseNumber("1"));
        assertEquals(5, com.blissmp.managers.ProgressionConfig.parsePhaseNumber("prog5"));
        assertEquals(3, com.blissmp.managers.ProgressionConfig.parsePhaseNumber("PROG3"));
        assertEquals(-1, com.blissmp.managers.ProgressionConfig.parsePhaseNumber("6"));
        assertEquals(-1, com.blissmp.managers.ProgressionConfig.parsePhaseNumber("abc"));
    }

    @Test
    void configMigrationAppendsProgressionSectionWithoutTouchingExistingSettings() throws Exception {
        String bundled = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/config.yml"), StandardCharsets.UTF_8);
        String legacy = "# My custom server comment\ndebug: true\nwebhook: \"https://discord.com/api/webhooks/123\"\n";

        String migrated = com.blissmp.managers.ConfigManager
                .appendProgressionSectionIfMissing(legacy, bundled);
        assertTrue(migrated.contains("# My custom server comment"));
        assertTrue(migrated.contains("debug: true"));
        assertTrue(migrated.contains("progression:"));
        assertTrue(migrated.contains("prog5:"));

        // Idempotent when already present
        assertEquals(migrated, com.blissmp.managers.ConfigManager
                .appendProgressionSectionIfMissing(migrated, bundled));

        // Migrated YAML parses cleanly with both user overrides and new progression defaults
        org.bukkit.configuration.file.YamlConfiguration parsed =
                new org.bukkit.configuration.file.YamlConfiguration();
        parsed.loadFromString(migrated);
        assertTrue(parsed.getBoolean("debug"));
        assertEquals(16000.0, com.blissmp.managers.ProgressionConfig.loadPhase(parsed, 4).border().size());
    }

    @Test
    void nativePaper12111AdvancementJsonIsValidForAll14BlissAdvancements() {
        var defs = com.blissmp.features.events.AdvancementsFeature.DEFINITIONS;
        assertEquals(14, defs.size());
        assertTrue(defs.get(0).isRoot(), "First definition must be bliss:my_root");

        for (var def : defs) {
            String json = com.blissmp.features.events.AdvancementsFeature
                    .buildVanillaAdvancementJson(def, true);
            com.google.gson.JsonObject root = com.google.gson.JsonParser.parseString(json)
                    .getAsJsonObject();

            com.google.gson.JsonObject display = root.getAsJsonObject("display");
            assertNotNull(display, def.key() + " missing display");
            com.google.gson.JsonObject icon = display.getAsJsonObject("icon");
            assertTrue(icon.get("id").getAsString().startsWith("minecraft:"));
            if (def.iconCmd() != null) {
                var floats = icon.getAsJsonObject("components")
                        .getAsJsonObject("minecraft:custom_model_data")
                        .getAsJsonArray("floats");
                assertEquals(def.iconCmd().floatValue(), floats.get(0).getAsFloat(), 0.001f);
            }

            if (def.isRoot()) {
                assertFalse(root.has("parent"));
                String bg = display.get("background").getAsString();
                assertEquals("minecraft:block/deepslate_tiles", bg,
                        "Minecraft 1.21.5+ background must omit textures/ prefix and .png suffix");
                assertFalse(display.get("show_toast").getAsBoolean());
                assertFalse(display.get("announce_to_chat").getAsBoolean());
            } else {
                assertEquals("bliss:my_root", root.get("parent").getAsString());
                assertFalse(display.has("background"));
                assertTrue(display.get("show_toast").getAsBoolean());
                assertTrue(display.get("announce_to_chat").getAsBoolean());
            }

            int expectedCrits = com.blissmp.features.events.AdvancementsFeature
                    .visualCriteriaCount(def.maxProgression());
            com.google.gson.JsonObject criteria = root.getAsJsonObject("criteria");
            assertEquals(expectedCrits, criteria.size(),
                    def.key() + " criteria count mismatch");

            // Fallback JSON without custom_model_data also parses cleanly
            String plainJson = com.blissmp.features.events.AdvancementsFeature
                    .buildVanillaAdvancementJson(def, false);
            com.google.gson.JsonObject plainRoot = com.google.gson.JsonParser
                    .parseString(plainJson).getAsJsonObject();
            assertFalse(plainRoot.getAsJsonObject("display")
                    .getAsJsonObject("icon").has("components"));
        }
    }

    @Test
    void advancementProgressScalingAndKeyLookupWorkWithoutUaa() {
        assertEquals("bliss:dagger",
                com.blissmp.features.events.AdvancementsFeature.normalize("bliss/dagger"));
        assertEquals("bliss:puff",
                com.blissmp.features.events.AdvancementsFeature.normalize("PUFF"));
        assertEquals("Piercing precesion",
                com.blissmp.features.events.AdvancementsFeature.getAdvancementTitle("bliss/dagger"));
        assertEquals("Bliss Smp",
                com.blissmp.features.events.AdvancementsFeature.getAdvancementTitle("bliss:my_root"));

        // Exact criteria counts: 1:1 for <= 100, capped at 100 for huge goals
        assertEquals(1, com.blissmp.features.events.AdvancementsFeature.visualCriteriaCount(1));
        assertEquals(5, com.blissmp.features.events.AdvancementsFeature.visualCriteriaCount(5));
        assertEquals(17, com.blissmp.features.events.AdvancementsFeature.visualCriteriaCount(17));
        assertEquals(100, com.blissmp.features.events.AdvancementsFeature.visualCriteriaCount(100));
        assertEquals(100, com.blissmp.features.events.AdvancementsFeature.visualCriteriaCount(1000));
        assertEquals(100, com.blissmp.features.events.AdvancementsFeature.visualCriteriaCount(30000));

        // Never completes early (e.g. 29999/30000 -> 99, only 30000/30000 -> 100)
        assertEquals(0, com.blissmp.features.events.AdvancementsFeature.computeVisualProgress(0, 30000, 100));
        assertEquals(50, com.blissmp.features.events.AdvancementsFeature.computeVisualProgress(15000, 30000, 100));
        assertEquals(99, com.blissmp.features.events.AdvancementsFeature.computeVisualProgress(29999, 30000, 100));
        assertEquals(100, com.blissmp.features.events.AdvancementsFeature.computeVisualProgress(30000, 30000, 100));
        assertEquals(4, com.blissmp.features.events.AdvancementsFeature.computeVisualProgress(4, 5, 5));
        assertEquals(5, com.blissmp.features.events.AdvancementsFeature.computeVisualProgress(5, 5, 5));
    }

    @Test
    void pluginYmlDeclaresAllCommandAndFeaturePermissions() throws Exception {
        String raw = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/plugin.yml"), StandardCharsets.UTF_8);
        org.bukkit.configuration.file.YamlConfiguration yml =
                new org.bukkit.configuration.file.YamlConfiguration();
        yml.loadFromString(raw);

        var perms = yml.getConfigurationSection("permissions");
        assertNotNull(perms, "plugin.yml must declare a permissions section");

        var commands = yml.getConfigurationSection("commands");
        assertNotNull(commands, "plugin.yml must declare a commands section");
        for (String cmd : commands.getKeys(false)) {
            String perm = commands.getString(cmd + ".permission");
            if (perm != null && !perm.isBlank()) {
                assertTrue(perms.contains(perm),
                        "Command /" + cmd + " uses undeclared permission: " + perm);
            }
        }
        for (String expected : java.util.List.of(
                "op", "bliss.menu", "prismaticblade.give", "sky.admin", "blisswave.admin")) {
            assertTrue(perms.contains(expected), "Missing declared permission: " + expected);
            assertEquals("op", perms.getString(expected + ".default"));
        }
    }

    @Test
    void mugmBotFeatureImplementsListenerAndAnnotatesHandlers() {
        Class<?> cls = com.blissmp.features.dev.MugmBotFeature.class;
        assertTrue(org.bukkit.event.Listener.class.isAssignableFrom(cls),
                "MugmBotFeature must implement Bukkit Listener");
        long annotated = java.util.Arrays.stream(cls.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(org.bukkit.event.EventHandler.class))
                .filter(m -> !java.lang.reflect.Modifier.isStatic(m.getModifiers()))
                .count();
        assertEquals(12, annotated, "MugmBotFeature must register all 12 instance @EventHandler methods");
    }

    @Test
    void glowingLibHandlesMissingExternalLibraryCleanlyAndCachesLookup() {
        // Without GlowingEntitiesLib on the test classpath, both calls must degrade cleanly
        // and cache the failed reflection lookup without throwing.
        assertDoesNotThrow(() -> {
            for (int i = 0; i < 5; i++) {
                com.blissmp.utils.GlowingLib.setGlowing(null, null, null);
                com.blissmp.utils.GlowingLib.unsetGlowing(null, null);
            }
        });
    }

    @Test
    void auditSecurityAndGameplayRegressionsStayFixed() throws Exception {
        String itemsSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/ItemsFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(itemsSrc.contains("Vars.setTemp(\"energytoken\"")
                && !itemsSrc.substring(itemsSrc.indexOf("energytoken"),
                        itemsSrc.indexOf("energytoken") + 260).contains("customModelData(302)"),
                "Energy Token must use CMD 301 to match EnergyGames/Prog villager trades");

        int dormant = itemsSrc.indexOf("Vars.setTemp(\"Bliss.Gold.Gem\"");
        int awakened = itemsSrc.indexOf("Vars.setTemp(\"Bliss.Gold.Full.Gem\"");
        assertTrue(dormant >= 0 && awakened > dormant);
        String dormantTemplate = itemsSrc.substring(dormant, awakened);
        assertTrue(dormantTemplate.contains("Dormant"));
        assertFalse(dormantTemplate.contains("Awakened"));
        assertTrue(dormantTemplate.contains("customModelData(10)"));

        String dgSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/events/DragonGamesFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(dgSrc.contains("world.setTime(18000L)"),
                "Blood Moon must set world time to midnight (18000L)");
        assertFalse(dgSrc.contains("Vars.set(barKey, bar)"),
                "DragonGamesFeature must never persist BossBar instances into SQLite");

        String coreSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/BlissCoreFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(coreSrc.contains("Vars.isSet(\"NoTrader::\" + uuid)"),
                "No-Trader curse must check persistent NoTrader::<uuid>");
        assertTrue(coreSrc.contains("Vars.isSet(\"NoUpgrader::\" + uuid)"),
                "No-Upgrader curse must check persistent NoUpgrader::<uuid>");

        String tradingSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/TradingFeature.java"),
                StandardCharsets.UTF_8);
        String snapshotSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/SwapGemSnapshot.java"),
                StandardCharsets.UTF_8);
        assertTrue(snapshotSrc.contains("Bliss.isGem(")
                        && tradingSrc.contains("SwapGemSnapshot.capture(p)")
                        && tradingSrc.contains("openTradeGuis"),
                "TradingFeature must select a real gem before the tier check and track open GUIs");
    }

    @Test
    void paper12111ModernHelpersAndZeroRemovalApis() throws Exception {
        assertNull(com.blissmp.utils.Bliss.getCustomModelData(null));
        assertFalse(com.blissmp.utils.Bliss.hasCustomModelData(null, 1));
        assertFalse(com.blissmp.utils.Bliss.isOnGround(null));
        assertDoesNotThrow(() -> {
            com.blissmp.utils.Bliss.setCustomModelData(null, 42);
            com.blissmp.utils.Bliss.setCustomModelData(null, null);
            com.blissmp.utils.Bliss.openMerchant(null, null);
        });

        String hcrSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/dev/HonoredControlRoom.java"),
                StandardCharsets.UTF_8);
        assertFalse(hcrSrc.contains("GameRule."),
                "HonoredControlRoom must use org.bukkit.GameRules instead of removed GameRule constants");
        assertTrue(hcrSrc.contains("GameRules.ADVANCE_TIME")
                && hcrSrc.contains("GameRules.ADVANCE_WEATHER")
                && hcrSrc.contains("GameRules.SPAWN_MOBS")
                && hcrSrc.contains("GameRules.KEEP_INVENTORY")
                && hcrSrc.contains("GameRules.FALL_DAMAGE"));

        String auratusSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/mythical/auratus/AuratusState.java"),
                StandardCharsets.UTF_8);
        assertFalse(auratusSrc.contains("GameRule.KEEP_INVENTORY"));
        assertTrue(auratusSrc.contains("GameRules.KEEP_INVENTORY"));

        String progCfgSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/managers/ProgressionConfig.java"),
                StandardCharsets.UTF_8);
        assertTrue(progCfgSrc.contains("setWarningTimeTicks(") && progCfgSrc.contains("changeSize("),
                "ProgressionConfig must use WorldBorder#setWarningTimeTicks and WorldBorder#changeSize");
        assertFalse(progCfgSrc.contains("wb.setWarningTime("));
    }

    @Test
    void ritualItemKeyResolutionSupportsBothSpellingsAndAliases() {
        assertEquals("Bliss.Revive.0", RevivalFeature.resolveRitualItemKey("RestoraionTomb0"));
        assertEquals("Bliss.Revive.0", RevivalFeature.resolveRitualItemKey("RestorationTomb0"));
        assertEquals("Bliss.Revive.1", RevivalFeature.resolveRitualItemKey("restorationtomb1"));
        assertEquals("Bliss.Revive.2", RevivalFeature.resolveRitualItemKey("RESTORAIONTOMB2"));
        assertEquals("Bliss.Revive.3", RevivalFeature.resolveRitualItemKey("RestorationTomb3"));
        assertEquals("Bliss.Revive.3", RevivalFeature.resolveRitualItemKey("restoration"));
        assertEquals("Bliss.Repair.4", RevivalFeature.resolveRitualItemKey("RepairKit"));
        assertEquals("Bliss.Repair.4", RevivalFeature.resolveRitualItemKey("repairkit"));
        assertEquals("Bliss.Fragment", RevivalFeature.resolveRitualItemKey("GemFragment"));
        assertEquals("Bliss.Restoration.Core", RevivalFeature.resolveRitualItemKey("RestorationCore"));
        assertEquals("energy", RevivalFeature.resolveRitualItemKey("Energy"));
        assertEquals("energy", RevivalFeature.resolveRitualItemKey("energybottle"));
        assertEquals("trader", RevivalFeature.resolveRitualItemKey("Trader"));
        assertEquals("upgrader", RevivalFeature.resolveRitualItemKey("Upgrader"));
        assertEquals("menu", RevivalFeature.resolveRitualItemKey("Remote"));
        assertNull(RevivalFeature.resolveRitualItemKey(null));
        assertNull(RevivalFeature.resolveRitualItemKey(""));
        assertNull(RevivalFeature.resolveRitualItemKey("unknown_item"));
    }

    @Test
    void energyCapAdminCheckAndNullSafePlayerHelpers() {
        assertEquals(10, Bliss.MAX_ENERGY);
        assertEquals(0, Bliss.currentEnergy(null));
        assertEquals(-1, Bliss.repairDamagedGems(null, 1));
        assertNull(Bliss.resolveOnlinePlayer(null));
        assertNull(Bliss.resolveOnlinePlayer("   "));
        assertFalse(Bliss.isOpOrAdmin(null));

        // Non-player CommandSender (console / command block) is always admin
        CommandSender consoleLike = (CommandSender) java.lang.reflect.Proxy.newProxyInstance(
                CommandSender.class.getClassLoader(),
                new Class<?>[]{CommandSender.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isOp" -> false;
                    case "hasPermission" -> false;
                    default -> null;
                });
        assertTrue(Bliss.isOpOrAdmin(consoleLike));

        // Player with isOp()=true but no literal "op" permission node is still admin
        org.bukkit.entity.Player vanillaOp = (org.bukkit.entity.Player)
                java.lang.reflect.Proxy.newProxyInstance(
                        org.bukkit.entity.Player.class.getClassLoader(),
                        new Class<?>[]{org.bukkit.entity.Player.class},
                        (proxy, method, args) -> switch (method.getName()) {
                            case "isOp" -> true;
                            case "hasPermission" -> false;
                            default -> null;
                        });
        assertTrue(Bliss.isOpOrAdmin(vanillaOp));

        // Player with literal "op" permission node (e.g. LuckPerms) is admin
        org.bukkit.entity.Player permOp = (org.bukkit.entity.Player)
                java.lang.reflect.Proxy.newProxyInstance(
                        org.bukkit.entity.Player.class.getClassLoader(),
                        new Class<?>[]{org.bukkit.entity.Player.class},
                        (proxy, method, args) -> switch (method.getName()) {
                            case "isOp" -> false;
                            case "hasPermission" -> args != null && args.length == 1
                                    && "op".equals(args[0]);
                            default -> null;
                        });
        assertTrue(Bliss.isOpOrAdmin(permOp));

        // Regular non-OP player is not admin
        org.bukkit.entity.Player regular = (org.bukkit.entity.Player)
                java.lang.reflect.Proxy.newProxyInstance(
                        org.bukkit.entity.Player.class.getClassLoader(),
                        new Class<?>[]{org.bukkit.entity.Player.class},
                        (proxy, method, args) -> switch (method.getName()) {
                            case "isOp" -> false;
                            case "hasPermission" -> false;
                            default -> null;
                        });
        assertFalse(Bliss.isOpOrAdmin(regular));
    }

    @Test
    void ritualAndCommandFixesStayWired() throws Exception {
        String pluginYml = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/plugin.yml"),
                StandardCharsets.UTF_8);
        org.bukkit.configuration.file.YamlConfiguration yml =
                new org.bukkit.configuration.file.YamlConfiguration();
        yml.loadFromString(pluginYml);
        assertTrue(yml.getStringList("commands.restoraionitems.aliases").contains("restorationitems"),
                "restoraionitems must expose restorationitems alias");
        assertTrue(yml.getStringList("commands.prismaticblade.aliases").contains("pedge"),
                "prismaticblade must expose pedge alias");

        String blissSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/utils/Bliss.java"),
                StandardCharsets.UTF_8);
        assertTrue(blissSrc.contains("repairDamagedGems(")
                && blissSrc.contains("MAX_ENERGY = 10"),
                "Bliss must expose MAX_ENERGY=10 and repairDamagedGems");

        String revivalSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/events/RevivalFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(revivalSrc.contains("recoverStaleRitualState()")
                && revivalSrc.contains("handleBeaconInteract(")
                && revivalSrc.contains("Bliss.repairDamagedGems(")
                && revivalSrc.contains("tryAutoStartCutscene(")
                && revivalSrc.contains("enableCutsceneFlight(")
                && revivalSrc.contains("RITUAL_ITEM_TAG"),
                "RevivalFeature must wire stale-state recovery, beacon click, repair helper, auto-cutscene, flight safety, and item lock");

        String coreSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/BlissCoreFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(coreSrc.contains("event.useItemInHand() == org.bukkit.event.Event.Result.DENY"),
                "BlissCoreFeature must not consume energy bottles already claimed by pedestal beacon interaction");

        String devSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/dev/BlissDevFeature.java"),
                StandardCharsets.UTF_8);
        assertFalse(devSrc.contains("\"villager.soul."),
                "BlissDevFeature must use exact case Villager.Soul.1..3 matching ItemsFeature");
        assertTrue(devSrc.contains("Vars.get(\"worth::\" + p.getUniqueId())"),
                "BlissDevFeature handleWorth must read worth:: rather than points::");

        String prismSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/mythical/PrismaticFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(prismSrc.contains("Vars.setTemp(\"-item::PEdgeItem\"")
                && prismSrc.contains("\"prismaticblade\", \"pedge\""),
                "PrismaticFeature must register -item::PEdgeItem and pedge alias");

        String cmdMgrSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/commands/CommandManager.java"),
                StandardCharsets.UTF_8);
        assertTrue(cmdMgrSrc.contains("handler.execute(sender, canonical, args)"),
                "CommandManager must pass canonical command name to handlers");

        String blissCmdSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/BlissCommands.java"),
                StandardCharsets.UTF_8);
        assertTrue(blissCmdSrc.contains("case \"revive\":")
                && blissCmdSrc.contains("case \"prog\":")
                && blissCmdSrc.contains("Bliss.isOpOrAdmin(sender)"),
                "BlissCommands must support /bliss revive, /bliss prog, and unified OP checks");
    }

    @Test
    void lostSoulsPdcReaderHandlesNonStringTagTypesSafely() throws Exception {
        org.bukkit.NamespacedKey intKey = new org.bukkit.NamespacedKey("blissmp", "energy");
        org.bukkit.NamespacedKey strKey = new org.bukkit.NamespacedKey("blissmp", "soul_tracker");
        org.bukkit.NamespacedKey exoticKey = new org.bukkit.NamespacedKey("other", "soul_blob");

        // Simulates Paper 1.21.11 strict PDC: calling get() with mismatched type throws IAE.
        org.bukkit.persistence.PersistentDataContainer pdc =
                (org.bukkit.persistence.PersistentDataContainer) java.lang.reflect.Proxy.newProxyInstance(
                        org.bukkit.persistence.PersistentDataContainer.class.getClassLoader(),
                        new Class<?>[]{org.bukkit.persistence.PersistentDataContainer.class},
                        (proxy, method, args) -> {
                            String m = method.getName();
                            if ("has".equals(m) && args.length == 2) {
                                Object k = args[0];
                                Object t = args[1];
                                if (intKey.equals(k)) {
                                    return t == org.bukkit.persistence.PersistentDataType.INTEGER;
                                }
                                if (strKey.equals(k)) {
                                    return t == org.bukkit.persistence.PersistentDataType.STRING;
                                }
                                return false;
                            }
                            if ("get".equals(m) && args.length == 2) {
                                Object k = args[0];
                                Object t = args[1];
                                if (intKey.equals(k)) {
                                    if (t == org.bukkit.persistence.PersistentDataType.INTEGER) {
                                        return 5;
                                    }
                                    throw new IllegalArgumentException(
                                            "The found tag instance (IntTag) cannot store " + t);
                                }
                                if (strKey.equals(k)) {
                                    if (t == org.bukkit.persistence.PersistentDataType.STRING) {
                                        return "DukeDennis";
                                    }
                                    throw new IllegalArgumentException(
                                            "The found tag instance (StringTag) cannot store " + t);
                                }
                                if (exoticKey.equals(k)) {
                                    throw new IllegalArgumentException(
                                            "The found tag instance (CompoundTag) cannot store " + t);
                                }
                                return null;
                            }
                            return null;
                        });

        assertEquals("5", com.blissmp.features.dev.LostSoulsFeature.safePdcValueText(pdc, intKey));
        assertEquals("DukeDennis",
                com.blissmp.features.dev.LostSoulsFeature.safePdcValueText(pdc, strKey));
        assertNull(com.blissmp.features.dev.LostSoulsFeature.safePdcValueText(pdc, exoticKey));
        assertNull(com.blissmp.features.dev.LostSoulsFeature.safePdcValueText(null, intKey));

        // Verify EnergyBottleFeature and LostSoulsFeature guard PDC reads with has(...)
        String bottleSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/EnergyBottleFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(bottleSrc.contains("container.has(namespacedKey, PersistentDataType.INTEGER)")
                && bottleSrc.contains("container.has(namespacedKey, PersistentDataType.DOUBLE)")
                && bottleSrc.contains("container.has(namespacedKey, PersistentDataType.STRING)"));
    }

    @Test
    void shopConfigControlsEnabledItemsPricesAndKillReward() throws Exception {
        String rawCfg = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/config.yml"),
                StandardCharsets.UTF_8);
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.loadFromString(rawCfg);

        assertTrue(com.blissmp.features.events.DragonGamesFeature.isShopEnabled(cfg));
        assertFalse(com.blissmp.features.events.DragonGamesFeature.showDisabledShopItems(cfg));
        assertEquals(35, com.blissmp.features.events.DragonGamesFeature.killReward(cfg));

        Set<Integer> seenSlots = new HashSet<>();
        for (var item : com.blissmp.features.events.DragonGamesFeature.ShopItem.values()) {
            assertTrue(seenSlots.add(item.slot()), "Duplicate shop slot for " + item.name());
            assertEquals(item, com.blissmp.features.events.DragonGamesFeature.ShopItem.bySlot(item.slot()));
            assertTrue(cfg.isConfigurationSection("shop.items." + item.configKey()),
                    "config.yml must contain shop.items." + item.configKey());
            assertTrue(com.blissmp.features.events.DragonGamesFeature.isShopItemEnabled(
                    cfg, item.configKey()));
            assertEquals(item.defaultPrice(),
                    com.blissmp.features.events.DragonGamesFeature.shopItemPrice(
                            cfg, item.configKey(), item.defaultPrice()));
        }

        // Dynamic overrides behave as expected
        cfg.set("shop.items.totem_of_undying.enabled", false);
        cfg.set("shop.items.golden_apples.price", 99);
        cfg.set("shop.kill-reward", 50);
        cfg.set("shop.show-disabled-items", true);
        assertFalse(com.blissmp.features.events.DragonGamesFeature.isShopItemEnabled(
                cfg, "totem_of_undying"));
        assertTrue(com.blissmp.features.events.DragonGamesFeature.isShopItemEnabled(
                cfg, "golden_apples"));
        assertEquals(99, com.blissmp.features.events.DragonGamesFeature.shopItemPrice(
                cfg, "golden_apples", 15));
        assertEquals(50, com.blissmp.features.events.DragonGamesFeature.killReward(cfg));
        assertTrue(com.blissmp.features.events.DragonGamesFeature.showDisabledShopItems(cfg));

        cfg.set("shop.enabled", false);
        assertFalse(com.blissmp.features.events.DragonGamesFeature.isShopEnabled(cfg));
    }

    @Test
    void blissPointConfigAndListenersStayWired() throws Exception {
        String rawCfg = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/config.yml"),
                StandardCharsets.UTF_8);
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.loadFromString(rawCfg);

        assertFalse(com.blissmp.features.BlissOrbSystem.useResourcePackModel(cfg));
        assertEquals(2.5d, com.blissmp.features.BlissOrbSystem.detectionRadius(cfg), 1e-9);
        assertEquals(250.0d, com.blissmp.features.BlissOrbSystem.launchHeight(cfg), 1e-9);

        cfg.set("bliss-point.use-resource-pack-model", true);
        cfg.set("bliss-point.detection-radius", 4.0d);
        cfg.set("bliss-point.launch-height", 180.0d);
        assertTrue(com.blissmp.features.BlissOrbSystem.useResourcePackModel(cfg));
        assertEquals(4.0d, com.blissmp.features.BlissOrbSystem.detectionRadius(cfg), 1e-9);
        assertEquals(180.0d, com.blissmp.features.BlissOrbSystem.launchHeight(cfg), 1e-9);

        UUID id = UUID.randomUUID();
        org.bukkit.entity.Player mockPlayer = (org.bukkit.entity.Player)
                java.lang.reflect.Proxy.newProxyInstance(
                        org.bukkit.entity.Player.class.getClassLoader(),
                        new Class<?>[]{org.bukkit.entity.Player.class},
                        (proxy, method, args) -> "getUniqueId".equals(method.getName()) ? id : null);
        assertFalse(com.blissmp.features.BlissOrbSystem.isGliding(mockPlayer));
        assertFalse(com.blissmp.features.BlissOrbSystem.hasNoFallDamage(mockPlayer));
        Vars.setTemp("BlissPointGliding::" + id, true);
        assertTrue(com.blissmp.features.BlissOrbSystem.isGliding(mockPlayer));
        assertTrue(com.blissmp.features.BlissOrbSystem.hasNoFallDamage(mockPlayer));

        String orbSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/BlissOrbSystem.java"),
                StandardCharsets.UTF_8);
        assertFalse(orbSrc.contains("run summon minecraft:item_display"),
                "BlissOrbSystem must spawn ItemDisplay natively via Paper API");
        assertTrue(orbSrc.contains("world.spawn(orbLoc, ItemDisplay.class"));

        String coreSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/BlissCoreFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(coreSrc.contains("EntityToggleGlideEvent")
                && coreSrc.contains("BlissOrbSystem.isGliding(p)")
                && coreSrc.contains("DamageCause.FALL")
                && coreSrc.contains("BlissOrbSystem.hasNoFallDamage(p)"),
                "BlissCoreFeature must keep Bliss Point gliders gliding and protect from fall damage");
    }

    @Test
    void itemRecipeCatalogAndCommandRegistrationAreValid() throws Exception {
        String rawYml = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/plugin.yml"),
                StandardCharsets.UTF_8);
        YamlConfiguration yml = new YamlConfiguration();
        yml.loadFromString(rawYml);
        assertTrue(yml.isConfigurationSection("commands.itemrecipe"),
                "plugin.yml must register /itemrecipe");
        assertNull(yml.getString("commands.itemrecipe.permission"),
                "/itemrecipe must be accessible to all players without op permission");
        assertTrue(yml.getStringList("commands.itemrecipe.aliases").contains("itemrecipes"));
        assertTrue(yml.getStringList("commands.itemrecipe.aliases").contains("blissrecipes"));

        var values = com.blissmp.features.RecipesFeature.RecipeCatalog.values();
        assertEquals(6, values.length);
        Set<Integer> usedSlots = new HashSet<>();
        for (var entry : values) {
            assertTrue(entry.itemSlot() >= 0 && entry.itemSlot() < 54);
            assertTrue(entry.statusSlot() >= 0 && entry.statusSlot() < 54);
            assertTrue(usedSlots.add(entry.itemSlot()), "Duplicate itemSlot for " + entry);
            assertTrue(usedSlots.add(entry.statusSlot()), "Duplicate statusSlot for " + entry);
            assertEquals(entry,
                    com.blissmp.features.RecipesFeature.RecipeCatalog.byOverviewSlot(entry.itemSlot()));
            assertEquals(entry,
                    com.blissmp.features.RecipesFeature.RecipeCatalog.byOverviewSlot(entry.statusSlot()));
            if (!entry.alwaysEnabled()) {
                assertNotNull(entry.toggleTarget());
                assertEquals(entry.toggleTarget(),
                        com.blissmp.features.RecipesFeature.parseTarget(entry.toggleTarget()));
            }
        }

        assertEquals(com.blissmp.features.RecipesFeature.RecipeCatalog.GEM_FRAGMENT,
                com.blissmp.features.RecipesFeature.RecipeCatalog.parse("gemfrag"));
        assertEquals(com.blissmp.features.RecipesFeature.RecipeCatalog.RESTORATION_CORE,
                com.blissmp.features.RecipesFeature.RecipeCatalog.parse("core"));
        assertEquals(com.blissmp.features.RecipesFeature.RecipeCatalog.UPGRADER,
                com.blissmp.features.RecipesFeature.RecipeCatalog.parse("upgrader"));
        assertEquals(com.blissmp.features.RecipesFeature.RecipeCatalog.TRADER,
                com.blissmp.features.RecipesFeature.RecipeCatalog.parse("trader"));
        assertEquals(com.blissmp.features.RecipesFeature.RecipeCatalog.REPAIR_KIT,
                com.blissmp.features.RecipesFeature.RecipeCatalog.parse("repairkit"));
        assertEquals(com.blissmp.features.RecipesFeature.RecipeCatalog.RESTORATION_ITEM,
                com.blissmp.features.RecipesFeature.RecipeCatalog.parse("restoration"));
        assertTrue(com.blissmp.features.RecipesFeature.RecipeCatalog.GEM_FRAGMENT.alwaysEnabled());
        assertTrue(com.blissmp.features.RecipesFeature.RecipeCatalog.RESTORATION_CORE.alwaysEnabled());
        assertFalse(com.blissmp.features.RecipesFeature.RecipeCatalog.UPGRADER.alwaysEnabled());
    }

    @Test
    void deathSystemEnergyExchangeConservesEnergyAndFixesAllEdgeCases() {
        // Victim loses at most 1 energy per death (never all 9/10), clamped to 0..10
        assertEquals(9, com.blissmp.features.events.DeathSystemFeature.nextVictimEnergy(10, false));
        assertEquals(8, com.blissmp.features.events.DeathSystemFeature.nextVictimEnergy(9, false));
        assertEquals(4, com.blissmp.features.events.DeathSystemFeature.nextVictimEnergy(5, false));
        assertEquals(0, com.blissmp.features.events.DeathSystemFeature.nextVictimEnergy(1, false));
        assertEquals(0, com.blissmp.features.events.DeathSystemFeature.nextVictimEnergy(0, false));
        assertEquals(9, com.blissmp.features.events.DeathSystemFeature.nextVictimEnergy(99, false));
        assertEquals(0, com.blissmp.features.events.DeathSystemFeature.nextVictimEnergy(-3, false));
        // Vow protects victim from losing energy
        assertEquals(10, com.blissmp.features.events.DeathSystemFeature.nextVictimEnergy(10, true));
        assertEquals(5, com.blissmp.features.events.DeathSystemFeature.nextVictimEnergy(5, true));
        assertEquals(1, com.blissmp.features.events.DeathSystemFeature.nextVictimEnergy(1, true));

        // Normal PvP kill: attacker at energy 5 upgrades to 6, 0 bottles dropped
        var gain5 = com.blissmp.features.events.DeathSystemFeature.resolveAttackerExchange(
                true, true, false, false, List.of(5));
        assertEquals(com.blissmp.features.events.DeathSystemFeature.ExchangeType.GAIN_ENERGY, gain5.type());
        assertEquals(0, gain5.targetGemIndex());
        assertEquals(6, gain5.newEnergy());

        // Regression test: attacker at energy 9 must upgrade to 10 (NOT drop a bottle)
        var gain9 = com.blissmp.features.events.DeathSystemFeature.resolveAttackerExchange(
                true, true, false, false, List.of(9));
        assertEquals(com.blissmp.features.events.DeathSystemFeature.ExchangeType.GAIN_ENERGY, gain9.type());
        assertEquals(0, gain9.targetGemIndex());
        assertEquals(10, gain9.newEnergy());

        // Attacker with 9 maxed gems (MultipleGems): drops EXACTLY 1 bottle, never 9
        var maxed9 = com.blissmp.features.events.DeathSystemFeature.resolveAttackerExchange(
                true, true, false, false, List.of(10, 10, 10, 10, 10, 10, 10, 10, 10));
        assertEquals(com.blissmp.features.events.DeathSystemFeature.ExchangeType.DROP_SINGLE_BOTTLE,
                maxed9.type());

        // Attacker with mixed gems [10, 7, 10]: upgrades the non-maxed gem at index 1 to 8
        var mixed = com.blissmp.features.events.DeathSystemFeature.resolveAttackerExchange(
                true, true, false, false, List.of(10, 7, 10));
        assertEquals(com.blissmp.features.events.DeathSystemFeature.ExchangeType.GAIN_ENERGY, mixed.type());
        assertEquals(1, mixed.targetGemIndex());
        assertEquals(8, mixed.newEnergy());

        // Attacker with broken gem (0), no gem ([]), or NoGem:: -> single bottle drops
        assertEquals(com.blissmp.features.events.DeathSystemFeature.ExchangeType.DROP_SINGLE_BOTTLE,
                com.blissmp.features.events.DeathSystemFeature.resolveAttackerExchange(
                        true, true, false, false, List.of(0)).type());
        assertEquals(com.blissmp.features.events.DeathSystemFeature.ExchangeType.DROP_SINGLE_BOTTLE,
                com.blissmp.features.events.DeathSystemFeature.resolveAttackerExchange(
                        true, true, false, false, List.of()).type());
        assertEquals(com.blissmp.features.events.DeathSystemFeature.ExchangeType.DROP_SINGLE_BOTTLE,
                com.blissmp.features.events.DeathSystemFeature.resolveAttackerExchange(
                        true, true, true, false, List.of(5)).type());

        // PvE / self-kill when victim lost energy -> single bottle drops
        assertEquals(com.blissmp.features.events.DeathSystemFeature.ExchangeType.DROP_SINGLE_BOTTLE,
                com.blissmp.features.events.DeathSystemFeature.resolveAttackerExchange(
                        true, false, false, false, List.of(5)).type());

        // Victim lost no energy (gemless, broken gem, VowGem, Gold Gem) or victim NoGem -> NONE
        assertEquals(com.blissmp.features.events.DeathSystemFeature.ExchangeType.NONE,
                com.blissmp.features.events.DeathSystemFeature.resolveAttackerExchange(
                        false, true, false, false, List.of(5)).type());
        assertEquals(com.blissmp.features.events.DeathSystemFeature.ExchangeType.NONE,
                com.blissmp.features.events.DeathSystemFeature.resolveAttackerExchange(
                        false, true, false, false, List.of(10)).type());
        assertEquals(com.blissmp.features.events.DeathSystemFeature.ExchangeType.NONE,
                com.blissmp.features.events.DeathSystemFeature.resolveAttackerExchange(
                        true, true, false, true, List.of(5)).type());
    }

    @Test
    void deathSystemMissingGemRecoveryIsIdempotentAndNeverDupes() {
        // Paper's itemsToKeep already preserved the gem -> nothing missing, 0 dupes
        assertTrue(com.blissmp.features.events.DeathSystemFeature.computeMissingGemIdentities(
                List.of("strength"), List.of("strength")).isEmpty());

        // Third-party plugin wiped itemsToKeep -> missing gem detected and restored
        assertEquals(List.of("strength"),
                com.blissmp.features.events.DeathSystemFeature.computeMissingGemIdentities(
                        List.of("strength"), List.of()));

        // Multiset exact difference for duplicate gem types
        assertEquals(List.of("fire"),
                com.blissmp.features.events.DeathSystemFeature.computeMissingGemIdentities(
                        List.of("fire", "fire"), List.of("fire")));

        // Order-independent exact match
        assertTrue(com.blissmp.features.events.DeathSystemFeature.computeMissingGemIdentities(
                List.of("fire", "speed"), List.of("speed", "fire")).isEmpty());

        // Preserves special gem identities (gold, VowGem)
        assertEquals(List.of("VowGem"),
                com.blissmp.features.events.DeathSystemFeature.computeMissingGemIdentities(
                        List.of("gold", "VowGem"), List.of("gold")));
    }

    @Test
    void blissPlainLoreEnergyFallbackParsesAllEnergyLevels() {
        assertEquals(10, com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&f(Pristine + 5)"))));
        assertEquals(9, com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&f(Pristine + 4)"))));
        assertEquals(8, com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&f(Pristine + 3)"))));
        assertEquals(7, com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&f(Pristine + 2)"))));
        assertEquals(6, com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&f(Pristine + 1)"))));
        assertEquals(5, com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&f(Pristine)"))));
        assertEquals(4, com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&f(Scratched)"))));
        assertEquals(3, com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&f(Cracked)"))));
        assertEquals(2, com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&f(Damaged)"))));
        assertEquals(1, com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&f(Ruined)"))));
        assertEquals(0, com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&f&lᴜsᴇʟᴇss"))));
        assertEquals(10, com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&f(Awakened)"))));
        assertNull(com.blissmp.utils.Bliss.parseEnergyFromPlainLore(
                List.of(Text.parse("&7Just a regular item"))));
    }

    @Test
    void deathSystemSourceHardeningInvariants() throws Exception {
        String src = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/events/DeathSystemFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(src.contains("@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)"),
                "onDeath must run at HIGH priority and ignore cancelled death events");
        assertTrue(src.contains("event.getItemsToKeep().add("),
                "DeathSystemFeature must preserve gems via Paper's event.getItemsToKeep()");
        assertTrue(src.contains("victim.getItemOnCursor()"),
                "DeathSystemFeature must capture gems held on the cursor at death");
        assertTrue(src.contains("EnergyBottleFeature.createEnergyBottle(victim.getName(), 60)"),
                "DeathSystemFeature must drop PDC-tagged energy bottles via EnergyBottleFeature");
        assertTrue(src.contains("Bliss.isStandardEnergyGem("),
                "DeathSystemFeature must restrict energy exchange to standard gems");
        assertTrue(src.contains("@EventHandler(priority = EventPriority.LOWEST)")
                        && src.contains("public void onJoin(PlayerJoinEvent event)"),
                "onJoin recovery must run at LOWEST priority before ProgFeature.onJoin");
        assertTrue(src.contains("if (live == null || !live.isOnline() || live.isDead())"),
                "Recovery must verify live online non-dead player before clearing pendingRespawnGems");
    }

    @Test
    void windChargeIsNeverTreatedAsFireGemFireball() throws Exception {
        ClassLoader cl = org.bukkit.entity.WindCharge.class.getClassLoader();
        org.bukkit.entity.Entity windCharge = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.WindCharge.class},
                        (p, m, a) -> null);
        org.bukkit.entity.Entity breezeWindCharge = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.BreezeWindCharge.class},
                        (p, m, a) -> null);
        org.bukkit.entity.Entity smallFireball = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.SmallFireball.class},
                        (p, m, a) -> null);
        org.bukkit.entity.Entity largeFireball = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.LargeFireball.class},
                        (p, m, a) -> null);

        // WindCharge extends Fireball in Paper 1.21+ — FireGemFeature MUST reject it
        assertTrue(windCharge instanceof org.bukkit.entity.Fireball,
                "Sanity check: WindCharge extends Fireball on Paper 1.21+");
        assertFalse(com.blissmp.features.gems.FireGemFeature.isBlissFireballEntity(windCharge),
                "WindCharge must NEVER be treated as a Fire Gem fireball");
        assertFalse(com.blissmp.features.gems.FireGemFeature.isBlissFireballEntity(breezeWindCharge),
                "BreezeWindCharge must NEVER be treated as a Fire Gem fireball");
        assertFalse(com.blissmp.features.gems.FireGemFeature.isBlissFireballEntity(smallFireball),
                "SmallFireball must NOT trigger Fire Gem LargeFireball explosions");
        assertTrue(com.blissmp.features.gems.FireGemFeature.isBlissFireballEntity(largeFireball),
                "LargeFireball must be accepted as a Fire Gem fireball candidate");
        assertFalse(com.blissmp.features.gems.FireGemFeature.isBlissFireballEntity(null));

        assertEquals(3.0f, com.blissmp.features.gems.FireGemFeature.fireballExplosionForce(0.0), 1e-6);
        assertEquals(5.0f, com.blissmp.features.gems.FireGemFeature.fireballExplosionForce(45.0), 1e-6);
        assertEquals(8.0f, com.blissmp.features.gems.FireGemFeature.fireballExplosionForce(100.0), 1e-6);

        String fireSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/FireGemFeature.java"),
                StandardCharsets.UTF_8);
        assertFalse(fireSrc.contains("instanceof Fireball"),
                "FireGemFeature must never use bare 'instanceof Fireball' (matches WindCharge!)");
        assertTrue(fireSrc.contains("LAUNCHED_FIREBALLS") && fireSrc.contains("METEOR_FIREBALLS"),
                "FireGemFeature must track its own spawned LargeFireball UUIDs");

        String vowSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/mythical/FireBindingVowFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(vowSrc.contains("\"-vowfb::\" + fbId") && vowSrc.contains("\"-vowfb::exploding\""),
                "FireBindingVowFeature must verify tracked Vow fireballs and scope block-explosion cancellation");
    }

    @Test
    void strengthBountyHunterHardeningAndHelpers() throws Exception {
        assertFalse(StrengthFeature.canStartBountyAtDistance(true, 0.0));
        assertFalse(StrengthFeature.canStartBountyAtDistance(true, 16.0));
        assertTrue(StrengthFeature.canStartBountyAtDistance(true, 16.1));
        assertTrue(StrengthFeature.canStartBountyAtDistance(false, 0.0));

        assertEquals(0.0, StrengthFeature.bountyDurationSeconds(0), 1e-6);
        assertEquals(0.0, StrengthFeature.bountyDurationSeconds(-4), 1e-6);
        assertEquals(30.0, StrengthFeature.bountyDurationSeconds(1), 1e-6);
        assertEquals(150.0, StrengthFeature.bountyDurationSeconds(5), 1e-6);

        String src = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/StrengthFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(src.contains("BOUNTY_PICKER_UUID"),
                "StrengthFeature must stamp target UUID on picker skulls");
        assertTrue(src.contains("resolveTrackedTarget("),
                "StrengthFeature must resolve live target Player via UUID");
        assertTrue(src.contains("retainBountyDeposit(") && src.contains("StrengthBountyRecoveryRules.sameSlot("),
                "StrengthFeature must retain rejected deposits and recheck the validated snapshot");
        assertTrue(src.contains("canStartBountyAtDistance("),
                "StrengthFeature must return items if target is already within 16 blocks");
        assertTrue(src.contains("@EventHandler(ignoreCancelled = true)")
                        && src.contains("public void onDeath(PlayerDeathEvent event)"),
                "StrengthFeature.onDeath must ignore cancelled deaths");
    }

    @Test
    void astraDimensionalDriftHelpersAndPaper12111Invariants() throws Exception {
        assertFalse(AstraFeature.isWithinDoubleClickWindow(null, 1000L, 500L));
        assertTrue(AstraFeature.isWithinDoubleClickWindow(1000L, 1000L, 500L));
        assertTrue(AstraFeature.isWithinDoubleClickWindow(1000L, 1500L, 500L));
        assertFalse(AstraFeature.isWithinDoubleClickWindow(1000L, 1501L, 500L));
        assertFalse(AstraFeature.isWithinDoubleClickWindow(2000L, 1000L, 500L));

        org.bukkit.util.Vector idle = AstraFeature.computeDriftHorizontalVelocity(0f, false, false, false, false);
        assertEquals(0.0, idle.length(), 1e-9);
        org.bukkit.util.Vector fwd = AstraFeature.computeDriftHorizontalVelocity(0f, true, false, false, false);
        assertEquals(AstraFeature.DRIFT_HORIZONTAL_SPEED, fwd.length(), 1e-9);
        assertTrue(fwd.length() > 0.4, "Ghost horse speed must exceed vanilla sprint speed");
        org.bukkit.util.Vector diag = AstraFeature.computeDriftHorizontalVelocity(45f, true, false, true, false);
        assertEquals(AstraFeature.DRIFT_HORIZONTAL_SPEED, diag.length(), 1e-9);

        String astraSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/astra/AstraFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(astraSrc.contains("horse.setAdult()"),
                "summonDriftHorse must force adult horse so addPassenger never fails on baby spawns");
        assertTrue(astraSrc.contains("Bukkit.getMobGoals().removeAllGoals(horse)"),
                "summonDriftHorse must clear horse AI goals");
        assertTrue(astraSrc.contains("Attribute.STEP_HEIGHT"),
                "summonDriftHorse must raise STEP_HEIGHT for smooth block climbing");
        assertTrue(astraSrc.contains("public void onEntityDismount(EntityDismountEvent event)"),
                "AstraFeature must listen to EntityDismountEvent for Shift cancel on Paper 1.21+");
        assertTrue(astraSrc.contains("removeDriftHorse(") && astraSrc.contains("\"-driftSession::\""),
                "AstraFeature must silently remove drift horses and guard timers with session tokens");

        String fluxSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/flux/FluxFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(fluxSrc.contains("-FluxKineticDblClick::"),
                "FluxFeature Kinetic Burst must use a timed double-click window");
    }

    @Test
    void goldGemHarvestConfigLoadingAndMigration() throws Exception {
        String bundled = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/config.yml"), StandardCharsets.UTF_8);
        org.bukkit.configuration.file.YamlConfiguration cfg =
                new org.bukkit.configuration.file.YamlConfiguration();
        cfg.loadFromString(bundled);

        GoldGemFeature.HarvestSettings defaults = GoldGemFeature.loadHarvestSettings(cfg);
        assertFalse(defaults.removeVictimGem(),
                "Default mode must be Copy/Harvest (remove-victim-gem: false)");
        assertFalse(defaults.killVictimInCopyMode());
        assertFalse(defaults.drainVictimEnergyInCopyMode());
        assertTrue(defaults.returnGemOnHarvesterDeath());
        assertFalse(defaults.lockVictimGem());
        assertTrue(defaults.resetGoldGemOnDeath());
        assertFalse(defaults.allowHarvestVowGem());
        assertTrue(defaults.broadcastHarvest());

        // Legacy config migration appends gold-gem section idempotently without losing user settings
        String legacy = "# Existing server config\ndebug: true\nprogression:\n  border:\n    enabled: true\n";
        String migrated = com.blissmp.managers.ConfigManager
                .appendGoldGemSectionIfMissing(legacy, bundled);
        assertTrue(migrated.contains("# Existing server config"));
        assertTrue(migrated.contains("debug: true"));
        assertTrue(migrated.contains("gold-gem:"));
        assertTrue(migrated.contains("remove-victim-gem: false"));
        assertEquals(migrated, com.blissmp.managers.ConfigManager
                .appendGoldGemSectionIfMissing(migrated, bundled),
                "Gold-gem config migration must be idempotent");

        org.bukkit.configuration.file.YamlConfiguration migratedCfg =
                new org.bukkit.configuration.file.YamlConfiguration();
        migratedCfg.loadFromString(migrated);
        assertTrue(migratedCfg.getBoolean("debug"));
        assertFalse(GoldGemFeature.loadHarvestSettings(migratedCfg).removeVictimGem());
        assertTrue(GoldGemFeature.loadHarvestSettings(migratedCfg).returnGemOnHarvesterDeath());
    }

    @Test
    void goldGemHarvestModeResolutionAndGuards() throws Exception {
        // 1) Copy/Harvest mode (remove-victim-gem: false) — victim keeps their gem
        var copySettings = new GoldGemFeature.HarvestSettings(
                false, false, false, true, true, true, false, true);
        var copyOutcome = GoldGemFeature.resolveHarvestOutcome(copySettings);
        assertFalse(copyOutcome.removeVictimGem(), "Copy mode must NOT remove victim's gem");
        assertTrue(copyOutcome.cancelLethalDamage(), "Non-lethal copy mode spares victim");
        assertFalse(copyOutcome.drainVictimEnergy());
        assertFalse(copyOutcome.storeGemForReturn(), "Nothing stolen so nothing queued for return");
        assertFalse(copyOutcome.lockVictim(), "Copy mode must never gold-lock the victim");
        assertFalse(copyOutcome.markHarvestKillMessage(), "Non-lethal harvest must not leak death message");

        // 2) Copy/Harvest mode with energy drain
        var copyDrain = GoldGemFeature.resolveHarvestOutcome(new GoldGemFeature.HarvestSettings(
                false, false, true, true, false, true, false, true));
        assertFalse(copyDrain.removeVictimGem());
        assertTrue(copyDrain.cancelLethalDamage());
        assertTrue(copyDrain.drainVictimEnergy());

        // 3) Copy/Harvest mode with lethal kill (victim dies normally & keeps gem via DeathSystem)
        var copyKill = GoldGemFeature.resolveHarvestOutcome(new GoldGemFeature.HarvestSettings(
                false, true, true, true, false, true, false, true));
        assertFalse(copyKill.removeVictimGem());
        assertFalse(copyKill.cancelLethalDamage(), "Kill-in-copy mode lets DeathSystem handle normal death");
        assertFalse(copyKill.drainVictimEnergy(), "DeathSystem already drains 1 energy on normal death");
        assertTrue(copyKill.markHarvestKillMessage());

        // 4) Remove/Steal mode (remove-victim-gem: true) — removes victim gem, stores for return if enabled
        var removeReturn = GoldGemFeature.resolveHarvestOutcome(new GoldGemFeature.HarvestSettings(
                true, false, false, true, true, true, false, true));
        assertTrue(removeReturn.removeVictimGem(), "Remove mode must remove victim's gem");
        assertTrue(removeReturn.cancelLethalDamage());
        assertTrue(removeReturn.storeGemForReturn());
        assertTrue(removeReturn.lockVictim());
        assertFalse(removeReturn.markHarvestKillMessage());

        var removePermanent = GoldGemFeature.resolveHarvestOutcome(new GoldGemFeature.HarvestSettings(
                true, false, false, false, false, true, false, false));
        assertTrue(removePermanent.removeVictimGem());
        assertFalse(removePermanent.storeGemForReturn());
        assertFalse(removePermanent.lockVictim());

        // 5) Harvestable gem filtering & normalization
        for (String std : new String[]{"strength", "fire", "speed", "wealth", "flux", "astra", "life", "puff"}) {
            assertTrue(GoldGemFeature.isHarvestableGemType(std, false));
            assertEquals(std, GoldGemFeature.normalizeHarvestedFragment(std));
        }
        assertFalse(GoldGemFeature.isHarvestableGemType("VowGem", false));
        assertTrue(GoldGemFeature.isHarvestableGemType("VowGem", true));
        assertEquals("fire", GoldGemFeature.normalizeHarvestedFragment("VowGem"));
        assertFalse(GoldGemFeature.isHarvestableGemType("gold", true));
        assertFalse(GoldGemFeature.isHarvestableGemType("", true));
        assertFalse(GoldGemFeature.isHarvestableGemType(null, true));

        // 6) Lethal check accounts for exact lethal and Golden Apple absorption
        assertTrue(GoldGemFeature.isLethalHit(6.0, 6.0, 0.0), "Exact lethal damage must trigger");
        assertFalse(GoldGemFeature.isLethalHit(6.0, 4.0, 8.0),
                "Absorption hearts prevent premature harvest on non-lethal hits");
        assertTrue(GoldGemFeature.isLethalHit(12.0, 4.0, 8.0));
        assertFalse(GoldGemFeature.isLethalHit(0.0, 0.0, 0.0));

        // 7) Safe protection ticks fallback when bcfg values are unset
        assertEquals(40, GoldGemFeature.computeSafeHoldTicks(Double.NaN, Double.NaN));
        assertEquals(60, GoldGemFeature.computeSafeHoldTicks(20.0, 30.0));

        // 8) Command & config GUI registration invariants
        String pluginYml = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/plugin.yml"), StandardCharsets.UTF_8);
        assertTrue(pluginYml.contains("goldharvest:"), "plugin.yml must register /goldharvest");

        String bcfgSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/dev/BlissConfigFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(bcfgSrc.contains("\"goldremove\"") && bcfgSrc.contains("\"goldreturn\""),
                "BlissConfigFeature must expose Gold Gem harvest mode & return options");
    }

    @Test
    void pedestalAncientDebrisAndBeaconPlacementDoNotSelfCancel() throws Exception {
        // 1) Placing a Beacon at PedestalLoc after Ancient Debris is placed must succeed
        assertEquals(RevivalFeature.PlacementDecision.ALLOW_AND_ACTIVATE,
                RevivalFeature.evaluateBeaconPlacement(
                        true, Material.BEACON, Material.AIR, Material.ANCIENT_DEBRIS),
                "Placing Beacon on AIR above Ancient Debris when pedestal is active must be allowed");

        // 2) Beacon placement guards: closed pedestal, missing debris, already present, unrelated block
        assertEquals(RevivalFeature.PlacementDecision.CANCEL_PEDESTAL_CLOSED,
                RevivalFeature.evaluateBeaconPlacement(
                        false, Material.BEACON, Material.AIR, Material.ANCIENT_DEBRIS));
        assertEquals(RevivalFeature.PlacementDecision.CANCEL_NEED_DEBRIS_FIRST,
                RevivalFeature.evaluateBeaconPlacement(
                        true, Material.BEACON, Material.AIR, Material.AIR));
        assertEquals(RevivalFeature.PlacementDecision.CANCEL_NEED_DEBRIS_FIRST,
                RevivalFeature.evaluateBeaconPlacement(
                        true, Material.BEACON, Material.AIR, Material.BLACK_STAINED_GLASS));
        assertEquals(RevivalFeature.PlacementDecision.CANCEL_ALREADY_PRESENT,
                RevivalFeature.evaluateBeaconPlacement(
                        true, Material.BEACON, Material.BEACON, Material.ANCIENT_DEBRIS));
        assertEquals(RevivalFeature.PlacementDecision.IGNORE,
                RevivalFeature.evaluateBeaconPlacement(
                        true, Material.STONE, Material.AIR, Material.ANCIENT_DEBRIS));

        // 3) Placing Ancient Debris via BlockPlaceEvent into empty/glass pit must succeed
        assertEquals(RevivalFeature.PlacementDecision.ALLOW_AND_ACTIVATE,
                RevivalFeature.evaluateDebrisPlacement(
                        true, Material.ANCIENT_DEBRIS, Material.AIR));
        assertEquals(RevivalFeature.PlacementDecision.ALLOW_AND_ACTIVATE,
                RevivalFeature.evaluateDebrisPlacement(
                        true, Material.ANCIENT_DEBRIS, Material.BLACK_STAINED_GLASS));
        assertEquals(RevivalFeature.PlacementDecision.CANCEL_PEDESTAL_CLOSED,
                RevivalFeature.evaluateDebrisPlacement(
                        false, Material.ANCIENT_DEBRIS, Material.AIR));
        assertEquals(RevivalFeature.PlacementDecision.CANCEL_ALREADY_PRESENT,
                RevivalFeature.evaluateDebrisPlacement(
                        true, Material.ANCIENT_DEBRIS, Material.ANCIENT_DEBRIS));
        assertEquals(RevivalFeature.PlacementDecision.CANCEL_WRONG_BLOCK_IN_DEBRIS_PIT,
                RevivalFeature.evaluateDebrisPlacement(
                        true, Material.DIRT, Material.AIR));
        assertEquals(RevivalFeature.PlacementDecision.IGNORE,
                RevivalFeature.evaluateDebrisPlacement(
                        false, Material.DIRT, Material.AIR));

        // 4) Regression guard: neither BlockPlaceEvent handler may call syncPedestalBlockFlags()
        //    (Bukkit mutates the block before firing BlockPlaceEvent, which made sync set Beacon=true
        //     and immediately cancel every Beacon placement).
        String src = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/events/RevivalFeature.java"),
                StandardCharsets.UTF_8);
        int debrisStart = src.indexOf("private static void handleDebrisPlace(");
        int beaconStart = src.indexOf("private static void handleBeaconPlace(");
        int beaconEnd = src.indexOf("private static void activateBeaconSlot(");
        assertTrue(debrisStart > 0 && beaconStart > debrisStart && beaconEnd > beaconStart,
                "Expected handleDebrisPlace, handleBeaconPlace, and activateBeaconSlot in RevivalFeature");
        String debrisBody = src.substring(debrisStart, src.indexOf("private static void activateDebrisSlot("));
        String beaconBody = src.substring(beaconStart, beaconEnd);
        assertFalse(debrisBody.contains("syncPedestalBlockFlags()"),
                "handleDebrisPlace must never call syncPedestalBlockFlags() during BlockPlaceEvent");
        assertFalse(beaconBody.contains("syncPedestalBlockFlags()"),
                "handleBeaconPlace must never call syncPedestalBlockFlags() during BlockPlaceEvent");
        assertTrue(beaconBody.contains("getBlockReplacedState()") && beaconBody.contains("evaluateBeaconPlacement("),
                "handleBeaconPlace must inspect pre-placement block state via evaluateBeaconPlacement");
        assertTrue(src.contains("handleBeaconPlaceInteract(e)"),
                "RevivalFeature onInteract must wire standing-in-pit Beacon placement fallback");
    }

    @Test
    void windChargeExplosionsAreNotCancelledNearPedestalOrByUnsetRules() throws Exception {
        ClassLoader cl = org.bukkit.entity.Entity.class.getClassLoader();
        org.bukkit.entity.Entity windCharge = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.WindCharge.class},
                        (p, m, a) -> null);
        org.bukkit.entity.Entity breezeWindCharge = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.BreezeWindCharge.class},
                        (p, m, a) -> null);
        org.bukkit.entity.Entity tnt = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.TNTPrimed.class},
                        (p, m, a) -> null);
        org.bukkit.entity.Entity creeper = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.Creeper.class},
                        (p, m, a) -> null);
        org.bukkit.entity.Entity largeFireball = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.LargeFireball.class},
                        (p, m, a) -> null);

        // Wind charges do not break blocks; cancelling EntityExplodeEvent kills their knockback/jump.
        assertFalse(RevivalFeature.shouldCancelPedestalExplosion(windCharge),
                "Pedestal explosion guard must NEVER cancel player WindCharge bursts");
        assertFalse(RevivalFeature.shouldCancelPedestalExplosion(breezeWindCharge),
                "Pedestal explosion guard must NEVER cancel BreezeWindCharge bursts");
        assertTrue(RevivalFeature.shouldCancelPedestalExplosion(tnt),
                "Pedestal explosion guard must still cancel TNT explosions");
        assertTrue(RevivalFeature.shouldCancelPedestalExplosion(creeper),
                "Pedestal explosion guard must still cancel Creeper explosions");
        assertTrue(RevivalFeature.shouldCancelPedestalExplosion(largeFireball),
                "Pedestal explosion guard must still cancel LargeFireball explosions");
        assertTrue(RevivalFeature.shouldCancelPedestalExplosion(null),
                "Unknown explosion source near pedestal remains cancelled");

        String revivalSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/events/RevivalFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(revivalSrc.contains("shouldCancelPedestalExplosion(e.getEntity())"),
                "RevivalFeature.onExplode must delegate WindCharge check to shouldCancelPedestalExplosion");

        // HonoredControlRoom dispenser rule must default to allowing Wind Charges when unset/ALLOWED.
        assertFalse(HonoredControlRoom.isWindChargeDispenseBlocked(null));
        assertFalse(HonoredControlRoom.isWindChargeDispenseBlocked("ALLOWED"));
        assertTrue(HonoredControlRoom.isWindChargeDispenseBlocked("BANNED"));
        assertTrue(HonoredControlRoom.isWindChargeDispenseBlocked("CAPPED"));
    }

    @Test
    void skyAndDebugDisplayCleanupNeverDispatchesConsoleKill() throws Exception {
        UUID uid = UUID.fromString("de03cb3d-76fc-3a2f-81ce-0937c5a3eeed");
        String tag = SkyFeature.skyTag(uid);
        assertEquals("bliss_sky_de03cb3d-76fc-3a2f-81ce-0937c5a3eeed", tag);

        ClassLoader cl = org.bukkit.entity.Entity.class.getClassLoader();
        org.bukkit.entity.Entity matchingDisplay = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.ItemDisplay.class},
                        (p, m, a) -> switch (m.getName()) {
                            case "getScoreboardTags" -> java.util.Set.of("bliss_sky", tag);
                            case "customName" -> null;
                            default -> null;
                        });
        org.bukkit.entity.Entity namedDisplay = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.ItemDisplay.class},
                        (p, m, a) -> switch (m.getName()) {
                            case "getScoreboardTags" -> java.util.Set.of();
                            case "customName" -> Component.text(tag);
                            default -> null;
                        });
        org.bukkit.entity.Entity otherDisplay = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.ItemDisplay.class},
                        (p, m, a) -> switch (m.getName()) {
                            case "getScoreboardTags" -> java.util.Set.of("bliss_sky", "bliss_sky_other");
                            case "customName" -> Component.text("other");
                            default -> null;
                        });
        org.bukkit.entity.Entity player = (org.bukkit.entity.Entity)
                java.lang.reflect.Proxy.newProxyInstance(
                        cl, new Class<?>[]{org.bukkit.entity.Player.class},
                        (p, m, a) -> switch (m.getName()) {
                            case "getScoreboardTags" -> java.util.Set.of(tag);
                            case "customName" -> Component.text(tag);
                            default -> null;
                        });

        assertTrue(SkyFeature.isSkyEntityFor(matchingDisplay, tag),
                "Tagged ItemDisplay must match player's sky tag");
        assertTrue(SkyFeature.isSkyEntityFor(namedDisplay, tag),
                "Custom-named ItemDisplay must match player's sky tag");
        assertFalse(SkyFeature.isSkyEntityFor(otherDisplay, tag),
                "Another player's ItemDisplay must not match");
        assertFalse(SkyFeature.isSkyEntityFor(player, tag),
                "Non-ItemDisplay entities (especially Players!) must never match sky cleanup");
        assertFalse(SkyFeature.isSkyEntityFor(null, tag));
        assertFalse(SkyFeature.isSkyEntityFor(matchingDisplay, ""));

        // Regression guard across entire src/main/java: never dispatch console /kill @e[...]
        // (Essentials overrides /kill and breaks/kicks players when BlissMP runs it on join/quit).
        try (var stream = java.nio.file.Files.walk(java.nio.file.Path.of("src/main/java"))) {
            for (java.nio.file.Path file : stream.filter(p -> p.toString().endsWith(".java")).toList()) {
                String src = java.nio.file.Files.readString(file, StandardCharsets.UTF_8);
                assertFalse(src.contains("\"kill @e") || src.contains("run kill @e"),
                        file + " must never dispatch console '/kill @e[...]' (use native Entity#remove)");
            }
        }
    }

    @Test
    void protocolSafetyAndNoAutoKickVectors() throws Exception {
        // 1) Entire plugin must have zero explicit player kicks or server shutdowns
        try (var stream = java.nio.file.Files.walk(java.nio.file.Path.of("src/main/java"))) {
            for (java.nio.file.Path file : stream.filter(p -> p.toString().endsWith(".java")).toList()) {
                String src = java.nio.file.Files.readString(file, StandardCharsets.UTF_8);
                assertFalse(src.contains(".kick(") || src.contains(".kickPlayer(")
                                || src.contains("Bukkit.shutdown(") || src.contains("System.exit("),
                        file + " must not contain explicit kick/shutdown calls");
            }
        }

        // 2) AstraFeature NmsGlowBridge: never re-send METHOD_ADD on respawn or double-add on join;
        //    always clean up on quit and guard REMOVE against unsent teams.
        String astraSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/astra/AstraFeature.java"),
                StandardCharsets.UTF_8);
        int respawnStart = astraSrc.indexOf("public void onRespawn(PlayerRespawnEvent");
        int quitStart = astraSrc.indexOf("public void onQuit(PlayerQuitEvent");
        assertTrue(respawnStart > 0 && quitStart > respawnStart);
        String respawnBody = astraSrc.substring(respawnStart, quitStart);
        assertFalse(respawnBody.contains("deleteTemp(\"-AstraGlowViewerTeamSent::"),
                "onRespawn must never wipe -AstraGlowViewerTeamSent (MC 1.21 clients keep teams across respawn and disconnect on duplicate METHOD_ADD)");
        assertTrue(respawnBody.contains("!Boolean.TRUE.equals(")
                        && respawnBody.contains("-AstraGlowViewerTeamSent::"),
                "onRespawn must only send the team packet if it was never sent on this connection");

        String quitBody = astraSrc.substring(quitStart, astraSrc.indexOf("Utility helpers", quitStart));
        assertTrue(quitBody.contains("deleteTemp(\"-AstraGlowViewerTeamSent::")
                        && quitBody.contains("deleteTemp(\"-AstraGlowMembership::"),
                "onQuit must clean up per-connection glow team and membership flags");

        int sendTeamStart = astraSrc.indexOf("static void sendViewerGlowTeam(Player viewer)");
        int buildGlowStart = astraSrc.indexOf("private static Object buildGlowPacket(");
        assertTrue(sendTeamStart > 0 && buildGlowStart > sendTeamStart);
        String sendTeamBody = astraSrc.substring(sendTeamStart, buildGlowStart);
        assertTrue(sendTeamBody.indexOf("-AstraGlowViewerTeamSent::")
                        < sendTeamBody.indexOf("createAddOrModifyPacket"),
                "sendViewerGlowTeam must guard against duplicate METHOD_ADD before sending the packet");

        int removeGlowStart = astraSrc.indexOf("static void removeViewerGlow(Entity target, Player viewer)");
        assertTrue(removeGlowStart > 0);
        String removeGlowBody = astraSrc.substring(removeGlowStart);
        assertFalse(removeGlowBody.contains("ensureViewerGlowTeam("),
                "removeViewerGlow must not allocate a fresh unsent team");
        assertTrue(removeGlowBody.contains("team != null && teamSent"),
                "removeViewerGlow must only send REMOVE when the client already has the team");
        assertTrue(astraSrc.contains("hasRealScoreboardTeam(")
                        && astraSrc.contains("resolveRealNmsTeam(")
                        && removeGlowBody.contains("buildMembershipPacket(realNmsTeam, entry, \"ADD\")"),
                "AstraFeature.NmsGlowBridge must preserve and restore real scoreboard teams to prevent IllegalStateException team-remove disconnects");

        // 3) ShakeDebugFeature: finite check, Mojang 1.21.11 Vec3 & Set<Relative>, positive tpId
        String shakeSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/debug/ShakeDebugFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(shakeSrc.contains("Double.isFinite(vx)") && shakeSrc.contains("Float.isFinite(pitch)"));
        assertTrue(shakeSrc.contains("net.minecraft.world.phys.Vec3"));
        assertTrue(shakeSrc.contains("net.minecraft.world.entity.Relative"));
        assertFalse(shakeSrc.contains("Integer.MIN_VALUE"));

        // 4) FireGemFeature armor durability guard & LifeGemFeature max-health finite/range clamp
        String fireSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/FireGemFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(fireSrc.contains("getMaxDurability()") && fireSrc.contains("Math.min(maxDur,"),
                "FireGemFeature.buffArmor must skip non-damageable items and clamp DAMAGE to maxDurability");

        String lifeSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/LifeGemFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(lifeSrc.contains("Double.isFinite(hearts)") && lifeSrc.contains("Math.max(1.0,"),
                "LifeGemFeature.setMaxHealthHearts must clamp hearts to a positive finite value");

        // 5) MugmBotFeature: no self-subtract zero-vector normalize() -> NaN velocity
        String mugmSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/dev/MugmBotFeature.java"),
                StandardCharsets.UTF_8);
        assertFalse(mugmSrc.contains("f.getLocation().toVector()\n                        .subtract(f.getLocation().toVector())"),
                "MugmBotFeature must never normalize a zero self-difference vector into NaN velocity");
        assertTrue(mugmSrc.contains("Bliss.safeNormalize(v)"));

        // 6) Remaining console vanilla commands are minecraft:-namespaced against Essentials overrides
        String shaderSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/debug/ShaderDebugFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(shaderSrc.contains("\"minecraft:title "));

        String prismSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/mythical/PrismaticFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(prismSrc.contains("\"minecraft:execute as "));

        String waveSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/dev/BlissWaveFeature.java"),
                StandardCharsets.UTF_8);
        assertFalse(waveSrc.contains("\"team remove ") || waveSrc.contains("\"team add ")
                || waveSrc.contains("\"team modify ") || waveSrc.contains("\"team join "));
        assertTrue(waveSrc.contains("\"minecraft:team remove ")
                && waveSrc.contains("\"minecraft:team join "));

        // 7) AstraFeature must never create/spawn Citizens PLAYER NPCs on PlayerJoinEvent
        //    or park persistent NPCs at world-border coordinates (29000000, 200, 29000000)
        int joinStart = astraSrc.indexOf("public void onJoin(PlayerJoinEvent");
        assertTrue(joinStart > 0 && respawnStart > joinStart);
        String joinBody = astraSrc.substring(joinStart, respawnStart);
        assertFalse(joinBody.contains("astraEnsureNpcCache("),
                "AstraFeature.onJoin must not create/spawn Citizens PLAYER NPCs during PlayerJoinEvent");
        assertFalse(astraSrc.contains("29000000"),
                "AstraFeature must despawn temporary in-memory NPCs instead of spawning at 29,000,000");
        assertFalse(astraSrc.contains("saveToStore"),
                "AstraFeature must use an in-memory Citizens registry instead of leaking into saves.yml");
        assertTrue(astraSrc.contains("createInMemoryNPCRegistry") && astraSrc.contains("\"BlissAstra\"")
                        && astraSrc.contains("!tex.isBlank()") && astraSrc.contains("!sig.isBlank()"),
                "AstraFeature must use in-memory BlissAstra registry and reject blank SkinsRestorer textures/signatures");

        String nemAstraSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/blissmp/features/gems/NemAstraFeature.java"),
                StandardCharsets.UTF_8);
        assertTrue(nemAstraSrc.contains("createInMemoryNPCRegistry") && nemAstraSrc.contains("\"BlissNemAstra\""),
                "NemAstraFeature must use an in-memory Citizens registry");
    }
}
