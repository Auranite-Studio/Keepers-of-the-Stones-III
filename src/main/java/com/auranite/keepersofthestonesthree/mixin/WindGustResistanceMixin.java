package com.auranite.keepersofthestonesthree.mixin;

import com.auranite.abloom.util.ElementType;
import com.auranite.abloom.util.IElementalType;
import com.auranite.keepersofthestonesthree.event.WindStoneAbilityHandler;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Use the target's resistance for our ability, matching ordinary Abloom weapon attacks. */
@Mixin(targets = "com.auranite.abloom.handler.ElementDamageAttributes", remap = false)
public class WindGustResistanceMixin {
    @Shadow
    static float getEventResistance(LivingEntity target, LivingEntity attacker, IElementalType type, boolean purePrismatic) {
        throw new AssertionError();
    }

    @Inject(method = "getDirectResistance", at = @At("HEAD"), cancellable = true)
    private static void kots$useTargetResistance(LivingEntity target, LivingEntity attacker, IElementalType type,
                                                CallbackInfoReturnable<Float> cir) {
        if (type == ElementType.WIND && WindStoneAbilityHandler.isApplyingWindGust(target, attacker)) {
            cir.setReturnValue(getEventResistance(target, attacker, type, false));
        }
    }
}
