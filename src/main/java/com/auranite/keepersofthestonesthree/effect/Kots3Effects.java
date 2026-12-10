package com.auranite.keepersofthestonesthree.effect;

import com.auranite.keepersofthestonesthree.KeepersOfTheStonesIIIMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public class Kots3Effects {
    public static final DeferredRegister<MobEffect> REGISTRY = DeferredRegister.create(Registries.MOB_EFFECT, KeepersOfTheStonesIIIMod.MODID);
    public static final DeferredHolder<MobEffect, MobEffect> BURNER = REGISTRY.register("burner", BurnerEffect::new);
}
