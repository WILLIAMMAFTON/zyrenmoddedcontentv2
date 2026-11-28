package net.zyren.cultivation.ability.kits;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import net.zyren.cultivation.ability.core.TimedAttributes;
import net.zyren.cultivation.config.DarkConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/** Light / darkness, temporary absorption and safe teleport spots (Dark + Light kits, 2026-11-28). */
@EventBusSubscriber(modid = "zyrenmoddedcontent_v2")
public final class KitWorld {
	private KitWorld() {
	}

	// ================================================================== light

	/** "Counts as daylight" areas (Light -> Sun pocket sun). */
	static final List<java.util.function.BiPredicate<Level, Vec3>> DAYLIGHT_AREAS = new ArrayList<>();

	static int light(Entity e) {
		return e.level().getMaxLocalRawBrightness(e.blockPosition());
	}

	static boolean inDaylightArea(Entity e) {
		return inDaylightArea(e.level(), e.position());
	}

	static boolean inDaylightArea(Level level, Vec3 at) {
		for (java.util.function.BiPredicate<Level, Vec3> p : DAYLIGHT_AREAS)
			if (p.test(level, at))
				return true;
		return false;
	}

	/** Darkness: light at the entity <= the Dark threshold, and not inside a daylight area. */
	static boolean dark(Entity e) {
		return light(e) <= DarkConfig.DARK_LIGHT.get() && !inDaylightArea(e);
	}

	/** Bright: light >= the Light threshold, or daytime under open sky, or inside a daylight area. */
	static boolean bright(Entity e) {
		return brightAt(e.level(), e.blockPosition()) || inDaylightArea(e);
	}

	static boolean brightAt(Level level, BlockPos pos) {
		return level.getMaxLocalRawBrightness(pos) >= net.zyren.cultivation.config.LightConfig.BRIGHT_LIGHT.get() || day(level) && level.canSeeSky(pos);
	}

	/** Daytime under open sky (or a daylight area): Light -> Sun passive. */
	static boolean openSkyDay(Entity e) {
		return day(e.level()) && e.level().canSeeSky(e.blockPosition().above()) || inDaylightArea(e);
	}

	/** Direct daylight: daytime + open sky + not raining (or a daylight area). */
	static boolean directDaylight(Entity e) {
		return directDaylightAt(e.level(), e.blockPosition().above()) || inDaylightArea(e);
	}

	static boolean directDaylightAt(Level level, BlockPos pos) {
		return day(level) && level.canSeeSky(pos) && !level.isRaining();
	}

	static boolean darkAt(Level level, BlockPos pos) {
		return level.getMaxLocalRawBrightness(pos) <= DarkConfig.DARK_LIGHT.get() && !inDaylightArea(level, Vec3.atBottomCenterOf(pos));
	}

	static boolean day(Level level) {
		if (level.dimensionType().hasFixedTime())
			return false;
		long t = level.getDayTime() % 24000L;
		return t < 12300 || t > 23850;
	}

	/** Midnight in a day-cycle dimension (keeps the day count). */
	static void setMidnight(ServerLevel level) {
		if (level.dimensionType().hasFixedTime())
			return;
		long day = level.getDayTime() - level.getDayTime() % 24000L;
		level.setDayTime(day + 18000L);
	}

	// ================================================================== temporary absorption (exact amounts)

	private static final Map<UUID, Map<String, Long>> ABSORB = new HashMap<>();

	/** Adds {@code hp} absorption health (2 = 1 heart) for the time: raises max absorption with a timed modifier. */
	static void absorb(ServerPlayer p, String id, float hp, int ticks) {
		if (hp <= 0 || ticks <= 0)
			return;
		TimedAttributes.apply(p, Attributes.MAX_ABSORPTION, "absorb_" + id, hp, AttributeModifier.Operation.ADD_VALUE, ticks);
		p.setAbsorptionAmount(p.getAbsorptionAmount() + hp);
		ABSORB.computeIfAbsent(p.getUUID(), k -> new HashMap<>()).put(id, p.serverLevel().getGameTime() + ticks);
	}

	/** Removes up to {@code hp} absorption health; returns how much was removed. */
	static float removeAbsorption(LivingEntity e, float hp) {
		float take = Math.min(hp, e.getAbsorptionAmount());
		if (take > 0)
			e.setAbsorptionAmount(e.getAbsorptionAmount() - take);
		return take;
	}

	static void endAbsorb(ServerPlayer p, String id) {
		Map<String, Long> m = ABSORB.get(p.getUUID());
		if (m == null || m.remove(id) == null)
			return;
		TimedAttributes.remove(p, "absorb_" + id);
		p.setAbsorptionAmount(Math.min(p.getAbsorptionAmount(), p.getMaxAbsorption()));
	}

	@SubscribeEvent
	public static void onTick(PlayerTickEvent.Post event) {
		if (ABSORB.isEmpty() || !(event.getEntity() instanceof ServerPlayer p) || (p.tickCount & 7) != 0)
			return;
		Map<String, Long> m = ABSORB.get(p.getUUID());
		if (m == null)
			return;
		long now = p.serverLevel().getGameTime();
		if (m.values().removeIf(u -> u <= now)) {
			// TimedAttributes removes the modifiers itself; just drop the extra absorption
			p.setAbsorptionAmount(Math.min(p.getAbsorptionAmount(), p.getMaxAbsorption()));
		}
		if (m.isEmpty())
			ABSORB.remove(p.getUUID());
	}

	@SubscribeEvent
	public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		ABSORB.remove(event.getEntity().getUUID());
	}

	public static void resetAll() {
		ABSORB.clear();
	}

	// ================================================================== safe spots

	/** Feet position where the player can stand (solid floor, room for the body). */
	static boolean standable(ServerPlayer p, BlockPos feet) {
		ServerLevel level = p.serverLevel();
		BlockPos floor = feet.below();
		if (level.getBlockState(floor).getCollisionShape(level, floor).isEmpty())
			return false;
		Vec3 at = Vec3.atBottomCenterOf(feet);
		return level.noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(at)) && !level.getBlockState(feet).liquid()
				&& !level.getBlockState(feet.above()).liquid();
	}

	/**
	 * "Selected" spot (user rec 20): the looked-at block within range (standing on top of it); else the
	 * nearest suitable spot within 4 blocks of it; else null (the cast is refused, no cost).
	 */
	static Vec3 selectedSpot(ServerPlayer p, double range, Predicate<BlockPos> extra) {
		BlockPos hit = KitHelp.lookedBlock(p, range);
		if (hit == null)
			return null;
		BlockPos first = hit.above();
		if (standable(p, first) && extra.test(first) && first.getCenter().distanceTo(p.position()) <= range + 1)
			return Vec3.atBottomCenterOf(first);
		BlockPos best = null;
		double bestD = Double.MAX_VALUE;
		for (BlockPos bp : BlockPos.betweenClosed(first.offset(-4, -4, -4), first.offset(4, 4, 4))) {
			double d = bp.distSqr(first);
			if (d > 16 || d >= bestD || bp.getCenter().distanceTo(p.position()) > range + 1)
				continue;
			if (standable(p, bp) && extra.test(bp)) {
				best = bp.immutable();
				bestD = d;
			}
		}
		return best == null ? null : Vec3.atBottomCenterOf(best);
	}
}
