package com.auranite.keepersofthestonesthree.mixin;

import com.auranite.keepersofthestonesthree.event.EarthStoneAbilityHandler;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.auranite.abloom.handler.CriticalHitCalculator", remap = false)
public class EarthCriticalHitMixin {
    @Inject(method = "apply", at = @At("RETURN"))
    private static void kots$recordActualCritical(LivingEntity attacker, float damage, boolean resonance,
                                                  CallbackInfoReturnable<?> cir) {
        EarthStoneAbilityHandler.recordCritical(attacker, ((AbloomCritResultAccessor) cir.getReturnValue()).kots$isCritical());
    }
}
