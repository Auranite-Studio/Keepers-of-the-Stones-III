package com.auranite.keepersofthestonesthree.ability;

/** Server-owned combat state. Only the stone activation, points and gain cooldown are saved. */
public final class FireStoneState {
    public static final int FLAME_COST = 3;
    public static final int BURNING_HIT_COOLDOWN = 60;
    public static final int ABILITY_DURATION = 60;
    public static final int DAMAGE_INTERVAL = 20;
    public static final float DAMAGE_MULTIPLIER = 1.8F;

    private boolean stoneActive;
    private int flamePoints;
    private long nextBurningHitTick;
    private int abilityTicksRemaining;
    private float abilityDamage;

    public FireStoneState(boolean stoneActive, int flamePoints, long nextBurningHitTick) {
        this.stoneActive = stoneActive;
        this.flamePoints = stoneActive ? Math.max(0, flamePoints) : 0;
        this.nextBurningHitTick = stoneActive ? Math.max(0, nextBurningHitTick) : 0;
    }

    public boolean setStoneActive(boolean active) {
        if (stoneActive == active) {
            return false;
        }
        stoneActive = active;
        flamePoints = active ? FLAME_COST : 0;
        nextBurningHitTick = 0;
        cancelAbility();
        return true;
    }

    public boolean recordBurningHit(long gameTime) {
        if (!stoneActive || gameTime < nextBurningHitTick) {
            return false;
        }
        addFlamePoints(1);
        nextBurningHitTick = gameTime + BURNING_HIT_COOLDOWN;
        return true;
    }

    public void recordFireResonance() {
        if (stoneActive) {
            addFlamePoints(2);
        }
    }

    private void addFlamePoints(int amount) {
        // No maximum balance is specified; protect the saved integer against overflow.
        flamePoints = (int) Math.min(Integer.MAX_VALUE, (long) flamePoints + amount);
    }

    public boolean startFlameTongue(float baseWeaponDamage) {
        if (!stoneActive || isAbilityActive() || flamePoints < FLAME_COST
                || !Float.isFinite(baseWeaponDamage) || baseWeaponDamage <= 0
                || !Float.isFinite(baseWeaponDamage * DAMAGE_MULTIPLIER)) {
            return false;
        }
        flamePoints -= FLAME_COST;
        abilityTicksRemaining = ABILITY_DURATION;
        abilityDamage = baseWeaponDamage * DAMAGE_MULTIPLIER;
        return true;
    }

    /** Includes the pulse at tick 60, before the completed cast is discarded. */
    public boolean tickAbility() {
        if (!isAbilityActive()) {
            return false;
        }
        abilityTicksRemaining--;
        return abilityTicksRemaining % DAMAGE_INTERVAL == 0;
    }

    public void cancelAbility() {
        abilityTicksRemaining = 0;
        abilityDamage = 0;
    }

    public boolean isStoneActive() {
        return stoneActive;
    }

    public int getFlamePoints() {
        return flamePoints;
    }

    public long getNextBurningHitTick() {
        return nextBurningHitTick;
    }

    public boolean isAbilityActive() {
        return abilityTicksRemaining > 0;
    }

    public float getAbilityDamage() {
        return abilityDamage;
    }
}
