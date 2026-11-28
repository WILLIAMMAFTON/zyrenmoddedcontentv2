package net.zyren.cultivation.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.handling.IPayloadContext;

import net.zyren.cultivation.client.ClientHearth;

/** Server -> client: the open Qi Network Hearth's state (shown on its GUI). */
public record HearthStatusMessage(BlockPos pos, double qi, double capacity, boolean on, String owner) implements CustomPacketPayload {
	public static final Type<HearthStatusMessage> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("zyrenmoddedcontent_v2", "hearth_status"));
	public static final StreamCodec<RegistryFriendlyByteBuf, HearthStatusMessage> STREAM_CODEC = StreamCodec.of((buf, m) -> {
		buf.writeBlockPos(m.pos());
		buf.writeDouble(m.qi());
		buf.writeDouble(m.capacity());
		buf.writeBoolean(m.on());
		buf.writeUtf(m.owner(), 64);
	}, buf -> new HearthStatusMessage(buf.readBlockPos(), buf.readDouble(), buf.readDouble(), buf.readBoolean(), buf.readUtf(64)));

	@Override
	public Type<HearthStatusMessage> type() {
		return TYPE;
	}

	static void handle(HearthStatusMessage msg, IPayloadContext context) {
		context.enqueueWork(() -> ClientHearth.update(msg));
	}
}
