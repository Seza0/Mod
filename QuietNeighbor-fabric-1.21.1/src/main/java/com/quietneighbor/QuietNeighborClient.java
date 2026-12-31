package com.quietneighbor;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.util.Identifier;

public class QuietNeighborClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(QuietNeighbor.NEIGHBOR, Renderer::new);
    }

    private static class Renderer extends BipedEntityRenderer<NeighborEntity, BipedEntityModel<NeighborEntity>> {
        private static final Identifier TEXTURE = Identifier.of(QuietNeighbor.ID, "textures/entity/neighbor.png");

        Renderer(EntityRendererFactory.Context context) {
            super(context, new BipedEntityModel<>(context.getPart(EntityModelLayers.PLAYER)), 0.5f);
        }

        @Override
        public Identifier getTexture(NeighborEntity entity) {
            return TEXTURE;
        }
    }
}
