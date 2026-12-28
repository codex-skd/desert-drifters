package com.skd.desertdrifters.clienttest;

import com.skd.desertdrifters.config.DesertDriftersConfig;
import com.skd.desertdrifters.entity.TumbleweedEntity;
import com.skd.desertdrifters.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Locale;

/** T06 to T08: crop trampling, naming with a name tag and the drop behavior. */
final class InteractionTests {

    private InteractionTests() {
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    // ------------------------------------------------------------------ T06 crops

    static void crops(TestContext context, TestReport.TestEntry entry) {
        // Move the player back next to the patch area so the patch chunks tick entities.
        context.movePlayer(0.5D, 0.0D, 0.5D);

        // Statistical part: canTrample on a server-side entity, driven only through config
        // values and the mobGriefing rule, one variable at a time.
        int[] rates = context.onServer(() -> {
            ServerLevel level = context.level();
            GameRules rules = level.getGameRules();
            GameRules.BooleanValue mobGriefing = rules.getRule(GameRules.RULE_MOBGRIEFING);
            mobGriefing.set(true, level.getServer());
            TumbleweedEntity entity = ModEntities.TUMBLEWEED.get().create(level);
            if (entity == null) {
                throw new IllegalStateException("Could not create a tumbleweed entity");
            }
            entity.moveTo(0.5D, 0.0D, 0.5D, 0.0F, 0.0F);
            BlockState farmland = Blocks.FARMLAND.defaultBlockState();
            BlockPos pos = new BlockPos(0, 0, 0);

            int[] results = new int[3];
            for (int i = 0; i < 300; i++) {
                if (entity.canTrample(farmland, pos, 1.0F)) {
                    results[0]++;
                }
            }
            DesertDriftersConfig.DAMAGE_CROPS.set(false);
            for (int i = 0; i < 300; i++) {
                if (entity.canTrample(farmland, pos, 1.0F)) {
                    results[1]++;
                }
            }
            DesertDriftersConfig.DAMAGE_CROPS.set(true);
            mobGriefing.set(false, level.getServer());
            for (int i = 0; i < 300; i++) {
                if (entity.canTrample(farmland, pos, 1.0F)) {
                    results[2]++;
                }
            }
            mobGriefing.set(true, level.getServer());
            return results;
        });
        entry.check("canTrample default", rates[0] + "/300 = " + fmt(rates[0] / 3.0D) + "% true",
            "between 55% and 85%", rates[0] >= 165 && rates[0] <= 255);
        entry.check("damageCrops=false", rates[1] + "/300 true", "exactly 0", rates[1] == 0);
        entry.check("mobGriefing=false", rates[2] + "/300 true", "exactly 0", rates[2] == 0);

        // Physical part: patches of moist farmland with grown wheat and dropped tumbleweeds.
        context.resetConfig();
        plantPatch(context, 4, 4);
        dropTumbleweeds(context, 4, 4);
        context.waitServerTicks(100);
        int dirtTrue = countDirt(context, 4, 4);
        entry.check("damageCrops=true physically", dirtTrue + " of 25 farmland blocks became dirt",
            ">= 1", dirtTrue >= 1);

        context.resetConfig();
        DesertDriftersConfig.DAMAGE_CROPS.set(false);
        plantPatch(context, 14, 4);
        dropTumbleweeds(context, 14, 4);
        context.waitServerTicks(100);
        int dirtFalse = countDirt(context, 14, 4);
        entry.check("damageCrops=false physically", dirtFalse + " of 25 farmland blocks became dirt",
            "exactly 0", dirtFalse == 0);
    }

    private static void plantPatch(TestContext context, int originX, int originZ) {
        context.runOnServer(() -> {
            ServerLevel level = context.level();
            BlockState farmland = Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7);
            BlockState wheat = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
            for (int dx = 0; dx < 5; dx++) {
                for (int dz = 0; dz < 5; dz++) {
                    level.setBlock(new BlockPos(originX + dx, -1, originZ + dz), farmland, 2);
                    level.setBlock(new BlockPos(originX + dx, 0, originZ + dz), wheat, 2);
                }
            }
        });
    }

    private static void dropTumbleweeds(TestContext context, int originX, int originZ) {
        context.runOnServer(() -> {
            ServerLevel level = context.level();
            double[] spots = {1.5D, 3.5D, 2.5D};
            int index = 0;
            for (double dx : spots) {
                for (double dz : spots) {
                    context.spawnStill(level, 0, true, originX + dx, 3.0D, originZ + dz);
                    index++;
                    if (index == 9) {
                        // A tenth one in the middle with a slight offset.
                        context.spawnStill(level, 0, true, originX + 2.5D, 3.5D, originZ + 2.5D);
                        return;
                    }
                }
            }
        });
    }

    private static int countDirt(TestContext context, int originX, int originZ) {
        return context.onServer(() -> {
            int dirt = 0;
            for (int dx = 0; dx < 5; dx++) {
                for (int dz = 0; dz < 5; dz++) {
                    if (context.level().getBlockState(new BlockPos(originX + dx, -1, originZ + dz)).is(Blocks.DIRT)) {
                        dirt++;
                    }
                }
            }
            return dirt;
        });
    }

    // ------------------------------------------------------------------ T07 name tag

    static void nameTag(TestContext context, TestReport.TestEntry entry) {
        Minecraft minecraft = context.minecraft;
        context.movePlayer(0.5D, 0.0D, 0.5D);
        context.runOnServer(() -> {
            ServerPlayer player = context.serverPlayer();
            player.setGameMode(GameType.SURVIVAL);
            ItemStack nameTag = new ItemStack(Items.NAME_TAG);
            nameTag.set(DataComponents.CUSTOM_NAME, Component.literal("Rodadora"));
            player.setItemInHand(InteractionHand.MAIN_HAND, nameTag);
        });
        context.waitUntil("the client to hold the named name tag", 10, () -> context.onClient(() -> {
            ItemStack held = minecraft.player.getMainHandItem();
            return held.is(Items.NAME_TAG) && held.has(DataComponents.CUSTOM_NAME);
        }));

        int entityId = context.onServer(() -> {
            TumbleweedEntity tumbleweed = context.spawnStill(context.level(), 0, false, 2.5D, 0.0D, 0.5D);
            context.serverPlayer().lookAt(EntityAnchorArgument.Anchor.EYES, tumbleweed.position().add(0.0D, 0.4D, 0.0D));
            return tumbleweed.getId();
        });
        context.waitUntil("the tumbleweed to exist on the client", 10, () ->
            context.onClient(() -> minecraft.level.getEntity(entityId) instanceof TumbleweedEntity));

        InteractionResult result = context.onClient(() -> {
            Entity entity = minecraft.level.getEntity(entityId);
            if (!(entity instanceof TumbleweedEntity target)) {
                throw new IllegalStateException("Tumbleweed " + entityId + " is missing on the client");
            }
            return minecraft.gameMode.interact(minecraft.player, target, InteractionHand.MAIN_HAND);
        });

        context.waitUntil("the server tumbleweed to be named and persistent", 10, () -> context.onServer(() -> {
            Entity entity = context.level().getEntity(entityId);
            return entity instanceof TumbleweedEntity t && t.getCustomName() != null && t.persistent;
        }));

        context.waitClientTicks(10);

        boolean serverNamed = context.onServer(() -> {
            Entity entity = context.level().getEntity(entityId);
            return entity instanceof TumbleweedEntity t && t.getCustomName() != null
                && "Rodadora".equals(t.getCustomName().getString()) && t.persistent;
        });
        boolean stackEmpty = context.onServer(() -> context.serverPlayer().getMainHandItem().isEmpty());
        boolean clientNamed = context.onClient(() -> {
            Entity entity = minecraft.level.getEntity(entityId);
            return entity instanceof TumbleweedEntity t && t.getCustomName() != null
                && "Rodadora".equals(t.getCustomName().getString());
        });

        entry.check("interaction", "client returned " + result,
            "InteractionResult.SUCCESS", result == InteractionResult.SUCCESS);
        entry.check("server name and persistence", serverNamed
                ? "server entity is named 'Rodadora' and persistent"
                : "server entity is missing the name or persistence",
            "named 'Rodadora' and persistent=true", serverNamed);
        entry.check("name tag consumed", stackEmpty ? "the held stack is empty" : "the name tag is still held",
            "empty", stackEmpty);
        entry.check("client sees the name", clientNamed
                ? "the client entity shows 'Rodadora'"
                : "the client entity has no custom name",
            "'Rodadora'", clientNamed);
        context.screenshot("name_tag");
    }

    // ------------------------------------------------------------------ T08 loot

    static void loot(TestContext context, TestReport.TestEntry entry) {
        Minecraft minecraft = context.minecraft;
        // Real client attack on a tumbleweed standing in front of the player.
        context.movePlayer(0.5D, 0.0D, 0.5D);
        int entityId = context.onServer(() -> {
            TumbleweedEntity tumbleweed = context.spawnStill(context.level(), 0, false, 4.0D, 0.0D, 0.5D);
            context.serverPlayer().lookAt(EntityAnchorArgument.Anchor.EYES, tumbleweed.position().add(0.0D, 0.4D, 0.0D));
            return tumbleweed.getId();
        });
        context.waitUntil("the tumbleweed to exist on the client", 10, () ->
            context.onClient(() -> minecraft.level.getEntity(entityId) instanceof TumbleweedEntity));
        context.runOnClient(() -> {
            Entity entity = minecraft.level.getEntity(entityId);
            if (!(entity instanceof TumbleweedEntity target)) {
                throw new IllegalStateException("Tumbleweed " + entityId + " is missing on the client");
            }
            minecraft.gameMode.attack(minecraft.player, target);
        });
        context.waitUntil("the attacked tumbleweed to be removed", 10, () ->
            context.onClient(() -> minecraft.level.getEntity(entityId) == null)
                && context.onServer(() -> context.level().getEntity(entityId) == null));
        int dropped = context.onServer(() ->
            context.itemsInBox(context.level(), new AABB(1.5D, -1.0D, -2.0D, 6.5D, 4.0D, 3.0D)).size());
        entry.check("client attack drop", dropped + " ItemEntity left after the client attack",
            ">= 1", dropped >= 1);

        // Server-side hurt batches, all inside one server task without waiting for ticks.
        int[] batch = context.onServer(() -> {
            ServerLevel level = context.level();
            ServerPlayer player = context.serverPlayer();
            DamageSources sources = level.damageSources();
            DamageSource playerAttack = sources.playerAttack(player);

            int[] results = new int[5];
            results[0] = hurtRepeatedly(level, playerAttack, 100, 40.0D);
            DesertDriftersConfig.ENABLE_DROPS.set(false);
            results[1] = hurtRepeatedly(level, sources.playerAttack(player), 50, 43.0D);
            DesertDriftersConfig.ENABLE_DROPS.set(true);
            DesertDriftersConfig.DROP_ONLY_BY_PLAYER.set(true);
            results[2] = hurtRepeatedly(level, sources.cactus(), 50, 46.0D);
            results[3] = hurtRepeatedly(level, sources.playerAttack(player), 50, 49.0D);
            DesertDriftersConfig.DROP_ONLY_BY_PLAYER.set(false);
            results[4] = hurtRepeatedly(level, sources.cactus(), 50, 52.0D);
            return results;
        });
        entry.check("player attack drops", batch[0] + " item stacks from 100 kills with playerAttack",
            "100", batch[0] == 100);
        entry.check("enableDrops=false", batch[1] + " item stacks from 50 kills with playerAttack",
            "0", batch[1] == 0);
        entry.check("dropOnlyByPlayer=true + cactus", batch[2] + " item stacks from 50 kills with cactus",
            "0", batch[2] == 0);
        entry.check("dropOnlyByPlayer=true + playerAttack", batch[3] + " item stacks from 50 kills",
            "50", batch[3] == 50);
        entry.check("dropOnlyByPlayer=false + cactus", batch[4] + " item stacks from 50 kills with cactus",
            "50", batch[4] == 50);

        // Music discs: the loot table requires a skeleton attacker.
        int skeletonId = context.onServer(() -> {
            ServerLevel level = context.level();
            Skeleton skeleton = EntityType.SKELETON.create(level);
            if (skeleton == null) {
                throw new IllegalStateException("Could not create a skeleton");
            }
            skeleton.setNoAi(true);
            skeleton.setPersistenceRequired();
            skeleton.moveTo(30.5D, 0.0D, 0.5D, 0.0F, 0.0F);
            level.addFreshEntity(skeleton);
            return skeleton.getId();
        });
        int[] discs = context.onServer(() -> {
            ServerLevel level = context.level();
            Entity skeletonEntity = level.getEntity(skeletonId);
            if (!(skeletonEntity instanceof Skeleton skeleton)) {
                throw new IllegalStateException("Skeleton " + skeletonId + " is missing");
            }
            DamageSource skeletonAttack = level.damageSources().mobAttack(skeleton);
            DamageSource playerAttack = level.damageSources().playerAttack(context.serverPlayer());
            int[] results = new int[2];
            results[0] = hurtCountingDiscs(level, skeletonAttack, 400);
            results[1] = hurtCountingDiscs(level, playerAttack, 400);
            skeleton.discard();
            return results;
        });
        entry.check("music discs from skeleton", discs[0] + " discs from 400 kills with mobAttack(skeleton)",
            "between 8 and 80", discs[0] >= 8 && discs[0] <= 80);
        entry.check("music discs from player", discs[1] + " discs from 400 kills with playerAttack",
            "0", discs[1] == 0);
    }

    /**
     * Kills {@code times} fresh tumbleweeds at a fixed spot with the given damage source,
     * counting and discarding the ItemEntity stacks that appear around it.
     */
    private static int hurtRepeatedly(ServerLevel level, DamageSource source, int times, double x) {
        AABB box = new AABB(x - 2.0D, -1.0D, -2.0D, x + 2.0D, 4.0D, 2.0D);
        int drops = 0;
        for (int i = 0; i < times; i++) {
            TumbleweedEntity entity = ModEntities.TUMBLEWEED.get().create(level);
            if (entity == null) {
                throw new IllegalStateException("Could not create a tumbleweed entity");
            }
            entity.moveTo(x, 0.0D, 0.5D, 0.0F, 0.0F);
            entity.hurt(source, 1.0F);
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box, t -> true)) {
                drops++;
                item.discard();
            }
        }
        return drops;
    }

    private static int hurtCountingDiscs(ServerLevel level, DamageSource source, int times) {
        AABB box = new AABB(28.5D, -1.0D, -1.5D, 32.5D, 4.0D, 2.5D);
        int discs = 0;
        for (int i = 0; i < times; i++) {
            TumbleweedEntity entity = ModEntities.TUMBLEWEED.get().create(level);
            if (entity == null) {
                throw new IllegalStateException("Could not create a tumbleweed entity");
            }
            entity.moveTo(30.5D, 0.0D, 0.5D, 0.0F, 0.0F);
            entity.hurt(source, 1.0F);
            List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, box, t -> true);
            for (ItemEntity item : items) {
                if (item.getItem().is(ItemTags.CREEPER_DROP_MUSIC_DISCS)) {
                    discs += item.getItem().getCount();
                }
                item.discard();
            }
        }
        return discs;
    }
}
