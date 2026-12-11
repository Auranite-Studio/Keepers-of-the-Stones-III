package com.auranite.keepersofthestonesthree;

import com.auranite.abloom.handler.ElementDamageHandler;
import com.auranite.abloom.init.AbloomModAttributes;
import com.auranite.abloom.init.AbloomModEffects;
import com.auranite.abloom.network.SpawnDamageNumberPacket;
import com.auranite.abloom.registries.ElementalWeaponRegistry;
import com.auranite.abloom.util.ElementType;
import com.auranite.keepersofthestonesthree.event.EarthStoneAbilityHandler;
import com.auranite.keepersofthestonesthree.event.ElementalStoneCuriosHandler;
import com.auranite.keepersofthestonesthree.item.Kots3Items;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

@GameTestHolder("kots")
@PrefixGameTestTemplate(false)
public class EarthStoneGameTests {
    private static final EarthStoneAbilityHandler HANDLER = new EarthStoneAbilityHandler();
    private static final ElementalStoneCuriosHandler EQUIPMENT = new ElementalStoneCuriosHandler();

    private static ServerPlayer createPlayer(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Earth-Test"));
        player.setPos(helper.absoluteVec(new Vec3(1.5, 1.5, 1.5)));
        player.setNoGravity(true);
        WindStoneGameTests.setStone(player, Kots3Items.EARTH_STONE.get());
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Kots3Items.EARTH_HAMMER.get()));
        player.getAttribute(AbloomModAttributes.CRIT_CHANCE).setBaseValue(-1);
        HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
        return player;
    }

    private static void removePlayer(ServerPlayer player) {
        HANDLER.onPlayerLogout(new PlayerEvent.PlayerLoggedOutEvent(player));
        player.discard();
    }

    private static Villager createTarget(GameTestHelper helper, ServerPlayer player, double x, double y, double z) {
        Villager target = helper.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 4));
        target.setPos(player.position().add(x, y, z));
        target.setNoAi(true);
        target.setNoGravity(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        target.setHealth(1000);
        return target;
    }

    private static CompoundTag state(ServerPlayer player) {
        return player.getPersistentData().getCompound("Kots3EarthState");
    }

    private static int charges(ServerPlayer player) {
        return state(player).getInt("CrushingStacks");
    }

    private static void grantByStun(ServerPlayer player, Villager target) {
        target.removeEffect(AbloomModEffects.STUN);
        ElementDamageHandler.triggerShatteredResonanceExplosion(target, ElementType.EARTH, 1, 0, player);
    }

    private static void hit(ServerPlayer player, Villager target) {
        target.invulnerableTime = 0;
        target.hurt(player.damageSources().playerAttack(player), 1);
    }

    private static void assertClose(GameTestHelper helper, double actual, double expected, String message) {
        helper.assertTrue(Math.abs(actual - expected) < 0.001, message + ": expected " + expected + ", was " + actual);
    }

    /** Captures actual tracking broadcasts without requiring a client protocol handshake. */
    private static final class DamageNumberObserver implements ServerPlayerConnection, AutoCloseable {
        private final ServerPlayer player;
        private final List<Set<ServerPlayerConnection>> trackers = new ArrayList<>();
        final List<SpawnDamageNumberPacket> packets = new ArrayList<>();

        @SuppressWarnings("unchecked")
        DamageNumberObserver(ServerPlayer player, LivingEntity... targets) {
            this.player = player;
            try {
                var chunkMap = player.serverLevel().getChunkSource().chunkMap;
                var entityMapField = chunkMap.getClass().getDeclaredField("entityMap");
                entityMapField.setAccessible(true);
                Map<?, ?> entityMap = (Map<?, ?>) entityMapField.get(chunkMap);
                for (LivingEntity target : targets) {
                    Object tracker = entityMap.get(target.getId());
                    var seenByField = tracker.getClass().getDeclaredField("seenBy");
                    seenByField.setAccessible(true);
                    var seenBy = (Set<ServerPlayerConnection>) seenByField.get(tracker);
                    trackers.add(seenBy);
                    seenBy.add(this);
                }
            } catch (ReflectiveOperationException failure) {
                close();
                throw new AssertionError("Could not observe damage-number packets", failure);
            }
        }

        @Override
        public ServerPlayer getPlayer() {
            return player;
        }

        @Override
        public void send(Packet<?> packet) {
            if (packet instanceof ClientboundCustomPayloadPacket payload
                    && payload.payload() instanceof SpawnDamageNumberPacket damage) packets.add(damage);
        }

        @Override
        public void close() {
            for (var tracker : trackers) tracker.remove(this);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void hammerStagesAccumulateTwoFourThreeSixRP(GameTestHelper helper) {
        var stages = ElementalWeaponRegistry.getStages(ResourceLocation.parse("kots:earth_hammer"));
        helper.assertValueEqual(stages.stream().map(stage -> stage.element()).toList(),
                List.of(ElementType.PHYSICAL, ElementType.PHYSICAL, ElementType.EARTH, ElementType.EARTH), "hammer stages");
        helper.assertValueEqual(stages.stream().map(stage -> stage.accumulation()).toList(),
                List.of(2.0F, 4.0F, 3.0F, 6.0F), "hammer RP");
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper, player, 0, 0, 3);
            for (int stage = 0; stage < 4; stage++) hit(player, target);
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.PHYSICAL), 6, "physical RP");
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.EARTH), 9, "earth RP");
            assertClose(helper, 1000 - target.getHealth(), 3.6, "ordinary stage multipliers");
            helper.assertValueEqual(charges(player), 0, "activation must not grant free Crushing");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void actualCriticalHitsAwardOneChargeAndUseThirtyExtraCritDamage(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper, player, 0, 0, 3);
            player.getAttribute(AbloomModAttributes.CRIT_CHANCE).setBaseValue(0.76);
            hit(player, target);
            assertClose(helper, 1000 - target.getHealth(), 0.6 * (1 + 1.5 + 0.3), "critical hit with stone bonus");
            helper.assertValueEqual(charges(player), 1, "critical charge");
            long deadline = state(player).getLong("NextCrushingTick");
            helper.assertValueEqual(deadline, player.server.overworld().getGameTime() + 300,
                    "critical hit starts a fifteen-second gain cooldown");
            grantByStun(player, target);
            hit(player, target);
            helper.assertValueEqual(charges(player), 1, "Stun and critical hits share the cooldown");
            helper.assertValueEqual(state(player).getLong("NextCrushingTick"), deadline, "cooldown must not restart on a blocked gain");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void normalAndShatteredStunGrantChargesToTheirOwnAttacker(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        ServerPlayer other = createPlayer(helper);
        try {
            Villager target = createTarget(helper, player, 0, 0, 3);
            ElementDamageHandler.dealElementDamage(target, ElementType.EARTH, 1, 100.0F, player, false);
            helper.assertTrue(target.hasEffect(AbloomModEffects.STUN), "threshold earth resonance applies Stun");
            helper.assertValueEqual(charges(player), 1, "threshold resonance charge");
            helper.assertValueEqual(state(player).getLong("NextCrushingTick"), player.server.overworld().getGameTime() + 300,
                    "threshold Stun starts a fifteen-second gain cooldown");
            helper.assertValueEqual(charges(other), 0, "another earth keeper must not gain a charge");
            grantByStun(other, target);
            helper.assertValueEqual(charges(other), 1, "shattered resonance charge");
            helper.assertValueEqual(state(other).getLong("NextCrushingTick"), other.server.overworld().getGameTime() + 300,
                    "shattered Stun starts a fifteen-second gain cooldown");
            helper.succeed();
        } finally {
            removePlayer(player);
            removePlayer(other);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void directCriticalDamageAwardsChargesButZeroHealthDamageDoesNot(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper, player, 0, 0, 3);
            player.getAttribute(AbloomModAttributes.CRIT_CHANCE).setBaseValue(0.76);
            Consumer<LivingDamageEvent.Pre> cancelDamage = event -> {
                if (event.getEntity() == target) event.setNewDamage(0);
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancelDamage);
            try {
                hit(player, target);
                helper.assertValueEqual(charges(player), 0, "zero damage critical must not grant a charge");
            } finally {
                NeoForge.EVENT_BUS.unregister(cancelDamage);
            }
            target.invulnerableTime = 0;
            ElementDamageHandler.dealElementDamage(target, ElementType.PHYSICAL, 1, 0.0F, player, false);
            helper.assertValueEqual(charges(player), 1, "direct API critical charge");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void rightClickPreparesOneEarthquakeForTheFourthSuccessfulHammerHit(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper, player, 0, 0, 3);
            Villager nearby = createTarget(helper, player, 6, 0, 0);
            Villager edge = createTarget(helper, player, 8, 0, 0);
            Villager corner = createTarget(helper, player, 6, 0, 6);
            Villager above = createTarget(helper, player, 0, 8.1, 0);
            nearby.getAttribute(AbloomModAttributes.EARTH_RESIST_MOD).setBaseValue(0.25);
            player.getAttribute(AbloomModAttributes.EARTH_RESIST_MOD).setBaseValue(0.6);
            grantByStun(player, target);
            helper.assertTrue(EarthStoneAbilityHandler.tryToggleEarthquake(player), "right click should prepare Earthquake");
            helper.assertValueEqual(charges(player), 0, "right click spends one stack immediately");
            for (int stage = 0; stage < 3; stage++) hit(player, target);
            helper.assertValueEqual(nearby.getHealth(), 1000.0F, "first three stages must not trigger area damage");
            helper.assertTrue(state(player).getBoolean("EarthquakeArmed"), "enhancement waits for stage four");
            hit(player, target);
            assertClose(helper, 1000 - target.getHealth(), 3.6 + 38.4, "primary target receives the full separate quake damage");
            assertClose(helper, 1000 - nearby.getHealth(), 28.8, "nearby target's resistance is used");
            assertClose(helper, 1000 - edge.getHealth(), 38.4, "eight block boundary");
            helper.assertValueEqual(corner.getHealth(), 1000.0F, "radius is spherical, not a cube");
            helper.assertValueEqual(above.getHealth(), 1000.0F, "vertical radius limit");
            helper.assertFalse(state(player).getBoolean("EarthquakeArmed"), "enhancement consumed");
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(nearby, ElementType.EARTH), 0, "quake adds no RP");
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.EARTH), 9, "quake does not advance hammer stages");
            hit(player, target);
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.PHYSICAL), 8, "next hit returns to stage one");
            for (int stage = 0; stage < 3; stage++) hit(player, target);
            assertClose(helper, 1000 - nearby.getHealth(), 28.8, "next fourth hit must not repeat the quake");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void earthquakeDamageNumberSurvivesWeaponDisplayCooldown(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper, player, 0, 0, 3);
            Villager nearby = createTarget(helper, player, 6, 0, 0);
            nearby.getAttribute(AbloomModAttributes.EARTH_RESIST_MOD).setBaseValue(0.25);
            grantByStun(player, target);
            helper.assertTrue(EarthStoneAbilityHandler.tryToggleEarthquake(player), "prepare quake");
            try (var observer = new DamageNumberObserver(player, target, nearby)) {
                for (int stage = 0; stage < 4; stage++) hit(player, target);
                var targetNumbers = observer.packets.stream().filter(packet -> packet.entityId() == target.getId()).toList();
                helper.assertValueEqual(targetNumbers.size(), 2, "ordinary hit and earthquake must both be displayed");
                assertClose(helper, targetNumbers.getFirst().damage(), 0.6, "ordinary number retains display cooldown");
                var quakeNumber = targetNumbers.getLast();
                assertClose(helper, quakeNumber.damage(), 38.4, "earthquake number contains full 320% ability damage from a 12-damage hammer");
                helper.assertValueEqual(quakeNumber.elementType(), ElementType.EARTH, "earthquake number element");
                helper.assertFalse(quakeNumber.isCrit(), "noncritical earthquake number");
                helper.assertValueEqual(observer.packets.stream().filter(packet -> packet.entityId() == nearby.getId()).count(),
                        1L, "nearby target gets exactly one earthquake number");
                var nearbyNumber = observer.packets.stream().filter(packet -> packet.entityId() == nearby.getId()).findFirst().orElseThrow();
                assertClose(helper, nearbyNumber.damage(), 28.8, "nearby earthquake number includes target resistance");
                assertClose(helper, nearbyNumber.resistancePercent(), 25, "nearby earthquake number resistance metadata");
                assertClose(helper, 1000 - target.getHealth(), 42.0, "display fix preserves primary target health damage");
                assertClose(helper, 1000 - nearby.getHealth(), 28.8, "display fix preserves nearby target health damage");
                hit(player, target);
                helper.assertValueEqual(observer.packets.size(), 3, "ordinary damage still respects display cooldown after quake");
            }
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_player_attack", skyAccess = true, timeoutTicks = 140)
    public static void fullyChargedPlayerAttacksTriggerEarthquakeOnTheFourthHit(GameTestHelper helper) {
        var profile = new GameProfile(UUID.randomUUID(), "Kots-Earth-Attack");
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), profile,
                ClientInformation.createDefault());
        // Use a real ticking player with the test connection, without a client protocol handshake.
        player.connection = FakePlayerFactory.get(helper.getLevel(), profile).connection;
        player.setGameMode(GameType.SURVIVAL);
        Vec3 origin = helper.absoluteVec(new Vec3(1.5, 1.5, 1.5));
        player.setPos(origin);
        player.setNoGravity(true);
        WindStoneGameTests.setStone(player, Kots3Items.EARTH_STONE.get());
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Kots3Items.EARTH_HAMMER.get()));
        player.getAttribute(AbloomModAttributes.CRIT_CHANCE).setBaseValue(-1);
        helper.getLevel().addNewPlayer(player);
        HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
        Villager target = createTarget(helper, player, 0, 0, 3);
        Villager nearby = createTarget(helper, player, 6, 0, 0);
        target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        nearby.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        grantByStun(player, target);
        helper.assertTrue(Kots3Items.EARTH_HAMMER.get().use(player.level(), player, InteractionHand.MAIN_HAND)
                .getResult().consumesAction(), "right click prepares quake");
        player.releaseUsingItem();
        for (int tick = 1; tick <= 100; tick++) {
            helper.runAtTickTime(tick, player::doTick);
        }
        for (int stage = 0; stage < 4; stage++) {
            final int expectedStage = stage;
            helper.runAtTickTime(25 + stage * 25, () -> {
                try {
                    player.setPos(origin);
                    assertClose(helper, player.getAttributeValue(Attributes.ATTACK_DAMAGE), 12, "equipped hammer attack damage");
                    assertClose(helper, player.getAttributeValue(Attributes.ATTACK_SPEED), 0.9, "equipped hammer attack speed");
                    helper.assertTrue(player.getAttackStrengthScale(0.5F) > 0.99F, "ordinary player attack is fully charged");
                    player.attack(target);
                    if (expectedStage < 3) {
                        helper.assertTrue(state(player).getBoolean("EarthquakeArmed"), "first three hits keep preparation");
                        helper.assertValueEqual(nearby.getHealth(), 1000.0F, "first three hits have no quake damage");
                    } else {
                        helper.assertFalse(state(player).getBoolean("EarthquakeArmed"), "fourth hit triggers quake");
                        assertClose(helper, 1000 - nearby.getHealth(), 38.4, "ordinary player attacks cause full quake damage");
                        helper.assertTrue(target.getHealth() < 1000 - 38.4, "primary target takes both weapon and quake damage");
                        helper.succeed();
                    }
                } catch (RuntimeException | Error failure) {
                    if (expectedStage != 3) removePlayer(player);
                    throw failure;
                } finally {
                    if (expectedStage == 3) removePlayer(player);
                }
            });
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void repeatedRightClickCancelsPreparationAndRefundsOneStack(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper, player, 0, 0, 3);
            Villager nearby = createTarget(helper, player, 6, 0, 0);
            grantByStun(player, target);
            long deadline = state(player).getLong("NextCrushingTick");
            Item hammer = Kots3Items.EARTH_HAMMER.get();
            helper.assertTrue(hammer.use(player.level(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                    "first right click prepares quake");
            helper.assertValueEqual(charges(player), 0, "first right click reserves one stack");
            helper.assertTrue(state(player).getBoolean("EarthquakeArmed"), "quake prepared");
            helper.assertTrue(player.isUsingItem(), "holding right click must stay in one use action");
            for (int repeatedUse = 0; repeatedUse < 4; repeatedUse++) {
                hammer.use(player.level(), player, InteractionHand.MAIN_HAND);
                helper.assertTrue(state(player).getBoolean("EarthquakeArmed"), "held right click must not cancel preparation");
                helper.assertValueEqual(charges(player), 0, "held right click must not refund a stack");
            }
            player.releaseUsingItem();
            helper.assertTrue(hammer.use(player.level(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                    "second right click cancels quake even with no available stacks");
            helper.assertValueEqual(charges(player), 1, "cancellation refunds exactly one stack");
            helper.assertFalse(state(player).getBoolean("EarthquakeArmed"), "quake cancelled");
            helper.assertValueEqual(state(player).getLong("NextCrushingTick"), deadline, "cancellation preserves gain cooldown");
            hammer.use(player.level(), player, InteractionHand.MAIN_HAND);
            helper.assertFalse(state(player).getBoolean("EarthquakeArmed"), "holding the cancel press must not rearm quake");
            helper.assertValueEqual(charges(player), 1, "holding cancel preserves the refunded stack");
            player.releaseUsingItem();
            for (int stage = 0; stage < 4; stage++) hit(player, target);
            helper.assertValueEqual(nearby.getHealth(), 1000.0F, "cancelled quake must not trigger on the fourth hit");
            helper.assertTrue(hammer.use(player.level(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                    "refunded stack can prepare another quake");
            player.releaseUsingItem();
            for (int stage = 0; stage < 4; stage++) hit(player, target);
            assertClose(helper, 1000 - nearby.getHealth(), 38.4, "prepared quake triggers once after reactivation");
            helper.assertValueEqual(charges(player), 0, "quake consumes the reserved stack");
            helper.assertFalse(state(player).getBoolean("EarthquakeArmed"), "quake preparation consumed");
            helper.assertFalse(hammer.use(player.level(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                    "right click after the quake must not refund a spent stack");
            helper.assertValueEqual(charges(player), 0, "spent stacks cannot be refunded");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void chargesAloneDoNotCastEarthquakeAndBlockedFourthHitsKeepItPrepared(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper, player, 0, 0, 3);
            Villager nearby = createTarget(helper, player, 6, 0, 0);
            grantByStun(player, target);
            for (int stage = 0; stage < 4; stage++) hit(player, target);
            helper.assertValueEqual(charges(player), 1, "ordinary fourth hit does not spend an unprepared stack");
            helper.assertValueEqual(nearby.getHealth(), 1000.0F, "unprepared fourth hit has no quake");
            helper.assertTrue(EarthStoneAbilityHandler.tryToggleEarthquake(player), "prepare quake");
            for (int stage = 0; stage < 3; stage++) hit(player, target);
            Consumer<LivingDamageEvent.Pre> cancelDamage = event -> {
                if (event.getEntity() == target) event.setNewDamage(0);
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancelDamage);
            try {
                hit(player, target);
            } finally {
                NeoForge.EVENT_BUS.unregister(cancelDamage);
            }
            helper.assertTrue(state(player).getBoolean("EarthquakeArmed"), "blocked fourth hit must not lose prepared quake");
            helper.assertValueEqual(nearby.getHealth(), 1000.0F, "blocked hit does not cause area damage");
            for (int stage = 0; stage < 4; stage++) hit(player, target);
            assertClose(helper, 1000 - nearby.getHealth(), 38.4, "next successful fourth hit triggers the prepared quake");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void stageFourFollowsAbloomsActualPerTargetProgress(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager first = createTarget(helper, player, 0, 0, 3);
            Villager second = createTarget(helper, player, 3, 0, 0);
            grantByStun(player, first);
            EarthStoneAbilityHandler.tryToggleEarthquake(player);
            for (int stage = 0; stage < 3; stage++) hit(player, first);
            hit(player, second);
            helper.assertTrue(state(player).getBoolean("EarthquakeArmed"), "another target's first stage is not a fourth stage");
            hit(player, first);
            helper.assertFalse(state(player).getBoolean("EarthquakeArmed"), "actual fourth stage consumes prepared quake");
            assertClose(helper, 1000 - second.getHealth(), 0.6 + 38.4, "quake reaches the other target");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void earthquakeCriticalsCannotGenerateCrushingAfterGainCooldownExpires(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper, player, 0, 0, 3);
            Villager nearby = createTarget(helper, player, 6, 0, 0);
            grantByStun(player, target);
            helper.assertTrue(EarthStoneAbilityHandler.tryToggleEarthquake(player), "prepare quake");
            HANDLER.onPlayerLogout(new PlayerEvent.PlayerLoggedOutEvent(player));
            state(player).putLong("NextCrushingTick", 0);
            HANDLER.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
            for (int stage = 0; stage < 3; stage++) hit(player, target);
            Consumer<LivingDamageEvent.Post> enableQuakeCritical = event -> {
                if (event.getEntity() == target) {
                    player.getAttribute(AbloomModAttributes.CRIT_CHANCE).setBaseValue(0.76);
                }
            };
            // The fourth weapon hit has already rolled before Post; only the separate wave is critical.
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, enableQuakeCritical);
            try (var observer = new DamageNumberObserver(player, target, nearby)) {
                hit(player, target);
                var quakeNumber = observer.packets.stream().filter(packet -> packet.entityId() == target.getId()).toList();
                helper.assertValueEqual(quakeNumber.size(), 1, "critical quake number survives the ordinary hit display cooldown");
                assertClose(helper, quakeNumber.getFirst().damage(), 38.4 * 2.8, "critical quake number damage");
                helper.assertTrue(quakeNumber.getFirst().isCrit(), "critical quake number flag");
                helper.assertFalse(quakeNumber.getFirst().isMultiCrit(), "single critical quake number flag");
            } finally {
                NeoForge.EVENT_BUS.unregister(enableQuakeCritical);
            }
            assertClose(helper, 1000 - nearby.getHealth(), 38.4 * 2.8, "confirmed critical quake damage");
            helper.assertValueEqual(charges(player), 0, "critical quake must not grant a new stack");
            helper.assertFalse(state(player).getBoolean("EarthquakeArmed"), "quake triggers only once");
            helper.assertFalse(EarthStoneAbilityHandler.tryToggleEarthquake(player), "quake cannot pay for another quake");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void undergroundBonusesDoNotStackOrEraseOtherSources(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            player.getAttribute(AbloomModAttributes.CRIT_DMG).setBaseValue(0.1);
            player.getAttribute(AbloomModAttributes.CRIT_CHANCE).setBaseValue(0.1);
            player.getAttribute(AbloomModAttributes.EARTH_DMG_BONUS).setBaseValue(0.1);
            player.getAttribute(AbloomModAttributes.PHYSICAL_DMG_BONUS).setBaseValue(0.1);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.CRIT_DMG), 0.4, "active crit damage");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.EARTH_DMG_BONUS), 0.1, "surface earth damage");
            helper.setBlock(new BlockPos(1, 4, 1), Blocks.STONE);
            for (int tick = 0; tick < 20; tick++) HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.EARTH_DMG_BONUS), 0.3, "underground earth damage");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.PHYSICAL_DMG_BONUS), 0.2, "underground physical damage");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.CRIT_CHANCE), 0.17, "underground crit chance");
            helper.setBlock(new BlockPos(1, 4, 1), Blocks.AIR);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.EARTH_DMG_BONUS), 0.1, "surface after leaving shelter");
            WindStoneGameTests.setStone(player, Items.AIR);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.CRIT_DMG), 0.1, "other crit damage remains");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.CRIT_CHANCE), 0.1, "other crit chance remains");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.PHYSICAL_DMG_BONUS), 0.1, "other physical damage remains");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void mountainBiomeGrantsBonusesUnderOpenSky(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        var level = helper.getLevel();
        BlockPos testPos = helper.absolutePos(new BlockPos(80, 250, 80));
        int x = (testPos.getX() & ~15) + 8;
        int z = (testPos.getZ() & ~15) + 8;
        BlockPos center = new BlockPos(x, 250, z);
        var original = level.getBiome(center);
        var mountain = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.JAGGED_PEAKS);
        level.getChunkAt(center);
        try {
            var result = FillBiomeCommand.fill(level, center.offset(-4, -4, -4), center.offset(4, 4, 4), mountain);
            helper.assertTrue(result.left().isPresent(), "mountain test biome should be installed");
            player.setPos(x + 0.5, 250, z + 0.5);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.EARTH_DMG_BONUS), 0.2, "mountain earth bonus");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.PHYSICAL_DMG_BONUS), 0.1, "mountain physical bonus");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.CRIT_CHANCE), -0.93, "mountain crit bonus");
            helper.succeed();
        } finally {
            FillBiomeCommand.fill(level, center.offset(-4, -4, -4), center.offset(4, 4, 4), original);
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void earthquakeExcludesAlliesAndOwnPets(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        var scoreboard = helper.getLevel().getScoreboard();
        var team = scoreboard.addPlayerTeam("earth-" + player.getUUID().toString().substring(0, 8));
        try {
            Villager target = createTarget(helper, player, 0, 0, 3);
            Villager ally = createTarget(helper, player, 3, 0, 0);
            scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
            scoreboard.addPlayerToTeam(ally.getScoreboardName(), team);
            var wolf = helper.spawn(EntityType.WOLF, new BlockPos(1, 1, 5));
            wolf.setPos(player.position().add(0, 0, 5));
            wolf.setNoAi(true);
            wolf.setNoGravity(true);
            wolf.tame(player);
            float petHealth = wolf.getHealth();
            grantByStun(player, target);
            EarthStoneAbilityHandler.tryToggleEarthquake(player);
            for (int stage = 0; stage < 4; stage++) hit(player, target);
            helper.assertValueEqual(ally.getHealth(), 1000.0F, "ally health");
            helper.assertValueEqual(wolf.getHealth(), petHealth, "own pet health");
            helper.succeed();
        } finally {
            scoreboard.removePlayerTeam(team);
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void reloadingPreservesPaidEnhancementAndStoneRemovalKeepsGainCooldown(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper, player, 0, 0, 3);
            grantByStun(player, target);
            EarthStoneAbilityHandler.tryToggleEarthquake(player);
            long deadline = state(player).getLong("NextCrushingTick");
            HANDLER.onPlayerLogout(new PlayerEvent.PlayerLoggedOutEvent(player));
            HANDLER.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
            helper.assertTrue(state(player).getBoolean("EarthquakeArmed"), "relog retains paid enhancement");
            helper.assertValueEqual(charges(player), 0, "relog must not refund or duplicate the charge");
            WindStoneGameTests.setStone(player, Items.AIR);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertFalse(state(player).getBoolean("EarthquakeArmed"), "stone removal cancels enhancement");
            WindStoneGameTests.setStone(player, Kots3Items.EARTH_STONE.get());
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            grantByStun(player, target);
            helper.assertValueEqual(charges(player), 0, "stone swap cannot bypass the gain cooldown");
            helper.assertValueEqual(state(player).getLong("NextCrushingTick"), deadline, "saved gain deadline");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void earthEquipmentSurvivesElementSwapsAndDeathDropsOriginalArmorOnce(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        ServerPlayer clone = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Earth-Clone"));
        var rule = helper.getLevel().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean originalRule = rule.get();
        try {
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
            for (Item stone : List.of(Kots3Items.EARTH_STONE.get(), Kots3Items.FIRE_STONE.get(),
                    Kots3Items.AIR_STONE.get(), Kots3Items.EARTH_STONE.get())) {
                WindStoneGameTests.setStone(player, stone);
                EQUIPMENT.onPlayerTick(new PlayerTickEvent.Post(player));
            }
            rule.set(true, helper.getLevel().getServer());
            EQUIPMENT.onPlayerClone(new PlayerEvent.Clone(clone, player, true));
            clone.setItemSlot(EquipmentSlot.HEAD, player.getItemBySlot(EquipmentSlot.HEAD).copy());
            EQUIPMENT.onPlayerTick(new PlayerTickEvent.Post(clone));
            helper.assertTrue(clone.getItemBySlot(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET), "keepInventory clone restores original armor");
            helper.assertTrue(player.getPersistentData().contains("Kots3EarthOriginalArmor"), "clone armor must be independent");
            rule.set(false, helper.getLevel().getServer());
            List<ItemEntity> drops = new ArrayList<>();
            drops.add(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), new ItemStack(Kots3Items.EARTH_HAMMER.get())));
            player.getInventory().clearContent();
            var event = new LivingDropsEvent(player, player.damageSources().generic(), drops, false);
            EQUIPMENT.onPlayerDeath(event);
            EQUIPMENT.onPlayerDeath(event);
            helper.assertValueEqual(drops.size(), 2, "only the original helmet and earth stone drop once");
            helper.assertValueEqual(drops.stream().filter(item -> item.getItem().is(Items.DIAMOND_HELMET)).count(), 1L, "original helmet count");
            helper.assertValueEqual(drops.stream().filter(item -> item.getItem().is(Kots3Items.EARTH_STONE.get())).count(), 1L, "earth stone count");
            EQUIPMENT.onPlayerClone(new PlayerEvent.Clone(clone, player, true));
            helper.assertFalse(clone.getPersistentData().contains("Kots3EarthOriginalArmor"), "dropped armor must not be cloned");
            helper.succeed();
        } finally {
            rule.set(originalRule, helper.getLevel().getServer());
            removePlayer(player);
            removePlayer(clone);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void deathClearsCrushingAndBonusesButCloningKeepsGainDeadline(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        ServerPlayer clone = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Earth-Clone"));
        try {
            Villager target = createTarget(helper, player, 0, 0, 3);
            grantByStun(player, target);
            EarthStoneAbilityHandler.tryToggleEarthquake(player);
            long deadline = state(player).getLong("NextCrushingTick");
            HANDLER.onPlayerDeath(new LivingDeathEvent(player, player.damageSources().generic()));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.CRIT_DMG), 0, "crit damage after death");
            HANDLER.onPlayerClone(new PlayerEvent.Clone(clone, player, true));
            WindStoneGameTests.setStone(clone, Kots3Items.EARTH_STONE.get());
            clone.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Kots3Items.EARTH_HAMMER.get()));
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(clone));
            helper.assertFalse(state(clone).getBoolean("EarthquakeArmed"), "death clears enhancement");
            helper.assertValueEqual(charges(clone), 0, "death clears charges");
            helper.assertValueEqual(state(clone).getLong("NextCrushingTick"), deadline, "clone retains gain deadline");
            helper.assertFalse(EarthStoneAbilityHandler.tryToggleEarthquake(clone), "no free enhancement after death");
            helper.succeed();
        } finally {
            removePlayer(player);
            removePlayer(clone);
        }
    }

    @GameTest(template = "empty", batch = "earth_stone", skyAccess = true)
    public static void earthHammerCannotBeTransferredAndStaleEquipmentIsRemoved(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            ItemStack hammer = player.getMainHandItem().copy();
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            var toss = new ItemTossEvent(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), hammer), player);
            EQUIPMENT.onItemToss(toss);
            helper.assertTrue(toss.isCanceled(), "hammer toss cancelled");
            helper.assertValueEqual(player.getInventory().countItem(Kots3Items.EARTH_HAMMER.get()), 1, "hammer returned");
            ItemStack storedHammer = new ItemStack(Kots3Items.EARTH_HAMMER.get());
            helper.assertFalse(new Slot(new SimpleContainer(1), 0, 0, 0).mayPlace(storedHammer), "external slots reject hammer");
            player.setItemSlot(EquipmentSlot.OFFHAND, storedHammer);
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Kots3Items.EARTH_ARMOR_HELMET.get()));
            WindStoneGameTests.setStone(player, Items.AIR);
            EQUIPMENT.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
            helper.assertTrue(player.getOffhandItem().isEmpty(), "stale offhand hammer removed");
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "stale helmet removed");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }
}
