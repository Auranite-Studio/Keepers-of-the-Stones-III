package com.auranite.keepersofthestonesthree;

import com.mojang.authlib.GameProfile;
import com.auranite.abloom.handler.ElementDamageHandler;
import com.auranite.abloom.init.AbloomModAttributes;
import com.auranite.abloom.registries.ElementalWeaponRegistry;
import com.auranite.abloom.util.ElementType;
import com.auranite.keepersofthestonesthree.effect.Kots3Effects;
import com.auranite.keepersofthestonesthree.event.FireStoneAbilityHandler;
import com.auranite.keepersofthestonesthree.event.FireStoneCuriosHandler;
import com.auranite.keepersofthestonesthree.item.Kots3Items;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.List;
import java.util.ArrayList;
import java.util.UUID;

@GameTestHolder("kots")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = "kots")
public class FireStoneGameTests {
    private static final FireStoneAbilityHandler HANDLER = new FireStoneAbilityHandler();

    @SubscribeEvent
    public static void createEmptyTemplate(ServerStartedEvent event) {
        ServerLevel level = event.getServer().overworld();
        CompoundTag template = new CompoundTag();
        ListTag size = new ListTag();
        for (int dimension : new int[]{12, 6, 12}) size.add(IntTag.valueOf(dimension));
        template.put("size", size);
        ListTag palette = new ListTag();
        CompoundTag air = new CompoundTag();
        air.putString("Name", "minecraft:air");
        palette.add(air);
        template.put("palette", palette);
        template.put("blocks", new ListTag());
        template.put("entities", new ListTag());
        level.getStructureManager().getOrCreate(ResourceLocation.fromNamespaceAndPath("kots", "empty"))
                .load(level.holderLookup(Registries.BLOCK), template);
    }

    private static ServerPlayer createPlayer(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Fire-Test"));
        var position = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1.5, 1.5));
        player.setPos(position);
        player.setYRot(0);
        player.setXRot(0);
        player.setNoGravity(true);
        CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("stone").orElseThrow()
                .getStacks().setStackInSlot(0, new ItemStack(Kots3Items.FIRE_STONE.get()));
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Kots3Items.FIRE_SWORD.get()));
        player.getAttribute(AbloomModAttributes.CRIT_CHANCE).setBaseValue(-1);
        HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
        return player;
    }

    private static int flamePoints(ServerPlayer player) {
        return player.getPersistentData().getCompound("Kots3FireState").getInt("FlamePoints");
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

    @GameTest(template = "empty", batch = "fire_stone")
    public static void swordStagesLoadedFromData(GameTestHelper helper) {
        var stages = ElementalWeaponRegistry.getStages(ResourceLocation.fromNamespaceAndPath("kots", "fire_sword"));
        helper.assertValueEqual(stages.stream().map(stage -> stage.element()).toList(),
                List.of(ElementType.PHYSICAL, ElementType.PHYSICAL, ElementType.FIRE, ElementType.FIRE), "stage elements");
        helper.assertValueEqual(stages.stream().map(stage -> stage.accumulation()).toList(),
                List.of(2.0F, 3.0F, 3.0F, 6.0F), "stage RP");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void elementalWeaponsHaveTheRequestedDamageAndAttackSpeed(GameTestHelper helper) {
        var weapons = List.of(Kots3Items.FIRE_SWORD.get(), Kots3Items.AIR_RAPIER.get(), Kots3Items.EARTH_HAMMER.get(), Kots3Items.WATER_KATANA.get());
        double[] damage = {9.0, 6.0, 12.0, 9.0};
        double[] speed = {1.6, 2.0, 0.9, 1.6};
        for (int index = 0; index < weapons.size(); index++) {
            ItemStack stack = new ItemStack(weapons.get(index));
            AttributeMap attributes = new AttributeMap(Player.createAttributes().build());
            stack.forEachModifier(EquipmentSlot.MAINHAND,
                    (attribute, modifier) -> attributes.getInstance(attribute).addTransientModifier(modifier));
            helper.assertTrue(Math.abs(attributes.getValue(Attributes.ATTACK_DAMAGE) - damage[index]) < 0.0001,
                    stack.getDescriptionId() + " equipped damage must include the player's base damage exactly once");
            helper.assertTrue(Math.abs(attributes.getValue(Attributes.ATTACK_SPEED) - speed[index]) < 0.0001,
                    stack.getDescriptionId() + " equipped attack speed");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void burningHitsAndBothResonancePathsAwardPoints(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            target.igniteForSeconds(10);
            target.hurt(player.damageSources().playerAttack(player), 1);
            helper.assertValueEqual(flamePoints(player), 4, "first burning hit");
            target.invulnerableTime = 0;
            target.hurt(player.damageSources().playerAttack(player), 1);
            helper.assertValueEqual(flamePoints(player), 4, "shared burning hit cooldown");
            target.invulnerableTime = 0;
            ElementDamageHandler.dealElementDamage(target, ElementType.FIRE, 1, 100.0F, player, false);
            helper.assertValueEqual(flamePoints(player), 6, "threshold FIRE resonance");
            ElementDamageHandler.triggerShatteredResonanceExplosion(target, ElementType.FIRE, 1, 0, player);
            helper.assertValueEqual(flamePoints(player), 8, "shattered FIRE resonance on an already burning target");
            ElementDamageHandler.triggerShatteredResonanceExplosion(target, ElementType.PHYSICAL, 1, 0, player);
            helper.assertValueEqual(flamePoints(player), 8, "non-fire resonance");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void streamDealsThreeFirePulsesWithBurnerAndTargetResistance(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            target.getAttribute(AbloomModAttributes.FIRE_RESIST_MOD).setBaseValue(0.20);
            helper.assertTrue(FireStoneAbilityHandler.tryUseFlameTongue(player), "ability should activate");
            helper.assertValueEqual(flamePoints(player), 0, "ability cost");
            helper.assertLivingEntityHasMobEffect(player, Kots3Effects.BURNER, 0);
            for (int tick = 1; tick <= 60; tick++) {
                player.tickCount = tick;
                target.invulnerableTime = 0;
                HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            }
            float expectedDamage = 9 * 5.4F * 1.10F * 0.80F;
            helper.assertTrue(Math.abs((200 - target.getHealth()) - expectedDamage) < 0.001F,
                    "Expected three 180% pulses from a 9-damage sword with +10% fire damage and the target's 20% resistance; damage was "
                            + (200 - target.getHealth()));
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.PHYSICAL), 0, "stream physical RP");
            helper.assertValueEqual(ElementDamageHandler.getElementPoints(target, ElementType.FIRE), 0, "stream fire RP");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void streamCannotPassThroughWalls(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            Villager target = createTarget(helper);
            helper.setBlock(new BlockPos(1, 3, 3), Blocks.STONE);
            helper.setBlock(new BlockPos(1, 2, 3), Blocks.STONE);
            helper.assertTrue(FireStoneAbilityHandler.tryUseFlameTongue(player), "ability should activate");
            for (int tick = 1; tick <= 60; tick++) {
                player.tickCount = tick;
                target.invulnerableTime = 0;
                HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            }
            helper.assertValueEqual(target.getHealth(), 200.0F, "target behind wall health");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void heatUsesSphericalRadiusAndDoesNotRefreshDuration(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            helper.assertTrue(FireStoneAbilityHandler.tryUseFlameTongue(player), "ability should activate");
            BlockPos corner = new BlockPos(11, 1, 11);
            helper.setBlock(corner, Blocks.LAVA);
            player.tickCount = 20;
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertLivingEntityHasMobEffect(player, Kots3Effects.BURNER, 0);
            helper.setBlock(corner, Blocks.AIR);
            BlockPos edge = new BlockPos(11, 1, 1);
            helper.setBlock(edge, Blocks.LAVA);
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertLivingEntityHasMobEffect(player, Kots3Effects.BURNER, 1);
            helper.assertTrue(Math.abs(player.getAttributeValue(AbloomModAttributes.FIRE_DMG_BONUS) - 0.20) < 0.0001,
                    "Burner II fire bonus");
            helper.assertTrue(Math.abs(player.getAttributeValue(AbloomModAttributes.FIRE_RESIST_MOD) - 0.10) < 0.0001,
                    "Burner II fire resistance");
            helper.assertValueEqual(player.getEffect(Kots3Effects.BURNER).getDuration(), 200, "original duration");
            helper.setBlock(edge, Blocks.AIR);
            player.getEffect(Kots3Effects.BURNER).tick(player, () -> {});
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertLivingEntityHasMobEffect(player, Kots3Effects.BURNER, 0);
            helper.assertValueEqual(player.getEffect(Kots3Effects.BURNER).getDuration(), 199, "duration after downgrade");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void reloadingStateAndRemovingStonePreserveTheEquipmentLifecycle(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            FireStoneCuriosHandler equipment = new FireStoneCuriosHandler();
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            equipment.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(Kots3Items.FIRE_ARMOR_HELMET.get()),
                    "equipping the stone should grant fire armor");
            helper.assertTrue(FireStoneAbilityHandler.tryUseFlameTongue(player), "ability should activate");
            HANDLER.onPlayerLogout(new PlayerEvent.PlayerLoggedOutEvent(player));
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertValueEqual(flamePoints(player), 0, "saved balance after reloading player state");
            helper.assertFalse(FireStoneAbilityHandler.tryUseFlameTongue(player), "reload must not grant another charge");
            CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("stone").orElseThrow()
                    .getStacks().setStackInSlot(0, ItemStack.EMPTY);
            equipment.onPlayerTick(new PlayerTickEvent.Post(player));
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET),
                    "removing the stone should restore original armor");
            helper.assertFalse(player.hasEffect(Kots3Effects.BURNER), "removing the stone should clear Burner");
            helper.assertFalse(player.getPersistentData().contains("Kots3FireState"), "inactive combat state should be removed");
            CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("stone").orElseThrow()
                    .getStacks().setStackInSlot(0, new ItemStack(Kots3Items.FIRE_STONE.get()));
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertValueEqual(flamePoints(player), 3, "a new stone activation should grant three points");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void netherGrantsBurnerTwoWithoutNearbyHeat(GameTestHelper helper) {
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        ServerPlayer player = FakePlayerFactory.get(nether, new GameProfile(UUID.randomUUID(), "Kots-Nether-Test"));
        try {
            player.setPos(0.5, 250.5, 0.5);
            CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("stone").orElseThrow()
                    .getStacks().setStackInSlot(0, new ItemStack(Kots3Items.FIRE_STONE.get()));
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Kots3Items.FIRE_SWORD.get()));
            helper.assertTrue(FireStoneAbilityHandler.tryUseFlameTongue(player), "ability should activate in the Nether");
            helper.assertLivingEntityHasMobEffect(player, Kots3Effects.BURNER, 1);
            helper.assertValueEqual(player.getEffect(Kots3Effects.BURNER).getDuration(), 200, "Burner duration in the Nether");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void heatSearchCrossesChunkAndSectionBoundaries(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        ServerLevel level = helper.getLevel();
        BlockPos center = player.blockPosition();
        center = new BlockPos((center.getX() & ~15) + 15, (center.getY() & ~15) + 15, (center.getZ() & ~15) + 15);
        BlockPos heat = center.offset(1, 1, 1);
        BlockState original = level.getBlockState(heat);
        try {
            player.setPos(center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5);
            level.setBlockAndUpdate(heat, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, false));
            helper.assertTrue(FireStoneAbilityHandler.tryUseFlameTongue(player), "ability should activate");
            helper.assertLivingEntityHasMobEffect(player, Kots3Effects.BURNER, 0);
            player.tickCount = 20;
            level.setBlockAndUpdate(heat, Blocks.CAMPFIRE.defaultBlockState());
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertLivingEntityHasMobEffect(player, Kots3Effects.BURNER, 1);
            level.setBlockAndUpdate(heat, Blocks.AIR.defaultBlockState());
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertLivingEntityHasMobEffect(player, Kots3Effects.BURNER, 0);
            level.setBlockAndUpdate(heat, Blocks.LAVA.defaultBlockState());
            HANDLER.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertLivingEntityHasMobEffect(player, Kots3Effects.BURNER, 1);
            helper.succeed();
        } finally {
            level.setBlockAndUpdate(heat, original);
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void deathDropsOriginalArmorOnlyOnce(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        ServerPlayer clone = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Clone-Test"));
        FireStoneCuriosHandler equipment = new FireStoneCuriosHandler();
        GameRules.BooleanValue keepInventory = helper.getLevel().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean originalRule = keepInventory.get();
        try {
            keepInventory.set(false, helper.getLevel().getServer());
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            equipment.onPlayerTick(new PlayerTickEvent.Post(player));
            // By LivingDropsEvent the inventory may already have been emptied by vanilla.
            List<ItemEntity> drops = new ArrayList<>();
            drops.add(new ItemEntity(helper.getLevel(), player.getX(), player.getY(), player.getZ(),
                    player.getItemBySlot(EquipmentSlot.HEAD).copy()));
            drops.add(new ItemEntity(helper.getLevel(), player.getX(), player.getY(), player.getZ(),
                    new ItemStack(Kots3Items.FIRE_SWORD.get())));
            player.getInventory().clearContent();
            LivingDropsEvent event = new LivingDropsEvent(player, player.damageSources().generic(), drops, false);
            equipment.onPlayerDeath(event);
            helper.assertValueEqual(drops.stream().filter(item -> item.getItem().is(Items.IRON_HELMET)).count(),
                    1L, "original helmet drop count");
            helper.assertValueEqual(drops.stream().filter(item -> item.getItem().is(Kots3Items.FIRE_STONE.get())).count(),
                    1L, "fire stone drop count");
            helper.assertValueEqual(drops.size(), 2, "only the original helmet and stone should drop");
            helper.assertFalse(player.getPersistentData().contains("Kots3OriginalArmor"), "dropped armor must leave saved state");
            equipment.onPlayerDeath(event);
            helper.assertValueEqual(drops.size(), 2, "repeated cleanup must not duplicate drops");
            equipment.onPlayerClone(new PlayerEvent.Clone(clone, player, true));
            equipment.onPlayerTick(new PlayerTickEvent.Post(clone));
            helper.assertTrue(clone.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "respawning must not duplicate the dropped helmet");
            helper.assertFalse(clone.getPersistentData().contains("Kots3FireSetGranted"), "respawn should not retain the granted flag");
            helper.succeed();
        } finally {
            keepInventory.set(originalRule, helper.getLevel().getServer());
            removePlayer(player);
            removePlayer(clone);
        }
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void cloningPreservesArmorWhenInventoryIsKeptOrPlayerReturnsFromEnd(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        ServerPlayer clone = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Kots-Clone-Test"));
        FireStoneCuriosHandler equipment = new FireStoneCuriosHandler();
        GameRules.BooleanValue keepInventory = helper.getLevel().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean originalRule = keepInventory.get();
        try {
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            equipment.onPlayerTick(new PlayerTickEvent.Post(player));
            for (boolean wasDeath : new boolean[]{true, false}) {
                keepInventory.set(wasDeath, helper.getLevel().getServer());
                if (wasDeath) {
                    List<ItemEntity> drops = new ArrayList<>();
                    equipment.onPlayerDeath(new LivingDropsEvent(player, player.damageSources().generic(), drops, false));
                    helper.assertTrue(drops.isEmpty(), "keepInventory should preserve the equipment without drops");
                    helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(Kots3Items.FIRE_ARMOR_HELMET.get()),
                            "keepInventory should preserve equipped fire armor");
                }
                equipment.onPlayerClone(new PlayerEvent.Clone(clone, player, wasDeath));
                clone.setItemSlot(EquipmentSlot.HEAD, player.getItemBySlot(EquipmentSlot.HEAD).copy());
                helper.assertTrue(clone.getPersistentData().getBoolean("Kots3FireSetGranted"), "clone should retain equipment state");
                equipment.onPlayerTick(new PlayerTickEvent.Post(clone));
                helper.assertTrue(clone.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET),
                        "removing the stone after cloning should restore the original helmet");
                helper.assertTrue(player.getPersistentData().contains("Kots3OriginalArmor"), "clone state must be an independent copy");
            }
            helper.succeed();
        } finally {
            keepInventory.set(originalRule, helper.getLevel().getServer());
            removePlayer(player);
            removePlayer(clone);
        }
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void removingStoneCleansAllSwordsAndLoginRepairsStaleEquipment(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        FireStoneCuriosHandler equipment = new FireStoneCuriosHandler();
        try {
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            equipment.onPlayerTick(new PlayerTickEvent.Post(player));
            player.getInventory().setItem(8, new ItemStack(Kots3Items.FIRE_SWORD.get()));
            player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Kots3Items.FIRE_SWORD.get()));
            CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("stone").orElseThrow()
                    .getStacks().setStackInSlot(0, ItemStack.EMPTY);
            equipment.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertValueEqual(player.getInventory().countItem(Kots3Items.FIRE_SWORD.get()), 0, "all swords should be removed");
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "original helmet should be restored");
            equipment.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "repeated inactive ticks should preserve ordinary armor");
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Kots3Items.FIRE_ARMOR_HELMET.get()));
            player.getInventory().setItem(8, new ItemStack(Kots3Items.FIRE_SWORD.get()));
            equipment.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "login should remove stale fire armor");
            helper.assertValueEqual(player.getInventory().countItem(Kots3Items.FIRE_SWORD.get()), 0, "login should remove stale swords");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void equipmentCreatedWithoutGrantIsRemovedWhenNoStoneIsEquipped(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        try {
            ItemStack sword = player.getMainHandItem();
            ItemStack helmet = new ItemStack(Kots3Items.FIRE_ARMOR_HELMET.get());
            ItemStack storedBoots = new ItemStack(Kots3Items.FIRE_ARMOR_BOOTS.get());
            player.setItemSlot(EquipmentSlot.HEAD, helmet);
            player.getInventory().setItem(8, storedBoots);
            sword.getItem().inventoryTick(sword, player.level(), player, 0, true);
            helmet.getItem().inventoryTick(helmet, player.level(), player, 0, false);
            helper.assertFalse(sword.isEmpty(), "a sword with an equipped stone should remain available");
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD) == helmet, "armor with an equipped stone should remain equipped");
            CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("stone").orElseThrow()
                    .getStacks().setStackInSlot(0, ItemStack.EMPTY);
            sword.getItem().inventoryTick(sword, player.level(), player, 0, true);
            helmet.getItem().inventoryTick(helmet, player.level(), player, 0, false);
            storedBoots.getItem().inventoryTick(storedBoots, player.level(), player, 8, false);
            helper.assertTrue(sword.isEmpty(), "a sword created without a grant should disappear without the stone");
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "untracked equipped fire armor should be removed");
            helper.assertFalse(storedBoots.isEmpty(), "unequipped fire armor should remain in inventory");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }

    @GameTest(template = "empty", batch = "fire_stone")
    public static void swordCannotBeTossedOrPlacedInExternalContainers(GameTestHelper helper) {
        ServerPlayer player = createPlayer(helper);
        FireStoneCuriosHandler equipment = new FireStoneCuriosHandler();
        try {
            ItemStack sword = player.getMainHandItem().copy();
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            ItemEntity dropped = new ItemEntity(helper.getLevel(), player.getX(), player.getY(), player.getZ(), sword);
            ItemTossEvent toss = new ItemTossEvent(dropped, player);
            equipment.onItemToss(toss);
            helper.assertTrue(toss.isCanceled(), "sword toss should be cancelled");
            helper.assertValueEqual(player.getInventory().countItem(Kots3Items.FIRE_SWORD.get()), 1, "tossed sword should return to inventory");
            sword = new ItemStack(Kots3Items.FIRE_SWORD.get());
            helper.assertFalse(new Slot(new SimpleContainer(1), 0, 0, 0).mayPlace(sword), "external container should reject the sword");
            helper.assertTrue(new Slot(player.getInventory(), 0, 0, 0).mayPlace(sword), "player inventory should accept the sword");
            player.setItemSlot(EquipmentSlot.MAINHAND, sword);
            PlayerInteractEvent.EntityInteract frame = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND,
                    new ItemFrame(helper.getLevel(), player.blockPosition(), Direction.NORTH));
            equipment.onEntityInteract(frame);
            helper.assertTrue(frame.isCanceled(), "item frame should reject the sword");
            PlayerInteractEvent.EntityInteract stand = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND,
                    new ArmorStand(helper.getLevel(), player.getX(), player.getY(), player.getZ()));
            equipment.onEntityInteract(stand);
            helper.assertTrue(stand.isCanceled(), "armor stand should reject the sword");
            helper.succeed();
        } finally {
            removePlayer(player);
        }
    }
}
