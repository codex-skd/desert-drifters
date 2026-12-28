package com.skd.desertdrifters.clienttest;

import com.skd.desertdrifters.entity.TumbleweedEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** T04: client and server tumbleweed positions stay close together while they roll. */
final class SyncTests {

    private SyncTests() {
    }

    static void positionSync(TestContext context, TestReport.TestEntry entry) {
        // High enough not to be hit by the rolling tumbleweeds.
        context.movePlayer(0.5D, 10.0D, 0.5D);
        context.runOnServer(() -> {
            ServerLevel level = context.level();
            context.spawnRolling(level, 0, 4.5D, 0.0D, 4.5D);
            context.spawnRolling(level, 1, -4.5D, 0.0D, 4.5D);
            context.spawnRolling(level, 2, 4.5D, 0.0D, -4.5D);
            context.spawnRolling(level, -1, -4.5D, 0.0D, -4.5D);
            context.spawnRolling(level, 0, 8.5D, 0.0D, 0.5D);
        });
        context.waitServerTicks(40);

        record ClientPosition(int id, double x, double y, double z) {
        }
        double sumHorizontal = 0.0D;
        double sumVertical = 0.0D;
        double maxHorizontal = 0.0D;
        double maxVertical = 0.0D;
        int samples = 0;
        for (int tick = 0; tick < 200; tick++) {
            List<ClientPosition> clientPositions = context.onClient(() -> {
                List<ClientPosition> list = new ArrayList<>();
                for (TumbleweedEntity tumbleweed : context.clientTumbleweeds()) {
                    list.add(new ClientPosition(
                        tumbleweed.getId(), tumbleweed.getX(), tumbleweed.getY(), tumbleweed.getZ()));
                }
                return list;
            });
            Map<Integer, Vec3> serverPositions = context.serverPositions();
            for (ClientPosition client : clientPositions) {
                Vec3 server = serverPositions.get(client.id());
                if (server == null) {
                    continue;
                }
                double dx = client.x() - server.x;
                double dz = client.z() - server.z;
                double horizontal = Math.sqrt(dx * dx + dz * dz);
                double vertical = Math.abs(client.y() - server.y);
                sumHorizontal += horizontal;
                sumVertical += vertical;
                maxHorizontal = Math.max(maxHorizontal, horizontal);
                maxVertical = Math.max(maxVertical, vertical);
                samples++;
            }
            context.waitClientTicks(1);
        }

        double meanHorizontal = samples == 0 ? 0.0D : sumHorizontal / samples;
        double meanVertical = samples == 0 ? 0.0D : sumVertical / samples;
        entry.check("horizontal mean", String.format(Locale.ROOT, "%.3f", meanHorizontal) + " blocks over "
                + samples + " samples", "<= 0.5", meanHorizontal <= 0.5D);
        entry.check("horizontal max", String.format(Locale.ROOT, "%.3f", maxHorizontal) + " blocks",
            "<= 1.5", maxHorizontal <= 1.5D);
        entry.check("sample count", samples + " samples in 200 client ticks",
            ">= 500", samples >= 500);
        entry.check("vertical mean (informative)", String.format(Locale.ROOT, "%.3f", meanVertical) + " blocks",
            "informational only, no threshold", true);
        entry.check("vertical max (informative)", String.format(Locale.ROOT, "%.3f", maxVertical) + " blocks",
            "informational only, no threshold", true);
    }
}
