package com.auranite.keepersofthestonesthree.ability;

/** Server-owned healing charges; gaining a charge never heals by itself. */
public final class WaterStoneState {
    public static final int MAX_PURE_WATER_POINTS = 5;
    public static final float HEALING_FRACTION = 0.10F;

    private boolean stoneActive;
    private int pureWaterPoints;

    public WaterStoneState(boolean stoneActive, int pureWaterPoints) {
        this.stoneActive = stoneActive;
        this.pureWaterPoints = stoneActive ? Math.clamp(pureWaterPoints, 0, MAX_PURE_WATER_POINTS) : 0;
    }

    public boolean setStoneActive(boolean active) {
        if (stoneActive == active) return false;
        stoneActive = active;
        pureWaterPoints = active ? 1 : 0;
        return true;
    }

    public boolean grantPureWater() {
        if (!stoneActive || pureWaterPoints >= MAX_PURE_WATER_POINTS) return false;
        pureWaterPoints++;
        return true;
    }

    public boolean spendPureWater() {
        if (!stoneActive || pureWaterPoints == 0) return false;
        pureWaterPoints--;
        return true;
    }

    public boolean isStoneActive() {
        return stoneActive;
    }

    public int getPureWaterPoints() {
        return pureWaterPoints;
    }
}
