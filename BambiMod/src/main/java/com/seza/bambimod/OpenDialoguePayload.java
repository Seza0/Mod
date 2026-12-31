package com.seza.bambimod;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record OpenDialoguePayload(int entityId, String node) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<OpenDialoguePayload> TYPE = new CustomPacketPayload.Type<>(BambiMod.id("open_dialogue"));
	public static final StreamCodec<RegistryFriendlyByteBuf, OpenDialoguePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, OpenDialoguePayload::entityId,
			ByteBufCodecs.STRING_UTF8, OpenDialoguePayload::node,
			OpenDialoguePayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
