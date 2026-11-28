package net.zyren.cultivation.network;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import net.zyren.cultivation.client.ClientConcealed;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Server -> all clients: entity ids of concealed players (name tags hidden). Sent when the set changes. */
public record ConcealedPlayersMessage(List<Integer> ids) implements CustomPacketPayload {
	public static final Type<ConcealedPlayersMessage> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("zyrenmoddedcontent_v2", "concealed_players"));
	public static final StreamCodec<ByteBuf, ConcealedPlayersMessage> STREAM_CODEC = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list())
			.map(ConcealedPlayersMessage::new, ConcealedPlayersMessage::ids);

	@Override
	public Type<ConcealedPlayersMessage> type() {
		return TYPE;
	}

	public static void broadcast(MinecraftServer server, Set<Integer> ids) {
		PacketDistributor.sendToAllPlayers(new ConcealedPlayersMessage(new ArrayList<>(ids)));
	}

	public static void send(ServerPlayer p, Set<Integer> ids) {
		PacketDistributor.sendToPlayer(p, new ConcealedPlayersMessage(new ArrayList<>(ids)));
	}

	static void handle(ConcealedPlayersMessage msg, IPayloadContext context) {
		context.enqueueWork(() -> ClientConcealed.update(msg.ids()));
	}
}
