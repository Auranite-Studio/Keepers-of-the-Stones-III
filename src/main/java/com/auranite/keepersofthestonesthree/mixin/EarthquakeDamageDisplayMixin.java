package com.auranite.keepersofthestonesthree.mixin;

import com.auranite.keepersofthestonesthree.event.EarthStoneAbilityHandler;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.auranite.abloom.handler.ElementDamageDisplay", remap = false)
public class EarthquakeDamageDisplayMixin {
    @ModifyExpressionValue(method = "showDamage", at = @At(value = "INVOKE", target =
            "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private static Object kots$showSeparateEarthquakeDamage(Object lastTime, @Local(argsOnly = true) LivingEntity target) {
        // The weapon number was just sent; this separate ability number must also reach the client.
        return EarthStoneAbilityHandler.isApplyingEarthquake(target) ? null : lastTime;
    }
}
