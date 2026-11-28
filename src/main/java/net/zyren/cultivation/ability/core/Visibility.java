package net.zyren.cultivation.ability.core;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import net.zyren.cultivation.network.ConcealedPlayersMessage;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Concealment / revelation (Dark -> Shadow, Light). A CONCEALED player has no name tag and is left
 * off HUD sensing lists (direct sight / targeting by looking still works). A REVEALED player
 * glows and can't be concealed (and loses revealable targeting hides, see CastRules). Space's
 * dimentional shift is not affected by reveals. Name tags are hidden client-side from the set of
 * concealed players that this class broadcasts when it changes.
 */
@EventBusSubscriber(modid = "zyrenmoddedcontent_v2")
public final class Visibility {
	private Visibility() {
	}

	private static final Map<UUID, Long> CONCEALED = new HashMap<>(), REVEALED = new HashMap<>();
	private static Set<Integer> lastSent = Set.of();

	private static boolean live(Map<UUID, Long> map, ServerPlayer p) {
		Long u = map.get(p.getUUID());
		if (u == null)
			return false;
		if (p.serverLevel().getGameTime() >= u) {
			map.remove(p.getUUID());
			return false;
		}
		return true;
	}

	/** Concealed for this long (refreshed by passives each second). */
	public static void conceal(ServerPlayer p, int ticks) {
		CONCEALED.put(p.getUUID(), p.serverLevel().getGameTime() + ticks);
	}

	public static void unconceal(ServerPlayer p) {
		CONCEALED.remove(p.getUUID());
	}

	public static boolean revealed(ServerPlayer p) {
		return !REVEALED.isEmpty() && live(REVEALED, p);
	}

	/** Revealed (and Glowing) for this long; ends concealment. */
	public static void reveal(ServerPlayer p, int ticks) {
		long until = p.serverLevel().getGameTime() + ticks;
		REVEALED.merge(p.getUUID(), until, Math::max);
		QiEffects.applyEffect(p, MobEffects.GLOWING, 1, ticks, false);
	}

	public static boolean concealed(ServerPlayer p) {
		return !CONCEALED.isEmpty() && live(CONCEALED, p) && !revealed(p);
	}

	/** Left off HUD sensing lists / Qi info: concealed, or hidden from targeting (Space dimentional shift, sidestep...). */
	public static boolean hiddenFromSensing(ServerPlayer p) {
		return concealed(p) || CastRules.hiddenFromTargeting(p);
	}

	@SubscribeEvent
	public static void onServerTick(ServerTickEvent.Post event) {
		MinecraftServer server = event.getServer();
		if (server.getTickCount() % 10 != 0)
			return;
		Set<Integer> now = new HashSet<>();
		for (ServerPlayer p : server.getPlayerList().getPlayers())
			if (concealed(p))
				now.add(p.getId());
		if (!now.equals(lastSent)) {
			lastSent = now;
			ConcealedPlayersMessage.broadcast(server, now);
		}
	}

	@SubscribeEvent
	public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer p)
			ConcealedPlayersMessage.send(p, lastSent);
	}

	@SubscribeEvent
	public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		CONCEALED.remove(event.getEntity().getUUID());
		REVEALED.remove(event.getEntity().getUUID());
	}

	public static void resetAll() {
		CONCEALED.clear();
		REVEALED.clear();
		lastSent = Set.of();
	}
}
