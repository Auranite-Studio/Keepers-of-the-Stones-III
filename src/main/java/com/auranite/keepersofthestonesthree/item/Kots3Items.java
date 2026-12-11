
package com.auranite.keepersofthestonesthree.item;

import com.auranite.keepersofthestonesthree.KeepersOfTheStonesIIIMod;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public class Kots3Items {
    public static final DeferredRegister.Items REGISTRY = DeferredRegister.createItems(KeepersOfTheStonesIIIMod.MODID);

    public static final DeferredItem<Item> FIRE_STONE;
    public static final DeferredItem<Item> FIRE_SWORD;
    public static final DeferredItem<Item> FIRE_ARMOR_HELMET;
    public static final DeferredItem<Item> FIRE_ARMOR_CHESTPLATE;
    public static final DeferredItem<Item> FIRE_ARMOR_LEGGINGS;
    public static final DeferredItem<Item> FIRE_ARMOR_BOOTS;
    public static final DeferredItem<Item> AIR_STONE;
    public static final DeferredItem<Item> AIR_RAPIER;
    public static final DeferredItem<Item> AIR_ARMOR_HELMET;
    public static final DeferredItem<Item> AIR_ARMOR_CHESTPLATE;
    public static final DeferredItem<Item> AIR_ARMOR_LEGGINGS;
    public static final DeferredItem<Item> AIR_ARMOR_BOOTS;
    public static final DeferredItem<Item> EARTH_STONE;
    public static final DeferredItem<Item> EARTH_HAMMER;
    public static final DeferredItem<Item> EARTH_ARMOR_HELMET;
    public static final DeferredItem<Item> EARTH_ARMOR_CHESTPLATE;
    public static final DeferredItem<Item> EARTH_ARMOR_LEGGINGS;
    public static final DeferredItem<Item> EARTH_ARMOR_BOOTS;
    public static final DeferredItem<Item> WATER_STONE;
    public static final DeferredItem<Item> WATER_KATANA;
    public static final DeferredItem<Item> WATER_ARMOR_HELMET;
    public static final DeferredItem<Item> WATER_ARMOR_CHESTPLATE;
    public static final DeferredItem<Item> WATER_ARMOR_LEGGINGS;
    public static final DeferredItem<Item> WATER_ARMOR_BOOTS;

    private static final Item.Properties STONE_PROPS = new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.RARE);

    static {
        FIRE_STONE     = REGISTRY.register("fire_stone", () -> new ElementalStoneItem(STONE_PROPS, "fire", "flame_tongue"));
        FIRE_SWORD = REGISTRY.register("fire_sword", FireSwordItem::new);
        FIRE_ARMOR_HELMET = REGISTRY.register("fire_armor_helmet", FireArmorItem.Helmet::new);
        FIRE_ARMOR_CHESTPLATE = REGISTRY.register("fire_armor_chestplate", FireArmorItem.Chestplate::new);
        FIRE_ARMOR_LEGGINGS = REGISTRY.register("fire_armor_leggings", FireArmorItem.Leggings::new);
        FIRE_ARMOR_BOOTS = REGISTRY.register("fire_armor_boots", FireArmorItem.Boots::new);
        AIR_STONE = REGISTRY.register("air_stone", () -> new ElementalStoneItem(
                new Item.Properties().stacksTo(1).rarity(Rarity.RARE), "wind", "wind_gust"));
        AIR_RAPIER = REGISTRY.register("air_rapier", AirRapierItem::new);
        AIR_ARMOR_HELMET = REGISTRY.register("air_armor_helmet", AirArmorItem.Helmet::new);
        AIR_ARMOR_CHESTPLATE = REGISTRY.register("air_armor_chestplate", AirArmorItem.Chestplate::new);
        AIR_ARMOR_LEGGINGS = REGISTRY.register("air_armor_leggings", AirArmorItem.Leggings::new);
        AIR_ARMOR_BOOTS = REGISTRY.register("air_armor_boots", AirArmorItem.Boots::new);
        EARTH_STONE = REGISTRY.register("earth_stone", () -> new ElementalStoneItem(
                new Item.Properties().stacksTo(1).rarity(Rarity.RARE), "earth", "earthquake"));
        EARTH_HAMMER = REGISTRY.register("earth_hammer", EarthHammerItem::new);
        EARTH_ARMOR_HELMET = REGISTRY.register("earth_armor_helmet", EarthArmorItem.Helmet::new);
        EARTH_ARMOR_CHESTPLATE = REGISTRY.register("earth_armor_chestplate", EarthArmorItem.Chestplate::new);
        EARTH_ARMOR_LEGGINGS = REGISTRY.register("earth_armor_leggings", EarthArmorItem.Leggings::new);
        EARTH_ARMOR_BOOTS = REGISTRY.register("earth_armor_boots", EarthArmorItem.Boots::new);
        WATER_STONE = REGISTRY.register("water_stone", () -> new ElementalStoneItem(
                new Item.Properties().stacksTo(1).rarity(Rarity.RARE), "water", "healing"));
        WATER_KATANA = REGISTRY.register("water_katana", WaterKatanaItem::new);
        WATER_ARMOR_HELMET = REGISTRY.register("water_armor_helmet", WaterArmorItem.Helmet::new);
        WATER_ARMOR_CHESTPLATE = REGISTRY.register("water_armor_chestplate", WaterArmorItem.Chestplate::new);
        WATER_ARMOR_LEGGINGS = REGISTRY.register("water_armor_leggings", WaterArmorItem.Leggings::new);
        WATER_ARMOR_BOOTS = REGISTRY.register("water_armor_boots", WaterArmorItem.Boots::new);
    }

    private static DeferredItem<Item> block(DeferredHolder<Block, Block> block) {
        return block(block, new Item.Properties());
    }

    private static DeferredItem<Item> block(DeferredHolder<Block, Block> block, Item.Properties properties) {
        return REGISTRY.register(block.getId().getPath(), () -> new BlockItem(block.get(), properties));
    }
}
