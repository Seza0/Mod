package com.seza.bambimod;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ReplyPayload(int entityId, String node, int choice) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<ReplyPayload> TYPE = new CustomPacketPayload.Type<>(BambiMod.id("reply"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ReplyPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, ReplyPayload::entityId,
			ByteBufCodecs.STRING_UTF8, ReplyPayload::node,
			ByteBufCodecs.VAR_INT, ReplyPayload::choice,
			ReplyPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
