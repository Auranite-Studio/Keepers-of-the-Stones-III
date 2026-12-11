package com.auranite.keepersofthestonesthree.ability;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EarthStoneStateTest {
    @Test
    void activationDoesNotGrantFreeCharges() {
        EarthStoneState state = new EarthStoneState(false, 0, 0, false);
        assertTrue(state.setStoneActive(true));
        assertEquals(0, state.getCrushingStacks());
        assertFalse(state.armEarthquake());
        assertFalse(state.triggerEarthquake());
        assertFalse(state.cancelEarthquake());
    }

    @Test
    void criticalHitsAndStunsShareAnExactFifteenSecondCooldown() {
        EarthStoneState state = new EarthStoneState(true, 0, 0, false);
        assertTrue(state.grantCrushing(100));
        assertEquals(400, state.getNextCrushingTick());
        assertFalse(state.grantCrushing(100));
        assertFalse(state.grantCrushing(340));
        assertFalse(state.grantCrushing(399));
        assertEquals(400, state.getNextCrushingTick());
        assertTrue(state.grantCrushing(400));
        assertEquals(2, state.getCrushingStacks());
        assertEquals(700, state.getNextCrushingTick());
    }

    @Test
    void armingSpendsExactlyOneChargeAndCanTriggerOnlyOnce() {
        EarthStoneState state = new EarthStoneState(true, 3, 1000, false);
        assertTrue(state.armEarthquake());
        assertEquals(2, state.getCrushingStacks());
        assertFalse(state.armEarthquake());
        assertEquals(2, state.getCrushingStacks());
        assertTrue(state.triggerEarthquake());
        assertFalse(state.triggerEarthquake());
        assertFalse(state.cancelEarthquake());
        assertEquals(2, state.getCrushingStacks());
        assertTrue(state.armEarthquake());
        assertEquals(1, state.getCrushingStacks());
        assertEquals(1000, state.getNextCrushingTick());
    }

    @Test
    void cancellingRefundsOnlyTheReservedStackAndPreservesGainCooldown() {
        EarthStoneState state = new EarthStoneState(true, 2, 340, false);
        for (int toggle = 0; toggle < 3; toggle++) {
            assertTrue(state.armEarthquake());
            assertEquals(1, state.getCrushingStacks());
            assertTrue(state.cancelEarthquake());
            assertEquals(2, state.getCrushingStacks());
            assertFalse(state.isEarthquakeArmed());
            assertFalse(state.triggerEarthquake());
            assertFalse(state.cancelEarthquake());
            assertEquals(2, state.getCrushingStacks());
        }
        assertEquals(340, state.getNextCrushingTick());
        assertFalse(state.grantCrushing(339));
        assertTrue(state.grantCrushing(340));
        assertEquals(3, state.getCrushingStacks());
    }

    @Test
    void stoneRemovalClearsStacksAndArmedAttackWithoutResettingCooldown() {
        EarthStoneState state = new EarthStoneState(true, 2, 340, true);
        assertTrue(state.setStoneActive(false));
        assertEquals(0, state.getCrushingStacks());
        assertFalse(state.isEarthquakeArmed());
        assertFalse(state.grantCrushing(500));
        assertFalse(state.armEarthquake());
        assertFalse(state.triggerEarthquake());
        assertFalse(state.cancelEarthquake());
        state.setStoneActive(true);
        assertFalse(state.grantCrushing(339));
        assertTrue(state.grantCrushing(340));
        assertEquals(1, state.getCrushingStacks());
    }

    @Test
    void restoringStatePreservesChargesArmedAttackAndDeadline() {
        EarthStoneState state = new EarthStoneState(true, 2, 340, true);
        assertFalse(state.setStoneActive(true));
        assertEquals(2, state.getCrushingStacks());
        assertTrue(state.isEarthquakeArmed());
        assertFalse(state.grantCrushing(339));
        assertTrue(state.triggerEarthquake());
        assertTrue(state.grantCrushing(340));
        assertEquals(3, state.getCrushingStacks());
    }

    @Test
    void invalidSavedValuesAndLargeChargeCountsCannotOverflow() {
        EarthStoneState invalid = new EarthStoneState(false, 50, -1, true);
        assertEquals(0, invalid.getCrushingStacks());
        assertEquals(0, invalid.getNextCrushingTick());
        assertFalse(invalid.isEarthquakeArmed());
        EarthStoneState full = new EarthStoneState(true, Integer.MAX_VALUE, 0, false);
        assertFalse(full.grantCrushing(100));
        assertEquals(Integer.MAX_VALUE, full.getCrushingStacks());
        assertTrue(full.armEarthquake());
        assertTrue(full.grantCrushing(100));
        assertEquals(Integer.MAX_VALUE, full.getCrushingStacks());
        assertTrue(full.cancelEarthquake());
        assertEquals(Integer.MAX_VALUE, full.getCrushingStacks());
        assertFalse(full.cancelEarthquake());
    }
}
