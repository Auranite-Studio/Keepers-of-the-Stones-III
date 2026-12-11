package com.auranite.keepersofthestonesthree.item;

import com.auranite.keepersofthestonesthree.event.ElementalStoneCuriosHandler;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.EnumMap;
import java.util.List;

@EventBusSubscriber(modid = "kots")
public abstract class WaterArmorItem extends ArmorItem {
    public static Holder<ArmorMaterial> ARMOR_MATERIAL;

    @SubscribeEvent
    public static void registerArmorMaterial(RegisterEvent event) {
        event.register(Registries.ARMOR_MATERIAL, helper -> {
            ArmorMaterial material = new ArmorMaterial(Util.make(new EnumMap<>(Type.class), armor -> {
                armor.put(Type.BOOTS, 3);
                armor.put(Type.LEGGINGS, 6);
                armor.put(Type.CHESTPLATE, 8);
                armor.put(Type.HELMET, 3);
                armor.put(Type.BODY, 8);
            }), 1, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.EMPTY), Ingredient::of,
                    List.of(new ArmorMaterial.Layer(ResourceLocation.parse("kots:water_armor"))), 0, 0);
            helper.register(ResourceLocation.parse("kots:water_armor"), material);
            ARMOR_MATERIAL = BuiltInRegistries.ARMOR_MATERIAL.wrapAsHolder(material);
        });
    }

    protected WaterArmorItem(Type type) {
        super(ARMOR_MATERIAL, type, new Item.Properties().durability(type.getDurability(37)));
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (entity instanceof ServerPlayer player && player.getItemBySlot(getEquipmentSlot()) == stack
                && !ElementalStoneCuriosHandler.hasWaterSetGranted(player)
                && !ElementalStoneCuriosHandler.hasWaterStoneEquipped(player)) {
            player.setItemSlot(getEquipmentSlot(), ItemStack.EMPTY);
        }
    }

    public static class Helmet extends WaterArmorItem {
        public Helmet() { super(Type.HELMET); }
    }

    public static class Chestplate extends WaterArmorItem {
        public Chestplate() { super(Type.CHESTPLATE); }
    }

    public static class Leggings extends WaterArmorItem {
        public Leggings() { super(Type.LEGGINGS); }
    }

    public static class Boots extends WaterArmorItem {
        public Boots() { super(Type.BOOTS); }
    }
}
