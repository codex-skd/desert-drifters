package com.skd.desertdrifters.clienttest;

import com.skd.desertdrifters.client.TumbleweedRenderer;
import com.skd.desertdrifters.entity.TumbleweedEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** T01 to T03: rendering, rolling/flexing and the fade-out behavior. */
final class VisualTests {

    private VisualTests() {
    }

    private static final String FMT = "%.3f";

    private static String fmt(double value) {
        return String.format(Locale.ROOT, FMT, value);
    }

    /** T01: five still tumbleweeds of every size render, sync their size and are visible. */
    static void renderSizes(TestContext context, TestReport.TestEntry entry) {
        Minecraft minecraft = context.minecraft;
        context.runOnClient(() -> minecraft.options.hideGui = true);
        context.movePlayer(0.5D, 0.0D, 0.5D);
        context.runOnServer(() -> {
            ServerPlayer player = context.serverPlayer();
            player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(0.5D, 0.4D, 8.5D));
        });
        context.waitClientTicks(20);

        // Two shots of the same empty scene measure how much it changes by itself.
        TestContext.Shot control = context.screenshot("control");

        TestContext.Shot before = context.screenshot("before");

        context.runOnServer(() -> {
            ServerLevel level = context.level();
            for (int size = -2; size <= 2; size++) {
                context.spawnStill(level, size, true, 0.5D + size * 3.0D, 0.0D, 8.5D);
            }
        });
        context.waitServerTicks(60);
        TestContext.Shot sizes = context.screenshot("sizes");

        record ClientSnapshot(int id, int size, double boxWidth, boolean tumbleweedRenderer) {
        }
        List<ClientSnapshot> snapshots = context.onClient(() -> {
            List<ClientSnapshot> list = new ArrayList<>();
            for (TumbleweedEntity entity : context.clientTumbleweeds()) {
                list.add(new ClientSnapshot(
                    entity.getId(),
                    entity.getSize(),
                    entity.getBbWidth(),
                    minecraft.getEntityRenderDispatcher().getRenderer(entity) instanceof TumbleweedRenderer));
            }
            return list;
        });
        Map<Integer, Integer> serverSizes = context.onServer(() -> {
            Map<Integer, Integer> byId = new HashMap<>();
            for (TumbleweedEntity entity : context.tumbleweeds(context.level())) {
                byId.put(entity.getId(), entity.getSize());
            }
            return byId;
        });

        int rendererOk = 0;
        int sizeMismatches = 0;
        double maxBoxDeviation = 0.0D;
        for (ClientSnapshot snapshot : snapshots) {
            if (snapshot.tumbleweedRenderer()) {
                rendererOk++;
            }
            Integer serverSize = serverSizes.get(snapshot.id());
            if (serverSize == null || serverSize != snapshot.size()) {
                sizeMismatches++;
                continue;
            }
            double expectedWidth = 0.75D + snapshot.size() / 8.0D;
            maxBoxDeviation = Math.max(maxBoxDeviation, Math.abs(snapshot.boxWidth() - expectedWidth));
        }

        entry.check("client renderer", rendererOk + "/" + snapshots.size() + " entities use TumbleweedRenderer",
            "5/5", snapshots.size() == 5 && rendererOk == 5);
        entry.check("size sync", sizeMismatches + " of " + snapshots.size() + " entities differ between client and server",
            "0 mismatches", sizeMismatches == 0 && snapshots.size() == 5);
        entry.check("bounding box width", "max deviation " + fmt(maxBoxDeviation) + " from 0.75 + size/8",
            "<= 0.01", maxBoxDeviation <= 0.01D);

        int differing = TestContext.Shot.differingPixels(before, sizes);
        int noise = TestContext.Shot.differingPixels(control, before);
        entry.check("pixel difference", differing + " pixels differ with the tumbleweeds, " + noise + " without them",
            "at least 300 more than without them", differing >= noise + 300);

        int magentaBefore = TestContext.Shot.magentaPixels(before);
        int magentaSizes = TestContext.Shot.magentaPixels(sizes);
        entry.check("missing-texture magenta", "before " + magentaBefore + " px, sizes " + magentaSizes + " px",
            "0 px in both", magentaBefore == 0 && magentaSizes == 0);

        context.runOnClient(() -> minecraft.options.hideGui = false);
    }

    /** T02: a rolling tumbleweed rotates and squashes on landing. */
    static void rollAndSquash(TestContext context, TestReport.TestEntry entry) {
        Minecraft minecraft = context.minecraft;
        context.movePlayer(0.5D, 0.0D, 0.5D);
        context.runOnServer(() -> {
            ServerPlayer player = context.serverPlayer();
            player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(8.5D, 0.4D, 8.5D));
        });
        int entityId = context.onServer(() ->
            context.spawnRolling(context.level(), 0, 8.5D, 0.25D, 8.5D).getId());

        record Sample(Quaternionf quat, float stretch) {
        }
        List<Sample> samples = new ArrayList<>();
        for (int tick = 0; tick < 80; tick++) {
            int currentTick = tick;
            samples.add(context.onClient(() -> {
                Entity entity = minecraft.level.getEntity(entityId);
                if (!(entity instanceof TumbleweedEntity tumbleweed) || tumbleweed.quat == null) {
                    throw new IllegalStateException("Tumbleweed " + entityId + " is missing on the client");
                }
                return new Sample(new Quaternionf(tumbleweed.quat), tumbleweed.stretch);
            }));
            if (currentTick % 20 == 19) {
                context.screenshot("roll_" + (currentTick / 20 + 1));
            }
            context.waitClientTicks(1);
        }

        Quaternionf first = samples.get(0).quat();
        double minDot = 1.0D;
        float minStretch = Float.MAX_VALUE;
        float maxStretch = -Float.MAX_VALUE;
        for (Sample sample : samples) {
            minDot = Math.min(minDot, first.dot(sample.quat()));
            minStretch = Math.min(minStretch, sample.stretch());
            maxStretch = Math.max(maxStretch, sample.stretch());
        }

        entry.check("rotation", "lowest dot product with the first sample was " + fmt(minDot),
            "< 0.95 at some point", minDot < 0.95D);
        entry.check("stretch squash", "lowest stretch was " + fmt(minStretch),
            "< 0.95", minStretch < 0.95F);
        entry.check("stretch ceiling", "highest stretch was " + fmt(maxStretch),
            "<= 1.0", maxStretch <= 1.0F);
    }

    /** T03: an aged, non-persistent tumbleweed fades out and is removed on both sides. */
    static void fade(TestContext context, TestReport.TestEntry entry) {
        Minecraft minecraft = context.minecraft;
        context.movePlayer(0.5D, 0.0D, 0.5D);
        context.runOnServer(() -> {
            ServerPlayer player = context.serverPlayer();
            player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(0.5D, 0.4D, 5.5D));
        });
        int entityId = context.onServer(() -> {
            TumbleweedEntity tumbleweed = context.spawnStill(context.level(), 0, false, 0.5D, 0.0D, 5.5D);
            TestContext.setAge(tumbleweed, TestContext.lifetime(tumbleweed) + 1);
            return tumbleweed.getId();
        });

        context.waitUntil("the client to see the tumbleweed fading", 10, () ->
            context.onClient(() -> minecraft.level.getEntity(entityId) instanceof TumbleweedEntity t && t.isFading()));

        int maxProgress = 0;
        int[] milestones = {20, 40, 60};
        String[] screenshots = {"fade_25", "fade_50", "fade_75"};
        for (int i = 0; i < milestones.length; i++) {
            int milestone = milestones[i];
            context.waitUntil("client fadeProgress to pass " + milestone, 10, () ->
                context.onClient(() -> {
                    Entity entity = minecraft.level.getEntity(entityId);
                    return entity instanceof TumbleweedEntity t && t.fadeProgress >= milestone;
                }));
            context.screenshot(screenshots[i]);
            int progress = context.onClient(() -> {
                Entity entity = minecraft.level.getEntity(entityId);
                return entity instanceof TumbleweedEntity t ? t.fadeProgress : 0;
            });
            maxProgress = Math.max(maxProgress, progress);
        }
        entry.check("client fading", "client saw isFading() and fadeProgress reached " + maxProgress,
            ">= 60", maxProgress >= 60);

        long startGone = System.currentTimeMillis();
        context.waitUntil("the tumbleweed to be gone on client and server", 10, () ->
            context.onClient(() -> minecraft.level.getEntity(entityId) == null)
                && context.onServer(() -> context.level().getEntity(entityId) == null));
        long goneMillis = System.currentTimeMillis() - startGone;
        entry.check("despawn", "gone on client and server after " + goneMillis + " ms",
            "<= 10000 ms", goneMillis <= 10000L);
    }
}
