package com.seza.bambimod.client;

import com.geckolib.renderer.GeoEntityRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import com.seza.bambimod.BambiEntity;
import com.seza.bambimod.BambiMod;
import com.seza.bambimod.HunterEntity;
import com.seza.bambimod.MenuRequestPayload;
import com.seza.bambimod.OpenDialoguePayload;
import com.seza.bambimod.OpenMenuPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class BambiModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRenderers.register(BambiMod.BAMBI,
				context -> new GeoEntityRenderer<BambiEntity, LivingEntityRenderState>(context, BambiMod.BAMBI));
		EntityRenderers.register(BambiMod.ARCHER,
				context -> new GeoEntityRenderer<HunterEntity, LivingEntityRenderState>(context, BambiMod.ARCHER));
		EntityRenderers.register(BambiMod.TRAPPER,
				context -> new GeoEntityRenderer<HunterEntity, LivingEntityRenderState>(context, BambiMod.TRAPPER));
		EntityRenderers.register(BambiMod.BOSS,
				context -> new GeoEntityRenderer<HunterEntity, LivingEntityRenderState>(context, BambiMod.BOSS));
		ClientPlayNetworking.registerGlobalReceiver(OpenDialoguePayload.TYPE, (payload, context) ->
				context.client().gui.setScreen(new DialogueScreen(payload)));
		ClientPlayNetworking.registerGlobalReceiver(OpenMenuPayload.TYPE, (payload, context) ->
				context.client().gui.setScreen(new MenuScreen(payload)));

		KeyMapping.Category category = KeyMapping.Category.register(BambiMod.id("main"));
		KeyMapping menu = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.bambimod.menu", InputConstants.KEY_G, category));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (menu.consumeClick()) {
				if (client.player != null) {
					ClientPlayNetworking.send(new MenuRequestPayload());
				}
			}
		});
	}
}
