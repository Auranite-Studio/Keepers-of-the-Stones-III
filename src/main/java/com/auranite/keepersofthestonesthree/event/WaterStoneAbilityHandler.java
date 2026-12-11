package com.auranite.keepersofthestonesthree.event;

import com.auranite.abloom.init.AbloomModAttributes;
import com.auranite.keepersofthestonesthree.ability.WaterStoneState;
import com.auranite.keepersofthestonesthree.item.Kots3Items;
import com.auranite.keepersofthestonesthree.network.SyncPureWaterPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class WaterStoneAbilityHandler {
    private static final String TAG_STATE = "Kots3WaterState";
    private static final ResourceLocation WATER_DAMAGE_ID = ResourceLocation.parse("kots:water_stone_damage");
    private static final ResourceLocation BUILDUP_ID = ResourceLocation.parse("kots:water_stone_buildup");
    private static final int WATER_RADIUS = 8;
    private static final Map<UUID, WaterStoneState> STATES = new HashMap<>();
    private static final Map<UUID, SyncPureWaterPayload> LAST_SYNCED = new HashMap<>();
    private static final Map<UUID, WaterSearch> WATER_SEARCHES = new HashMap<>();
    private static final Set<UUID> HEALING_PLAYERS = new HashSet<>();

    private record WaterSearch(ResourceKey<Level> dimension, BlockPos position, long expiresAt, boolean nearby) {}

    private static WaterStoneState getState(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), id -> {
            CompoundTag tag = player.getPersistentData().getCompound(TAG_STATE);
            return new WaterStoneState(tag.getBoolean("StoneActive"), tag.getInt("PureWaterPoints"));
        });
    }

    private static void saveState(ServerPlayer player, WaterStoneState state) {
        if (state.isStoneActive()) {
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("StoneActive", true);
            tag.putInt("PureWaterPoints", state.getPureWaterPoints());
            player.getPersistentData().put(TAG_STATE, tag);
        } else {
            player.getPersistentData().remove(TAG_STATE);
        }
        syncPureWater(player, state);
    }

    private static boolean hasActiveStone(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator()
                && ElementalStoneCuriosHandler.hasWaterStoneEquipped(player);
    }

    private static WaterStoneState updateActivation(ServerPlayer player, boolean refreshEnvironment) {
        WaterStoneState state = getState(player);
        if (state.setStoneActive(hasActiveStone(player))) saveState(player, state);
        else syncPureWater(player, state);
        updateModifiers(player, state.isStoneActive(), refreshEnvironment);
        return state;
    }

    private static void updateModifiers(ServerPlayer player, boolean active, boolean refreshEnvironment) {
        boolean nearWater = active && isNearWater(player, refreshEnvironment);
        setModifier(player, AbloomModAttributes.WATER_DMG_BONUS, WATER_DAMAGE_ID, 0.30, nearWater);
        setModifier(player, AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP, BUILDUP_ID, 0.25, nearWater);
        if (!active) WATER_SEARCHES.remove(player.getUUID());
    }

    private static void setModifier(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id,
                                    double amount, boolean enabled) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        if (enabled) {
            if (!instance.hasModifier(id)) {
                instance.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
            }
        } else {
            instance.removeModifier(id);
        }
    }

    private static boolean isNearWater(ServerPlayer player, boolean refresh) {
        if (player.isInWater()) return true;
        long now = player.server.overworld().getGameTime();
        BlockPos position = player.blockPosition();
        WaterSearch cached = WATER_SEARCHES.get(player.getUUID());
        if (!refresh && cached != null && cached.dimension().equals(player.level().dimension())
                && cached.position().equals(position) && now < cached.expiresAt()) return cached.nearby();
        boolean nearby = findNearbyWater(player);
        WATER_SEARCHES.put(player.getUUID(), new WaterSearch(player.level().dimension(), position.immutable(), now + 20, nearby));
        return nearby;
    }

    private static boolean findNearbyWater(ServerPlayer player) {
        var level = player.serverLevel();
        BlockPos center = player.blockPosition();
        int minX = center.getX() - WATER_RADIUS;
        int maxX = center.getX() + WATER_RADIUS;
        int minY = Math.max(center.getY() - WATER_RADIUS, level.getMinBuildHeight());
        int maxY = Math.min(center.getY() + WATER_RADIUS, level.getMaxBuildHeight() - 1);
        int minZ = center.getZ() - WATER_RADIUS;
        int maxZ = center.getZ() + WATER_RADIUS;
        for (int chunkX = minX >> 4; chunkX <= (maxX >> 4); chunkX++) {
            for (int chunkZ = minZ >> 4; chunkZ <= (maxZ >> 4); chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) continue;
                for (int sectionY = minY >> 4; sectionY <= (maxY >> 4); sectionY++) {
                    LevelChunkSection section = chunk.getSection(sectionY - level.getMinSection());
                    if (section.hasOnlyAir() || !section.maybeHas(block -> block.getFluidState().is(FluidTags.WATER))) continue;
                    for (BlockPos position : BlockPos.betweenClosed(
                            Math.max(minX, chunkX << 4), Math.max(minY, sectionY << 4), Math.max(minZ, chunkZ << 4),
                            Math.min(maxX, (chunkX << 4) + 15), Math.min(maxY, (sectionY << 4) + 15), Math.min(maxZ, (chunkZ << 4) + 15))) {
                        if (position.distToCenterSqr(player.position()) <= WATER_RADIUS * WATER_RADIUS
                                && section.getBlockState(position.getX() & 15, position.getY() & 15, position.getZ() & 15)
                                        .getFluidState().is(FluidTags.WATER)) return true;
                    }
                }
            }
        }
        return false;
    }

    public static void onWaterResonance(LivingEntity attacker, LivingEntity target) {
        if (attacker instanceof ServerPlayer player && canHit(player, target)) {
            WaterStoneState state = updateActivation(player, false);
            if (state.grantPureWater()) saveState(player, state);
        }
    }

    public static boolean tryUseHealing(ServerPlayer player) {
        if (!player.getMainHandItem().is(Kots3Items.WATER_KATANA.get())
                || HEALING_PLAYERS.contains(player.getUUID())) return false;
        WaterStoneState state = updateActivation(player, false);
        float health = player.getHealth();
        float healing = player.getMaxHealth() * WaterStoneState.HEALING_FRACTION;
        if (health >= player.getMaxHealth() || !Float.isFinite(healing) || healing <= 0
                || !state.spendPureWater()) return false;
        boolean healed = false;
        HEALING_PLAYERS.add(player.getUUID());
        try {
            player.heal(healing);
            healed = player.getHealth() > health;
        } finally {
            if (!healed) state.grantPureWater();
            saveState(player, state);
            HEALING_PLAYERS.remove(player.getUUID());
        }
        if (!healed) return false;
        player.serverLevel().sendParticles(ParticleTypes.FALLING_WATER, player.getX(), player.getY() + 1,
                player.getZ(), 12, 0.35, 0.5, 0.35, 0.02);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY,
                SoundSource.PLAYERS, 0.8F, 1.2F);
        return true;
    }

    private static boolean canHit(ServerPlayer player, LivingEntity target) {
        return target != player && !target.isSpectator()
                && !player.isAlliedTo(target) && !target.isAlliedTo(player)
                && !player.isPassengerOfSameVehicle(target)
                && (!(target instanceof ServerPlayer other) || player.canHarmPlayer(other))
                && (!(target instanceof TamableAnimal pet) || !player.getUUID().equals(pet.getOwnerUUID()));
    }

    private static void syncPureWater(ServerPlayer player, WaterStoneState state) {
        SyncPureWaterPayload previous = LAST_SYNCED.get(player.getUUID());
        if (previous != null && previous.stoneActive() == state.isStoneActive()
                && previous.pureWaterPoints() == state.getPureWaterPoints()) return;
        SyncPureWaterPayload payload = new SyncPureWaterPayload(state.isStoneActive(), state.getPureWaterPoints());
        PacketDistributor.sendToPlayer(player, payload);
        LAST_SYNCED.put(player.getUUID(), payload);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void beforeDamage(LivingDamageEvent.Pre event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player) updateActivation(player, true);
    }

    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) updateActivation(player, false);
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_SYNCED.remove(player.getUUID());
            updateActivation(player, true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            WaterStoneState state = getState(player);
            state.setStoneActive(false);
            saveState(player, state);
            updateModifiers(player, false, false);
            STATES.remove(player.getUUID());
            LAST_SYNCED.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            updateModifiers(player, false, false);
            STATES.remove(player.getUUID());
            LAST_SYNCED.remove(player.getUUID());
            HEALING_PLAYERS.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        UUID id = event.getEntity().getUUID();
        STATES.remove(id);
        LAST_SYNCED.remove(id);
        WATER_SEARCHES.remove(id);
        HEALING_PLAYERS.remove(id);
        if (!event.isWasDeath() && event.getOriginal().getPersistentData().contains(TAG_STATE)) {
            event.getEntity().getPersistentData().put(TAG_STATE,
                    event.getOriginal().getPersistentData().getCompound(TAG_STATE).copy());
        } else {
            event.getEntity().getPersistentData().remove(TAG_STATE);
        }
    }

    @SubscribeEvent
    public void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) updateActivation(player, true);
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
        LAST_SYNCED.clear();
        WATER_SEARCHES.clear();
        HEALING_PLAYERS.clear();
    }
}
