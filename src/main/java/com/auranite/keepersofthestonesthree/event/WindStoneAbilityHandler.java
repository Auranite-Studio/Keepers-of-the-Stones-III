package com.auranite.keepersofthestonesthree.event;

import com.auranite.abloom.handler.ElementDamageHandler;
import com.auranite.abloom.init.AbloomModAttributes;
import com.auranite.abloom.init.AbloomModEffects;
import com.auranite.abloom.util.ElementType;
import com.auranite.abloom.util.IElementalType;
import com.auranite.keepersofthestonesthree.ability.WindStoneState;
import com.auranite.keepersofthestonesthree.item.AirRapierItem;
import com.auranite.keepersofthestonesthree.item.Kots3Items;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.level.ClipContext;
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

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class WindStoneAbilityHandler {
    private static final String TAG_STATE = "Kots3WindState";
    private static final ResourceLocation FREQUENCY_ID = ResourceLocation.parse("kots:wind_stone_frequency");
    private static final ResourceLocation BUILDUP_ID = ResourceLocation.parse("kots:wind_stone_buildup");
    private static final ResourceLocation OUTDOOR_ID = ResourceLocation.parse("kots:wind_stone_outdoors");
    private static final double GUST_LENGTH = 8.0;
    private static final double GUST_RADIUS = 0.65;
    private static final double KNOCKBACK_STRENGTH = 1.5;
    private static final Map<UUID, WindStoneState> STATES = new HashMap<>();
    private static final Set<DamageKey> WIND_WEAPON_HITS = new HashSet<>();
    private static final ThreadLocal<GustDamage> GUST_DAMAGE = new ThreadLocal<>();

    private record DamageKey(LivingEntity target, DamageSource source) {}

    private static final class GustDamage {
        final LivingEntity target;
        final ServerPlayer attacker;
        boolean hit;

        GustDamage(LivingEntity target, ServerPlayer attacker) {
            this.target = target;
            this.attacker = attacker;
        }
    }

    private static long gameTime(ServerPlayer player) {
        return player.server.overworld().getGameTime();
    }

    private static WindStoneState getState(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), id -> {
            CompoundTag tag = player.getPersistentData().getCompound(TAG_STATE);
            return new WindStoneState(tag.getBoolean("StoneActive"), tag.getLong("BuildupUntilTick"),
                    tag.getLong("NextGustTick"));
        });
    }

    private static void saveState(ServerPlayer player, WindStoneState state) {
        if (!state.isStoneActive() && gameTime(player) >= state.getNextGustTick()) {
            player.getPersistentData().remove(TAG_STATE);
            return;
        }
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("StoneActive", state.isStoneActive());
        tag.putLong("BuildupUntilTick", state.getBuildupUntilTick());
        tag.putLong("NextGustTick", state.getNextGustTick());
        player.getPersistentData().put(TAG_STATE, tag);
    }

    private static boolean hasActiveStone(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator()
                && ElementalStoneCuriosHandler.hasWindStoneEquipped(player);
    }

    private static WindStoneState updateActivation(ServerPlayer player) {
        WindStoneState state = getState(player);
        if (state.setStoneActive(hasActiveStone(player))) {
            saveState(player, state);
            if (state.isStoneActive()) syncCooldown(player, state);
        }
        updateModifiers(player, state);
        if (!state.isStoneActive() && gameTime(player) >= state.getNextGustTick()
                && player.getPersistentData().contains(TAG_STATE)) {
            player.getPersistentData().remove(TAG_STATE);
        }
        return state;
    }

    private static void updateModifiers(ServerPlayer player, WindStoneState state) {
        setModifier(player, AbloomModAttributes.RESONANCE_FREQUENCY_BONUS, FREQUENCY_ID,
                45.0, state.isStoneActive());
        setModifier(player, AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP, BUILDUP_ID,
                0.40, state.isBuildupActive(gameTime(player)));
        setModifier(player, AbloomModAttributes.WIND_DMG_BONUS, OUTDOOR_ID,
                0.20, state.isStoneActive() && isOutdoors(player));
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

    private static boolean isOutdoors(ServerPlayer player) {
        BlockPos eyes = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
        // Heightmaps update with blocks; skylight propagation can lag behind newly placed roofs.
        return !player.level().dimensionType().hasCeiling()
                && player.level().getHeight(Heightmap.Types.MOTION_BLOCKING, eyes.getX(), eyes.getZ()) <= eyes.getY();
    }

    /** Receives the resolved stage element, including enchantment and prismatic overrides. */
    public static void recordWeaponDamage(LivingEntity target, DamageSource source, IElementalType type) {
        if (type == ElementType.WIND && source.is(DamageTypes.PLAYER_ATTACK)
                && source.getEntity() instanceof ServerPlayer player && source.getDirectEntity() == player
                && hasActiveStone(player) && canHit(player, target)) {
            WIND_WEAPON_HITS.add(new DamageKey(target, source));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void beforeDamage(LivingDamageEvent.Pre event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player) updateActivation(player);
    }

    @SubscribeEvent
    public void afterDamage(LivingDamageEvent.Post event) {
        boolean weaponHit = WIND_WEAPON_HITS.remove(new DamageKey(event.getEntity(), event.getSource()));
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || event.getNewDamage() <= 0
                || !canHit(player, event.getEntity())) return;
        GustDamage gust = GUST_DAMAGE.get();
        boolean gustHit = gust != null && gust.target == event.getEntity() && gust.attacker == player;
        if (gustHit) gust.hit = true;
        if (weaponHit || gustHit) {
            WindStoneState state = updateActivation(player);
            if (state.isStoneActive()) {
                state.recordWindHit(gameTime(player));
                saveState(player, state);
                updateModifiers(player, state);
            }
        }
    }

    /** Adjust the incoming effect before merging, so repeated resonance never stacks extra seconds. */
    public static MobEffectInstance extendWindswept(MobEffectInstance effect, LivingEntity attacker) {
        if (effect.is(AbloomModEffects.WINDSWEPT) && !effect.isInfiniteDuration()
                && attacker instanceof ServerPlayer player && hasActiveStone(player) && isOutdoors(player)) {
            return new MobEffectInstance(effect.getEffect(), effect.getDuration() + 40, effect.getAmplifier(),
                    effect.isAmbient(), effect.isVisible(), effect.showIcon());
        }
        return effect;
    }

    public static boolean tryUseWindGust(ServerPlayer player) {
        if (!player.getMainHandItem().is(Kots3Items.AIR_RAPIER.get())) return false;
        WindStoneState state = updateActivation(player);
        if (!state.isStoneActive()) {
            player.displayClientMessage(Component.translatable("message.kots.wind_stone_required"), true);
            return false;
        }
        long now = gameTime(player);
        if (!state.tryUseGust(now)) {
            player.displayClientMessage(Component.translatable("message.kots.wind_gust_cooldown",
                    (state.getNextGustTick() - now + 19) / 20), true);
            return false;
        }
        saveState(player, state);
        player.getCooldowns().addCooldown(Kots3Items.AIR_RAPIER.get(), WindStoneState.GUST_COOLDOWN);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
        emitWindGust(player);
        return true;
    }

    public static boolean isApplyingWindGust(LivingEntity target, LivingEntity attacker) {
        GustDamage damage = GUST_DAMAGE.get();
        return damage != null && damage.target == target && damage.attacker == attacker;
    }

    private static void emitWindGust(ServerPlayer player) {
        var level = player.serverLevel();
        Vec3 origin = player.getEyePosition();
        Vec3 end = level.clip(new ClipContext(origin, origin.add(player.getLookAngle().scale(GUST_LENGTH)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        Vec3 stream = end.subtract(origin);
        if (stream.lengthSqr() < 0.000001) return;
        Vec3 direction = stream.normalize();
        for (double distance = 0.4; distance < stream.length(); distance += 0.6) {
            Vec3 point = origin.add(direction.scale(distance));
            level.sendParticles(ParticleTypes.GUST, point.x, point.y, point.z, 1, 0.15, 0.15, 0.15, 0);
        }
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(origin, end).inflate(GUST_RADIUS), entity -> entity.isAlive() && canHit(player, entity))) {
            AABB hitbox = target.getBoundingBox().inflate(GUST_RADIUS);
            if ((!hitbox.contains(origin) && hitbox.clip(origin, end).isEmpty()) || !player.hasLineOfSight(target)) continue;
            GustDamage previous = GUST_DAMAGE.get();
            GustDamage damage = new GustDamage(target, player);
            GUST_DAMAGE.set(damage);
            try {
                // Direct damage adds no RP and does not advance ordinary attack stages.
                ElementDamageHandler.dealElementDamage(target, ElementType.WIND,
                        AirRapierItem.BASE_ATTACK_DAMAGE * WindStoneState.DAMAGE_MULTIPLIER, 0.0F, player, false);
            } finally {
                if (previous == null) GUST_DAMAGE.remove();
                else GUST_DAMAGE.set(previous);
            }
            if (damage.hit) {
                target.knockback(KNOCKBACK_STRENGTH, player.getX() - target.getX(), player.getZ() - target.getZ());
                target.hurtMarked = true;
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

    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) updateActivation(player);
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncCooldown(player, updateActivation(player));
        }
    }

    private static void syncCooldown(ServerPlayer player, WindStoneState state) {
        long remaining = state.getNextGustTick() - gameTime(player);
        if (remaining > 0) {
            player.getCooldowns().addCooldown(Kots3Items.AIR_RAPIER.get(),
                    (int) Math.min(WindStoneState.GUST_COOLDOWN, remaining));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            WindStoneState state = getState(player);
            state.setStoneActive(false);
            saveState(player, state);
            updateModifiers(player, state);
            STATES.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            updateModifiers(player, new WindStoneState(false, 0, 0));
            STATES.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        STATES.remove(event.getEntity().getUUID());
        CompoundTag tag = event.getOriginal().getPersistentData().getCompound(TAG_STATE).copy();
        if (event.isWasDeath() && !tag.isEmpty()) {
            tag.putBoolean("StoneActive", false);
            tag.putLong("BuildupUntilTick", 0);
        }
        if (!tag.isEmpty()) event.getEntity().getPersistentData().put(TAG_STATE, tag);
        else event.getEntity().getPersistentData().remove(TAG_STATE);
    }

    @SubscribeEvent
    public void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) updateActivation(player);
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        WIND_WEAPON_HITS.clear();
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
        WIND_WEAPON_HITS.clear();
    }
}
