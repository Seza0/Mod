package com.quietneighbor;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.command.CommandManager;
import net.minecraft.util.Identifier;

public class QuietNeighbor implements ModInitializer {
    public static final String ID = "quietneighbor";
    public static EntityType<NeighborEntity> NEIGHBOR;

    @Override
    public void onInitialize() {
        NEIGHBOR = Registry.register(Registries.ENTITY_TYPE, Identifier.of(ID, "neighbor"),
                EntityType.Builder.<NeighborEntity>create(NeighborEntity::new, SpawnGroup.MISC)
                        .dimensions(0.6f, 1.95f).disableSaving().build("neighbor"));
        FabricDefaultAttributeRegistry.register(NEIGHBOR, MobEntity.createMobAttributes());
        ServerTickEvents.END_SERVER_TICK.register(Haunting::tick);
        // keep trust after death
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            for (String tag : oldPlayer.getCommandTags()) {
                if (tag.startsWith("qn_")) newPlayer.addCommandTag(tag);
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
                dispatcher.register(CommandManager.literal("neighbor").requires(s -> s.hasPermissionLevel(2))
                        .then(CommandManager.literal("appear").executes(c -> {
                            Haunting.appear(c.getSource().getPlayerOrThrow());
                            return 1;
                        }))
                        .then(CommandManager.literal("jumpscare").executes(c -> {
                            Haunting.jumpscare(c.getSource().getPlayerOrThrow());
                            return 1;
                        }))));
    }
}
