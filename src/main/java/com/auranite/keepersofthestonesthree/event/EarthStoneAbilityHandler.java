package com.auranite.keepersofthestonesthree.event;

import com.auranite.abloom.handler.ElementDamageHandler;
import com.auranite.abloom.init.AbloomModAttributes;
import com.auranite.abloom.registries.ElementalWeaponRegistry;
import com.auranite.abloom.util.ElementType;
import com.auranite.keepersofthestonesthree.ability.EarthStoneState;
import com.auranite.keepersofthestonesthree.item.EarthHammerItem;
import com.auranite.keepersofthestonesthree.item.Kots3Items;
import com.auranite.keepersofthestonesthree.network.SyncCrushingPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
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
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

public class EarthStoneAbilityHandler {
    private static final String TAG_STATE = "Kots3EarthState";
    private static final ResourceLocation CRIT_DAMAGE_ID = ResourceLocation.parse("kots:earth_stone_critical_damage");
    private static final ResourceLocation EARTH_DAMAGE_ID = ResourceLocation.parse("kots:earth_stone_earth_damage");
    private static final ResourceLocation PHYSICAL_DAMAGE_ID = ResourceLocation.parse("kots:earth_stone_physical_damage");
    private static final ResourceLocation CRIT_CHANCE_ID = ResourceLocation.parse("kots:earth_stone_critical_chance");
    private static final ResourceLocation HAMMER_ID = ResourceLocation.parse("kots:earth_hammer");
    private static final Map<UUID, EarthStoneState> STATES = new HashMap<>();
    private static final Map<UUID, SyncCrushingPayload> LAST_SYNCED = new HashMap<>();
    private static final Map<DamageKey, Attack> PENDING_HITS = new HashMap<>();
    private static final ThreadLocal<Attack> CURRENT_ATTACK = new ThreadLocal<>();
    private static final ThreadLocal<QuakeDamage> QUAKE_DAMAGE = new ThreadLocal<>();

    private record DamageKey(LivingEntity target, DamageSource source) {}
    private record QuakeDamage(LivingEntity target, ServerPlayer attacker) {}

    private static final class Attack {
        final LivingEntity target;
        final ServerPlayer attacker;
        final boolean hammerAttack;
        boolean fourthStage;
        boolean critical;

        Attack(LivingEntity target, ServerPlayer attacker, boolean hammerAttack) {
            this.target = target;
            this.attacker = attacker;
            this.hammerAttack = hammerAttack;
        }
    }

    private static long gameTime(ServerPlayer player) {
        return player.server.overworld().getGameTime();
    }

    private static EarthStoneState getState(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), id -> {
            CompoundTag tag = player.getPersistentData().getCompound(TAG_STATE);
            return new EarthStoneState(tag.getBoolean("StoneActive"), tag.getInt("CrushingStacks"),
                    tag.getLong("NextCrushingTick"), tag.getBoolean("EarthquakeArmed"));
        });
    }

    private static void saveState(ServerPlayer player, EarthStoneState state) {
        if (!state.isStoneActive() && gameTime(player) >= state.getNextCrushingTick()) {
            player.getPersistentData().remove(TAG_STATE);
        } else {
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("StoneActive", state.isStoneActive());
            tag.putInt("CrushingStacks", state.getCrushingStacks());
            tag.putLong("NextCrushingTick", state.getNextCrushingTick());
            tag.putBoolean("EarthquakeArmed", state.isEarthquakeArmed());
            player.getPersistentData().put(TAG_STATE, tag);
        }
        syncCrushing(player, state);
    }

    private static boolean hasActiveStone(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator()
                && ElementalStoneCuriosHandler.hasEarthStoneEquipped(player);
    }

    private static EarthStoneState updateActivation(ServerPlayer player) {
        EarthStoneState state = getState(player);
        if (state.setStoneActive(hasActiveStone(player))) saveState(player, state);
        else syncCrushing(player, state);
        updateModifiers(player, state.isStoneActive());
        if (!state.isStoneActive() && gameTime(player) >= state.getNextCrushingTick()) {
            player.getPersistentData().remove(TAG_STATE);
        }
        return state;
    }

    private static void updateModifiers(ServerPlayer player, boolean active) {
        boolean environment = active && isUndergroundOrInMountains(player);
        setModifier(player, AbloomModAttributes.CRIT_DMG, CRIT_DAMAGE_ID, 0.30, active);
        setModifier(player, AbloomModAttributes.EARTH_DMG_BONUS, EARTH_DAMAGE_ID, 0.20, environment);
        setModifier(player, AbloomModAttributes.PHYSICAL_DMG_BONUS, PHYSICAL_DAMAGE_ID, 0.10, environment);
        setModifier(player, AbloomModAttributes.CRIT_CHANCE, CRIT_CHANCE_ID, 0.07, environment);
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

    private static boolean isUndergroundOrInMountains(ServerPlayer player) {
        BlockPos eyes = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
        return player.level().getBiome(player.blockPosition()).is(BiomeTags.IS_MOUNTAIN)
                || player.level().dimensionType().hasCeiling()
                || player.level().getHeight(Heightmap.Types.MOTION_BLOCKING, eyes.getX(), eyes.getZ()) > eyes.getY();
    }

    /** Wraps Abloom's actual event processing; the snapshot survives until confirmed damage. */
    public static float trackWeaponDamage(LivingEntity target, DamageSource source, Supplier<Float> action) {
        if (!(source.getEntity() instanceof ServerPlayer player) || QUAKE_DAMAGE.get() != null
                || !hasActiveStone(player) || !canHit(player, target)) return action.get();
        updateActivation(player);
        Attack previous = CURRENT_ATTACK.get();
        Attack attack = new Attack(target, player, source.is(DamageTypes.PLAYER_ATTACK)
                && source.getDirectEntity() == player && player.getMainHandItem().is(Kots3Items.EARTH_HAMMER.get()));
        CURRENT_ATTACK.set(attack);
        try {
            float result = action.get();
            if (attack.fourthStage || attack.critical) PENDING_HITS.put(new DamageKey(target, source), attack);
            return result;
        } finally {
            restoreAttack(previous);
        }
    }

    /** Direct elemental damage hurts inside the wrapper, so Post consumes this live context. */
    public static void trackDirectDamage(Entity target, Entity attacker, Runnable action) {
        if (!(target instanceof LivingEntity livingTarget) || !(attacker instanceof ServerPlayer player)
                || QUAKE_DAMAGE.get() != null || !hasActiveStone(player) || !canHit(player, livingTarget)) {
            action.run();
            return;
        }
        updateActivation(player);
        Attack previous = CURRENT_ATTACK.get();
        CURRENT_ATTACK.set(new Attack(livingTarget, player, false));
        try {
            action.run();
        } finally {
            restoreAttack(previous);
        }
    }

    private static void restoreAttack(Attack previous) {
        if (previous == null) CURRENT_ATTACK.remove();
        else CURRENT_ATTACK.set(previous);
    }

    public static void recordStage(ElementalWeaponRegistry.StageData stage) {
        Attack attack = CURRENT_ATTACK.get();
        if (attack == null || !attack.hammerAttack) return;
        var stages = ElementalWeaponRegistry.getStages(HAMMER_ID);
        attack.fourthStage = stages.size() >= 4 && stage == stages.get(3);
    }

    public static void recordCritical(LivingEntity attacker, boolean critical) {
        Attack attack = CURRENT_ATTACK.get();
        if (critical && QUAKE_DAMAGE.get() == null && attack != null && attack.attacker == attacker) {
            attack.critical = true;
        }
    }

    /** Called only when Abloom successfully adds its STUN resonance effect. */
    public static void onStunApplied(LivingEntity attacker, LivingEntity target) {
        if (QUAKE_DAMAGE.get() == null && attacker instanceof ServerPlayer player && canHit(player, target)) {
            EarthStoneState state = updateActivation(player);
            if (state.grantCrushing(gameTime(player))) saveState(player, state);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void beforeDamage(LivingDamageEvent.Pre event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player) updateActivation(player);
    }

    @SubscribeEvent
    public void afterDamage(LivingDamageEvent.Post event) {
        Attack attack = PENDING_HITS.remove(new DamageKey(event.getEntity(), event.getSource()));
        if (QUAKE_DAMAGE.get() != null || event.getNewDamage() <= 0
                || !(event.getSource().getEntity() instanceof ServerPlayer player)
                || !canHit(player, event.getEntity())) return;
        if (attack == null) {
            Attack current = CURRENT_ATTACK.get();
            if (current != null && current.target == event.getEntity() && current.attacker == player) attack = current;
        }
        if (attack == null) return;
        EarthStoneState state = updateActivation(player);
        if (attack.critical && state.grantCrushing(gameTime(player))) saveState(player, state);
        if (attack.fourthStage && state.triggerEarthquake()) {
            saveState(player, state);
            emitEarthquake(player);
        }
    }

    public static boolean tryToggleEarthquake(ServerPlayer player) {
        if (!player.getMainHandItem().is(Kots3Items.EARTH_HAMMER.get())) return false;
        EarthStoneState state = updateActivation(player);
        boolean changed = state.isEarthquakeArmed() ? state.cancelEarthquake() : state.armEarthquake();
        if (!changed) return false;
        saveState(player, state);
        return true;
    }

    public static boolean isApplyingEarthquake(LivingEntity target, LivingEntity attacker) {
        QuakeDamage damage = QUAKE_DAMAGE.get();
        return damage != null && damage.target() == target && damage.attacker() == attacker;
    }

    public static boolean isApplyingEarthquake(LivingEntity target) {
        QuakeDamage damage = QUAKE_DAMAGE.get();
        return damage != null && damage.target() == target;
    }

    private static void emitEarthquake(ServerPlayer player) {
        var level = player.serverLevel();
        Vec3 center = player.position();
        double radius = EarthStoneState.EARTHQUAKE_RADIUS;
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.0F, 0.7F);
        BlockParticleOption particles = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());
        for (int point = 0; point < 48; point++) {
            double angle = point * Math.PI * 2 / 48;
            level.sendParticles(particles, center.x + Math.cos(angle) * radius, center.y + 0.2,
                    center.z + Math.sin(angle) * radius, 3, 0.2, 0.1, 0.2, 0.1);
        }
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
                entity -> entity.isAlive() && canHit(player, entity) && entity.distanceToSqr(center) <= radius * radius)) {
            QuakeDamage previous = QUAKE_DAMAGE.get();
            QUAKE_DAMAGE.set(new QuakeDamage(target, player));
            int invulnerableTime = target.invulnerableTime;
            // This separate ability hit must deal its full damage even just after an ordinary hit.
            target.invulnerableTime = 0;
            try {
                ElementDamageHandler.dealElementDamage(target, ElementType.EARTH,
                        EarthHammerItem.BASE_ATTACK_DAMAGE * EarthStoneState.EARTHQUAKE_MULTIPLIER, 0.0F, player, false);
            } finally {
                target.invulnerableTime = Math.max(invulnerableTime, target.invulnerableTime);
                if (previous == null) QUAKE_DAMAGE.remove();
                else QUAKE_DAMAGE.set(previous);
            }
        }
    }

    private static boolean canHit(ServerPlayer player, LivingEntity target) {
        return target != player && !target.isSpectator()
                && !player.isAlliedTo(target) && !target.isAlliedTo(player)
                && !player.isPassengerOfSameVehicle(target)
                && (!(target instanceof ServerPlayer otherPlayer) || player.canHarmPlayer(otherPlayer))
                && (!(target instanceof TamableAnimal pet) || !player.getUUID().equals(pet.getOwnerUUID()));
    }

    private static void syncCrushing(ServerPlayer player, EarthStoneState state) {
        SyncCrushingPayload last = LAST_SYNCED.get(player.getUUID());
        if (last != null && last.stoneActive() == state.isStoneActive()
                && last.crushingStacks() == state.getCrushingStacks() && last.earthquakeArmed() == state.isEarthquakeArmed()) return;
        SyncCrushingPayload payload = new SyncCrushingPayload(state.isStoneActive(), state.getCrushingStacks(), state.isEarthquakeArmed());
        PacketDistributor.sendToPlayer(player, payload);
        LAST_SYNCED.put(player.getUUID(), payload);
    }

    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) updateActivation(player);
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_SYNCED.remove(player.getUUID());
            updateActivation(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EarthStoneState state = getState(player);
            state.setStoneActive(false);
            saveState(player, state);
            updateModifiers(player, false);
            STATES.remove(player.getUUID());
            LAST_SYNCED.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            updateModifiers(player, false);
            STATES.remove(player.getUUID());
            LAST_SYNCED.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        STATES.remove(event.getEntity().getUUID());
        LAST_SYNCED.remove(event.getEntity().getUUID());
        CompoundTag tag = event.getOriginal().getPersistentData().getCompound(TAG_STATE).copy();
        if (event.isWasDeath() && !tag.isEmpty()) {
            tag.putBoolean("StoneActive", false);
            tag.putInt("CrushingStacks", 0);
            tag.putBoolean("EarthquakeArmed", false);
        }
        if (tag.isEmpty()) event.getEntity().getPersistentData().remove(TAG_STATE);
        else event.getEntity().getPersistentData().put(TAG_STATE, tag);
    }

    @SubscribeEvent
    public void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) updateActivation(player);
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        PENDING_HITS.clear();
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
        LAST_SYNCED.clear();
        PENDING_HITS.clear();
    }
}
