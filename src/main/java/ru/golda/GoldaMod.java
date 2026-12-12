package ru.golda;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public final class GoldaMod implements ModInitializer {
    public static final String MOD_ID = "golda_prison_hunter";
    private static final double MIN_SPAWN_DISTANCE = 3.0;
    private static final double MAX_SPAWN_DISTANCE = 10.0;
    private static final Map<UUID, Integer> TIMOFEY_SPEECH_TICKS = new ConcurrentHashMap<>();

    @Override
    public void onInitialize() {
        NpcBehavior.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("golda_npcs").executes(context -> {
                ServerPlayer player = context.getSource().getPlayerOrException();
                ServerLevel level = (ServerLevel) player.level();
                String[] names = {
                    "Навальный",
                    "Алексей Навальный (зелёнка)",
                    "Старик-охранник 1",
                    "Старик-охранник 2",
                    "Старик-охранник 3",
                    "Охранник на посту",
                    "коч братан"
                };
                int spawned = 0;
                for (int i = 0; i < names.length; i++) {
                    var type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:villager"));
                    Villager npc = (Villager) type.create(level, EntitySpawnReason.COMMAND);
                    if (npc == null) continue;
                    double angle = (Math.PI * 2.0 * i) / names.length;
                    npc.setPos(player.getX() + Math.cos(angle) * 3.0, player.getY(), player.getZ() + Math.sin(angle) * 3.0);
                    npc.setCustomName(Component.literal(names[i]));
                    npc.setCustomNameVisible(true);
                    npc.setPersistenceRequired();
                    if (level.addFreshEntity(npc)) spawned++;
                }
                final int count = spawned;
                context.getSource().sendSuccess(
                    () -> Component.literal("Создано NPC: " + count + ". Поведение активировано."), false);
                return spawned;
            }))
        );

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("golda").executes(context -> {
                ServerPlayer player = context.getSource().getPlayerOrException();
                ServerLevel level = (ServerLevel) player.level();

                Zombie hunter = (Zombie) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:zombie")).create(level, EntitySpawnReason.COMMAND);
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

                hunter.setPos(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5);
                hunter.setYRot(level.getRandom().nextFloat() * 360.0F);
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
                TIMOFEY_SPEECH_TICKS.put(hunter.getUUID(), 0);

                context.getSource().sendSuccess(
                    () -> Component.literal("Тимофей появился в пределах 10 блоков. Спасайся!"), false);
                return 1;
            }))
        );

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // Use a snapshot so stale entries can be removed without mutating a live map view.
            for (Map.Entry<UUID, Integer> entry :
                    new java.util.HashMap<>(TIMOFEY_SPEECH_TICKS).entrySet()) {
                UUID uuid = entry.getKey();
                int previousTicks = entry.getValue();
                Zombie hunter = null;
                for (ServerLevel level : server.getAllLevels()) {
                    var found = level.getEntity(uuid);
                    if (found instanceof Zombie zombie) {
                        hunter = zombie;
                        break;
                    }
                }
                if (hunter == null || !hunter.isAlive() || !hunter.isAggressive()
                        || hunter.getTarget() == null) {
                    TIMOFEY_SPEECH_TICKS.remove(uuid, previousTicks);
                    continue;
                }

                int ticks = previousTicks + 1;
                if (ticks >= 200) {
                    server.getPlayerList().broadcastSystemMessage(
                        Component.literal("КОБЕЛЬДЖОООООН"), false);
                    ticks = 0;
                }
                TIMOFEY_SPEECH_TICKS.replace(uuid, previousTicks, ticks);
            }
        });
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

            hunter.setPos(x + 0.5, y, z + 0.5);
            if (level.noCollision(hunter)) return feet;
        }
        return null;
    }
}
