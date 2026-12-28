package com.skd.desertdrifters.registry;

import com.skd.desertdrifters.DesertDrifters;
import com.skd.desertdrifters.entity.TumbleweedEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Entity type registry for Desert Drifters.
 */
public final class ModEntities {

    private ModEntities() {
    }

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
        DeferredRegister.create(Registries.ENTITY_TYPE, DesertDrifters.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<TumbleweedEntity>> TUMBLEWEED =
        ENTITY_TYPES.register("tumbleweed", () -> EntityType.Builder
            .<TumbleweedEntity>of(TumbleweedEntity::new, MobCategory.MISC)
            .clientTrackingRange(10)
            .setUpdateInterval(30)
            .setShouldReceiveVelocityUpdates(true)
            .build("tumbleweed"));
}
