package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class AwakenedGoldRulesTest {
    @Test void blackFlashDamageRequiresFiniteNonnegativeInput() {
        assertEquals(6, AwakenedGoldRules.blackFlashDamage(0));
        assertEquals(10, AwakenedGoldRules.blackFlashDamage(4));
        assertTrue(Double.isNaN(AwakenedGoldRules.blackFlashDamage(-1)));
        assertTrue(Double.isNaN(AwakenedGoldRules.blackFlashDamage(Double.NaN)));
        assertTrue(Double.isNaN(AwakenedGoldRules.blackFlashDamage(Double.POSITIVE_INFINITY)));
    }
    @Test void fragmentSettingsAndDamageRejectInvalidOrOverflowingValues() {
        assertEquals(.5, AwakenedGoldRules.combatSetting(null, .5));
        assertEquals(2, AwakenedGoldRules.combatSetting(2, .5));
        assertTrue(Double.isNaN(AwakenedGoldRules.combatSetting(-1, .5)));
        assertTrue(Double.isNaN(AwakenedGoldRules.combatSetting("bad", .5)));
        assertTrue(Double.isNaN(AwakenedGoldRules.combatSetting(Double.POSITIVE_INFINITY, .5)));
        assertTrue(Double.isNaN(AwakenedGoldRules.conduction(Double.MAX_VALUE, true, Double.MAX_VALUE, 4)));
        assertTrue(Double.isNaN(AwakenedGoldRules.conduction(0, false, -1, 4)));
        assertTrue(Double.isNaN(AwakenedGoldRules.conduction(0, false, 1, -1)));
        assertEquals(10, AwakenedGoldRules.conduction(0, false, 10, 4));
        assertEquals(4, AwakenedGoldRules.conduction(1, true, 10, 4));
        assertEquals(4, AwakenedGoldRules.conductionDamage(2, 1));
        assertTrue(Double.isNaN(AwakenedGoldRules.conductionDamage(1, Double.MAX_VALUE)));
        assertTrue(Double.isNaN(AwakenedGoldRules.conductionDamage(Double.NaN, 1)));
    }
    @Test void parsesExactHarvestNamesAndHandlesMissingOrDuplicateFields() {
        assertEquals(Set.of(), AwakenedGoldRules.harvests(null));
        assertEquals(Set.of(), AwakenedGoldRules.harvests(""));
        assertEquals(Set.of("fire", "flux"), AwakenedGoldRules.harvests("fire,flux,fire,fires"));
        assertFalse(AwakenedGoldRules.harvests("wildfire").contains("fire"));
    }
    @Test void cooldownDisplayRoundsUpAndUsesMinutes() {
        assertEquals(0, AwakenedGoldRules.cooldownSeconds(1000, 1000));
        assertEquals(1, AwakenedGoldRules.cooldownSeconds(1000, 1001));
        assertEquals(60, AwakenedGoldRules.cooldownSeconds(1000, 61000));
        assertEquals("&aReady!", AwakenedGoldRules.cooldownText(0, 0));
        assertEquals("<##FFE9B0>1m 1s", AwakenedGoldRules.cooldownText(0, 60001));
        assertEquals("<##FFE9B0>59s", AwakenedGoldRules.cooldownText(0, 59000));
    }
    @Test void awakenedSelectionsCycleInHarvestOrder() {
        assertEquals("goldgem2", AwakenedGoldRules.nextSelection("fire,life", "", 1));
        assertEquals("fire", AwakenedGoldRules.nextSelection("fire,life", "", 2));
        assertEquals("life", AwakenedGoldRules.nextSelection("fire,life", "fire", 1));
        assertEquals("goldgem1", AwakenedGoldRules.nextSelection("fire,life", "life", 2));
        assertEquals("goldgem1", AwakenedGoldRules.nextSelection("", "unknown", 2));
        assertEquals("goldgem1", AwakenedGoldRules.nextSelection("", "", 2));
        assertTrue(AwakenedGoldRules.canSelect("fire,life", "fire"));
        assertTrue(AwakenedGoldRules.canSelect("", "goldgem2"));
        assertFalse(AwakenedGoldRules.canSelect("fire,life", "flux"));
        assertFalse(AwakenedGoldRules.canSelect("fire", ""));
    }
    @Test void ladderPulsesThreeTimesAtTwentyTickIntervals() {
        for (int tick = 0; tick <= 80; tick++) {
            assertEquals(tick == 20 || tick == 40 || tick == 60, AwakenedGoldRules.ladderPulse(tick));
        }
    }
    @Test void markExpiresAndRequiresLivingSameWorldTarget() {
        assertTrue(AwakenedGoldRules.validMark(true, true, 99, 100));
        assertFalse(AwakenedGoldRules.validMark(true, true, 100, 100));
        assertFalse(AwakenedGoldRules.validMark(false, true, 1, 100));
        assertFalse(AwakenedGoldRules.validMark(true, false, 1, 100));
    }
    @Test void aimedAndNearbyTargetsMustRemainLiveValidAndInWorld() {
        assertTrue(AwakenedGoldRules.targetCandidate(false, true, false, true));
        assertFalse(AwakenedGoldRules.targetCandidate(true, true, false, true));
        assertFalse(AwakenedGoldRules.targetCandidate(false, false, false, true));
        assertFalse(AwakenedGoldRules.targetCandidate(false, true, true, true));
        assertFalse(AwakenedGoldRules.targetCandidate(false, true, false, false));
    }
    @Test void raylerMovesInStepsAndHitsEachLivingTargetOnce() {
        assertEquals(2.6, AwakenedGoldRules.raylerNext(1.5), 1e-9);
        assertEquals(36, AwakenedGoldRules.raylerNext(35.5), 1e-9);
        assertTrue(AwakenedGoldRules.raylerTarget(false, true, false, 9, 3));
        assertFalse(AwakenedGoldRules.raylerTarget(false, true, false, 9.01, 3));
        assertFalse(AwakenedGoldRules.raylerTarget(false, true, true, 1, 3));
        assertFalse(AwakenedGoldRules.raylerTarget(true, true, false, 1, 3));
        assertFalse(AwakenedGoldRules.raylerTarget(false, false, false, 1, 3));
    }
    @Test void raylerKnockbackRequiresConfirmedBeamDamageInTheSameWorld() {
        assertTrue(AwakenedGoldRules.raylerKnockback(true, true, true));
        assertFalse(AwakenedGoldRules.raylerKnockback(false, true, true));
        assertFalse(AwakenedGoldRules.raylerKnockback(true, false, true));
        assertFalse(AwakenedGoldRules.raylerKnockback(true, true, false));
    }
    @Test void wrathUsesSevenBlockSphereAndExcludesCasterOrDeadTargets() {
        assertTrue(AwakenedGoldRules.wrathTarget(false, true, 49));
        assertFalse(AwakenedGoldRules.wrathTarget(false, true, 49.01));
        assertFalse(AwakenedGoldRules.wrathTarget(true, true, 1));
        assertFalse(AwakenedGoldRules.wrathTarget(false, false, 1));
        assertFalse(AwakenedGoldRules.wrathTarget(false, true, Double.NaN));
    }
    @Test void snapTargetsLiveSameWorldPlayersInsideTheTwelveBlockSphere() {
        assertTrue(AwakenedGoldRules.snapTarget(false, true, true, false, true, 144));
        assertFalse(AwakenedGoldRules.snapTarget(true, true, true, false, true, 0));
        assertFalse(AwakenedGoldRules.snapTarget(false, false, true, false, true, 0));
        assertFalse(AwakenedGoldRules.snapTarget(false, true, false, false, true, 0));
        assertFalse(AwakenedGoldRules.snapTarget(false, true, true, true, true, 0));
        assertFalse(AwakenedGoldRules.snapTarget(false, true, true, false, false, 0));
        assertFalse(AwakenedGoldRules.snapTarget(false, true, true, false, true, 144.01));
        assertFalse(AwakenedGoldRules.snapTarget(false, true, true, false, true, -1));
        assertFalse(AwakenedGoldRules.snapTarget(false, true, true, false, true, Double.NaN));
    }
    @Test void snappedGemInteractionRequiresAnAffectedPlayerAndEitherNamedGem() {
        assertTrue(AwakenedGoldRules.snapBlocks(true, true, false));
        assertTrue(AwakenedGoldRules.snapBlocks(true, false, true));
        assertTrue(AwakenedGoldRules.snapBlocks(true, true, true));
        assertFalse(AwakenedGoldRules.snapBlocks(true, false, false));
        assertFalse(AwakenedGoldRules.snapBlocks(false, true, true));
        assertFalse(AwakenedGoldRules.snapBlocks(false, false, false));
    }
    @Test void snapFeedbackRecognizesGemNamesWithoutMatchingOrdinaryItems() {
        assertEquals(Set.of("fire"), AwakenedGoldRules.snapGemTypes("ꜰɪʀᴇ ɢᴇᴍ"));
        assertEquals(Set.of("strength"), AwakenedGoldRules.snapGemTypes("sᴛʀᴇɴɢᴛʜ ɢᴇᴍ"));
        assertEquals(Set.of("puff", "life"), AwakenedGoldRules.snapGemTypes("Puff Life Gem"));
        assertEquals(Set.of(), AwakenedGoldRules.snapGemTypes("Fire Sword"));
        assertEquals(Set.of(), AwakenedGoldRules.snapGemTypes(null));
    }
    @Test void snapFeedbackUsesSourceOrderColorsAndUppercase() {
        assertEquals("&7&lɴᴏ ɢᴇᴍꜱ", AwakenedGoldRules.snapGemList(Set.of()));
        assertEquals("<##2EE85A>&lWEALTH&f, <##FFFFFF>&lPUFF&f, <##A64DFF>&lASTRA&f, "
                        + "<##FF7A1A>&lFIRE&f, <##3FD0FF>&lFLUX&f, <##FF5FA8>&lLIFE&f, "
                        + "<##FFE13A>&lSPEED&f, <##E0242A>&lSTRENGTH",
                AwakenedGoldRules.snapGemList(Set.of("strength", "speed", "life", "flux", "fire", "astra", "puff", "wealth")));
        assertEquals("<##FF7A1A>&lFIRE", AwakenedGoldRules.snapGemList(Set.of("fire", "unknown")));
    }
    @Test void mainHandAwakenedUseIsCancelledButSelectedAndOffhandUsesAreNot() {
        assertTrue(AwakenedGoldRules.cancelAwakenedMainUse(true, false));
        assertFalse(AwakenedGoldRules.cancelAwakenedMainUse(true, true));
        assertFalse(AwakenedGoldRules.cancelAwakenedMainUse(false, false));
    }
    @Test void cleanupKeepsOnlineCooldownsUntilTheirReadyNotice() {
        assertFalse(AwakenedGoldRules.pruneOfflineCooldown(true, 100, 100));
        assertTrue(AwakenedGoldRules.pruneOfflineCooldown(false, 100, 100));
        assertFalse(AwakenedGoldRules.pruneOfflineCooldown(false, 99, 100));
    }
    @Test void snapRequiresValidInputAndExpiredCooldown() {
        assertTrue(AwakenedGoldRules.snapReady(true, false, false, false, 100, 100));
        assertFalse(AwakenedGoldRules.snapReady(true, false, false, false, 99, 100));
        assertFalse(AwakenedGoldRules.snapReady(false, false, false, false, 100, 0));
        assertFalse(AwakenedGoldRules.snapReady(true, true, false, false, 100, 0));
        assertFalse(AwakenedGoldRules.snapReady(true, false, true, false, 100, 0));
        assertFalse(AwakenedGoldRules.snapReady(true, false, false, true, 100, 0));
    }
    @Test void protectsAllContainerMovementPathsButAllowsPersonalInventory() {
        assertTrue(AwakenedGoldRules.protectInventoryMove(false, true, false, false));
        assertTrue(AwakenedGoldRules.protectInventoryMove(false, false, true, false));
        assertTrue(AwakenedGoldRules.protectInventoryMove(false, false, false, true));
        assertFalse(AwakenedGoldRules.protectInventoryMove(false, false, false, false));
        assertFalse(AwakenedGoldRules.protectInventoryMove(true, true, true, true));
    }
    @Test void blackFlashRequiresCarryCooldownAndTenPercentRoll() {
        assertTrue(AwakenedGoldRules.blackFlashTriggers(true, false, 0));
        assertTrue(AwakenedGoldRules.blackFlashTriggers(true, false, 9));
        assertFalse(AwakenedGoldRules.blackFlashTriggers(true, false, 10));
        assertFalse(AwakenedGoldRules.blackFlashTriggers(true, false, -1));
        assertFalse(AwakenedGoldRules.blackFlashTriggers(false, false, 0));
        assertFalse(AwakenedGoldRules.blackFlashTriggers(true, true, 0));
    }
    @Test void blackFlashVisualRequiresSettledDamageAndLiveOriginalSession() {
        assertTrue(AwakenedGoldRules.blackFlashVisual(true, false, 1, true, true, true));
        assertFalse(AwakenedGoldRules.blackFlashVisual(false, false, 1, true, true, true));
        assertFalse(AwakenedGoldRules.blackFlashVisual(true, true, 1, true, true, true));
        assertFalse(AwakenedGoldRules.blackFlashVisual(true, false, 0, true, true, true));
        assertFalse(AwakenedGoldRules.blackFlashVisual(true, false, Double.NaN, true, true, true));
        assertFalse(AwakenedGoldRules.blackFlashVisual(true, false, 1, false, true, true));
        assertFalse(AwakenedGoldRules.blackFlashVisual(true, false, 1, true, false, true));
        assertFalse(AwakenedGoldRules.blackFlashVisual(true, false, 1, true, true, false));
    }
    @Test void phaseRequiresAstraAndAValidTenPercentRoll() {
        assertTrue(AwakenedGoldRules.phaseTriggers(true, false, false, 0));
        assertTrue(AwakenedGoldRules.phaseTriggers(true, false, false, 9));
        assertFalse(AwakenedGoldRules.phaseTriggers(true, false, false, 10));
        assertFalse(AwakenedGoldRules.phaseTriggers(true, false, false, -1));
        assertFalse(AwakenedGoldRules.phaseTriggers(false, false, false, 0));
        assertFalse(AwakenedGoldRules.phaseTriggers(true, true, false, 0));
        assertFalse(AwakenedGoldRules.phaseTriggers(true, false, true, 0));
    }
    @Test void markVisualBudgetDoesNotTreatInvalidOrFullCountsAsAvailable() {
        assertTrue(AwakenedGoldRules.markVisualAllowed(0));
        assertTrue(AwakenedGoldRules.markVisualAllowed(31));
        assertFalse(AwakenedGoldRules.markVisualAllowed(32));
        assertFalse(AwakenedGoldRules.markVisualAllowed(100));
        assertFalse(AwakenedGoldRules.markVisualAllowed(-1));
    }
    @Test void ichorUsesDistinctAcquireAndReleaseRadii() {
        assertTrue(AwakenedGoldRules.ichorAcquire("ENDER_PEARL", false, 16));
        assertTrue(AwakenedGoldRules.ichorAcquire("WIND_CHARGE", false, 0));
        assertFalse(AwakenedGoldRules.ichorAcquire("WIND_CHARGE", true, 0));
        assertFalse(AwakenedGoldRules.ichorAcquire("ARROW", false, 1));
        assertFalse(AwakenedGoldRules.ichorAcquire("ENDER_PEARL", false, 16.01));
        assertTrue(AwakenedGoldRules.ichorKeep(true, true, 20.25));
        assertFalse(AwakenedGoldRules.ichorKeep(true, true, 20.26));
        assertFalse(AwakenedGoldRules.ichorKeep(false, true, 0));
        assertFalse(AwakenedGoldRules.ichorKeep(true, false, 0));
        assertFalse(AwakenedGoldRules.ichorKeep(true, true, Double.NaN));
    }
    @Test void ichorRequiresALiveValidOwnerAndProjectile() {
        assertTrue(AwakenedGoldRules.ichorOwner(true, true, false, true));
        assertFalse(AwakenedGoldRules.ichorOwner(false, true, false, true));
        assertFalse(AwakenedGoldRules.ichorOwner(true, false, false, true));
        assertFalse(AwakenedGoldRules.ichorOwner(true, true, true, true));
        assertFalse(AwakenedGoldRules.ichorOwner(true, true, false, false));
        assertTrue(AwakenedGoldRules.ichorProjectile(true, false));
        assertFalse(AwakenedGoldRules.ichorProjectile(false, false));
        assertFalse(AwakenedGoldRules.ichorProjectile(true, true));
    }
    @Test void conductionAccumulatesCapsAndResetsOnTargetChange() {
        assertEquals(.5, AwakenedGoldRules.conduction(3, false, .5, 4), 1e-9);
        assertEquals(1, AwakenedGoldRules.conduction(.5, true, .5, 4), 1e-9);
        assertEquals(4, AwakenedGoldRules.conduction(3.8, true, .5, 4), 1e-9);
        assertTrue(Double.isNaN(AwakenedGoldRules.conduction(0, false, Double.NaN, Double.NaN)));
        assertEquals(0, AwakenedGoldRules.conduction(-1, true, 0, 4), 1e-9);
    }
    @Test void conductionCommitRequiresSettledPositiveDamageAndUnchangedSessionState() {
        assertTrue(AwakenedGoldRules.conductionCommit(true, false, 1, true, true, true));
        assertFalse(AwakenedGoldRules.conductionCommit(false, false, 1, true, true, true));
        assertFalse(AwakenedGoldRules.conductionCommit(true, true, 1, true, true, true));
        assertFalse(AwakenedGoldRules.conductionCommit(true, false, 0, true, true, true));
        assertFalse(AwakenedGoldRules.conductionCommit(true, false, Double.NaN, true, true, true));
        assertFalse(AwakenedGoldRules.conductionCommit(true, false, Double.POSITIVE_INFINITY, true, true, true));
        assertFalse(AwakenedGoldRules.conductionCommit(true, false, 1, false, true, true));
        assertFalse(AwakenedGoldRules.conductionCommit(true, false, 1, true, false, true));
        assertFalse(AwakenedGoldRules.conductionCommit(true, false, 1, true, true, false));
    }
    @Test void midasRequiresUnchangedSuccessfulDropAndEligibleOwner() {
        assertTrue(AwakenedGoldRules.midasCommit(true, false, true, true, true, true, true));
        assertFalse(AwakenedGoldRules.midasCommit(false, false, true, true, true, true, true));
        assertFalse(AwakenedGoldRules.midasCommit(true, true, true, true, true, true, true));
        assertFalse(AwakenedGoldRules.midasCommit(true, false, false, true, true, true, true));
        assertFalse(AwakenedGoldRules.midasCommit(true, false, true, false, true, true, true));
        assertFalse(AwakenedGoldRules.midasCommit(true, false, true, true, false, true, true));
        assertFalse(AwakenedGoldRules.midasCommit(true, false, true, true, true, false, true));
        assertFalse(AwakenedGoldRules.midasCommit(true, false, true, true, true, true, false));
    }
    @Test void midasNeverErasesCustomItemMetadata() {
        assertEquals("GOLDEN_APPLE", AwakenedGoldRules.midas("APPLE", false));
        assertEquals("ENCHANTED_GOLDEN_APPLE", AwakenedGoldRules.midas("GOLDEN_APPLE", false));
        assertEquals("GOLDEN_CARROT", AwakenedGoldRules.midas("CARROT", false));
        assertNull(AwakenedGoldRules.midas("APPLE", true));
        assertNull(AwakenedGoldRules.midas("DIAMOND", false));
    }
}
