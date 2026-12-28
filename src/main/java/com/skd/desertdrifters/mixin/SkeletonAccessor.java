// Derived from Tumbleweed by konwboj (LGPL v3), modified for NeoForge 1.21.1 by Stalking Dragons, 2026-12-22.
package com.skd.desertdrifters.mixin;

import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractSkeleton.class)
public interface SkeletonAccessor {

    @Invoker("getArrow")
    AbstractArrow desert_drifters$invokeGetArrow(ItemStack arrow, float velocity, @Nullable ItemStack weapon);
}
