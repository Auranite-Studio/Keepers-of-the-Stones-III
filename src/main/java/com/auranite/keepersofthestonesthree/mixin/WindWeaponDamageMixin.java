package com.auranite.keepersofthestonesthree.mixin;

import com.auranite.abloom.util.IElementalType;
import com.auranite.keepersofthestonesthree.event.WindStoneAbilityHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.auranite.abloom.handler.ElementDamageProcessor", remap = false)
public class WindWeaponDamageMixin {
    @WrapOperation(method = "doProcessLivingHurt", at = @At(value = "INVOKE", target =
            "Lcom/auranite/abloom/handler/ElementDamageAttributes;applyDamageModifiers(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;Lcom/auranite/abloom/util/IElementalType;FF)F"))
    private static float kots$recordResolvedElement(LivingEntity target, LivingEntity attacker, IElementalType type,
                                                   float damage, float resistance, Operation<Float> original,
                                                   LivingEntity eventTarget, DamageSource source, float currentDamage) {
        float result = original.call(target, attacker, type, damage, resistance);
        WindStoneAbilityHandler.recordWeaponDamage(target, source, type);
        return result;
    }
}
