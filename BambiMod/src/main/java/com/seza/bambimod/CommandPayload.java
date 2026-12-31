package com.seza.bambimod;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record CommandPayload(int entityId, int command) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<CommandPayload> TYPE = new CustomPacketPayload.Type<>(BambiMod.id("command"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CommandPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, CommandPayload::entityId,
			ByteBufCodecs.VAR_INT, CommandPayload::command,
			CommandPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
