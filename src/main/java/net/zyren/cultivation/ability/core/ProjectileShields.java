package net.zyren.cultivation.ability.core;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Barriers that stop hostile ordinary projectiles (arrows, tridents, fireballs, snowballs...) — Dark
 * Void and Light Shielding. A projectile is hostile unless its owner is the shield's owner or an
 * ally of them; ownerless / mob projectiles are hostile. Shapes:
 *  - sphere, "crossing": stops projectiles moving from outside to inside (allies' shots from
 *    inside pass anyway since they aren't hostile);
 *  - sphere, "whole area": stops every hostile projectile inside it;
 *  - wall: a flat rectangle, stops projectiles passing through it.
 * Capacity: a count of projectiles, or damage points (arrows: base damage x speed, other projectiles
 * 1, see {@link #damageOf}). Reaching 0 breaks the shield. Instant Qi beams aren't projectiles.
 */
@EventBusSubscriber(modid = "zyrenmoddedcontent_v2")
public final class ProjectileShields {
	private ProjectileShields() {
	}

	public static final class Shield {
		final UUID owner;
		final ResourceKey<Level> level;
		final Supplier<Vec3> center;
		final double radius;
		final boolean wholeArea;
		final Vec3 normal; // wall only
		final double halfWidth, halfHeight;
		final boolean byDamage;
		double capacity;
		final long until;
		boolean broken;
		Runnable onBreak;

		private Shield(ServerPlayer owner, Supplier<Vec3> center, double radius, boolean wholeArea, Vec3 normal, double halfWidth, double halfHeight,
				boolean byDamage, double capacity, int ticks) {
			this.owner = owner.getUUID();
			this.level = owner.level().dimension();
			this.center = center;
			this.radius = radius;
			this.wholeArea = wholeArea;
			this.normal = normal;
			this.halfWidth = halfWidth;
			this.halfHeight = halfHeight;
			this.byDamage = byDamage;
			this.capacity = capacity;
			this.until = owner.serverLevel().getGameTime() + ticks;
		}

		public Shield onBreak(Runnable r) {
			this.onBreak = r;
			return this;
		}

		public boolean alive() {
			return !broken;
		}

		public double capacityLeft() {
			return capacity;
		}

		public void end() {
			broken = true;
		}

		/** Uses up to {@code amount} of the capacity (e.g. melee damage prevented); returns how much was used. Breaks at 0. */
		public double consume(double amount) {
			if (broken || amount <= 0)
				return 0;
			double used = Math.min(amount, capacity);
			capacity -= used;
			if (capacity <= 0) {
				broken = true;
				if (onBreak != null)
					onBreak.run();
			}
			return used;
		}
	}

	private static final List<Shield> SHIELDS = new ArrayList<>();

	/** Sphere around a (possibly moving) center; capacity = projectile count. */
	public static Shield sphere(ServerPlayer owner, Supplier<Vec3> center, double radius, boolean wholeArea, int maxProjectiles, int ticks) {
		Shield s = new Shield(owner, center, radius, wholeArea, null, 0, 0, false, maxProjectiles, ticks);
		SHIELDS.add(s);
		return s;
	}

	/** Sphere whose capacity is damage points. */
	public static Shield sphereByDamage(ServerPlayer owner, Supplier<Vec3> center, double radius, double damageCapacity, int ticks) {
		Shield s = new Shield(owner, center, radius, false, null, 0, 0, true, damageCapacity, ticks);
		SHIELDS.add(s);
		return s;
	}

	/** Flat wall (normal = facing direction) with a damage capacity. */
	public static Shield wall(ServerPlayer owner, Vec3 center, Vec3 normal, double width, double height, double damageCapacity, int ticks) {
		Shield s = new Shield(owner, () -> center, 0, false, normal.normalize(), width / 2, height / 2, true, damageCapacity, ticks);
		SHIELDS.add(s);
		return s;
	}

	/** Damage a projectile would deal, for damage-capacity shields. */
	public static double damageOf(Projectile p) {
		if (p instanceof AbstractArrow a)
			return Math.max(1, Math.ceil(a.getBaseDamage() * a.getDeltaMovement().length()));
		return 1;
	}

	private static boolean hostile(Shield s, Projectile p, ServerLevel level) {
		Entity o = p.getOwner();
		if (o == null || !(o instanceof ServerPlayer op))
			return true;
		if (op.getUUID().equals(s.owner))
			return false;
		ServerPlayer owner = level.getServer().getPlayerList().getPlayer(s.owner);
		return owner == null || !Targeting.isAllied(owner, op);
	}

	private static boolean stops(Shield s, Vec3 from, Vec3 to) {
		Vec3 c = s.center.get();
		if (s.normal != null) {
			double a = from.subtract(c).dot(s.normal), b = to.subtract(c).dot(s.normal);
			if (a == b || Math.signum(a) == Math.signum(b) && a != 0 && b != 0)
				return false;
			double t = a / (a - b);
			Vec3 hit = from.add(to.subtract(from).scale(t)).subtract(c);
			Vec3 side = new Vec3(-s.normal.z, 0, s.normal.x);
			if (side.lengthSqr() < 1.0E-6)
				side = new Vec3(1, 0, 0);
			side = side.normalize();
			Vec3 up = s.normal.cross(side).normalize();
			return Math.abs(hit.dot(side)) <= s.halfWidth && Math.abs(hit.dot(up)) <= s.halfHeight;
		}
		double r2 = s.radius * s.radius;
		if (s.wholeArea)
			return to.distanceToSqr(c) <= r2 || from.distanceToSqr(c) <= r2;
		if (from.distanceToSqr(c) <= r2)
			return false; // already inside
		// closest approach of the segment to the center
		Vec3 d = to.subtract(from);
		double len2 = d.lengthSqr();
		double t = len2 < 1.0E-9 ? 0 : Math.max(0, Math.min(1, c.subtract(from).dot(d) / len2));
		return from.add(d.scale(t)).distanceToSqr(c) <= r2;
	}

	/** Before the projectile moves: if this tick's path crosses a shield, it's destroyed. */
	@SubscribeEvent
	public static void onEntityTick(EntityTickEvent.Pre event) {
		if (SHIELDS.isEmpty() || !(event.getEntity() instanceof Projectile p) || !(p.level() instanceof ServerLevel level) || p.isRemoved())
			return;
		if (p instanceof AbstractArrow a && a.isNoPhysics())
			return;
		Vec3 from = p.position(), to = from.add(p.getDeltaMovement());
		if (p.getDeltaMovement().lengthSqr() < 1.0E-6)
			return; // stuck in the ground
		long now = level.getGameTime();
		for (Shield s : SHIELDS) {
			if (s.broken || s.until <= now || s.level != level.dimension() || !stops(s, from, to) || !hostile(s, p, level))
				continue;
			s.capacity -= s.byDamage ? damageOf(p) : 1;
			level.sendParticles(ParticleTypes.SMOKE, p.getX(), p.getY(), p.getZ(), 6, 0.1, 0.1, 0.1, 0.02);
			p.discard();
			event.setCanceled(true);
			if (s.capacity <= 0) {
				s.broken = true;
				if (s.onBreak != null)
					s.onBreak.run();
			}
			return;
		}
	}

	@SubscribeEvent
	public static void onServerTick(ServerTickEvent.Post event) {
		if (SHIELDS.isEmpty())
			return;
		long now = event.getServer().overworld().getGameTime();
		SHIELDS.removeIf(s -> s.broken || s.until <= now);
	}

	public static void removeAll(UUID owner) {
		SHIELDS.removeIf(s -> s.owner.equals(owner));
	}

	@SubscribeEvent
	public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		removeAll(event.getEntity().getUUID());
	}

	public static void resetAll() {
		SHIELDS.clear();
	}
}
