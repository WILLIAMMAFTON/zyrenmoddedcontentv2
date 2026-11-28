package net.zyren.cultivation.ability.kits;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import net.zyren.cultivation.ability.core.Ability;
import net.zyren.cultivation.ability.core.AbilitySlot;
import net.zyren.cultivation.ability.core.AbilityState;
import net.zyren.cultivation.ability.core.Buff;
import net.zyren.cultivation.ability.core.KitResolver;
import net.zyren.cultivation.ability.core.Targeting;
import net.zyren.cultivation.data.AspectType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** Shared pieces for the Pure / Dark / Light kits (2026-11-28). */
final class KitHelp {
	private KitHelp() {
	}

	static long now(ServerPlayer p) {
		return p.serverLevel().getGameTime();
	}

	// ================================================================== "next hit within N seconds"

	/** A one-hit charge with its own window. Ends early on nullify of the aspect or when the ability stops being current. */
	static final class NextHit {
		static final List<NextHit> ALL = new ArrayList<>();
		private final String buff;
		private final AspectType aspect;
		private final Supplier<Ability> owner;
		private final Map<UUID, Long> until = new HashMap<>();

		NextHit(String buff, AspectType aspect, Supplier<Ability> owner) {
			this.buff = buff;
			this.aspect = aspect;
			this.owner = owner;
			ALL.add(this);
		}

		void start(ServerPlayer p, int ticks) {
			long end = now(p) + Math.max(1, ticks);
			AbilityState.of(p).addBuff(new Buff(buff, aspect, 1.0, 0, false, end));
			until.put(p.getUUID(), end);
		}

		boolean ready(ServerPlayer p) {
			Long u = until.get(p.getUUID());
			if (u == null)
				return false;
			AbilityState st = AbilityState.of(p);
			long now = now(p);
			if (now > u || !st.hasBuff(buff, now) || !KitResolver.isCurrent(p, owner.get()) || st.isNullified(aspect, now)) {
				clear(p);
				return false;
			}
			return true;
		}

		void clear(ServerPlayer p) {
			until.remove(p.getUUID());
			AbilityState.of(p).removeBuff(buff);
		}

		void clear(UUID id) {
			until.remove(id);
		}

		void clearAll() {
			until.clear();
		}
	}

	/** Ability that arms a NextHit for its window (the hit itself is handled by the kit's events). */
	static class Charge extends KitParts.Cfg {
		final NextHit hit;
		private final Supplier<? extends Number> window;
		private final String ready;

		Charge(AspectType a, AbilitySlot slot, String name, net.zyren.cultivation.data.SubAspectType sub, Supplier<? extends Number> cost, Supplier<? extends Number> cd,
				Supplier<? extends Number> window, String ready) {
			super(a, slot, name, sub, cost, cd, false);
			this.window = window;
			this.ready = ready;
			this.hit = new NextHit(a.id().toLowerCase(java.util.Locale.ROOT) + "_charge:" + name, a, () -> this);
		}

		@Override
		public net.zyren.cultivation.system.ActionResult checkUse(ServerPlayer p) {
			return hit.ready(p) ? net.zyren.cultivation.system.ActionResult.fail(name() + " is already ready.") : net.zyren.cultivation.system.ActionResult.ok("");
		}

		@Override
		public net.zyren.cultivation.system.ActionResult perform(ServerPlayer p) {
			hit.start(p, window.get().intValue() * 20);
			return net.zyren.cultivation.system.ActionResult.ok(name() + ": " + ready);
		}
	}

	/** Every armed hit of the player: the empowered hit and all NextHit charges (Dark "Empty Handed"). */
	static boolean clearArmed(ServerPlayer p) {
		boolean any = AbilityState.of(p).consumeEmpowered(now(p)) != null;
		for (NextHit n : NextHit.ALL)
			if (n.ready(p)) {
				n.clear(p);
				any = true;
			}
		return any;
	}

	static void forgetAll(UUID id) {
		for (NextHit n : NextHit.ALL)
			n.clear(id);
	}

	static void resetAll() {
		for (NextHit n : NextHit.ALL)
			n.clearAll();
	}

	// ================================================================== running timed abilities

	/** Running timed abilities of the player (Reinforce Body is a buff, never one of these). */
	static List<Ability> running(ServerPlayer p) {
		List<Ability> out = new ArrayList<>();
		for (Ability a : AbilityState.of(p).runningSustained())
			if (a.slot() != AbilitySlot.REINFORCE)
				out.add(a);
		return out;
	}

	/** Ends one random running timed ability; returns it or null. */
	static Ability endRandomRunning(ServerPlayer p) {
		List<Ability> list = running(p);
		if (list.isEmpty())
			return null;
		Ability a = list.get(p.getRandom().nextInt(list.size()));
		AbilityState.of(p).endSustained(a, now(p));
		return a;
	}

	static int endAllRunning(ServerPlayer p) {
		List<Ability> list = running(p);
		for (Ability a : list)
			AbilityState.of(p).endSustained(a, now(p));
		return list.size();
	}

	// ================================================================== areas

	static List<ServerPlayer> allies(ServerPlayer user, Vec3 c, double radius, boolean includeSelf) {
		List<ServerPlayer> out = new ArrayList<>();
		for (ServerPlayer o : user.serverLevel().players())
			if (o.isAlive() && !o.isSpectator() && o.position().distanceTo(c) <= radius && (o == user ? includeSelf : Targeting.isAllied(user, o)))
				out.add(o);
		return out;
	}

	/** Unallied living things (players and mobs) around a point. */
	static List<LivingEntity> enemies(ServerPlayer user, Vec3 c, double radius) {
		return PhysicalDefaultKit.around(user, c, radius, false);
	}

	/** Unallied living things touching a beam from the eyes along the look (width = full width). */
	static List<LivingEntity> beam(ServerPlayer user, double length, double width) {
		Vec3 from = user.getEyePosition(), dir = user.getLookAngle().normalize(), to = from.add(dir.scale(length));
		AABB box = new AABB(from, to).inflate(width / 2 + 1);
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : user.serverLevel().getEntitiesOfClass(LivingEntity.class, box, e -> e != user && e.isAlive() && !e.isSpectator()
				&& !(e instanceof ServerPlayer sp && Targeting.isAllied(user, sp)))) {
			Vec3 c = e.getBoundingBox().getCenter();
			double t = Math.max(0, Math.min(length, c.subtract(from).dot(dir)));
			if (c.distanceTo(from.add(dir.scale(t))) <= width / 2 + e.getBbWidth() / 2 + e.getBbHeight() / 4)
				out.add(e);
		}
		return out;
	}

	/** Looked-at player within range (in line of sight), allied or not as asked, or null. */
	static ServerPlayer lookedPlayer(ServerPlayer user, double range, boolean allied) {
		Vec3 eye = user.getEyePosition(), end = eye.add(user.getLookAngle().normalize().scale(range));
		ServerPlayer best = null;
		double bestDist = Double.MAX_VALUE;
		for (ServerPlayer o : user.serverLevel().players()) {
			if (!Targeting.isValid(user, o) || o.distanceTo(user) > range || Targeting.isAllied(user, o) != allied)
				continue;
			var hit = o.getBoundingBox().inflate(0.3).clip(eye, end);
			if (hit.isPresent() && user.hasLineOfSight(o) && eye.distanceToSqr(hit.get()) < bestDist) {
				bestDist = eye.distanceToSqr(hit.get());
				best = o;
			}
		}
		return best;
	}

	/** Distance to the first solid block along the look (or {@code length}). */
	static double clearLength(ServerPlayer user, double length) {
		Vec3 from = user.getEyePosition(), to = from.add(user.getLookAngle().normalize().scale(length));
		BlockHitResult hit = user.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
		return hit.getType() == HitResult.Type.MISS ? length : hit.getLocation().distanceTo(from);
	}

	/** Looked-at solid block within range, or null. */
	static BlockPos lookedBlock(ServerPlayer user, double range) {
		Vec3 from = user.getEyePosition(), to = from.add(user.getLookAngle().normalize().scale(range));
		BlockHitResult hit = user.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
		return hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
	}

	/** Unallied living things in a cone in front of the user (full angle in degrees). */
	static List<LivingEntity> cone(ServerPlayer user, double length, double angleDeg) {
		Vec3 eye = user.getEyePosition(), dir = user.getLookAngle().normalize();
		double cos = Math.cos(Math.toRadians(angleDeg / 2));
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : enemies(user, user.position(), length + 1)) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			double d = to.length();
			if (d <= length && (d < 1 || to.normalize().dot(dir) >= cos))
				out.add(e);
		}
		return out;
	}

	/** Can the user see this point (no solid block in between)? */
	static boolean canSee(ServerPlayer user, Vec3 point) {
		BlockHitResult hit = user.level().clip(new ClipContext(user.getEyePosition(), point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
		return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(point) < 1.0;
	}

	/** Damage falling linearly from {@code center} at the middle to {@code edge} at the radius; 0 outside. */
	static float falloff(double dist, double radius, double center, double edge) {
		if (dist > radius)
			return 0;
		double t = radius <= 0 ? 0 : dist / radius;
		return (float) (center + (edge - center) * t);
	}

	/** Permanent crater: ordinary blocks in the sphere removed with no drops (no block entities, nothing unbreakable or too hard). */
	static int crater(ServerPlayer user, BlockPos c, int radius, double maxHardness) {
		ServerLevel level = user.serverLevel();
		int n = 0;
		for (BlockPos bp : BlockPos.betweenClosed(c.offset(-radius, -radius, -radius), c.offset(radius, radius, radius))) {
			if (bp.distSqr(c) > (double) radius * radius)
				continue;
			BlockState s = level.getBlockState(bp);
			if (s.isAir() || level.getBlockEntity(bp) != null)
				continue;
			float h = s.getDestroySpeed(level, bp);
			if (h < 0 || h > maxHardness)
				continue;
			if (level.removeBlock(bp, false))
				n++;
		}
		return n;
	}
}
