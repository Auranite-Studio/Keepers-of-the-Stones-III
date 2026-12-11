package com.auranite.keepersofthestonesthree;

import com.auranite.abloom.handler.ElementDamageHandler;
import com.auranite.abloom.init.AbloomModAttributes;
import com.auranite.abloom.init.AbloomModEffects;
import com.auranite.abloom.registries.ElementalWeaponRegistry;
import com.auranite.abloom.util.ElementType;
import com.auranite.keepersofthestonesthree.event.ElementalStoneCuriosHandler;
import com.auranite.keepersofthestonesthree.event.WindStoneAbilityHandler;
import com.auranite.keepersofthestonesthree.item.Kots3Items;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@GameTestHolder("kots")
@PrefixGameTestTemplate(false)
public class WindStoneGameTests {
    private static final WindStoneAbilityHandler HANDLER = new WindStoneAbilityHandler();
    private static final ElementalStoneCuriosHandler EQUIPMENT = new ElementalStoneCuriosHandler();

    private static ServerPlayer createPlayer(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Wind-Test"));
        player.setPos(helper.absoluteVec(new Vec3(1.5, 1.5, 1.5)));
        player.setYRot(0);
        player.setXRot(0);
        player.setNoGravity(true);
        setStone(player, Kots3Items.AIR_STONE.get());
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Kots3Items.AIR_RAPIER.get()));
        player.getAttribute(AbloomModAttributes.CRIT_CHANCE).setBaseValue(-1);
        HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
        return player;
    }

    static void setStone(ServerPlayer player, Item stone) {
        CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("stone").orElseThrow()
                .getStacks().setStackInSlot(0, stone == Items.AIR ? ItemStack.EMPTY : new ItemStack(stone));
    }

    private static void removePlayer(ServerPlayer player) {
        HANDLER.onPlayerLogout(new PlayerEvent.PlayerLoggedOutEvent(player));
        player.discard();
    }

    private static Villager createTarget(GameTestHelper helper) {
        Villager target = helper.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 5));
        target.setNoAi(true);
        target.setNoGravity(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        target.setHealth(200);
        return target;
    }

    private static void assertClose(GameTestHelper helper, double actual, double expected, String message) {
        helper.assertTrue(Math.abs(actual - expected) < 0.0001, message + ": expected " + expected + ", was " + actual);
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true)
    public static void rapierStagesAndAccumulationUseTheActualHitElement(GameTestHelper helper) {
        var stages = ElementalWeaponRegistry.getStages(ResourceLocation.parse("kots:air_rapier"));
        helper.assertValueEqual(stages.stream().map(stage -> stage.element()).toList(),
                List.of(ElementType.PHYSICAL, ElementType.PHYSICAL, ElementType.WIND, ElementType.WIND), "stage elements");
        helper.assertValueEqual(stages.stream().map(stage -> stage.accumulation()).toList(),
                List.of(2.0F, 3.0F, 5.0F, 10.0F), "stage RP");
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            for (int stage = 1; stage <= 4; stage++) {
                target.invulnerableTime = 0;
                target.hurt(player.damageSources().playerAttack(player), 1);
                assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP),
                        stage < 3 ? 0 : 0.4, "buildup after stage " + stage);
            }
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.PHYSICAL), 5, "physical RP");
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.WIND), 19,
                    "5 RP on the triggering hit, then 10 * 1.4 = 14 RP");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true)
    public static void enchantmentOverridesDoNotFalselyTriggerWindPassive(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            player.getMainHandItem().enchant(player.level().holderOrThrow(Enchantments.FIRE_ASPECT), 1);
            Villager target = createTarget(helper);
            for (int stage = 0; stage < 4; stage++) {
                target.invulnerableTime = 0;
                target.hurt(player.damageSources().playerAttack(player), 1);
            }
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP), 0,
                    "fire override must not trigger the wind passive");
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.WIND), 0, "wind RP with fire override");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true)
    public static void stoneModifiersFollowTheSkyAndDoNotStack(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            player.getAttribute(AbloomModAttributes.RESONANCE_FREQUENCY_BONUS).setBaseValue(10);
            player.getAttribute(AbloomModAttributes.WIND_DMG_BONUS).setBaseValue(0.1);
            for (int tick = 0; tick < 20; tick++) HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_FREQUENCY_BONUS), 55, "frequency outdoors");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WIND_DMG_BONUS), 0.3, "wind bonus outdoors");
            helper.setBlock(new BlockPos(1, 4, 1), Blocks.STONE);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_FREQUENCY_BONUS), 55, "frequency underground");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WIND_DMG_BONUS), 0.1, "wind bonus underground");
            helper.setBlock(new BlockPos(1, 4, 1), Blocks.AIR);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WIND_DMG_BONUS), 0.3, "wind bonus after leaving shelter");
            setStone(player, Items.AIR);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_FREQUENCY_BONUS), 10, "base frequency after removal");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WIND_DMG_BONUS), 0.1, "base wind bonus after removal");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true)
    public static void bothWindResonancePathsExtendOnlyTheNewEffect(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            ElementDamageHandler.dealElementDamage(target, ElementType.WIND, 1, 100.0F, player, false);
            helper.assertValueEqual(target.getEffect(AbloomModEffects.WINDSWEPT).getDuration(), 340, "outdoor threshold duration");
            target.getEffect(AbloomModEffects.WINDSWEPT).tick(target, () -> {});
            target.invulnerableTime = 0;
            ElementDamageHandler.dealElementDamage(target, ElementType.WIND, 1, 100.0F, player, false);
            helper.assertValueEqual(target.getEffect(AbloomModEffects.WINDSWEPT).getDuration(), 340, "repeated resonance must not accumulate extensions");
            target.removeEffect(AbloomModEffects.WINDSWEPT);
            ElementDamageHandler.triggerShatteredResonanceExplosion(target, ElementType.WIND, 1, 0, player);
            helper.assertValueEqual(target.getEffect(AbloomModEffects.WINDSWEPT).getDuration(), 190, "outdoor shattered duration");
            target.removeEffect(AbloomModEffects.WINDSWEPT);
            helper.setBlock(new BlockPos(1, 4, 1), Blocks.STONE);
            ElementDamageHandler.triggerShatteredResonanceExplosion(target, ElementType.WIND, 1, 0, player);
            helper.assertValueEqual(target.getEffect(AbloomModEffects.WINDSWEPT).getDuration(), 150, "indoor shattered duration");
            target.removeEffect(AbloomModEffects.WINDSWEPT);
            helper.setBlock(new BlockPos(1, 4, 1), Blocks.AIR);
            setStone(player, Items.AIR);
            target.invulnerableTime = 0;
            ElementDamageHandler.dealElementDamage(target, ElementType.WIND, 1, 100.0F, player, false);
            helper.assertValueEqual(target.getEffect(AbloomModEffects.WINDSWEPT).getDuration(), 300, "duration without stone");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true)
    public static void gustDealsWindDamageAndKnockbackWithoutAdvancingStages(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            player.getAttribute(AbloomModAttributes.WIND_RESIST_MOD).setBaseValue(0.6);
            target.getAttribute(AbloomModAttributes.WIND_RESIST_MOD).setBaseValue(0.25);
            helper.assertTrue(WindStoneAbilityHandler.tryUseWindGust(player), "gust should activate");
            assertClose(helper, 200 - target.getHealth(), 6 * 2.4 * 1.2 * 0.75, "240% gust damage from a 6-damage rapier using target resistance");
            helper.assertTrue(target.getDeltaMovement().z > 0, "gust should push the target away");
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.WIND), 0, "gust wind RP");
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.PHYSICAL), 0, "gust physical RP");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP), 0.4,
                    "a successful rapier gust should trigger buildup");
            target.invulnerableTime = 0;
            target.hurt(player.damageSources().playerAttack(player), 1);
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.PHYSICAL), 3,
                    "first ordinary hit must still use stage one, with the active buildup bonus");
            helper.assertFalse(WindStoneAbilityHandler.tryUseWindGust(player), "gust must respect cooldown");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true)
    public static void gustCannotPassThroughWallsOrTriggerPassiveOnAnImmuneTarget(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            helper.setBlock(new BlockPos(1, 2, 3), Blocks.STONE);
            helper.setBlock(new BlockPos(1, 3, 3), Blocks.STONE);
            helper.assertTrue(WindStoneAbilityHandler.tryUseWindGust(player), "gust should activate against the wall");
            helper.assertValueEqual(target.getHealth(), 200.0F, "health behind wall");
            assertClose(helper, target.getDeltaMovement().lengthSqr(), 0, "knockback behind wall");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP), 0, "buildup after a miss");
            removePlayer(player);
            player = createPlayer(helper);
            helper.setBlock(new BlockPos(1, 2, 3), Blocks.AIR);
            helper.setBlock(new BlockPos(1, 3, 3), Blocks.AIR);
            target.setInvulnerable(true);
            helper.assertTrue(WindStoneAbilityHandler.tryUseWindGust(player), "gust should activate against an immune target");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP), 0,
                    "immune target must not trigger buildup");
            assertClose(helper, target.getDeltaMovement().lengthSqr(), 0, "immune target knockback");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true)
    public static void gustSkipsThePlayersOwnPet(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            var wolf = helper.spawn(EntityType.WOLF, new BlockPos(1, 1, 5));
            wolf.setNoAi(true);
            wolf.setNoGravity(true);
            wolf.tame(player);
            float health = wolf.getHealth();
            helper.assertTrue(WindStoneAbilityHandler.tryUseWindGust(player), "gust should activate");
            helper.assertValueEqual(wolf.getHealth(), health, "own pet health");
            assertClose(helper, wolf.getDeltaMovement().lengthSqr(), 0, "own pet knockback");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true, timeoutTicks = 100)
    public static void buildupExpiresAfterThreeSeconds(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        createTarget(helper);
        helper.assertTrue(WindStoneAbilityHandler.tryUseWindGust(player), "gust should activate");
        assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP), 0.4, "initial buildup");
        helper.runAfterDelay(60, () -> {
            try {
                HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
                assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP), 0,
                        "buildup at the three second boundary");
                helper.succeed();
            } finally {
                removePlayer(player);
            }
        });
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true)
    public static void reloadingAndSwappingStonesCannotResetCooldown(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            helper.assertTrue(WindStoneAbilityHandler.tryUseWindGust(player), "gust should activate");
            long deadline = player.getPersistentData().getCompound("Kots3WindState").getLong("NextGustTick");
            HANDLER.onPlayerLogout(new PlayerEvent.PlayerLoggedOutEvent(player));
            HANDLER.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
            helper.assertFalse(WindStoneAbilityHandler.tryUseWindGust(player), "relogging must preserve cooldown");
            setStone(player, Items.AIR);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertFalse(WindStoneAbilityHandler.tryUseWindGust(player), "no gust without stone");
            setStone(player, Kots3Items.AIR_STONE.get());
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertFalse(WindStoneAbilityHandler.tryUseWindGust(player), "reequipping must preserve cooldown");
            helper.assertValueEqual(player.getPersistentData().getCompound("Kots3WindState").getLong("NextGustTick"),
                    deadline, "saved gust deadline");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_FREQUENCY_BONUS), 45, "frequency after reload");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true)
    public static void changingElementsRestoresTheSameOriginalArmorInBothDirections(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
            for (Item stone : List.of(Kots3Items.AIR_STONE.get(), Kots3Items.FIRE_STONE.get(), Kots3Items.AIR_STONE.get())) {
                setStone(player, stone);
                EQUIPMENT.onPlayerTick(new PlayerTickEvent.Post(player));
                helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(stone == Kots3Items.AIR_STONE.get()
                        ? Kots3Items.AIR_ARMOR_HELMET.get() : Kots3Items.FIRE_ARMOR_HELMET.get()), "matching elemental helmet");
                helper.assertValueEqual(player.getInventory().countItem(stone == Kots3Items.AIR_STONE.get()
                        ? Kots3Items.FIRE_SWORD.get() : Kots3Items.AIR_RAPIER.get()), 0, "outgoing weapons removed");
            }
            setStone(player, Items.AIR);
            EQUIPMENT.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "original helmet after changing elements");
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE), "original chestplate after changing elements");
            helper.assertValueEqual(player.getInventory().countItem(Kots3Items.AIR_RAPIER.get()), 0, "rapiers after removal");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true)
    public static void deathClearsPassiveBonusesWhileCloningPreservesCooldown(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        ServerPlayer clone = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Wind-Clone"));
        try {
            createTarget(helper);
            helper.assertTrue(WindStoneAbilityHandler.tryUseWindGust(player), "gust should activate");
            long deadline = player.getPersistentData().getCompound("Kots3WindState").getLong("NextGustTick");
            HANDLER.onPlayerDeath(new LivingDeathEvent(player, player.damageSources().generic()));
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_FREQUENCY_BONUS), 0, "frequency after death");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.WIND_DMG_BONUS), 0, "outdoor bonus after death");
            assertClose(helper, player.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP), 0, "buildup after death");
            HANDLER.onPlayerClone(new PlayerEvent.Clone(clone, player, true));
            setStone(clone, Kots3Items.AIR_STONE.get());
            clone.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Kots3Items.AIR_RAPIER.get()));
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(clone));
            helper.assertFalse(WindStoneAbilityHandler.tryUseWindGust(clone), "death must not reset the gust cooldown");
            helper.assertValueEqual(clone.getPersistentData().getCompound("Kots3WindState").getLong("NextGustTick"),
                    deadline, "cloned gust deadline");
            assertClose(helper, clone.getAttributeValue(AbloomModAttributes.RESONANCE_ACCUMULATION_BUILDUP), 0, "clone must not inherit buildup");
            helper.succeed();
        } finally {
            removePlayer(player);
            removePlayer(clone);
        }
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true)
    public static void windDeathDropsArmorOnceAndKeepInventoryClonesPreserveIt(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        ServerPlayer clone = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Wind-Clone"));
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
                helper.assertTrue(player.getPersistentData().contains("Kots3WindOriginalArmor"), "original NBT must remain independent");
            }
            rule.set(false, helper.getLevel().getServer());
            List<ItemEntity> drops = new ArrayList<>();
            drops.add(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), new ItemStack(Kots3Items.AIR_RAPIER.get())));
            drops.add(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), new ItemStack(Kots3Items.AIR_ARMOR_HELMET.get())));
            player.getInventory().clearContent();
            var event = new LivingDropsEvent(player, player.damageSources().generic(), drops, false);
            EQUIPMENT.onPlayerDeath(event);
            EQUIPMENT.onPlayerDeath(event);
            helper.assertValueEqual(drops.size(), 2, "only one original helmet and wind stone should drop");
            helper.assertValueEqual(drops.stream().filter(item -> item.getItem().is(Items.IRON_HELMET)).count(), 1L, "original helmet drops");
            helper.assertValueEqual(drops.stream().filter(item -> item.getItem().is(Kots3Items.AIR_STONE.get())).count(), 1L, "wind stone drops");
            EQUIPMENT.onPlayerClone(new PlayerEvent.Clone(clone, player, true));
            helper.assertFalse(clone.getPersistentData().contains("Kots3WindOriginalArmor"), "dropped armor must not survive cloning");
            helper.succeed();
        } finally {
            rule.set(previous, helper.getLevel().getServer());
            removePlayer(player);
            removePlayer(clone);
        }
    }

    @GameTest(template = "empty", batch = "wind_stone", skyAccess = true)
    public static void rapierTransferRestrictionsAndUntrackedEquipmentMatchFire(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            ItemStack rapier = player.getMainHandItem();
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            var toss = new ItemTossEvent(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), rapier), player);
            EQUIPMENT.onItemToss(toss);
            helper.assertTrue(toss.isCanceled(), "rapier toss cancelled");
            helper.assertValueEqual(player.getInventory().countItem(Kots3Items.AIR_RAPIER.get()), 1, "rapier returned");
            rapier = new ItemStack(Kots3Items.AIR_RAPIER.get());
            helper.assertFalse(new Slot(new SimpleContainer(1), 0, 0, 0).mayPlace(rapier), "external container rejects rapier");
            helper.assertTrue(new Slot(player.getInventory(), 0, 0, 0).mayPlace(rapier), "player inventory accepts rapier");
            player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Kots3Items.AIR_RAPIER.get()));
            for (var target : List.of(new ItemFrame(player.level(), player.blockPosition(), Direction.NORTH),
                    new ArmorStand(player.level(), player.getX(), player.getY(), player.getZ()))) {
                var interact = new PlayerInteractEvent.EntityInteract(player, InteractionHand.OFF_HAND, target);
                EQUIPMENT.onEntityInteract(interact);
                helper.assertTrue(interact.isCanceled(), "decoration rejects rapier");
            }
            ItemStack helmet = new ItemStack(Kots3Items.AIR_ARMOR_HELMET.get());
            ItemStack storedBoots = new ItemStack(Kots3Items.AIR_ARMOR_BOOTS.get());
            player.setItemSlot(EquipmentSlot.HEAD, helmet);
            setStone(player, Items.AIR);
            rapier.getItem().inventoryTick(rapier, player.level(), player, 0, true);
            helmet.getItem().inventoryTick(helmet, player.level(), player, 0, false);
            storedBoots.getItem().inventoryTick(storedBoots, player.level(), player, 8, false);
            helper.assertTrue(rapier.isEmpty(), "untracked rapier removed without stone");
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "untracked equipped armor removed");
            helper.assertFalse(storedBoots.isEmpty(), "unequipped armor retained");
            EQUIPMENT.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
            helper.assertTrue(player.getOffhandItem().isEmpty(), "login cleans stale offhand rapier");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }
}
