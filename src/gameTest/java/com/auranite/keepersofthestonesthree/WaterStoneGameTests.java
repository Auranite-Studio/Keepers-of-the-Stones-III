package com.auranite.keepersofthestonesthree;

import com.auranite.abloom.handler.ElementDamageHandler;
import com.auranite.abloom.init.AbloomModAttributes;
import com.auranite.abloom.init.AbloomModEffects;
import com.auranite.abloom.registries.ElementalWeaponRegistry;
import com.auranite.abloom.util.ElementType;
import com.auranite.keepersofthestonesthree.event.ElementalStoneCuriosHandler;
import com.auranite.keepersofthestonesthree.event.WaterStoneAbilityHandler;
import com.auranite.keepersofthestonesthree.item.Kots3Items;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

@GameTestHolder("kots")
@PrefixGameTestTemplate(false)
public class WaterStoneGameTests {
    private static final WaterStoneAbilityHandler HANDLER = new WaterStoneAbilityHandler();
    private static final ElementalStoneCuriosHandler EQUIPMENT = new ElementalStoneCuriosHandler();

    private static ServerPlayer createPlayer(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Water-Test"));
        player.setPos(helper.absoluteVec(new Vec3(1.5, 1.5, 1.5)));
        player.setNoGravity(true);
        WindStoneGameTests.setStone(player, Kots3Items.WATER_STONE.get());
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Kots3Items.WATER_KATANA.get()));
        player.getAttribute(AbloomModAttributes.CRIT_CHANCE).setBaseValue(-1);
        HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
        return player;
    }

    private static void removePlayer(ServerPlayer player) {
        player.stopUsingItem();
        HANDLER.onPlayerLogout(new PlayerEvent.PlayerLoggedOutEvent(player));
        player.discard();
    }

    private static Villager createTarget(GameTestHelper helper) {
        Villager target = helper.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 5));
        target.setNoAi(true);
        target.setNoGravity(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        target.setHealth(1000);
        return target;
    }

    private static int points(ServerPlayer player) {
        return player.getPersistentData().getCompound("Kots3WaterState").getInt("PureWaterPoints");
    }

    private static void grantByResonance(ServerPlayer player, Villager target) {
        ElementDamageHandler.triggerShatteredResonanceExplosion(target, ElementType.WATER, 1, 0, player);
    }

    private static void reload(ServerPlayer player) {
        HANDLER.onPlayerLogout(new PlayerEvent.PlayerLoggedOutEvent(player));
        HANDLER.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
    }

    private static void assertClose(GameTestHelper helper, double actual, double expected, String message) {
        helper.assertTrue(Math.abs(actual - expected) < 0.001, message + ": expected " + expected + ", was " + actual);
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void katanaHasThreeWaterStagesWithTheRequestedDamageAndRP(GameTestHelper helper) {
        var stages = ElementalWeaponRegistry.getStages(ResourceLocation.parse("kots:water_katana"));
        helper.assertValueEqual(stages.stream().map(stage -> stage.element()).toList(),
                List.of(ElementType.WATER, ElementType.WATER, ElementType.WATER), "water elements");
        helper.assertValueEqual(stages.stream().map(stage -> stage.accumulation()).toList(), List.of(3.0F, 5.0F, 7.0F), "water RP");
        helper.assertValueEqual(stages.stream().map(stage -> stage.damageMultiplier()).toList(), List.of(0.5F, 0.75F, 1.0F), "water damage multipliers");
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            double[] damage = {4.5, 6.75, 9, 4.5};
            int[] rp = {3, 8, 15, 18};
            for (int stage = 0; stage < damage.length; stage++) {
                float health = target.getHealth();
                target.invulnerableTime = 0;
                target.hurt(player.damageSources().playerAttack(player), 9);
                assertClose(helper, health - target.getHealth(), damage[stage], "water damage at hit " + (stage + 1));
                helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.WATER), rp[stage], "water RP at hit " + (stage + 1));
                if (stage == 1) {
                    player.setHealth(10);
                    helper.assertTrue(WaterStoneAbilityHandler.tryUseHealing(player), "healing between attacks");
                }
            }
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.PHYSICAL), 0, "no physical RP");
            helper.assertFalse(player.getMainHandItem().isDamageableItem(), "katana has no durability");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "water_player_attack", skyAccess = true, timeoutTicks = 100)
    public static void fullyChargedPlayerAttacksUseNineDamageAndOnePointSixAttackSpeed(GameTestHelper helper) {
        var profile = new GameProfile(UUID.randomUUID(), "Kots-Water-Attack");
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), profile, ClientInformation.createDefault());
        player.connection = FakePlayerFactory.get(helper.getLevel(), profile).connection;
        player.setGameMode(GameType.SURVIVAL);
        Vec3 origin = helper.absoluteVec(new Vec3(1.5, 1.5, 1.5));
        player.setPos(origin);
        player.setNoGravity(true);
        WindStoneGameTests.setStone(player, Kots3Items.WATER_STONE.get());
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Kots3Items.WATER_KATANA.get()));
        player.getAttribute(AbloomModAttributes.CRIT_CHANCE).setBaseValue(-1);
        helper.getLevel().addNewPlayer(player);
        Villager target = createTarget(helper);
        for (int tick = 1; tick <= 60; tick++) helper.runAtTickTime(tick, player::doTick);
        double[] damage = {4.5, 11.25, 20.25, 24.75};
        for (int stage = 0; stage < damage.length; stage++) {
            final int hit = stage;
            helper.runAtTickTime(15 + stage * 15, () -> {
                try {
                    player.setPos(origin);
                    assertClose(helper, player.getAttributeValue(Attributes.ATTACK_DAMAGE), 9, "equipped katana damage");
                    assertClose(helper, player.getAttributeValue(Attributes.ATTACK_SPEED), 1.6, "equipped katana attack speed");
                    helper.assertTrue(player.getAttackStrengthScale(0.5F) > 0.99F, "fully charged katana attack");
                    player.attack(target);
                    assertClose(helper, 1000 - target.getHealth(), damage[hit], "ordinary katana damage after hit " + (hit + 1));
                    if (hit == 3) helper.succeed();
                } catch (RuntimeException | Error failure) {
                    if (hit != 3) removePlayer(player);
                    throw failure;
                } finally {
                    if (hit == 3) removePlayer(player);
                }
            });
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void bothWaterResonancePathsGrantOnePointWithoutHealingAndCapAtFive(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            player.setHealth(10);
            helper.assertValueEqual(points(player), 1, "initial reserve");
            ElementDamageHandler.dealElementDamage(target, ElementType.WATER, 1, 100.0F, player, false);
            helper.assertTrue(target.hasEffect(AbloomModEffects.WETNESS), "water threshold actually triggered");
            helper.assertValueEqual(points(player), 2, "threshold reward");
            grantByResonance(player, target);
            helper.assertValueEqual(points(player), 3, "shattered reward on an already wet target");
            target.invulnerableTime = 0;
            ElementDamageHandler.dealElementDamage(target, ElementType.WATER, 1, 100.0F, player, false);
            helper.assertValueEqual(points(player), 4, "repeated threshold reward");
            for (int resonance = 0; resonance < 5; resonance++) grantByResonance(player, target);
            helper.assertValueEqual(points(player), 5, "reserve cap");
            helper.assertValueEqual(player.getHealth(), 10.0F, "gaining points never heals");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void resonanceRewardsRequireTheOwnersActiveWaterStoneAndAnEnemy(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        ServerPlayer other = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            grantByResonance(other, target);
            helper.assertValueEqual(points(player), 1, "another player's resonance");
            helper.assertValueEqual(points(other), 2, "actual owner receives the reward");
            ElementDamageHandler.triggerShatteredResonanceExplosion(target, ElementType.FIRE, 1, 0, player);
            helper.assertValueEqual(points(player), 1, "different element");
            var pet = helper.spawn(EntityType.WOLF, new BlockPos(2, 1, 5));
            pet.tame(player);
            ElementDamageHandler.triggerShatteredResonanceExplosion(pet, ElementType.WATER, 1, 0, player);
            helper.assertValueEqual(points(player), 1, "own pet");
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STICK));
            grantByResonance(player, target);
            helper.assertValueEqual(points(player), 2, "resonance passive also works with other weapons");
            WindStoneGameTests.setStone(player, Items.AIR);
            grantByResonance(player, target);
            helper.assertValueEqual(points(player), 0, "no reward without stone");
            WindStoneGameTests.setStone(player, Kots3Items.WATER_STONE.get());
            player.setGameMode(GameType.SPECTATOR);
            grantByResonance(player, target);
            helper.assertValueEqual(points(player), 0, "spectator cannot earn points");
            helper.succeed();
        } finally {
            removePlayer(player);
            removePlayer(other);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void healingUsesTenPercentOfMaximumHealthAndPreservesUnusableCharges(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            helper.assertFalse(WaterStoneAbilityHandler.tryUseHealing(player), "full health cannot spend a point");
            helper.assertValueEqual(points(player), 1, "full health reserve");
            player.setHealth(10);
            helper.assertTrue(WaterStoneAbilityHandler.tryUseHealing(player), "initial healing");
            assertClose(helper, player.getHealth(), 12, "10% of 20 maximum HP");
            helper.assertValueEqual(points(player), 0, "exactly one point spent");
            helper.assertFalse(WaterStoneAbilityHandler.tryUseHealing(player), "empty reserve");
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
            grantByResonance(player, target);
            helper.assertTrue(WaterStoneAbilityHandler.tryUseHealing(player), "healing with increased maximum HP");
            assertClose(helper, player.getHealth(), 16, "10% of 40 maximum HP, not current HP");
            grantByResonance(player, target);
            player.setHealth(39.9F);
            helper.assertTrue(WaterStoneAbilityHandler.tryUseHealing(player), "partial healing at the cap");
            helper.assertValueEqual(player.getHealth(), 40.0F, "healing cannot exceed maximum HP");
            helper.assertValueEqual(points(player), 0, "partial healing still costs one point");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void cancelledHealingRefundsTheChargeAndCannotRecursivelyCast(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            player.setHealth(10);
            Consumer<LivingHealEvent> cancelHealing = event -> {
                if (event.getEntity() != player) return;
                helper.assertFalse(WaterStoneAbilityHandler.tryUseHealing(player), "healing event cannot reenter the ability");
                event.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancelHealing);
            try {
                helper.assertFalse(WaterStoneAbilityHandler.tryUseHealing(player), "cancelled heal reports failure");
                helper.assertValueEqual(points(player), 1, "cancelled heal preserves the point");
                helper.assertValueEqual(player.getHealth(), 10.0F, "cancelled heal preserves health");
            } finally {
                NeoForge.EVENT_BUS.unregister(cancelHealing);
            }
            helper.assertTrue(WaterStoneAbilityHandler.tryUseHealing(player), "next healing is allowed");
            helper.assertValueEqual(points(player), 0, "successful heal consumes the point");
            assertClose(helper, player.getHealth(), 12, "successful heal amount");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void holdingRightClickConsumesOneChargeUntilTheButtonIsReleased(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            for (int resonance = 0; resonance < 4; resonance++) grantByResonance(player, target);
            player.setHealth(10);
            Item katana = Kots3Items.WATER_KATANA.get();
            helper.assertTrue(katana.use(player.level(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(), "first use");
            helper.assertTrue(player.isUsingItem(), "holding katana remains one use action");
            for (int repeat = 0; repeat < 40; repeat++) katana.use(player.level(), player, InteractionHand.MAIN_HAND);
            helper.assertValueEqual(points(player), 4, "holding spends one point");
            assertClose(helper, player.getHealth(), 12, "holding heals once");
            player.releaseUsingItem();
            katana.use(player.level(), player, InteractionHand.MAIN_HAND);
            helper.assertValueEqual(points(player), 3, "second press spends one more point");
            assertClose(helper, player.getHealth(), 14, "second press heals again");
            player.releaseUsingItem();
            player.setItemSlot(EquipmentSlot.OFFHAND, player.getMainHandItem());
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            helper.assertFalse(katana.use(player.level(), player, InteractionHand.OFF_HAND).getResult().consumesAction(), "offhand cannot heal");
            helper.assertFalse(WaterStoneAbilityHandler.tryUseHealing(player), "handler requires mainhand katana");
            helper.assertValueEqual(points(player), 3, "invalid hand preserves points");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void waterSearchIncludesEightBlocksButExcludesCubeCornersAndVerticalOverflow(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            BlockPos edge = new BlockPos(9, 1, 1);
            helper.setBlock(edge, Blocks.WATER);
            reload(player);
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WATER_DMG_BONUS), 0.3, "eight block boundary");
            helper.setBlock(edge, Blocks.AIR);
            BlockPos corner = new BlockPos(7, 1, 7);
            helper.setBlock(corner, Blocks.WATER);
            reload(player);
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WATER_DMG_BONUS), 0, "sphere excludes cube corner");
            helper.setBlock(corner, Blocks.AIR);
            BlockPos high = new BlockPos(1, 10, 1);
            helper.setBlock(high, Blocks.WATER);
            reload(player);
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WATER_DMG_BONUS), 0, "vertical distance beyond eight blocks");
            helper.setBlock(high, Blocks.AIR);
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void sourceFlowingAndWaterloggedBlocksCountWhileLavaDoesNot(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            BlockPos nearby = new BlockPos(3, 1, 1);
            for (var water : List.of(Blocks.WATER.defaultBlockState(),
                    Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 4),
                    Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true))) {
                helper.setBlock(nearby, water);
                reload(player);
                assertClose(helper, player.getAttributeValue(AbloomModAttributes.WATER_DMG_BONUS), 0.3, "water fluid state " + water);
                assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP), 0.25, "water buildup " + water);
            }
            helper.setBlock(nearby, Blocks.LAVA);
            reload(player);
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WATER_DMG_BONUS), 0, "lava is not water");
            helper.setBlock(nearby, Blocks.AIR);
            helper.setBlock(new BlockPos(1, 1, 1), Blocks.WATER);
            reload(player);
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WATER_DMG_BONUS), 0.3, "water at player's feet");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void waterBonusesRefreshBeforeHitsAndPreserveOtherSources(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            helper.setBlock(new BlockPos(3, 1, 1), Blocks.WATER);
            target.hurt(player.damageSources().playerAttack(player), 9);
            assertClose(helper, 1000 - target.getHealth(), 4.5 * 1.3, "first hit sees new water without a tick");
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.WATER), 4, "first hit gets 3 * 1.25 rounded RP");
            target.invulnerableTime = 0;
            target.hurt(player.damageSources().playerAttack(player), 9);
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.WATER), 10, "second hit gets 5 * 1.25 rounded RP");
            player.getAttribute(AbloomModAttributes.WATER_DMG_BONUS).setBaseValue(0.1);
            player.getAttribute(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP).setBaseValue(0.2);
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STICK));
            for (int tick = 0; tick < 30; tick++) HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WATER_DMG_BONUS), 0.4, "water bonus does not stack and works without katana");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP), 0.45, "buildup preserves other sources");
            WindStoneGameTests.setStone(player, Items.AIR);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WATER_DMG_BONUS), 0.1, "removal preserves base damage bonus");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP), 0.2, "removal preserves base buildup");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void searchingAroundAnUnloadedPositionDoesNotLoadChunks(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            player.setPos(player.getX() + 100000, player.getY(), player.getZ() + 100000);
            var chunks = player.serverLevel().getChunkSource();
            int loaded = chunks.getLoadedChunksCount();
            reload(player);
            helper.assertValueEqual(chunks.getLoadedChunksCount(), loaded, "water search must not load chunks");
            helper.assertTrue(chunks.getChunkNow(player.blockPosition().getX() >> 4, player.blockPosition().getZ() >> 4) == null,
                    "distant player chunk stays unloaded");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WATER_DMG_BONUS), 0, "no water in unloaded chunks");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true, timeoutTicks = 60)
    public static void standingStillRechecksChangedWaterWithinOneSecond(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        BlockPos water = new BlockPos(3, 1, 1);
        for (Direction direction : Direction.values()) helper.setBlock(water.relative(direction), Blocks.GLASS);
        helper.setBlock(water, Blocks.WATER);
        helper.runAfterDelay(20, () -> {
            try {
                HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
                assertClose(helper, player.getAttributeValue(AbloomModAttributes.WATER_DMG_BONUS), 0.3, "stationary player notices water");
                helper.setBlock(water, Blocks.AIR);
            } catch (RuntimeException | Error failure) {
                removePlayer(player);
                throw failure;
            }
        });
        helper.runAfterDelay(40, () -> {
            try {
                HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
                assertClose(helper, player.getAttributeValue(AbloomModAttributes.WATER_DMG_BONUS), 0, "stationary player notices removed water");
                helper.succeed();
            } finally {
                removePlayer(player);
            }
        });
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void reserveSurvivesRelogWeaponChangeDimensionChangeAndEndCloning(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        ServerPlayer clone = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Water-Clone"));
        try {
            Villager target = createTarget(helper);
            grantByResonance(player, target);
            grantByResonance(player, target);
            reload(player);
            helper.assertValueEqual(points(player), 3, "relogin keeps three points");
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertValueEqual(points(player), 3, "weapon change preserves reserve");
            HANDLER.onDimensionChange(new PlayerEvent.PlayerChangedDimensionEvent(player, net.minecraft.world.level.Level.NETHER, player.level().dimension()));
            helper.assertValueEqual(points(player), 3, "dimension change preserves reserve");
            HANDLER.onPlayerClone(new PlayerEvent.Clone(clone, player, false));
            WindStoneGameTests.setStone(clone, Kots3Items.WATER_STONE.get());
            clone.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Kots3Items.WATER_KATANA.get()));
            clone.setHealth(10);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(clone));
            helper.assertValueEqual(points(clone), 3, "End clone preserves reserve");
            WaterStoneAbilityHandler.tryUseHealing(clone);
            helper.assertValueEqual(points(player), 3, "cloned reserve is independent");
            WindStoneGameTests.setStone(player, Items.AIR);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertFalse(player.getPersistentData().contains("Kots3WaterState"), "removing stone clears saved reserve");
            WindStoneGameTests.setStone(player, Kots3Items.WATER_STONE.get());
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertValueEqual(points(player), 1, "new activation grants one point");
            helper.succeed();
        } finally {
            removePlayer(player);
            removePlayer(clone);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void deathClearsWaterReserveAndBonusesForBothKeepInventoryValues(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        ServerPlayer clone = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Water-Clone"));
        var rule = helper.getLevel().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean previous = rule.get();
        try {
            helper.setBlock(new BlockPos(3, 1, 1), Blocks.WATER);
            Villager target = createTarget(helper);
            for (boolean keep : new boolean[]{false, true}) {
                rule.set(keep, helper.getLevel().getServer());
                HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
                grantByResonance(player, target);
                grantByResonance(player, target);
                HANDLER.onPlayerDeath(new LivingDeathEvent(player, player.damageSources().generic()));
                helper.assertFalse(player.getPersistentData().contains("Kots3WaterState"), "death clears saved reserve");
                assertClose(helper, player.getAttributeValue(AbloomModAttributes.WATER_DMG_BONUS), 0, "death clears water damage bonus");
                assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP), 0, "death clears buildup");
                HANDLER.onPlayerClone(new PlayerEvent.Clone(clone, player, true));
                WindStoneGameTests.setStone(clone, Kots3Items.WATER_STONE.get());
                HANDLER.onPlayerTick(new PlayerTickEvent.Post(clone));
                helper.assertValueEqual(points(clone), 1, "respawn starts with one point, keepInventory=" + keep);
                HANDLER.onPlayerLogout(new PlayerEvent.PlayerLoggedOutEvent(clone));
            }
            helper.succeed();
        } finally {
            rule.set(previous, helper.getLevel().getServer());
            removePlayer(player);
            removePlayer(clone);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void waterSetCanSwapWithEveryOtherElementAndRestoreOriginalArmor(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
            for (Item otherStone : List.of(Kots3Items.FIRE_STONE.get(), Kots3Items.AIR_STONE.get(), Kots3Items.EARTH_STONE.get())) {
                WindStoneGameTests.setStone(player, Kots3Items.WATER_STONE.get());
                EQUIPMENT.onPlayerTick(new PlayerTickEvent.Post(player));
                helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(Kots3Items.WATER_ARMOR_HELMET.get()), "water helmet equipped");
                player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Kots3Items.WATER_KATANA.get()));
                WindStoneGameTests.setStone(player, otherStone);
                EQUIPMENT.onPlayerTick(new PlayerTickEvent.Post(player));
                helper.assertValueEqual(player.getInventory().countItem(Kots3Items.WATER_KATANA.get()), 0, "outgoing katanas removed");
                helper.assertTrue(player.getOffhandItem().isEmpty(), "outgoing offhand katana removed");
            }
            WindStoneGameTests.setStone(player, Kots3Items.WATER_STONE.get());
            EQUIPMENT.onPlayerTick(new PlayerTickEvent.Post(player));
            WindStoneGameTests.setStone(player, Items.AIR);
            EQUIPMENT.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "original helmet restored");
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE), "original chestplate restored");
            helper.assertValueEqual(player.getInventory().countItem(Kots3Items.WATER_KATANA.get()), 0, "all katanas removed");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void waterDeathDropsArmorOnceAndClonesKeepIndependentSavedArmor(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        ServerPlayer clone = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Water-Clone"));
        var rule = helper.getLevel().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean previous = rule.get();
        try {
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            EQUIPMENT.onPlayerTick(new PlayerTickEvent.Post(player));
            for (boolean death : new boolean[]{false, true}) {
                rule.set(death, helper.getLevel().getServer());
                EQUIPMENT.onPlayerClone(new PlayerEvent.Clone(clone, player, death));
                clone.setItemSlot(EquipmentSlot.HEAD, player.getItemBySlot(EquipmentSlot.HEAD).copy());
                EQUIPMENT.onPlayerTick(new PlayerTickEvent.Post(clone));
                helper.assertTrue(clone.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "clone restores original helmet");
                helper.assertTrue(player.getPersistentData().contains("Kots3WaterOriginalArmor"), "original saved armor remains independent");
            }
            rule.set(false, helper.getLevel().getServer());
            List<ItemEntity> drops = new ArrayList<>();
            for (Item item : List.of(Kots3Items.WATER_KATANA.get(), Kots3Items.WATER_ARMOR_HELMET.get())) {
                drops.add(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), new ItemStack(item)));
            }
            player.getInventory().clearContent();
            var death = new LivingDropsEvent(player, player.damageSources().generic(), drops, false);
            EQUIPMENT.onPlayerDeath(death);
            EQUIPMENT.onPlayerDeath(death);
            helper.assertValueEqual(drops.size(), 2, "only original armor and stone drop");
            helper.assertValueEqual(drops.stream().filter(item -> item.getItem().is(Items.IRON_HELMET)).count(), 1L, "original helmet drops once");
            helper.assertValueEqual(drops.stream().filter(item -> item.getItem().is(Kots3Items.WATER_STONE.get())).count(), 1L, "water stone drops once");
            EQUIPMENT.onPlayerClone(new PlayerEvent.Clone(clone, player, true));
            helper.assertFalse(clone.getPersistentData().contains("Kots3WaterOriginalArmor"), "dropped armor cannot be cloned");
            helper.succeed();
        } finally {
            rule.set(previous, helper.getLevel().getServer());
            removePlayer(player);
            removePlayer(clone);
        }
    }

    @GameTest(template = "empty", batch = "water_stone", skyAccess = true)
    public static void katanaTransferRestrictionsAndUntrackedEquipmentMatchOtherStones(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            ItemStack katana = player.getMainHandItem();
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            var toss = new ItemTossEvent(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), katana), player);
            EQUIPMENT.onItemToss(toss);
            helper.assertTrue(toss.isCanceled(), "katana toss cancelled");
            helper.assertValueEqual(player.getInventory().countItem(Kots3Items.WATER_KATANA.get()), 1, "katana returned");
            katana = new ItemStack(Kots3Items.WATER_KATANA.get());
            helper.assertFalse(new Slot(new SimpleContainer(1), 0, 0, 0).mayPlace(katana), "external container rejects katana");
            helper.assertTrue(new Slot(player.getInventory(), 0, 0, 0).mayPlace(katana), "player inventory accepts katana");
            player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Kots3Items.WATER_KATANA.get()));
            for (var target : List.of(new ItemFrame(player.level(), player.blockPosition(), Direction.NORTH),
                    new ArmorStand(player.level(), player.getX(), player.getY(), player.getZ()))) {
                var interact = new PlayerInteractEvent.EntityInteract(player, InteractionHand.OFF_HAND, target);
                EQUIPMENT.onEntityInteract(interact);
                helper.assertTrue(interact.isCanceled(), "decoration rejects katana");
            }
            ItemStack helmet = new ItemStack(Kots3Items.WATER_ARMOR_HELMET.get());
            ItemStack storedBoots = new ItemStack(Kots3Items.WATER_ARMOR_BOOTS.get());
            player.setItemSlot(EquipmentSlot.HEAD, helmet);
            WindStoneGameTests.setStone(player, Items.AIR);
            katana.getItem().inventoryTick(katana, player.level(), player, 0, true);
            helmet.getItem().inventoryTick(helmet, player.level(), player, 0, false);
            storedBoots.getItem().inventoryTick(storedBoots, player.level(), player, 8, false);
            helper.assertTrue(katana.isEmpty(), "untracked katana removed");
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "untracked equipped armor removed");
            helper.assertFalse(storedBoots.isEmpty(), "unequipped armor retained");
            EQUIPMENT.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
            helper.assertTrue(player.getOffhandItem().isEmpty(), "login removes stale offhand katana");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }
}
