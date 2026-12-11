package com.auranite.keepersofthestonesthree.ability;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FireStoneStateTest {
    private FireStoneState activateStone() {
        FireStoneState state = new FireStoneState(false, 0, 0);
        state.setStoneActive(true);
        return state;
    }

    @Test
    void activationGrantsThreePointsOnlyOnce() {
        FireStoneState state = activateStone();
        assertEquals(3, state.getFlamePoints());
        assertTrue(state.startFlameTongue(8));
        for (int tick = 0; tick < 100; tick++) {
            assertFalse(state.setStoneActive(true));
        }
        assertEquals(0, state.getFlamePoints());
    }

    @Test
    void burningHitsShareOneCooldownAcrossAllTargets() {
        FireStoneState state = activateStone();
        assertTrue(state.recordBurningHit(100));
        assertFalse(state.recordBurningHit(100));
        assertFalse(state.recordBurningHit(159));
        assertTrue(state.recordBurningHit(160));
        assertEquals(5, state.getFlamePoints());
    }

    @Test
    void resonanceGrantsTwoPointsIndependentlyOfBurningHitCooldown() {
        FireStoneState state = activateStone();
        state.recordBurningHit(100);
        state.recordFireResonance();
        state.recordFireResonance();
        assertEquals(8, state.getFlamePoints());
        assertFalse(state.recordBurningHit(101));
    }

    @Test
    void abilityDeliversExactlyThreePulsesIncludingTheLastTick() {
        FireStoneState state = activateStone();
        assertTrue(state.startFlameTongue(9));
        List<Integer> pulses = new ArrayList<>();
        float totalDamage = 0;
        for (int tick = 1; tick <= 80; tick++) {
            if (state.tickAbility()) {
                pulses.add(tick);
                assertEquals(16.2F, state.getAbilityDamage(), 0.0001F);
                totalDamage += state.getAbilityDamage();
            }
        }
        assertEquals(List.of(20, 40, 60), pulses);
        assertEquals(48.6F, totalDamage, 0.0001F);
        assertFalse(state.isAbilityActive());
        assertEquals(0, state.getFlamePoints());
    }

    @Test
    void activeCastCannotConsumeAnotherChargeOrRestartItsTimer() {
        FireStoneState state = activateStone();
        state.recordFireResonance();
        state.recordFireResonance();
        assertTrue(state.startFlameTongue(9));
        for (int tick = 0; tick < 10; tick++) {
            state.tickAbility();
        }
        assertFalse(state.startFlameTongue(16));
        assertEquals(4, state.getFlamePoints());
        assertEquals(16.2F, state.getAbilityDamage(), 0.0001F);
        int pulses = 0;
        for (int tick = 0; tick < 50; tick++) {
            if (state.tickAbility()) pulses++;
        }
        assertEquals(3, pulses);
        assertFalse(state.isAbilityActive());
        assertTrue(state.startFlameTongue(8));
        assertEquals(1, state.getFlamePoints());
    }

    @Test
    void unequippingCancelsCastAndDisablesAllPointGains() {
        FireStoneState state = activateStone();
        state.startFlameTongue(8);
        state.setStoneActive(false);
        state.recordFireResonance();
        assertFalse(state.recordBurningHit(200));
        assertFalse(state.startFlameTongue(8));
        assertFalse(state.tickAbility());
        assertEquals(0, state.getFlamePoints());
        state.setStoneActive(true);
        assertEquals(3, state.getFlamePoints());
        assertTrue(state.recordBurningHit(201));
    }

    @Test
    void restoringStatePreservesBalanceAndCooldownWithoutResumingCast() {
        FireStoneState original = activateStone();
        original.recordBurningHit(100);
        original.startFlameTongue(8);
        FireStoneState restored = new FireStoneState(original.isStoneActive(), original.getFlamePoints(),
                original.getNextBurningHitTick());
        assertFalse(restored.setStoneActive(true));
        assertEquals(1, restored.getFlamePoints());
        assertFalse(restored.recordBurningHit(159));
        assertTrue(restored.recordBurningHit(160));
        assertFalse(restored.isAbilityActive());
    }

    @Test
    void invalidDamageCannotSpendPointsAndLargeBalancesCannotOverflow() {
        FireStoneState state = activateStone();
        for (float damage : new float[]{0, -1, Float.NaN, Float.POSITIVE_INFINITY, Float.MAX_VALUE}) {
            assertFalse(state.startFlameTongue(damage));
        }
        assertEquals(3, state.getFlamePoints());
        FireStoneState rich = new FireStoneState(true, Integer.MAX_VALUE - 1, 0);
        rich.recordFireResonance();
        rich.recordBurningHit(1);
        assertEquals(Integer.MAX_VALUE, rich.getFlamePoints());
    }
}
