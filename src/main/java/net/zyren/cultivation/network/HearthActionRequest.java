package net.zyren.cultivation.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -> server: a Qi Network Hearth GUI button (the server checks everything). */
public record HearthActionRequest(BlockPos pos, int action) implements CustomPacketPayload {
	public static final int FILL = 1, TOGGLE = 2;
	public static final Type<HearthActionRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("zyrenmoddedcontent_v2", "hearth_action"));
	public static final StreamCodec<RegistryFriendlyByteBuf, HearthActionRequest> STREAM_CODEC = StreamCodec.of((buf, m) -> {
		buf.writeBlockPos(m.pos());
		buf.writeVarInt(m.action());
	}, buf -> new HearthActionRequest(buf.readBlockPos(), buf.readVarInt()));

	@Override
	public Type<HearthActionRequest> type() {
		return TYPE;
	}

	static void handle(HearthActionRequest msg, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (context.player() instanceof ServerPlayer p)
				net.zyren.cultivation.system.QiHearths.action(p, msg.pos(), msg.action());
		});
	}
}
