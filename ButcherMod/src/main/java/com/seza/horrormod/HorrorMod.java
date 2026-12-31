package com.seza.horrormod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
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

public class HorrorMod implements ModInitializer {
	public static final String MOD_ID = "horrormod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final ResourceKey<EntityType<?>> BUTCHER_KEY = ResourceKey.create(Registries.ENTITY_TYPE, id("butcher"));
	public static final EntityType<ButcherEntity> BUTCHER = Registry.register(BuiltInRegistries.ENTITY_TYPE, BUTCHER_KEY,
			EntityType.Builder.of(ButcherEntity::new, MobCategory.MISC)
					.sized(0.8F, 2.3F)
					.eyeHeight(2.0F)
					.clientTrackingRange(10)
					.build(BUTCHER_KEY));

	public static final ResourceKey<EntityType<?>> BAMBI_KEY = ResourceKey.create(Registries.ENTITY_TYPE, id("bambi"));
	public static final EntityType<BambiEntity> BAMBI = Registry.register(BuiltInRegistries.ENTITY_TYPE, BAMBI_KEY,
			EntityType.Builder.of(BambiEntity::new, MobCategory.MISC)
					.sized(0.4F, 0.65F)
					.eyeHeight(0.45F)
					.clientTrackingRange(10)
					.build(BAMBI_KEY));

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ModSounds.init();
		FabricDefaultAttributeRegistry.register(BUTCHER, ButcherEntity.createButcherAttributes());
		FabricDefaultAttributeRegistry.register(BAMBI, BambiEntity.createBambiAttributes());
		// Place the one and only cabin of this world.
		ServerLifecycleEvents.SERVER_STARTED.register(CabinPlacer::placeOnce);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> ButcherCommands.register(dispatcher));
	}
}
