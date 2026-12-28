package com.skd.desertdrifters.clienttest;

import com.mojang.blaze3d.platform.NativeImage;
import com.skd.desertdrifters.config.DesertDriftersConfig;
import com.skd.desertdrifters.entity.TumbleweedEntity;
import com.skd.desertdrifters.registry.ModEntities;
import com.skd.desertdrifters.world.TumbleweedSpawner;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Shared state and helpers for the client test suite. Every helper that touches the game
 * runs through the client or the integrated server thread; the runner thread itself never
 * reads world or entity state directly.
 */
public class TestContext {

    private static final long TASK_TIMEOUT_SECONDS = 60;
    private static Field ageField;
    private static Field lifetimeField;
    private static Method trySpawnMethod;

    public final Minecraft minecraft;
    public final Path resultsDir;
    public final TestReport report;

    /** Positions of all tumbleweeds, published by the server tick listener on the server thread. */
    private volatile Map<Integer, Vec3> serverPositions = Map.of();

    public TestContext(Minecraft minecraft, Path resultsDir) {
        this.minecraft = minecraft;
        this.resultsDir = resultsDir;
        this.report = new TestReport(resultsDir);
        NeoForge.EVENT_BUS.addListener(this::onServerTickPost);
    }

    public TestReport report() {
        return report;
    }

    // ------------------------------------------------------------------ game threads

    // Both run nested calls directly: while a task is running, submit() only queues the new one
    // (ReentrantBlockableEventLoop), so waiting for it on the same thread would deadlock.
    public <T> T onClient(Supplier<T> task) {
        if (minecraft.isSameThread()) {
            return task.get();
        }
        return await(minecraft.submit(task), "client");
    }

    public <T> T onServer(Supplier<T> task) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        if (server == null) {
            throw new IllegalStateException("No singleplayer server is running");
        }
        if (server.isSameThread()) {
            return task.get();
        }
        return await(server.submit(task), "server");
    }

    public void runOnClient(Runnable task) {
        onClient(() -> {
            task.run();
            return null;
        });
    }

    public void runOnServer(Runnable task) {
        onServer(() -> {
            task.run();
            return null;
        });
    }

    private static <T> T await(CompletableFuture<T> future, String side) {
        try {
            return future.get(TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(side + " task was interrupted", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new IllegalStateException(side + " task failed: " + cause, cause);
        } catch (TimeoutException e) {
            throw new IllegalStateException(side + " task timed out after " + TASK_TIMEOUT_SECONDS + " s", e);
        }
    }

    // ------------------------------------------------------------------ waiting

    /**
     * Polls {@code condition} every 50 ms until it is true or the timeout elapses. Every
     * poll also checks for the ABORT file, so the launcher can stop the run cleanly.
     */
    public void waitUntil(String description, int timeoutSeconds, BooleanSupplier condition) {
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
        while (System.currentTimeMillis() < deadline) {
            checkAbort();
            if (condition.getAsBoolean()) {
                return;
            }
            sleep(50);
        }
        checkAbort();
        throw new IllegalStateException("Timed out after " + timeoutSeconds + " s waiting for " + description);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Test thread was interrupted", e);
        }
    }

    public void checkAbort() {
        if (Files.exists(resultsDir.resolve("ABORT"))) {
            throw new AbortedException("ABORT file found in " + resultsDir);
        }
    }

    public void waitServerTicks(int ticks) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        if (server == null) {
            throw new IllegalStateException("No singleplayer server is running");
        }
        int base = onServer(server::getTickCount);
        int timeoutSeconds = Math.max(10, ticks / 5 + 10);
        waitUntil("the server to advance " + ticks + " ticks", timeoutSeconds,
            () -> onServer(server::getTickCount) >= base + ticks);
    }

    /** Waits for client ticks, tracked through the player's public tickCount field. */
    public void waitClientTicks(int ticks) {
        int base = clientTickCount();
        int timeoutSeconds = Math.max(10, ticks / 5 + 10);
        waitUntil("the client to advance " + ticks + " ticks", timeoutSeconds,
            () -> clientTickCount() >= base + ticks);
    }

    private int clientTickCount() {
        return onClient(() -> minecraft.player == null ? -1 : minecraft.player.tickCount);
    }

    // ------------------------------------------------------------------ server tick publishing

    private void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        if (server == null) {
            serverPositions = Map.of();
            return;
        }
        ServerLevel level = server.overworld();
        Map<Integer, Vec3> positions = new HashMap<>();
        for (TumbleweedEntity tumbleweed : tumbleweeds(level)) {
            positions.put(tumbleweed.getId(), tumbleweed.position());
        }
        serverPositions = Map.copyOf(positions);
    }

    public Map<Integer, Vec3> serverPositions() {
        return serverPositions;
    }

    // ------------------------------------------------------------------ screenshots

    public Shot screenshot(String name) {
        waitClientTicks(5);
        return onClient(() -> {
            NativeImage image = Screenshot.takeScreenshot(minecraft.getMainRenderTarget());
            try {
                image.writeToFile(resultsDir.resolve(name + ".png").toFile());
                int width = image.getWidth();
                int height = image.getHeight();
                int[] pixels = new int[width * height];
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        pixels[y * width + x] = image.getPixelRGBA(x, y);
                    }
                }
                return new Shot(width, height, pixels);
            } catch (IOException e) {
                throw new UncheckedIOException("Failed to write screenshot " + name, e);
            } finally {
                image.close();
            }
        });
    }

    /**
     * One captured frame. Pixel ints are raw {@link NativeImage#getPixelRGBA} values, i.e.
     * ABGR style with the red channel in the lowest byte.
     */
    public record Shot(int width, int height, int[] pixels) {

        public int pixel(int x, int y) {
            return pixels[y * width + x];
        }

        public static int red(int value) {
            return value & 0xFF;
        }

        public static int green(int value) {
            return (value >>> 8) & 0xFF;
        }

        public static int blue(int value) {
            return (value >>> 16) & 0xFF;
        }

        public static int differingPixels(Shot first, Shot second) {
            int width = Math.min(first.width(), second.width());
            int height = Math.min(first.height(), second.height());
            int differing = 0;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    if (first.pixel(x, y) != second.pixel(x, y)) {
                        differing++;
                    }
                }
            }
            return differing;
        }

        public static int magentaPixels(Shot shot) {
            int count = 0;
            for (int y = 0; y < shot.height(); y++) {
                for (int x = 0; x < shot.width(); x++) {
                    int value = shot.pixel(x, y);
                    if (red(value) >= 240 && green(value) <= 10 && blue(value) >= 240) {
                        count++;
                    }
                }
            }
            return count;
        }
    }

    // ------------------------------------------------------------------ world setup

    /**
     * Creates a flat, permanent-noon desert superflat world with fixed seed and joins it.
     * The world creation itself is scheduled on the client thread without waiting for it;
     * the subsequent wait covers level, player, server and a closed screen.
     */
    public void createWorld() {
        checkAbort();
        String name = "ddtest_" + System.currentTimeMillis();
        runOnClient(() -> {
            GameRules rules = new GameRules();
            rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
            rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_RANDOMTICKING).set(0, null);
            rules.getRule(GameRules.RULE_COMMAND_MODIFICATION_BLOCK_LIMIT).set(Integer.MAX_VALUE, null);
            LevelSettings settings = new LevelSettings(
                name, GameType.CREATIVE, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
            WorldOptions options = new WorldOptions(12345L, false, false);
            minecraft.createWorldOpenFlows().createFreshLevel(name, settings, options, registryAccess -> {
                Holder<Biome> desert = registryAccess.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.DESERT);
                FlatLevelGeneratorSettings flatSettings = new FlatLevelGeneratorSettings(
                    Optional.of(HolderSet.direct()), desert, List.of());
                List<FlatLayerInfo> layers = flatSettings.getLayersInfo();
                layers.add(new FlatLayerInfo(1, Blocks.BEDROCK));
                layers.add(new FlatLayerInfo(3, Blocks.STONE));
                layers.add(new FlatLayerInfo(52, Blocks.SANDSTONE));
                layers.add(new FlatLayerInfo(8, Blocks.SAND));
                flatSettings.updateLayers();
                return WorldPresets.createNormalWorldDimensions(registryAccess)
                    .replaceOverworldGenerator(registryAccess, new FlatLevelSource(flatSettings));
            }, new TitleScreen());
        });
        waitUntil("level, player and singleplayer server to exist with no screen open", 120, () ->
            onClient(() -> minecraft.level != null && minecraft.player != null
                && minecraft.getSingleplayerServer() != null && minecraft.screen == null));
        runOnServer(() -> level().setDayTime(6000L));
        // Moving clouds would change pixels between two screenshots of the same scene.
        runOnClient(() -> minecraft.options.cloudStatus().set(CloudStatus.OFF));
    }

    // ------------------------------------------------------------------ per test preparation

    public void prepareForTest() {
        runOnServer(() -> {
            ServerLevel level = level();
            for (TumbleweedEntity tumbleweed : tumbleweeds(level)) {
                tumbleweed.discard();
            }
            for (ItemEntity item : level.getEntities(EntityType.ITEM, t -> true)) {
                item.discard();
            }
        });
        resetConfig();
        runOnClient(() -> minecraft.options.hideGui = false);
        runOnServer(() -> {
            ServerPlayer player = serverPlayer();
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
    }

    /** Teleports the player and waits until the chunks around it tick entities on the server and exist on the client. */
    public void movePlayer(double x, double y, double z) {
        runOnServer(() -> serverPlayer().teleportTo(level(), x, y, z, 0.0F, 0.0F));
        BlockPos center = BlockPos.containing(x, y, z);
        waitUntil("the chunks around the player to be ready", 60, () -> onServer(() -> {
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    if (!level().isPositionEntityTicking(center.offset(dx * 16, 0, dz * 16))) {
                        return false;
                    }
                }
            }
            return true;
        }) && onClient(() -> {
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    if (!minecraft.level.hasChunkAt(center.offset(dx * 16, 0, dz * 16))) {
                        return false;
                    }
                }
            }
            return minecraft.player.distanceToSqr(x, y, z) < 4.0D && minecraft.levelRenderer.hasRenderedAllSections();
        }));
    }

    public void resetConfig() {
        DesertDriftersConfig.ENABLE_DROPS.set(true);
        DesertDriftersConfig.SPAWN_CHANCE.set(0.5D);
        DesertDriftersConfig.MAX_PER_PLAYER.set(8);
        DesertDriftersConfig.DAMAGE_CROPS.set(true);
        DesertDriftersConfig.DROP_ONLY_BY_PLAYER.set(false);
    }

    /** Called in the finally of the whole run: restores state and stops the client. */
    public void finish() {
        try {
            resetConfig();
            runOnClient(() -> {
                if (minecraft.options != null) {
                    minecraft.options.hideGui = false;
                }
            });
        } catch (Throwable t) {
            // The client may already be shutting down; still finalize the report below.
            t.printStackTrace();
        }
        report.finish();
        try {
            minecraft.execute(minecraft::stop);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    // ------------------------------------------------------------------ access helpers

    public MinecraftServer server() {
        MinecraftServer server = minecraft.getSingleplayerServer();
        if (server == null) {
            throw new IllegalStateException("No singleplayer server is running");
        }
        return server;
    }

    public ServerLevel level() {
        return server().overworld();
    }

    public ServerPlayer serverPlayer() {
        ServerPlayer player = onServer(() -> {
            List<ServerPlayer> players = level().players();
            return players.isEmpty() ? null : players.get(0);
        });
        if (player == null) {
            throw new IllegalStateException("No player in the world");
        }
        return player;
    }

    public List<TumbleweedEntity> tumbleweeds(ServerLevel level) {
        List<TumbleweedEntity> list = new ArrayList<>();
        for (TumbleweedEntity entity : level.getEntities(ModEntities.TUMBLEWEED.get(), t -> true)) {
            list.add(entity);
        }
        return list;
    }

    public List<TumbleweedEntity> clientTumbleweeds() {
        return onClient(() -> {
            List<TumbleweedEntity> list = new ArrayList<>();
            for (Entity entity : minecraft.level.entitiesForRendering()) {
                if (entity instanceof TumbleweedEntity tumbleweed) {
                    list.add(tumbleweed);
                }
            }
            return list;
        });
    }

    public List<ItemEntity> itemsInBox(ServerLevel level, AABB box) {
        List<ItemEntity> list = new ArrayList<>();
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box, t -> true)) {
            list.add(item);
        }
        return list;
    }

    /**
     * Creates a tumbleweed through the public Entity#load path (which runs
     * readAdditionalSaveData), positions it and adds it to the level. With
     * {@code customZeroWind} the tumbleweed gets CustomWindEnabled=true with zero wind, i.e.
     * it stays still; otherwise it rolls with the mod's default wind.
     */
    public TumbleweedEntity spawnTumbleweed(ServerLevel level, int size, boolean customZeroWind,
                                            boolean persistent, double x, double y, double z) {
        TumbleweedEntity entity = ModEntities.TUMBLEWEED.get().create(level);
        if (entity == null) {
            throw new IllegalStateException("Could not create a tumbleweed entity");
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("Size", size);
        tag.putBoolean("CustomWindEnabled", customZeroWind);
        tag.putFloat("CustomWindX", 0.0F);
        tag.putFloat("CustomWindZ", 0.0F);
        tag.putBoolean("Persistent", persistent);
        entity.load(tag);
        entity.moveTo(x, y, z, 0.0F, 0.0F);
        level.addFreshEntity(entity);
        return entity;
    }

    public TumbleweedEntity spawnStill(ServerLevel level, int size, boolean persistent, double x, double y, double z) {
        return spawnTumbleweed(level, size, true, persistent, x, y, z);
    }

    public TumbleweedEntity spawnRolling(ServerLevel level, int size, double x, double y, double z) {
        return spawnTumbleweed(level, size, false, true, x, y, z);
    }

    public void discardTumbleweeds(ServerLevel level) {
        for (TumbleweedEntity tumbleweed : tumbleweeds(level)) {
            tumbleweed.discard();
        }
    }

    // ------------------------------------------------------------------ reflection

    /** Sets the private TumbleweedEntity#age field through reflection. */
    public static void setAge(TumbleweedEntity entity, int age) {
        try {
            if (ageField == null) {
                ageField = TumbleweedEntity.class.getDeclaredField("age");
                ageField.setAccessible(true);
            }
            ageField.setInt(entity, age);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to access TumbleweedEntity#age", e);
        }
    }

    /** Reads the private TumbleweedEntity#lifetime field through reflection. */
    public static int lifetime(TumbleweedEntity entity) {
        try {
            if (lifetimeField == null) {
                lifetimeField = TumbleweedEntity.class.getDeclaredField("lifetime");
                lifetimeField.setAccessible(true);
            }
            return lifetimeField.getInt(entity);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to access TumbleweedEntity#lifetime", e);
        }
    }

    /** Invokes the private TumbleweedSpawner#trySpawn(EntityType, ServerLevel) through reflection. */
    public static void trySpawn(ServerLevel level) {
        try {
            if (trySpawnMethod == null) {
                trySpawnMethod = TumbleweedSpawner.class.getDeclaredMethod("trySpawn", EntityType.class, ServerLevel.class);
                trySpawnMethod.setAccessible(true);
            }
            trySpawnMethod.invoke(null, ModEntities.TUMBLEWEED.get(), level);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to invoke TumbleweedSpawner#trySpawn", e);
        }
    }
}
