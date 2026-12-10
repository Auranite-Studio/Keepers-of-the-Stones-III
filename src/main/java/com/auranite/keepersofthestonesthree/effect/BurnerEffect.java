package com.auranite.keepersofthestonesthree.effect;

import com.auranite.abloom.init.AbloomModAttributes;
import com.auranite.keepersofthestonesthree.KeepersOfTheStonesIIIMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

public class BurnerEffect extends MobEffect {
    public BurnerEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF6600);
        addAttributeModifier(AbloomModAttributes.FIRE_DMG_BONUS,
                ResourceLocation.fromNamespaceAndPath(KeepersOfTheStonesIIIMod.MODID, "burner_damage"),
                0.10, AttributeModifier.Operation.ADD_VALUE);
        addAttributeModifier(AbloomModAttributes.FIRE_RESIST_MOD,
                ResourceLocation.fromNamespaceAndPath(KeepersOfTheStonesIIIMod.MODID, "burner_resistance"),
                0.05, AttributeModifier.Operation.ADD_VALUE);
    }
}
