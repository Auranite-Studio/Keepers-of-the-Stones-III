package com.auranite.keepersofthestonesthree.item;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.List;

public class ElementalStoneItem extends Item {
    private final String element;
    private final String ability;

    public ElementalStoneItem(Properties properties, String element, String ability) {
        super(properties);
        this.element = element;
        this.ability = ability;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        appendDescription(tooltip);
    }

    private void appendDescription(List<Component> tooltip) {
        if (FMLEnvironment.dist != Dist.CLIENT || !ClientInput.hasShiftDown()) {
            tooltip.add(Component.translatable("tooltip.kots.stone_hold_shift").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        String prefix = "tooltip.kots." + element + "_stone_";
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("tooltip.kots.stone_passive").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(prefix + "passive").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("tooltip.kots.stone_additional").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(prefix + "environment").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("tooltip.kots.stone_ability", Component.translatable("ability.kots." + ability))
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(prefix + "ability").withStyle(ChatFormatting.GRAY));
    }

    @OnlyIn(Dist.CLIENT)
    private static final class ClientInput {
        private static boolean hasShiftDown() {
            return Screen.hasShiftDown();
        }
    }
}
