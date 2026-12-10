package com.auranite.keepersofthestonesthree.mixin;

import com.auranite.abloom.registries.ElementalWeaponRegistry;
import com.auranite.abloom.util.IElementalType;
import com.auranite.keepersofthestonesthree.event.EarthStoneAbilityHandler;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.auranite.abloom.handler.ElementDamageProcessor", remap = false)
public class EarthDamageMixin {
    @WrapMethod(method = "doProcessLivingHurt")
    private static float kots$trackEarthAttack(LivingEntity target, DamageSource source, float damage, Operation<Float> original) {
        return EarthStoneAbilityHandler.trackWeaponDamage(target, source, () -> original.call(target, source, damage));
    }

    @WrapMethod(method = "dealElementDamage")
    private static void kots$trackDirectCritical(Entity target, IElementalType type, float damage, float accumulation,
                                                Entity attacker, boolean bypassKnockback, Operation<Void> original) {
        EarthStoneAbilityHandler.trackDirectDamage(target, attacker,
                () -> original.call(target, type, damage, accumulation, attacker, bypassKnockback));
    }

    @WrapOperation(method = "doProcessLivingHurt", at = @At(value = "INVOKE", target =
            "Lcom/auranite/abloom/handler/WeaponStageTracker;nextStage(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;)Lcom/auranite/abloom/registries/ElementalWeaponRegistry$StageData;"))
    private static ElementalWeaponRegistry.StageData kots$trackHammerStage(LivingEntity attacker, LivingEntity target,
                                                                         DamageSource source,
                                                                         Operation<ElementalWeaponRegistry.StageData> original) {
        var stage = original.call(attacker, target, source);
        EarthStoneAbilityHandler.recordStage(stage);
        return stage;
    }
}
