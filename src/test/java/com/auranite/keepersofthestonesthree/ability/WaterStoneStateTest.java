package com.auranite.keepersofthestonesthree.ability;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WaterStoneStateTest {
    @Test
    void activationGrantsOnePointAndRepeatedTicksCannotRefillIt() {
        WaterStoneState state = new WaterStoneState(false, 0);
        assertTrue(state.setStoneActive(true));
        assertEquals(1, state.getPureWaterPoints());
        assertTrue(state.spendPureWater());
        assertFalse(state.setStoneActive(true));
        assertEquals(0, state.getPureWaterPoints());
        assertFalse(state.spendPureWater());
    }

    @Test
    void resonancesCapAtFiveAndEachUseConsumesExactlyOnePoint() {
        WaterStoneState state = new WaterStoneState(true, 1);
        for (int point = 2; point <= 5; point++) {
            assertTrue(state.grantPureWater());
            assertEquals(point, state.getPureWaterPoints());
        }
        assertFalse(state.grantPureWater());
        for (int point = 4; point >= 0; point--) {
            assertTrue(state.spendPureWater());
            assertEquals(point, state.getPureWaterPoints());
        }
        assertFalse(state.spendPureWater());
    }

    @Test
    void deactivationClearsTheReserveAndBlocksRewardsAndSpending() {
        WaterStoneState state = new WaterStoneState(true, 5);
        assertTrue(state.setStoneActive(false));
        assertEquals(0, state.getPureWaterPoints());
        assertFalse(state.grantPureWater());
        assertFalse(state.spendPureWater());
        state.setStoneActive(true);
        assertEquals(1, state.getPureWaterPoints());
    }

    @Test
    void restoringAReserveDoesNotAddAnActivationPointAndClampsInvalidData() {
        WaterStoneState state = new WaterStoneState(true, 3);
        assertFalse(state.setStoneActive(true));
        assertEquals(3, state.getPureWaterPoints());
        assertEquals(0, new WaterStoneState(true, Integer.MIN_VALUE).getPureWaterPoints());
        assertEquals(5, new WaterStoneState(true, Integer.MAX_VALUE).getPureWaterPoints());
        assertEquals(0, new WaterStoneState(false, 5).getPureWaterPoints());
    }
}
