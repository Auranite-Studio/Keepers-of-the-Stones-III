package com.auranite.keepersofthestonesthree.ability;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WindStoneStateTest {
    @Test
    void windHitsRefreshOneThreeSecondWindow() {
        WindStoneState state = new WindStoneState(true, 0, 0);
        state.recordWindHit(100);
        assertTrue(state.isBuildupActive(159));
        assertFalse(state.isBuildupActive(160));
        state.recordWindHit(140);
        assertTrue(state.isBuildupActive(199));
        assertFalse(state.isBuildupActive(200));
        assertEquals(200, state.getBuildupUntilTick());
    }

    @Test
    void gustHasAnExactSevenSecondCooldown() {
        WindStoneState state = new WindStoneState(true, 0, 0);
        assertTrue(state.tryUseGust(100));
        assertFalse(state.tryUseGust(100));
        assertFalse(state.tryUseGust(239));
        assertTrue(state.tryUseGust(240));
        assertEquals(380, state.getNextGustTick());
    }

    @Test
    void switchingStonesClearsBuildupAndPreservesGustCooldown() {
        WindStoneState state = new WindStoneState(true, 0, 0);
        state.recordWindHit(100);
        state.tryUseGust(100);
        assertTrue(state.setStoneActive(false));
        assertFalse(state.isBuildupActive(101));
        state.recordWindHit(101);
        assertEquals(0, state.getBuildupUntilTick());
        assertFalse(state.tryUseGust(1000));
        state.setStoneActive(true);
        assertFalse(state.tryUseGust(239));
        assertTrue(state.tryUseGust(240));
        assertFalse(state.isBuildupActive(240));
    }

    @Test
    void restoringStateKeepsDeadlinesAndActivationDoesNotRefreshThem() {
        WindStoneState state = new WindStoneState(true, 160, 240);
        assertFalse(state.setStoneActive(true));
        assertEquals(160, state.getBuildupUntilTick());
        assertTrue(state.isBuildupActive(159));
        assertFalse(state.isBuildupActive(160));
        assertFalse(state.tryUseGust(239));
        assertTrue(state.tryUseGust(240));
        WindStoneState inactive = new WindStoneState(false, 500, 240);
        assertEquals(0, inactive.getBuildupUntilTick());
        assertFalse(inactive.isBuildupActive(100));
        assertEquals(240, inactive.getNextGustTick());
    }
}
