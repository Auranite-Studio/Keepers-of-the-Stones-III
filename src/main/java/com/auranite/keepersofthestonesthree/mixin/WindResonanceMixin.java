package com.auranite.keepersofthestonesthree.mixin;

import com.auranite.abloom.util.IElementalType;
import com.auranite.keepersofthestonesthree.event.WindStoneAbilityHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.auranite.abloom.handler.ResonanceHandler", remap = false)
public class WindResonanceMixin {
    @WrapOperation(method = "applyResonance", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"))
    private static boolean kots$extendWindswept(LivingEntity target, MobEffectInstance effect, Operation<Boolean> original,
                                               LivingEntity resonanceTarget, IElementalType type, float damage,
                                               float frequency, LivingEntity attacker, boolean shattered) {
        return original.call(target, WindStoneAbilityHandler.extendWindswept(effect, attacker));
    }
}
