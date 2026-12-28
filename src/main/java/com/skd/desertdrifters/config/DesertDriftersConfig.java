package com.skd.desertdrifters.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Mod config for Desert Drifters, ported from the original Tumbleweed ForgeConfig.
 */
public final class DesertDriftersConfig {

    private DesertDriftersConfig() {
    }

    public static final ModConfigSpec.BooleanValue ENABLE_DROPS;
    public static final ModConfigSpec.DoubleValue SPAWN_CHANCE;
    public static final ModConfigSpec.IntValue MAX_PER_PLAYER;
    public static final ModConfigSpec.BooleanValue DAMAGE_CROPS;
    public static final ModConfigSpec.BooleanValue DROP_ONLY_BY_PLAYER;

    public static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        ENABLE_DROPS = builder.comment(
                "Should tumbleweeds drop items upon destroying.",
                "The drop list is configurable using loot tables (using vanilla data packs or a mod like CraftTweaker).")
            .define("enableDrops", true);

        SPAWN_CHANCE = builder.comment(
                "Chance a tumbleweed spawns in a chunk.",
                "Spawner blocks and allowed biomes are customizable using data packs through block and biome tags.",
                "Tumbleweeds can spawn in non-solid blocks with a solid block below and sky access above.")
            .defineInRange("spawnChance", 0.5, 0.0, 1.0);

        MAX_PER_PLAYER = builder.comment(
                "Maximum number of tumbleweeds existing per player (technically per 17x17 loaded chunks).")
            .defineInRange("maxPerPlayer", 8, 0, Integer.MAX_VALUE);

        DAMAGE_CROPS = builder.comment(
                "Should tumbleweeds destroy crops they land upon.")
            .define("damageCrops", true);

        DROP_ONLY_BY_PLAYER = builder.comment(
                "Drop items only when destroyed by player (normally also drops on lava and cactus damage, for example).")
            .define("dropOnlyByPlayer", false);

        SPEC = builder.build();
    }

    public static boolean enableDrops() {
        return ENABLE_DROPS.get();
    }

    public static double spawnChance() {
        return SPAWN_CHANCE.get();
    }

    public static int maxPerPlayer() {
        return MAX_PER_PLAYER.get();
    }

    public static boolean damageCrops() {
        return DAMAGE_CROPS.get();
    }

    public static boolean dropOnlyByPlayer() {
        return DROP_ONLY_BY_PLAYER.get();
    }
}
