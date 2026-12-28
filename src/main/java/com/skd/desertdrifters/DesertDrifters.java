package com.skd.desertdrifters;

import com.mojang.logging.LogUtils;
import com.skd.desertdrifters.config.DesertDriftersConfig;
import com.skd.desertdrifters.entity.ShootTumbleweedGoal;
import com.skd.desertdrifters.registry.ModEntities;
import com.skd.desertdrifters.world.TumbleweedSpawner;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(DesertDrifters.MOD_ID)
public class DesertDrifters {
    public static final String MOD_ID = "desert_drifters";
    private static final Logger LOGGER = LogUtils.getLogger();

    public DesertDrifters(IEventBus modBus, ModContainer container) {
        ModEntities.ENTITY_TYPES.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, DesertDriftersConfig.SPEC);

        NeoForge.EVENT_BUS.addListener(TumbleweedSpawner::onLevelTick);
        NeoForge.EVENT_BUS.addListener(ShootTumbleweedGoal::onEntityJoinLevel);

        LOGGER.info("Desert Drifters loaded");
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
