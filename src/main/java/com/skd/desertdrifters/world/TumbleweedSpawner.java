// Derived from Tumbleweed by konwboj (LGPL v3), modified for NeoForge 1.21.1 by Stalking Dragons, 2026-12-22.
package com.skd.desertdrifters.world;

import com.google.common.collect.Lists;
import com.google.common.collect.Sets;
import com.skd.desertdrifters.DesertDrifters;
import com.skd.desertdrifters.config.DesertDriftersConfig;
import com.skd.desertdrifters.entity.TumbleweedEntity;
import com.skd.desertdrifters.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.Collections;
import java.util.List;
import java.util.Set;

public final class TumbleweedSpawner {
    private static final int TRY_SPAWN_TICKS = 10 * 20;
    private static final int MOB_COUNT_DIV = 17 * 17;
    private static final int SEARCH_RADIUS = 2;
    private static final int SPAWN_ATTEMPTS = 10;

    private static final TagKey<Biome> BIOME_WHITELIST =
        TagKey.create(Registries.BIOME, DesertDrifters.id("whitelist"));

    private static final TagKey<Block> SPAWNER_BLOCKS =
        TagKey.create(Registries.BLOCK, DesertDrifters.id("spawners"));

    private TumbleweedSpawner() {
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel world))
            return;

        if (world.getGameTime() % TRY_SPAWN_TICKS == 7) {
            world.getProfiler().push("spawn_tumbleweed");
            trySpawn(ModEntities.TUMBLEWEED.get(), world);
            world.getProfiler().pop();
        }

        world.getEntities(ModEntities.TUMBLEWEED.get(), t -> true).forEach(TumbleweedEntity::tickDespawnNonEntityProcessing);
    }

    private static void trySpawn(EntityType<TumbleweedEntity> type, ServerLevel world) {
        if (!world.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING))
            return;

        if (DesertDriftersConfig.maxPerPlayer() == 0)
            return;

        Set<ChunkPos> eligibleChunksForSpawning = Sets.newHashSet();

        for (Player entityplayer : world.players()) {
            if (entityplayer.isSpectator())
                continue;

            int playerX = Mth.floor(entityplayer.getX() / 16d);
            int playerZ = Mth.floor(entityplayer.getZ() / 16d);

            for (int x = 8; x >= -8; x--) {
                for (int z = 8; z >= -8; z--) {
                    boolean corner = x == -8 || x == 8 || z == -8 || z == 8;
                    ChunkPos chunk = new ChunkPos(x + playerX, z + playerZ);

                    if (eligibleChunksForSpawning.contains(chunk))
                        continue;

                    if (corner || !world.getWorldBorder().isWithinBounds(chunk))
                        continue;

                    if (isNonEntityProcessing(world, chunk.getWorldPosition()))
                        continue;

                    var biome = world
                        .getBiome(new BlockPos(chunk.getMinBlockX() + 8, 0, chunk.getMinBlockZ() + 8));

                    if (!biome.is(BIOME_WHITELIST))
                        continue;

                    eligibleChunksForSpawning.add(chunk);
                }
            }
        }

        List<ChunkPos> chunkList = Lists.newArrayList(eligibleChunksForSpawning);
        Collections.shuffle(chunkList);

        BlockPos worldSpawn = world.getSharedSpawnPos();
        long current = world.getEntities(type, e -> true).size();
        int max = Mth.ceil(DesertDriftersConfig.maxPerPlayer() * eligibleChunksForSpawning.size() / (double) MOB_COUNT_DIV);

        for (ChunkPos chunk : chunkList) {
            if (current > max)
                break;

            if (world.random.nextDouble() > DesertDriftersConfig.spawnChance())
                continue;

            BlockPos start = getRandomSurfacePosition(world, chunk.x, chunk.z);
            BlockPos spawner = null;

            for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++)
                for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                    BlockPos check = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(start.getX() + x, 0, start.getZ() + z));
                    BlockState state = world.getBlockState(check);

                    if (state.is(SPAWNER_BLOCKS) && world.canSeeSkyFromBelowWater(check)) {
                        spawner = check;
                        break;
                    }
                }

            if (spawner == null)
                continue;

            int packSize = 1 + (world.random.nextFloat() < 0.2f ? 1 : 0);
            int packSpawned = 0;

            for (int i = 0; i < SPAWN_ATTEMPTS; i++) {
                int x = spawner.getX() + world.random.nextInt(5) - world.random.nextInt(5);
                int y = spawner.getY() + world.random.nextInt(2) - world.random.nextInt(2);
                int z = spawner.getZ() + world.random.nextInt(5) - world.random.nextInt(5);

                if (isNonEntityProcessing(world, new BlockPos(x, y, z)))
                    continue;

                if (!world.getBlockState(new BlockPos(x, y - 1, z)).canOcclude())
                    continue;

                if (world.hasNearbyAlivePlayer(x, y, z, 32) || worldSpawn.distSqr(new Vec3i(x, y, z)) < 24.0 * 24.0)
                    continue;

                TumbleweedEntity entity = type.create(world);

                if (entity == null)
                    continue;

                entity.setSize(world.random.nextInt(5) - 2);
                entity.moveTo((double) x + 0.5, (double) y + 0.5 + 0.5 * world.random.nextDouble(), (double) z + 0.5, 0.0F, 0.0F);

                if (entity.isNotColliding()) {
                    current++;
                    packSpawned++;
                    world.addFreshEntity(entity);
                }

                if (packSpawned == packSize)
                    break;
            }
        }
    }

    private static BlockPos getRandomSurfacePosition(Level world, int chunkX, int chunkZ) {
        LevelChunk chunk = world.getChunk(chunkX, chunkZ);
        int x = chunkX * 16 + world.random.nextInt(16 - SEARCH_RADIUS) + SEARCH_RADIUS;
        int z = chunkZ * 16 + world.random.nextInt(16 - SEARCH_RADIUS) + SEARCH_RADIUS;
        int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);

        return new BlockPos(x, y, z);
    }

    public static boolean isNonEntityProcessing(ServerLevel world, BlockPos pos) {
        return !world.isPositionEntityTicking(pos);
    }
}
