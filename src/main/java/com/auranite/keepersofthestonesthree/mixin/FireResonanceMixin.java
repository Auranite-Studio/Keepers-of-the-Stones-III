package com.auranite.keepersofthestonesthree.mixin;

import com.auranite.abloom.util.ElementType;
import com.auranite.abloom.util.IElementalType;
import com.auranite.keepersofthestonesthree.event.FireStoneAbilityHandler;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Abloom 1.0.0-beta.40 has no resonance event; hook the two resonance completion paths. */
@Mixin(targets = "com.auranite.abloom.handler.ResonanceHandler", remap = false)
public class FireResonanceMixin {
    @Inject(method = {"applyThreshold", "triggerShattered"}, at = @At("RETURN"))
    private static void kots$awardFlamePoints(LivingEntity target, IElementalType type, float damage,
                                            float frequency, LivingEntity attacker, CallbackInfoReturnable<Float> cir) {
        if (type == ElementType.FIRE && target != null && !target.level().isClientSide) {
            FireStoneAbilityHandler.onFireResonance(attacker, target);
        }
    }
}
