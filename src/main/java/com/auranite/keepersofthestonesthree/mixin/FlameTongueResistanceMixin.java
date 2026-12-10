package com.auranite.keepersofthestonesthree.mixin;

import com.auranite.abloom.util.ElementType;
import com.auranite.abloom.util.IElementalType;
import com.auranite.keepersofthestonesthree.event.FireStoneAbilityHandler;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.auranite.abloom.handler.ElementDamageAttributes", remap = false)
public class FlameTongueResistanceMixin {
    @Shadow
    static float getEventResistance(LivingEntity target, LivingEntity attacker, IElementalType type, boolean purePrismatic) {
        throw new AssertionError();
    }

    @Inject(method = "getDirectResistance", at = @At("HEAD"), cancellable = true)
    private static void kots$useTargetResistance(LivingEntity target, LivingEntity attacker, IElementalType type,
                                                CallbackInfoReturnable<Float> cir) {
        // Abloom beta.40's direct API reads the attacker's resistance. Only our stream uses
        // the event formula, so Burner protects its bearer without reducing their outgoing stream.
        if (type == ElementType.FIRE && FireStoneAbilityHandler.isApplyingFlameTongue(target, attacker)) {
            cir.setReturnValue(getEventResistance(target, attacker, type, false));
        }
    }
}
