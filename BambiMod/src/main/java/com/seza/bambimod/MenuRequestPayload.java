package com.seza.bambimod;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record MenuRequestPayload() implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<MenuRequestPayload> TYPE = new CustomPacketPayload.Type<>(BambiMod.id("menu_request"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MenuRequestPayload> CODEC = StreamCodec.unit(new MenuRequestPayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
