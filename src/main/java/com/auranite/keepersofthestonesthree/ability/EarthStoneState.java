package com.auranite.keepersofthestonesthree.ability;

/** Server-owned charges and a separately paid enhancement for the next fourth hammer hit. */
public final class EarthStoneState {
    public static final int CRUSHING_COOLDOWN = 240;
    public static final float EARTHQUAKE_MULTIPLIER = 5.0F;
    public static final double EARTHQUAKE_RADIUS = 8.0;

    private boolean stoneActive;
    private int crushingStacks;
    private long nextCrushingTick;
    private boolean earthquakeArmed;

    public EarthStoneState(boolean stoneActive, int crushingStacks, long nextCrushingTick, boolean earthquakeArmed) {
        this.stoneActive = stoneActive;
        this.crushingStacks = stoneActive ? Math.max(0, crushingStacks) : 0;
        this.nextCrushingTick = Math.max(0, nextCrushingTick);
        this.earthquakeArmed = stoneActive && earthquakeArmed;
    }

    public boolean setStoneActive(boolean active) {
        if (stoneActive == active) return false;
        stoneActive = active;
        crushingStacks = 0;
        earthquakeArmed = false;
        return true;
    }

    public boolean grantCrushing(long gameTime) {
        if (!stoneActive || gameTime < nextCrushingTick || crushingStacks == Integer.MAX_VALUE) return false;
        crushingStacks++;
        nextCrushingTick = gameTime + CRUSHING_COOLDOWN;
        return true;
    }

    public boolean armEarthquake() {
        if (!stoneActive || earthquakeArmed || crushingStacks == 0) return false;
        crushingStacks--;
        earthquakeArmed = true;
        return true;
    }

    public boolean triggerEarthquake() {
        if (!stoneActive || !earthquakeArmed) return false;
        earthquakeArmed = false;
        return true;
    }

    public boolean cancelEarthquake() {
        if (!stoneActive || !earthquakeArmed) return false;
        earthquakeArmed = false;
        if (crushingStacks < Integer.MAX_VALUE) crushingStacks++;
        return true;
    }

    public boolean isStoneActive() {
        return stoneActive;
    }

    public int getCrushingStacks() {
        return crushingStacks;
    }

    public long getNextCrushingTick() {
        return nextCrushingTick;
    }

    public boolean isEarthquakeArmed() {
        return earthquakeArmed;
    }
}
