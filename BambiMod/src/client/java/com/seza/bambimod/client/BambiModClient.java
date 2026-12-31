package com.seza.bambimod.client;

import com.geckolib.renderer.GeoEntityRenderer;
import com.seza.bambimod.BambiEntity;
import com.seza.bambimod.BambiMod;
import com.seza.bambimod.OpenDialoguePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class BambiModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRenderers.register(BambiMod.BAMBI,
				context -> new GeoEntityRenderer<BambiEntity, LivingEntityRenderState>(context, BambiMod.BAMBI));
		ClientPlayNetworking.registerGlobalReceiver(OpenDialoguePayload.TYPE, (payload, context) ->
				context.client().gui.setScreen(new DialogueScreen(payload.entityId(), payload.node())));
	}
}
