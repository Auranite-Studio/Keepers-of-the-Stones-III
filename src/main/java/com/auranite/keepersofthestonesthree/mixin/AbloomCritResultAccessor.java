package com.auranite.keepersofthestonesthree.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Abloom beta.40 exposes the crit result as a package-private record. */
@Mixin(targets = "com.auranite.abloom.handler.CritResult", remap = false)
public interface AbloomCritResultAccessor {
    @Accessor("isCrit")
    boolean kots$isCritical();
}
