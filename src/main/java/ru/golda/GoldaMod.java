package ru.golda;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.concurrent.ThreadLocalRandom;

public final class GoldaMod implements ModInitializer {
    public static final String MOD_ID = "golda_prison_hunter";
    private static final double MIN_SPAWN_DISTANCE = 3.0;
    private static final double MAX_SPAWN_DISTANCE = 10.0;

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("golda").executes(context -> {
                ServerPlayer player = context.getSource().getPlayerOrException();
                ServerLevel level = (ServerLevel) player.level();

                Zombie hunter = EntityType.byString("minecraft:zombie")
                    .map(type -> (Zombie) type.create(level, EntitySpawnReason.COMMAND))
                    .orElse(null);
                if (hunter == null) {
                    context.getSource().sendFailure(Component.literal("Не удалось создать Тимофея."));
                    return 0;
                }

                BlockPos spawnPos = findSpawnPosition(level, player, hunter);
                if (spawnPos == null) {
                    context.getSource().sendFailure(Component.literal(
                        "Рядом нет безопасного места для появления Тимофея. Освободи пространство и попробуй снова."));
                    return 0;
                }

                hunter.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5,
                    level.getRandom().nextFloat() * 360.0F, 0.0F);
                hunter.setCustomName(Component.literal("Тимофей"));
                hunter.setCustomNameVisible(true);
                hunter.setPersistenceRequired();

                var maxHealth = hunter.getAttribute(Attributes.MAX_HEALTH);
                if (maxHealth != null) maxHealth.setBaseValue(40.0);
                var attack = hunter.getAttribute(Attributes.ATTACK_DAMAGE);
                if (attack != null) attack.setBaseValue(10.0);
                var follow = hunter.getAttribute(Attributes.FOLLOW_RANGE);
                if (follow != null) follow.setBaseValue(32.0);
                hunter.setHealth(40.0F);
                hunter.setTarget(player);
                hunter.setAggressive(true);

                if (!level.addFreshEntity(hunter)) {
                    context.getSource().sendFailure(Component.literal("Тимофей не смог появиться."));
                    return 0;
                }

                context.getSource().sendSuccess(
                    () -> Component.literal("Тимофей появился в пределах 10 блоков. Спасайся!"), false);
                return 1;
            }))
        );
    }

    /** Finds a clear position on solid ground, never farther than ten blocks away. */
    private static BlockPos findSpawnPosition(ServerLevel level, ServerPlayer player, Zombie hunter) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int attempt = 0; attempt < 48; attempt++) {
            double angle = random.nextDouble(0.0, Math.PI * 2.0);
            double distance = random.nextDouble(MIN_SPAWN_DISTANCE, MAX_SPAWN_DISTANCE);
            int x = (int) Math.floor(player.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(player.getZ() + Math.sin(angle) * distance);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos feet = new BlockPos(x, y, z);

            if (!level.getBlockState(feet.below()).isSolid()) continue;
            if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) continue;
            if (!level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) continue;

            hunter.moveTo(x + 0.5, y, z + 0.5, 0.0F, 0.0F);
            if (level.noCollision(hunter)) return feet;
        }
        return null;
    }
}