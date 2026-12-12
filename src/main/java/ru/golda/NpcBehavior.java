package ru.golda;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class NpcBehavior {
    private static final String NAVALNY = "Навальный";
    private static final String GREEN_NAVALNY = "Алексей Навальный (зелёнка)";
    private static final String KOCH = "коч братан";
    private static final EntityType<?> SLIME_TYPE = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:slime"));
    private static final EntityType<?> MAGMA_CUBE_TYPE = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:magma_cube"));
    private static final Map<UUID, Integer> KOCH_CHAT_TICKS = new ConcurrentHashMap<>();

    private NpcBehavior() {}

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> configure(entity));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damage, blocked) -> {
            if (!(entity instanceof Mob mob) || !isRetaliatingNpc(mob)) return;
            Entity attacker = source.getEntity();
            if (attacker instanceof LivingEntity livingAttacker) {
                mob.setTarget(livingAttacker);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // Iterate over a snapshot; do not mutate map entries from removeIf/replaceAll callbacks.
            for (Map.Entry<UUID, Integer> entry :
                    new java.util.HashMap<>(KOCH_CHAT_TICKS).entrySet()) {
                UUID uuid = entry.getKey();
                int previousTicks = entry.getValue();
                Entity entity = null;
                ServerLevel entityLevel = null;
                for (ServerLevel level : server.getAllLevels()) {
                    Entity found = level.getEntity(uuid);
                    if (found != null) {
                        entity = found;
                        entityLevel = level;
                        break;
                    }
                }
                if (!(entity instanceof Villager koch) || !koch.isAlive() || entityLevel == null) {
                    KOCH_CHAT_TICKS.remove(uuid, previousTicks);
                    continue;
                }

                boolean playerNearby = false;
                for (ServerPlayer player : entityLevel.players()) {
                    if (koch.distanceToSqr(player) <= 16.0 * 16.0) {
                        playerNearby = true;
                        break;
                    }
                }
                if (!playerNearby) {
                    KOCH_CHAT_TICKS.replace(uuid, previousTicks, 0);
                    continue;
                }
                int ticks = previousTicks + 1;
                if (ticks >= 60) {
                    server.getPlayerList().broadcastSystemMessage(
                        Component.literal("коч коооооч братан"), false);
                    ticks = 0;
                }
                KOCH_CHAT_TICKS.replace(uuid, previousTicks, ticks);
            }
        });
    }

    private static void configure(Entity entity) {
        if (!(entity instanceof Mob mob) || mob.getCustomName() == null) return;
        String name = mob.getCustomName().getString();

        if (KOCH.equalsIgnoreCase(name) && mob instanceof Villager villager) {
            villager.goalSelector.addGoal(0,
                new AvoidEntityGoal<>(villager, Player.class, 16.0F, 1.4D, 1.8D));
            KOCH_CHAT_TICKS.putIfAbsent(villager.getUUID(), 0);
            return;
        }

        if (isGuard(name) && mob instanceof Villager villager) {
            villager.goalSelector.addGoal(2, new MeleeAttackGoal(villager, 1.0D, true));
            villager.targetSelector.addGoal(1,
                new NearestAttackableTargetGoal<>(villager, LivingEntity.class, 10, true, false,
                    (target, level) -> (target instanceof Monster && !(target instanceof Creeper)) || target.getType() == SLIME_TYPE || target.getType() == MAGMA_CUBE_TYPE));
            return;
        }

        if ((NAVALNY.equals(name) || GREEN_NAVALNY.equals(name)) && mob instanceof Villager) {
            mob.targetSelector.removeAllGoals(goal -> goal instanceof NearestAttackableTargetGoal<?>);
            mob.goalSelector.addGoal(2, new MeleeAttackGoal((PathfinderMob) mob, 1.0D, true));
            mob.targetSelector.addGoal(1,
                new NearestAttackableTargetGoal<>(mob, Villager.class, 10, true, false,
                    (target, level) -> target.getCustomName() == null));
        }
    }

    private static boolean isGuard(String name) {
        return name.startsWith("Старик-охранник") || name.equals("Охранник на посту");
    }

    private static boolean isRetaliatingNpc(Mob mob) {
        if (mob.getCustomName() == null) return false;
        String name = mob.getCustomName().getString();
        return isGuard(name) || NAVALNY.equals(name) || GREEN_NAVALNY.equals(name);
    }
}
