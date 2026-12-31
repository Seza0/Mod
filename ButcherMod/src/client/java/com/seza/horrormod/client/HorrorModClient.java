package com.seza.horrormod.client;

import com.geckolib.renderer.GeoEntityRenderer;
import com.seza.horrormod.ButcherEntity;
import com.seza.horrormod.HorrorMod;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class HorrorModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRenderers.register(HorrorMod.BUTCHER,
				context -> new GeoEntityRenderer<ButcherEntity, LivingEntityRenderState>(context, HorrorMod.BUTCHER));
		EntityRenderers.register(HorrorMod.BAMBI,
				context -> new GeoEntityRenderer<com.seza.horrormod.BambiEntity, LivingEntityRenderState>(context, HorrorMod.BAMBI));
	}
}
