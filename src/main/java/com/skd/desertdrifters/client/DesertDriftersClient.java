package com.skd.desertdrifters.client;

import com.skd.desertdrifters.DesertDrifters;
import com.skd.desertdrifters.registry.ModEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.fml.common.Mod;

@Mod(value = DesertDrifters.MOD_ID, dist = Dist.CLIENT)
public class DesertDriftersClient {

    public DesertDriftersClient(IEventBus modBus) {
        modBus.addListener(DesertDriftersClient::registerLayerDefinition);
        modBus.addListener(DesertDriftersClient::registerEntityRenderer);
    }

    private static void registerLayerDefinition(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(TumbleweedRenderer.MAIN_LAYER, TumbleweedModel::createLayer);
    }

    private static void registerEntityRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.TUMBLEWEED.get(), TumbleweedRenderer::new);
    }
}
