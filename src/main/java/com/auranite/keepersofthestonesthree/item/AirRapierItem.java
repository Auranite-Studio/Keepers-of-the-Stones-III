package com.auranite.keepersofthestonesthree.item;

import com.auranite.keepersofthestonesthree.event.ElementalStoneCuriosHandler;
import com.auranite.keepersofthestonesthree.event.WindStoneAbilityHandler;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

@EventBusSubscriber(modid = "kots")
public class AirRapierItem extends SwordItem {
    public static final float BASE_ATTACK_DAMAGE = 6.0F;
    public static final float BASE_ATTACK_SPEED = 2.0F;

    public AirRapierItem() {
        super(Tiers.NETHERITE, new Item.Properties().attributes(SwordItem.createAttributes(
                Tiers.NETHERITE, BASE_ATTACK_DAMAGE - 1.0F - Tiers.NETHERITE.getAttackDamageBonus(), BASE_ATTACK_SPEED - 4.0F)));
    }

    @SubscribeEvent
    public static void removeDurability(ModifyDefaultComponentsEvent event) {
        event.modify(Kots3Items.AIR_RAPIER.get(), builder -> builder.remove(DataComponents.MAX_DAMAGE));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(stack);
        if (level.isClientSide) return InteractionResultHolder.success(stack);
        return player instanceof ServerPlayer serverPlayer && WindStoneAbilityHandler.tryUseWindGust(serverPlayer)
                ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (entity instanceof ServerPlayer player && !ElementalStoneCuriosHandler.hasWindSetGranted(player)
                && !ElementalStoneCuriosHandler.hasWindStoneEquipped(player)) {
            stack.setCount(0);
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
