package com.skd.desertdrifters.clienttest;

import com.skd.desertdrifters.config.DesertDriftersConfig;
import com.skd.desertdrifters.entity.TumbleweedEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * T05: the spawner's biome check, per-player caps, spawnChance, dead bush requirement and
 * the real level-tick event. Each case runs in a single server task so no tick can pass
 * between discarding, changing one variable and counting; the natural spawner therefore
 * cannot pollute a measurement.
 */
final class SpawnTests {

    private static final double PLAYER_X = 1000.5D;
    private static final double PLAYER_Z = 1000.5D;
    private static final int GRID_FROM = 880;
    private static final int GRID_TO = 1116;
    private static final int GRID_STEP = 4;
    private static final int CASE_CALLS = 30;

    private SpawnTests() {
    }

    /** One batch of reflective trySpawn calls plus everything measured during it. */
    private record SpawnRun(int total, int minSize, int maxSize, double minDistance) {
    }

    static void naturalSpawning(TestContext context, TestReport.TestEntry entry) {
        // Teleport to a fresh area and wait for the surrounding chunks to be entity ticking.
        context.runOnServer(() -> {
            ServerPlayer player = context.serverPlayer();
            player.teleportTo(context.level(), PLAYER_X, 20.0D, PLAYER_Z, 0.0F, 0.0F);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        context.waitUntil("the chunks in a radius of 7 to be entity ticking", 60, () -> context.onServer(() -> {
            ServerLevel level = context.level();
            for (int dx = -7; dx <= 7; dx++) {
                for (int dz = -7; dz <= 7; dz++) {
                    if (!level.isPositionEntityTicking(new BlockPos(992 + dx * 16 + 8, 20, 992 + dz * 16 + 8))) {
                        return false;
                    }
                }
            }
            return true;
        }));

        // a) Real event: the mod's own level tick has to spawn at least one tumbleweed.
        placeDeadBushes(context);
        context.runOnServer(() -> context.level().getGameRules()
            .getRule(GameRules.RULE_DOMOBSPAWNING).set(true, context.server()));
        // Polled by hand so that a miss is a failed check and the other cases still run.
        int naturalCount = 0;
        for (int second = 0; second < 45 && naturalCount == 0; second++) {
            context.waitServerTicks(20);
            naturalCount = context.onServer(() -> context.tumbleweeds(context.level()).size());
        }
        entry.check("a) real spawning event", naturalCount + " tumbleweed(s) spawned by the level tick",
            ">= 1", naturalCount >= 1);
        context.runOnServer(() -> context.discardTumbleweeds(context.level()));

        // b) 30 reflective trySpawn calls, discarding between calls.
        context.resetConfig();
        SpawnRun caseB = spawnCalls(context, CASE_CALLS, true, true);
        entry.check("b) trySpawn total", caseB.total() + " spawns in " + CASE_CALLS + " calls",
            "> 0", caseB.total() > 0);
        entry.check("b) spawn sizes", caseB.total() == 0 ? "no spawns observed"
                : "sizes span " + caseB.minSize() + ".." + caseB.maxSize(),
            "every spawn in -2..2", caseB.total() > 0 && caseB.minSize() >= -2 && caseB.maxSize() <= 2);
        entry.check("b) spawn distance", caseB.total() == 0 ? "no spawns observed"
                : "closest spawn " + String.format(Locale.ROOT, "%.2f", caseB.minDistance()) + " blocks from the player",
            ">= 31.0 (32 from the block corner)", caseB.total() > 0 && caseB.minDistance() >= 31.0D);

        // c) Cap counts: 30 calls without discarding, then maxPerPlayer=2 after discarding.
        context.resetConfig();
        SpawnRun caseC1 = spawnCalls(context, CASE_CALLS, false, true);
        int cap8 = (int) Math.ceil(8.0D * 225.0D / 289.0D) + 2;
        entry.check("c) cap with maxPerPlayer=8", caseC1.total() + " tumbleweeds after " + CASE_CALLS + " calls",
            ">= 1 and <= " + cap8, caseC1.total() >= 1 && caseC1.total() <= cap8);
        DesertDriftersConfig.MAX_PER_PLAYER.set(2);
        SpawnRun caseC2 = spawnCalls(context, CASE_CALLS, false, true);
        int cap2 = (int) Math.ceil(2.0D * 225.0D / 289.0D) + 2;
        entry.check("c) cap with maxPerPlayer=2", caseC2.total() + " spawns in " + CASE_CALLS + " calls",
            ">= 1 and <= " + cap2, caseC2.total() >= 1 && caseC2.total() <= cap2);

        // d) spawnChance = 0.
        context.resetConfig();
        DesertDriftersConfig.SPAWN_CHANCE.set(0.0D);
        SpawnRun caseD = spawnCalls(context, CASE_CALLS, true, true);
        entry.check("d) spawnChance=0", caseD.total() + " spawns in " + CASE_CALLS + " calls",
            "0", caseD.total() == 0);

        // e) maxPerPlayer = 0.
        context.resetConfig();
        DesertDriftersConfig.MAX_PER_PLAYER.set(0);
        SpawnRun caseE = spawnCalls(context, CASE_CALLS, true, true);
        entry.check("e) maxPerPlayer=0", caseE.total() + " spawns in " + CASE_CALLS + " calls",
            "0", caseE.total() == 0);

        // f) doMobSpawning = false.
        context.resetConfig();
        context.runOnServer(() -> context.level().getGameRules()
            .getRule(GameRules.RULE_DOMOBSPAWNING).set(false, context.server()));
        SpawnRun caseF = spawnCalls(context, CASE_CALLS, true, true);
        entry.check("f) doMobSpawning=false", caseF.total() + " spawns in " + CASE_CALLS + " calls",
            "0", caseF.total() == 0);

        // g) Biome whitelist: plains must block spawning, desert must allow it again.
        context.resetConfig();
        context.runOnServer(() -> context.level().getGameRules()
            .getRule(GameRules.RULE_DOMOBSPAWNING).set(true, context.server()));
        String fillArea = "fillbiome 864 -16 864 1135 16 1135 ";
        fillBiome(context, fillArea + "minecraft:plains");
        boolean plainsAsserted = biomeIs(context, Biomes.PLAINS);
        entry.check("g) biome is plains", "getBiome at y=0 is " + (plainsAsserted ? "plains" : "not plains"),
            "plains", plainsAsserted);
        SpawnRun caseG1 = spawnCalls(context, CASE_CALLS, true, true);
        entry.check("g) spawns in plains", caseG1.total() + " spawns in " + CASE_CALLS + " calls",
            "0", caseG1.total() == 0);
        fillBiome(context, fillArea + "minecraft:desert");
        boolean desertAsserted = biomeIs(context, Biomes.DESERT);
        entry.check("g) biome is desert again", "getBiome at y=0 is " + (desertAsserted ? "desert" : "not desert"),
            "desert", desertAsserted);
        SpawnRun caseG2 = spawnCalls(context, CASE_CALLS, true, true);
        entry.check("g) spawns in desert", caseG2.total() + " spawns in " + CASE_CALLS + " calls",
            "> 0", caseG2.total() > 0);

        // h) No dead bushes, no spawning.
        context.resetConfig();
        context.runOnServer(() -> {
            ServerLevel level = context.level();
            for (int x = GRID_FROM; x <= GRID_TO; x += GRID_STEP) {
                for (int z = GRID_FROM; z <= GRID_TO; z += GRID_STEP) {
                    level.setBlock(new BlockPos(x, 0, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        });
        SpawnRun caseH = spawnCalls(context, CASE_CALLS, true, true);
        entry.check("h) no dead bushes", caseH.total() + " spawns in " + CASE_CALLS + " calls",
            "0", caseH.total() == 0);

        // Cleanup: spawner rule off again and no foreign mobs left behind.
        context.runOnServer(() -> context.level().getGameRules()
            .getRule(GameRules.RULE_DOMOBSPAWNING).set(false, context.server()));
        context.runOnServer(() -> {
            List<Entity> entities = new ArrayList<>();
            context.level().getAllEntities().forEach(entities::add);
            for (Entity entity : entities) {
                if (entity instanceof ServerPlayer || entity instanceof TumbleweedEntity) {
                    continue;
                }
                entity.discard();
            }
        });
    }

    /**
     * Runs trySpawn {@code calls} times inside one server task. With {@code discardBetween}
     * every spawned tumbleweed is discarded right after it was measured; with
     * {@code discardFirst} any leftover tumbleweed is removed before the first call.
     */
    private static SpawnRun spawnCalls(TestContext context, int calls, boolean discardBetween, boolean discardFirst) {
        return context.onServer(() -> {
            ServerLevel level = context.level();
            if (discardFirst) {
                context.discardTumbleweeds(level);
            }
            Vec3 playerPosition = context.serverPlayer().position();
            int total = 0;
            int minSize = Integer.MAX_VALUE;
            int maxSize = Integer.MIN_VALUE;
            double minDistance = Double.MAX_VALUE;
            for (int i = 0; i < calls; i++) {
                Set<Integer> before = new HashSet<>();
                for (TumbleweedEntity existing : context.tumbleweeds(level)) {
                    before.add(existing.getId());
                }
                TestContext.trySpawn(level);
                for (TumbleweedEntity spawned : context.tumbleweeds(level)) {
                    if (before.contains(spawned.getId())) {
                        continue;
                    }
                    total++;
                    minSize = Math.min(minSize, spawned.getSize());
                    maxSize = Math.max(maxSize, spawned.getSize());
                    minDistance = Math.min(minDistance, playerPosition.distanceTo(spawned.position()));
                }
                if (discardBetween) {
                    context.discardTumbleweeds(level);
                }
            }
            if (total == 0) {
                minSize = 0;
                maxSize = 0;
                minDistance = -1.0D;
            }
            return new SpawnRun(total, minSize, maxSize, minDistance);
        });
    }

    private static void placeDeadBushes(TestContext context) {
        context.runOnServer(() -> {
            ServerLevel level = context.level();
            BlockState deadBush = Blocks.DEAD_BUSH.defaultBlockState();
            for (int x = GRID_FROM; x <= GRID_TO; x += GRID_STEP) {
                for (int z = GRID_FROM; z <= GRID_TO; z += GRID_STEP) {
                    level.setBlock(new BlockPos(x, 0, z), deadBush, 2);
                }
            }
        });
    }

    private static void fillBiome(TestContext context, String command) {
        context.runOnServer(() -> {
            MinecraftServer server = context.server();
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4), command);
        });
    }

    private static boolean biomeIs(TestContext context, ResourceKey<Biome> biomeKey) {
        return context.onServer(() -> context.level().getBiome(new BlockPos(1000, 0, 1000)).is(biomeKey));
    }
}
