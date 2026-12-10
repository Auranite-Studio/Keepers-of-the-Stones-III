package com.auranite.keepersofthestonesthree.event;

import com.auranite.abloom.handler.ElementDamageHandler;
import com.auranite.abloom.init.AbloomModEffects;
import com.auranite.abloom.util.ElementType;
import com.auranite.keepersofthestonesthree.ability.FireStoneState;
import com.auranite.keepersofthestonesthree.effect.Kots3Effects;
import com.auranite.keepersofthestonesthree.item.FireSwordItem;
import com.auranite.keepersofthestonesthree.item.Kots3Items;
import com.auranite.keepersofthestonesthree.network.SyncFlamePointsPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class FireStoneAbilityHandler {
    private static final String TAG_STATE = "Kots3FireState";
    private static final int BURNER_DURATION = 200;
    private static final int HEAT_RADIUS = 10;
    private static final double STREAM_LENGTH = 8.0;
    private static final double STREAM_RADIUS = 0.65;
    private static final Map<UUID, FireStoneState> STATES = new HashMap<>();
    private static final Map<UUID, SyncFlamePointsPayload> LAST_SYNCED_POINTS = new HashMap<>();
    private static final Set<DamageKey> BURNING_BEFORE_DAMAGE = new HashSet<>();
    private static final ThreadLocal<FlameDamage> FLAME_DAMAGE = new ThreadLocal<>();

    private record DamageKey(LivingEntity target, DamageSource source) {}
    private record FlameDamage(LivingEntity target, ServerPlayer attacker, boolean wasBurning) {}

    private static FireStoneState getState(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), id -> {
            CompoundTag tag = player.getPersistentData().getCompound(TAG_STATE);
            return new FireStoneState(tag.getBoolean("StoneActive"), tag.getInt("FlamePoints"),
                    tag.getLong("NextBurningHitTick"));
        });
    }

    private static void saveState(ServerPlayer player, FireStoneState state) {
        if (!state.isStoneActive()) {
            player.getPersistentData().remove(TAG_STATE);
        } else {
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("StoneActive", true);
            tag.putInt("FlamePoints", state.getFlamePoints());
            tag.putLong("NextBurningHitTick", state.getNextBurningHitTick());
            player.getPersistentData().put(TAG_STATE, tag);
        }
        syncFlamePoints(player, state);
    }

    private static boolean hasActiveStone(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && FireStoneCuriosHandler.hasFireStoneEquipped(player);
    }

    private static FireStoneState updateActivation(ServerPlayer player) {
        FireStoneState state = getState(player);
        if (state.setStoneActive(hasActiveStone(player))) {
            saveState(player, state);
            if (!state.isStoneActive()) {
                player.removeEffect(Kots3Effects.BURNER);
            }
        } else {
            syncFlamePoints(player, state);
        }
        return state;
    }

    public static boolean tryUseFlameTongue(ServerPlayer player) {
        if (!player.getMainHandItem().is(Kots3Items.FIRE_SWORD.get())) {
            return false;
        }
        FireStoneState state = updateActivation(player);
        if (!state.isStoneActive()) {
            player.displayClientMessage(Component.translatable("message.kots.fire_stone_required"), true);
            return false;
        }
        if (state.isAbilityActive()) {
            return false;
        }
        if (!state.startFlameTongue(FireSwordItem.BASE_ATTACK_DAMAGE)) {
            player.displayClientMessage(Component.translatable("message.kots.flame_points_required", FireStoneState.FLAME_COST), true);
            return false;
        }
        saveState(player, state);
        player.removeEffect(Kots3Effects.BURNER);
        player.addEffect(new MobEffectInstance(Kots3Effects.BURNER, BURNER_DURATION,
                isNearHeat(player) ? 1 : 0, false, true, true));
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE,
                SoundSource.PLAYERS, 1.0F, 1.0F);
        return true;
    }

    public static boolean isApplyingFlameTongue(LivingEntity target, LivingEntity attacker) {
        FlameDamage damage = FLAME_DAMAGE.get();
        return damage != null && damage.target() == target && damage.attacker() == attacker;
    }

    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        FireStoneState state = updateActivation(player);
        if (!state.isStoneActive()) {
            return;
        }
        if (player.tickCount % 20 == 0) {
            updateBurnerLevel(player);
        }
        if (state.isAbilityActive()) {
            if (!player.getMainHandItem().is(Kots3Items.FIRE_SWORD.get())) {
                state.cancelAbility();
            } else {
                boolean damagePulse = state.tickAbility();
                if (damagePulse || player.tickCount % 2 == 0) {
                    emitFlameStream(player, state.getAbilityDamage(), damagePulse);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void beforeDamage(LivingDamageEvent.Pre event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            LivingEntity target = event.getEntity();
            FlameDamage flameDamage = FLAME_DAMAGE.get();
            boolean wasBurning = flameDamage != null && flameDamage.target() == target && flameDamage.attacker() == player
                    ? flameDamage.wasBurning()
                    : target.isOnFire() || target.hasEffect(AbloomModEffects.BURN);
            if (wasBurning && hasActiveStone(player)) {
                BURNING_BEFORE_DAMAGE.add(new DamageKey(target, event.getSource()));
            } else if (!BURNING_BEFORE_DAMAGE.isEmpty()) {
                BURNING_BEFORE_DAMAGE.remove(new DamageKey(target, event.getSource()));
            }
        }
    }

    @SubscribeEvent
    public void afterDamage(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        boolean wasBurning = BURNING_BEFORE_DAMAGE.remove(new DamageKey(event.getEntity(), event.getSource()));
        if (!wasBurning || event.getNewDamage() <= 0 || !canHit(player, event.getEntity())) {
            return;
        }
        FireStoneState state = updateActivation(player);
        if (state.recordBurningHit(player.server.overworld().getGameTime())) {
            saveState(player, state);
        }
    }

    /** Called for both threshold and shattered FIRE resonance, with Abloom's actual attacker. */
    public static void onFireResonance(LivingEntity attacker, LivingEntity target) {
        if (attacker instanceof ServerPlayer player && canHit(player, target)) {
            FireStoneState state = updateActivation(player);
            if (state.isStoneActive()) {
                state.recordFireResonance();
                saveState(player, state);
            }
        }
    }

    private static void emitFlameStream(ServerPlayer player, float damage, boolean damagePulse) {
        ServerLevel level = player.serverLevel();
        Vec3 origin = player.getEyePosition();
        Vec3 end = level.clip(new ClipContext(origin, origin.add(player.getLookAngle().scale(STREAM_LENGTH)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        Vec3 stream = end.subtract(origin);
        double length = stream.length();
        if (length < 0.001) {
            return;
        }
        Vec3 direction = stream.normalize();
        for (double distance = 0.4; distance < length; distance += 0.6) {
            Vec3 point = origin.add(direction.scale(distance));
            double spread = 0.05 + STREAM_RADIUS * distance / STREAM_LENGTH * 0.5;
            level.sendParticles(ParticleTypes.FLAME, point.x, point.y, point.z, 2, spread, spread, spread, 0.01);
        }
        if (!damagePulse) {
            return;
        }
        AABB area = new AABB(origin, end).inflate(STREAM_RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity.isAlive() && canHit(player, entity))) {
            AABB hitbox = target.getBoundingBox().inflate(STREAM_RADIUS);
            if ((hitbox.contains(origin) || hitbox.clip(origin, end).isPresent()) && player.hasLineOfSight(target)) {
                // The ability has no specified RP gain and must not advance the sword's attack stages.
                FlameDamage previous = FLAME_DAMAGE.get();
                FLAME_DAMAGE.set(new FlameDamage(target, player, target.isOnFire() || target.hasEffect(AbloomModEffects.BURN)));
                try {
                    ElementDamageHandler.dealElementDamage(target, ElementType.FIRE, damage, 0.0F, player, false);
                } finally {
                    if (previous != null) {
                        FLAME_DAMAGE.set(previous);
                    } else {
                        FLAME_DAMAGE.remove();
                    }
                }
            }
        }
    }

    private static boolean canHit(ServerPlayer player, LivingEntity target) {
        return target != player && !target.isSpectator()
                && !player.isAlliedTo(target) && !target.isAlliedTo(player)
                && !player.isPassengerOfSameVehicle(target)
                && (!(target instanceof ServerPlayer otherPlayer) || player.canHarmPlayer(otherPlayer))
                && (!(target instanceof TamableAnimal pet) || !pet.isOwnedBy(player));
    }

    private static void updateBurnerLevel(ServerPlayer player) {
        MobEffectInstance effect = player.getEffect(Kots3Effects.BURNER);
        if (effect == null) {
            return;
        }
        int amplifier = isNearHeat(player) ? 1 : 0;
        if (effect.getAmplifier() != amplifier) {
            int duration = effect.getDuration();
            player.removeEffect(Kots3Effects.BURNER);
            player.addEffect(new MobEffectInstance(Kots3Effects.BURNER, duration, amplifier, false, true, true));
        }
    }

    private static boolean isNearHeat(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (level.dimension().equals(Level.NETHER)) {
            return true;
        }
        BlockPos center = player.blockPosition();
        Vec3 position = player.position();
        int minX = center.getX() - HEAT_RADIUS;
        int maxX = center.getX() + HEAT_RADIUS;
        int minY = Math.max(center.getY() - HEAT_RADIUS, level.getMinBuildHeight());
        int maxY = Math.min(center.getY() + HEAT_RADIUS, level.getMaxBuildHeight() - 1);
        int minZ = center.getZ() - HEAT_RADIUS;
        int maxZ = center.getZ() + HEAT_RADIUS;
        for (int chunkX = minX >> 4; chunkX <= (maxX >> 4); chunkX++) {
            for (int chunkZ = minZ >> 4; chunkZ <= (maxZ >> 4); chunkZ++) {
                // Inspect loaded chunks only, and reject sections without heat using their block palette.
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (int sectionY = minY >> 4; sectionY <= (maxY >> 4); sectionY++) {
                    LevelChunkSection section = chunk.getSection(sectionY - level.getMinSection());
                    if (section.hasOnlyAir() || !section.maybeHas(FireStoneAbilityHandler::isHeatSource)) {
                        continue;
                    }
                    for (BlockPos pos : BlockPos.betweenClosed(
                            Math.max(minX, chunkX << 4), Math.max(minY, sectionY << 4), Math.max(minZ, chunkZ << 4),
                            Math.min(maxX, (chunkX << 4) + 15), Math.min(maxY, (sectionY << 4) + 15), Math.min(maxZ, (chunkZ << 4) + 15))) {
                        if (pos.distToCenterSqr(position) <= HEAT_RADIUS * HEAT_RADIUS
                                && isHeatSource(section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15))) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private static boolean isHeatSource(BlockState block) {
        return block.is(BlockTags.FIRE) || block.getFluidState().is(FluidTags.LAVA)
                || (block.is(BlockTags.CAMPFIRES) && block.hasProperty(BlockStateProperties.LIT)
                && block.getValue(BlockStateProperties.LIT));
    }

    private static void syncFlamePoints(ServerPlayer player, FireStoneState state) {
        SyncFlamePointsPayload lastSynced = LAST_SYNCED_POINTS.get(player.getUUID());
        if (lastSynced != null && lastSynced.stoneActive() == state.isStoneActive()
                && lastSynced.flamePoints() == state.getFlamePoints()) {
            return;
        }
        SyncFlamePointsPayload payload = new SyncFlamePointsPayload(state.isStoneActive(), state.getFlamePoints());
        PacketDistributor.sendToPlayer(player, payload);
        LAST_SYNCED_POINTS.put(player.getUUID(), payload);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            FireStoneState state = getState(player);
            state.setStoneActive(false);
            saveState(player, state);
            STATES.remove(player.getUUID());
            LAST_SYNCED_POINTS.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
        LAST_SYNCED_POINTS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        STATES.remove(event.getEntity().getUUID());
        LAST_SYNCED_POINTS.remove(event.getEntity().getUUID());
        if (!event.isWasDeath() && event.getOriginal().getPersistentData().contains(TAG_STATE)) {
            event.getEntity().getPersistentData().put(TAG_STATE,
                    event.getOriginal().getPersistentData().getCompound(TAG_STATE).copy());
        } else {
            event.getEntity().getPersistentData().remove(TAG_STATE);
        }
    }

    @SubscribeEvent
    public void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            getState(player).cancelAbility();
            LAST_SYNCED_POINTS.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        BURNING_BEFORE_DAMAGE.clear();
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
        LAST_SYNCED_POINTS.clear();
        BURNING_BEFORE_DAMAGE.clear();
    }
}
