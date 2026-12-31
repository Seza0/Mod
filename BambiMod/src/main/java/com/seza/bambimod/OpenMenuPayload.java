package com.seza.bambimod;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record OpenMenuPayload(int entityId, int points, int level, int need) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<OpenMenuPayload> TYPE = new CustomPacketPayload.Type<>(BambiMod.id("open_menu"));
	public static final StreamCodec<RegistryFriendlyByteBuf, OpenMenuPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, OpenMenuPayload::entityId,
			ByteBufCodecs.VAR_INT, OpenMenuPayload::points,
			ByteBufCodecs.VAR_INT, OpenMenuPayload::level,
			ByteBufCodecs.VAR_INT, OpenMenuPayload::need,
			OpenMenuPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
