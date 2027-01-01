package com.seza.bambimod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class BambiMod implements ModInitializer {
	public static final String MOD_ID = "bambimod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final ResourceKey<EntityType<?>> BAMBI_KEY = ResourceKey.create(Registries.ENTITY_TYPE, id("bambi"));
	public static final EntityType<BambiEntity> BAMBI = Registry.register(BuiltInRegistries.ENTITY_TYPE, BAMBI_KEY,
			EntityType.Builder.of(BambiEntity::new, MobCategory.MISC)
					.sized(0.6F, 1.2F)
					.eyeHeight(0.9F)
					.clientTrackingRange(10)
					.build(BAMBI_KEY));

	public static final EntityType<HunterEntity> ARCHER = hunter("hunter_archer");
	public static final EntityType<HunterEntity> TRAPPER = hunter("hunter_trapper");
	public static final EntityType<HunterEntity> BOSS = hunter("hunter_boss");

	// A little bigger to look at than a player, but no taller than a doorway.
	private static EntityType<HunterEntity> hunter(String name) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key,
				EntityType.Builder.<HunterEntity>of(HunterEntity::new, MobCategory.MONSTER)
						.sized(0.6F, 1.95F)
						.eyeHeight(1.7F)
						.clientTrackingRange(10)
						.build(key));
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		FabricDefaultAttributeRegistry.register(BAMBI, BambiEntity.createBambiAttributes());
		FabricDefaultAttributeRegistry.register(ARCHER, HunterEntity.attributes(20.0, 3.0, 0.28));
		FabricDefaultAttributeRegistry.register(TRAPPER, HunterEntity.attributes(24.0, 4.0, 0.27));
		FabricDefaultAttributeRegistry.register(BOSS, HunterEntity.attributes(100.0, 7.0, 0.29));

		PayloadTypeRegistry.clientboundPlay().register(OpenDialoguePayload.TYPE, OpenDialoguePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ReplyPayload.TYPE, ReplyPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(ReplyPayload.TYPE, (payload, context) -> {
			if (context.player().level().getEntity(payload.entityId()) instanceof BambiEntity bambi) {
				bambi.reply(context.player(), payload.node(), payload.choice());
			}
		});

		PayloadTypeRegistry.serverboundPlay().register(MenuRequestPayload.TYPE, MenuRequestPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(CommandPayload.TYPE, CommandPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(OpenMenuPayload.TYPE, OpenMenuPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(MenuRequestPayload.TYPE, (payload, context) -> BambiEntity.openMenu(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(CommandPayload.TYPE, (payload, context) -> {
			if (context.player().level().getEntity(payload.entityId()) instanceof BambiEntity bambi) {
				bambi.command(context.player(), payload.command());
			}
		});

		ModSounds.init();
		ServerLifecycleEvents.SERVER_STARTED.register(HousePlacer::placeOnce);
		ServerTickEvents.END_SERVER_TICK.register(HousePlacer::tick);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> BambiCommands.register(dispatcher));
	}
}
