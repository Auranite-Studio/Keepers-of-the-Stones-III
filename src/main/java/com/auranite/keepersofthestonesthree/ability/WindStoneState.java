package com.auranite.keepersofthestonesthree.ability;

/** Absolute server ticks keep cooldowns consistent across dimensions, relogs and stone swaps. */
public final class WindStoneState {
    public static final int BUILDUP_DURATION = 60;
    public static final int GUST_COOLDOWN = 140;
    public static final float DAMAGE_MULTIPLIER = 2.4F;

    private boolean stoneActive;
    private long buildupUntilTick;
    private long nextGustTick;

    public WindStoneState(boolean stoneActive, long buildupUntilTick, long nextGustTick) {
        this.stoneActive = stoneActive;
        this.buildupUntilTick = stoneActive ? Math.max(0, buildupUntilTick) : 0;
        this.nextGustTick = Math.max(0, nextGustTick);
    }

    public boolean setStoneActive(boolean active) {
        if (stoneActive == active) return false;
        stoneActive = active;
        buildupUntilTick = 0;
        return true;
    }

    public void recordWindHit(long gameTime) {
        if (stoneActive) buildupUntilTick = gameTime + BUILDUP_DURATION;
    }

    public boolean tryUseGust(long gameTime) {
        if (!stoneActive || gameTime < nextGustTick) return false;
        nextGustTick = gameTime + GUST_COOLDOWN;
        return true;
    }

    public boolean isStoneActive() {
        return stoneActive;
    }

    public boolean isBuildupActive(long gameTime) {
        return stoneActive && gameTime < buildupUntilTick;
    }

    public long getBuildupUntilTick() {
        return buildupUntilTick;
    }

    public long getNextGustTick() {
        return nextGustTick;
    }
}
