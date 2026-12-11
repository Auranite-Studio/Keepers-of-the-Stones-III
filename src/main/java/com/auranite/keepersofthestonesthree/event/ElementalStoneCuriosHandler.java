package com.auranite.keepersofthestonesthree.event;

import com.auranite.keepersofthestonesthree.item.Kots3Items;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/** Reconciles all stone sets in two passes, so changing elements never saves elemental armor. */
public class ElementalStoneCuriosHandler {
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final String[] SLOT_NAMES = {"Head", "Chest", "Legs", "Feet"};

    private enum StoneSet {
        FIRE("Kots3FireSetGranted", "Kots3OriginalArmor", Kots3Items.FIRE_STONE, Kots3Items.FIRE_SWORD,
                Kots3Items.FIRE_ARMOR_HELMET, Kots3Items.FIRE_ARMOR_CHESTPLATE,
                Kots3Items.FIRE_ARMOR_LEGGINGS, Kots3Items.FIRE_ARMOR_BOOTS),
        WIND("Kots3WindSetGranted", "Kots3WindOriginalArmor", Kots3Items.AIR_STONE, Kots3Items.AIR_RAPIER,
                Kots3Items.AIR_ARMOR_HELMET, Kots3Items.AIR_ARMOR_CHESTPLATE,
                Kots3Items.AIR_ARMOR_LEGGINGS, Kots3Items.AIR_ARMOR_BOOTS),
        EARTH("Kots3EarthSetGranted", "Kots3EarthOriginalArmor", Kots3Items.EARTH_STONE, Kots3Items.EARTH_HAMMER,
                Kots3Items.EARTH_ARMOR_HELMET, Kots3Items.EARTH_ARMOR_CHESTPLATE,
                Kots3Items.EARTH_ARMOR_LEGGINGS, Kots3Items.EARTH_ARMOR_BOOTS),
        WATER("Kots3WaterSetGranted", "Kots3WaterOriginalArmor", Kots3Items.WATER_STONE, Kots3Items.WATER_KATANA,
                Kots3Items.WATER_ARMOR_HELMET, Kots3Items.WATER_ARMOR_CHESTPLATE,
                Kots3Items.WATER_ARMOR_LEGGINGS, Kots3Items.WATER_ARMOR_BOOTS);

        final String grantedTag;
        final String armorTag;
        final Supplier<Item> stone;
        final Supplier<Item> weapon;
        final List<Supplier<Item>> armor;

        StoneSet(String grantedTag, String armorTag, Supplier<Item> stone, Supplier<Item> weapon,
                 Supplier<Item> helmet, Supplier<Item> chestplate, Supplier<Item> leggings, Supplier<Item> boots) {
            this.grantedTag = grantedTag;
            this.armorTag = armorTag;
            this.stone = stone;
            this.weapon = weapon;
            this.armor = List.of(helmet, chestplate, leggings, boots);
        }

        boolean isArmor(ItemStack stack) {
            return !stack.isEmpty() && armor.stream().anyMatch(item -> stack.is(item.get()));
        }
    }

    public static boolean hasFireSetGranted(ServerPlayer player) {
        return player.getPersistentData().getBoolean(StoneSet.FIRE.grantedTag);
    }

    public static boolean hasWindSetGranted(ServerPlayer player) {
        return player.getPersistentData().getBoolean(StoneSet.WIND.grantedTag);
    }

    public static boolean hasEarthSetGranted(ServerPlayer player) {
        return player.getPersistentData().getBoolean(StoneSet.EARTH.grantedTag);
    }

    public static boolean hasWaterSetGranted(ServerPlayer player) {
        return player.getPersistentData().getBoolean(StoneSet.WATER.grantedTag);
    }

    public static boolean hasFireStoneEquipped(ServerPlayer player) {
        return hasStoneEquipped(player, StoneSet.FIRE);
    }

    public static boolean hasWindStoneEquipped(ServerPlayer player) {
        return hasStoneEquipped(player, StoneSet.WIND);
    }

    public static boolean hasEarthStoneEquipped(ServerPlayer player) {
        return hasStoneEquipped(player, StoneSet.EARTH);
    }

    public static boolean hasWaterStoneEquipped(ServerPlayer player) {
        return hasStoneEquipped(player, StoneSet.WATER);
    }

    private static boolean hasStoneEquipped(ServerPlayer player, StoneSet set) {
        return CuriosApi.getCuriosInventory(player).flatMap(handler -> handler.getStacksHandler("stone"))
                .map(handler -> {
                    var stacks = handler.getStacks();
                    for (int slot = 0; slot < stacks.getSlots(); slot++) {
                        if (stacks.getStackInSlot(slot).is(set.stone.get())) return true;
                    }
                    return false;
                }).orElse(false);
    }

    public static boolean isBoundWeapon(ItemStack stack) {
        return stack.is(Kots3Items.FIRE_SWORD.get()) || stack.is(Kots3Items.AIR_RAPIER.get())
                || stack.is(Kots3Items.EARTH_HAMMER.get()) || stack.is(Kots3Items.WATER_KATANA.get());
    }

    @SubscribeEvent
    public void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if ((event.getTarget() instanceof ItemFrame || event.getTarget() instanceof ArmorStand)
                && (isBoundWeapon(event.getEntity().getMainHandItem())
                || isBoundWeapon(event.getEntity().getOffhandItem()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onItemToss(ItemTossEvent event) {
        if (!event.getEntity().level().isClientSide && isBoundWeapon(event.getEntity().getItem())) {
            ItemStack stack = event.getEntity().getItem();
            event.setCanceled(true);
            event.getEntity().discard();
            if (event.getPlayer() instanceof ServerPlayer player) {
                player.getInventory().add(stack);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;

        // Always restore an outgoing set before saving the armor for an incoming set.
        for (StoneSet set : StoneSet.values()) {
            if (!hasStoneEquipped(player, set) && hasSetState(player, set)) removeSet(player, set);
        }
        for (StoneSet set : StoneSet.values()) {
            if (hasStoneEquipped(player, set)) grantSet(player, set);
        }
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (StoneSet set : StoneSet.values()) {
            if (!hasStoneEquipped(player, set)) removeSet(player, set);
        }
        for (StoneSet set : StoneSet.values()) {
            if (!hasStoneEquipped(player, set)) continue;
            CompoundTag data = player.getPersistentData();
            if (data.getBoolean(set.grantedTag) && !data.contains(set.armorTag) && hasArmorEquipped(player, set)) {
                removeArmor(player, set);
                data.remove(set.grantedTag);
            }
            grantSet(player, set);
        }
    }

    @SubscribeEvent
    public void onPlayerDeath(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;

        CompoundTag data = player.getPersistentData();
        Collection<ItemEntity> drops = event.getDrops();
        for (StoneSet set : StoneSet.values()) {
            drops.removeIf(item -> set.isArmor(item.getItem()) || item.getItem().is(set.weapon.get()));
            dropStone(player, set, drops);
            CompoundTag armor = data.getCompound(set.armorTag);
            for (String slotName : SLOT_NAMES) {
                if (!armor.contains(slotName)) continue;
                ItemStack original = ItemStack.parse(player.level().registryAccess(), armor.getCompound(slotName))
                        .orElse(ItemStack.EMPTY);
                if (!original.isEmpty()) {
                    drops.add(new ItemEntity(player.level(), player.getX(), player.getY() + 0.5,
                            player.getZ(), original));
                }
            }
            removeArmor(player, set);
            removeWeapon(player, set);
            // Saved armor is consumed here, even if vanilla already emptied the inventory.
            data.remove(set.armorTag);
            data.remove(set.grantedTag);
        }
    }

    private static void dropStone(ServerPlayer player, StoneSet set, Collection<ItemEntity> drops) {
        CuriosApi.getCuriosInventory(player).flatMap(handler -> handler.getStacksHandler("stone"))
                .ifPresent(handler -> {
                    var stacks = handler.getStacks();
                    for (int slot = 0; slot < stacks.getSlots(); slot++) {
                        ItemStack stack = stacks.getStackInSlot(slot);
                        if (stack.is(set.stone.get())) {
                            drops.add(new ItemEntity(player.level(), player.getX(), player.getY(),
                                    player.getZ(), stack.copy()));
                            stacks.setStackInSlot(slot, ItemStack.EMPTY);
                        }
                    }
                });
    }

    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        if (!(event.getOriginal() instanceof ServerPlayer original)
                || !(event.getEntity() instanceof ServerPlayer clone)) return;
        boolean preserve = !event.isWasDeath()
                || original.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY);
        for (StoneSet set : StoneSet.values()) {
            clone.getPersistentData().remove(set.grantedTag);
            clone.getPersistentData().remove(set.armorTag);
            if (!preserve) continue;
            CompoundTag oldData = original.getPersistentData();
            if (oldData.contains(set.grantedTag)) {
                clone.getPersistentData().putBoolean(set.grantedTag, oldData.getBoolean(set.grantedTag));
            }
            if (oldData.contains(set.armorTag)) {
                clone.getPersistentData().put(set.armorTag, oldData.getCompound(set.armorTag).copy());
            }
        }
    }

    private static boolean hasSetState(ServerPlayer player, StoneSet set) {
        return player.getPersistentData().getBoolean(set.grantedTag)
                || player.getPersistentData().contains(set.armorTag);
    }

    private static void grantSet(ServerPlayer player, StoneSet set) {
        CompoundTag data = player.getPersistentData();
        if (data.getBoolean(set.grantedTag)) return;
        if (hasArmorEquipped(player, set)) {
            data.putBoolean(set.grantedTag, true);
            return;
        }
        CompoundTag armor = new CompoundTag();
        for (int slot = 0; slot < ARMOR_SLOTS.length; slot++) {
            ItemStack original = player.getItemBySlot(ARMOR_SLOTS[slot]);
            if (!original.isEmpty() && !set.isArmor(original)) {
                armor.put(SLOT_NAMES[slot], original.save(player.level().registryAccess()));
            }
        }
        data.put(set.armorTag, armor);
        data.putBoolean(set.grantedTag, true);
        for (int slot = 0; slot < ARMOR_SLOTS.length; slot++) {
            player.setItemSlot(ARMOR_SLOTS[slot], createBoundStack(player, set.armor.get(slot).get()));
        }
        player.getInventory().add(createBoundStack(player, set.weapon.get()));
    }

    private static ItemStack createBoundStack(ServerPlayer player, Item item) {
        ItemStack stack = new ItemStack(item);
        stack.enchant(player.level().holderOrThrow(Enchantments.BINDING_CURSE), 1);
        stack.enchant(player.level().holderOrThrow(Enchantments.VANISHING_CURSE), 1);
        return stack;
    }

    private static void removeSet(ServerPlayer player, StoneSet set) {
        removeArmor(player, set);
        CompoundTag data = player.getPersistentData();
        if (data.contains(set.armorTag)) {
            CompoundTag armor = data.getCompound(set.armorTag);
            for (int slot = 0; slot < ARMOR_SLOTS.length; slot++) {
                ItemStack restored = armor.contains(SLOT_NAMES[slot])
                        ? ItemStack.parse(player.level().registryAccess(), armor.getCompound(SLOT_NAMES[slot]))
                                .orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
                player.setItemSlot(ARMOR_SLOTS[slot], restored);
            }
        }
        data.remove(set.armorTag);
        data.remove(set.grantedTag);
        removeWeapon(player, set);
    }

    private static void removeArmor(ServerPlayer player, StoneSet set) {
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (set.isArmor(player.getItemBySlot(slot))) player.setItemSlot(slot, ItemStack.EMPTY);
        }
    }

    private static boolean hasArmorEquipped(Player player, StoneSet set) {
        for (ItemStack stack : player.getArmorSlots()) {
            if (set.isArmor(stack)) return true;
        }
        return false;
    }

    private static void removeWeapon(ServerPlayer player, StoneSet set) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(set.weapon.get())) {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
            }
        }
    }
}
