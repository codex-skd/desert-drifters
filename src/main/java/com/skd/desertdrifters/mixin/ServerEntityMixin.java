// Derived from Tumbleweed by konwboj (LGPL v3), modified for NeoForge 1.21.1 by Stalking Dragons, 2026-12-22.
package com.skd.desertdrifters.mixin;

import com.skd.desertdrifters.entity.TumbleweedEntity;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

// Starting at one update interval makes the first sendChanges() also broadcast the motion (vanilla skips it at tickCount 0).
// The original also quantized the position base and sent an anchor packet for MC-170907; neither is ported here, because in
// 1.21.1 ClientboundAddEntityPacket already carries ServerEntity's position base and VecDeltaCodec rounds the same way on both sides.
@Mixin(ServerEntity.class)
public abstract class ServerEntityMixin {

    @Shadow
    private int tickCount;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void desert_drifters$startAtUpdateInterval(ServerLevel level, Entity entity, int updateInterval, boolean trackDelta, Consumer<Packet<?>> broadcast, CallbackInfo ci) {
        if (entity instanceof TumbleweedEntity) {
            tickCount = 30;
        }
    }
}
