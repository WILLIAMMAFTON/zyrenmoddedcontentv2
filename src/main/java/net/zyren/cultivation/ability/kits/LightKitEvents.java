package net.zyren.cultivation.ability.kits;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import net.zyren.cultivation.ability.core.CastRules;
import net.zyren.cultivation.ability.core.EffectHelper;
import net.zyren.cultivation.ability.core.KitResolver;
import net.zyren.cultivation.ability.core.Motion;
import net.zyren.cultivation.ability.core.ProjectileShields;
import net.zyren.cultivation.ability.core.QiEffects;
import net.zyren.cultivation.ability.core.QiRules;
import net.zyren.cultivation.ability.core.Stun;
import net.zyren.cultivation.ability.core.Targeting;
import net.zyren.cultivation.ability.core.Visibility;
import net.zyren.cultivation.config.LightConfig;
import net.zyren.cultivation.data.AspectData;
import net.zyren.cultivation.data.AspectType;
import net.zyren.cultivation.data.SubAspectType;
import net.zyren.cultivation.network.SensedPlayersMessage;
import net.zyren.cultivation.system.AspectMastery;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Event side of the Light kits (LightKits). */
@EventBusSubscriber(modid = "zyrenmoddedcontent_v2")
public final class LightKitEvents {
	private LightKitEvents() {
	}

	private static long now(ServerPlayer p) {
		return p.serverLevel().getGameTime();
	}

	private static int s(int seconds) {
		return seconds * 20;
	}

	private static final List<Runnable> LATER = new ArrayList<>();

	// ================================================================== fields (WAKey WAKey, Pocket Sun)

	record Field(ResourceKey<Level> level, Vec3 center) {
	}

	static final Map<UUID, Field> WAKEY_FIELDS = new HashMap<>(), SUN_FIELDS = new HashMap<>();

	static void startField(Map<UUID, Field> map, ServerPlayer p) {
		map.put(p.getUUID(), new Field(p.level().dimension(), p.position()));
	}

	static void setMorning(ServerPlayer p) {
		ServerLevel level = p.serverLevel();
		if (level.dimensionType().hasFixedTime())
			return;
		level.setDayTime(level.getDayTime() - level.getDayTime() % 24000L + 1000L);
	}

	static void setNoon(ServerPlayer p) {
		ServerLevel level = p.serverLevel();
		if (level.dimensionType().hasFixedTime())
			return;
		level.setDayTime(level.getDayTime() - level.getDayTime() % 24000L + 6000L);
	}

	static void wakeyTick(ServerPlayer owner) {
		Field f = WAKEY_FIELDS.get(owner.getUUID());
		if (f == null || owner.level().dimension() != f.level())
			return;
		double r = LightConfig.AB2_RADIUS.get();
		for (ServerPlayer o : owner.serverLevel().players()) {
			if (!o.isAlive() || o.isSpectator() || o.position().distanceTo(f.center()) > r)
				continue;
			boolean ally = o == owner || Targeting.isAllied(owner, o);
			if (AspectData.of(o).getActive() == AspectType.LIGHT) {
				EffectHelper.applyPassive(o, MobEffects.MOVEMENT_SPEED, LightConfig.AB2_SPEED.get());
				EffectHelper.applyPassive(o, MobEffects.DIG_SPEED, LightConfig.AB2_HASTE.get());
			}
			if (ally)
				continue;
			if (Visibility.concealed(o) || Visibility.revealed(o))
				Visibility.reveal(o, 40);
			if (AspectData.of(o).getActive() == AspectType.DARK)
				QiEffects.applyEffect(o, MobEffects.WEAKNESS, LightConfig.AB2_WEAKNESS.get(), 40, false);
		}
		Vec3 c = f.center();
		owner.serverLevel().sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1, c.z, 20, r / 3, 1, r / 3, 0);
	}

	/** Inside a running Pocket Sun (anyone's): counts as daylight for Light Sun and Dark darkness checks. */
	static boolean inPocketSun(Level level, Vec3 at) {
		if (SUN_FIELDS.isEmpty() || !(level instanceof ServerLevel sl))
			return false;
		for (Map.Entry<UUID, Field> e : SUN_FIELDS.entrySet()) {
			Field f = e.getValue();
			if (level.dimension() != f.level() || at.distanceTo(f.center()) > LightConfig.SU_AB1_RADIUS.get())
				continue;
			ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(e.getKey());
			if (owner != null && KitParts.running(owner, LightKits.POCKET_SUN))
				return true;
		}
		return false;
	}

	static void sunParticles(ServerPlayer p) {
		Field f = SUN_FIELDS.get(p.getUUID());
		if (f == null || p.level().dimension() != f.level())
			return;
		double r = LightConfig.SU_AB1_RADIUS.get();
		Vec3 c = f.center();
		p.serverLevel().sendParticles(ParticleTypes.WAX_ON, c.x, c.y + 3, c.z, 30, r / 3, 2, r / 3, 0);
	}

	// ================================================================== I See You

	private record Seen(UUID target, long until) {
	}

	private static final Map<UUID, Seen> SEEN = new HashMap<>();

	/** Looked-at unallied player in range; also finds Shadow-concealed players (not unrevealable hides). */
	static ServerPlayer lookedUnallied(ServerPlayer p, double range) {
		Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().normalize().scale(range));
		ServerPlayer best = null;
		double bestD = Double.MAX_VALUE;
		for (ServerPlayer o : p.serverLevel().players()) {
			if (o == p || !o.isAlive() || o.isSpectator() || o.distanceTo(p) > range || Targeting.isAllied(p, o) || CastRules.hiddenUnrevealably(o))
				continue;
			var hit = o.getBoundingBox().inflate(0.3).clip(eye, end);
			if (hit.isPresent() && p.hasLineOfSight(o) && eye.distanceToSqr(hit.get()) < bestD) {
				bestD = eye.distanceToSqr(hit.get());
				best = o;
			}
		}
		return best;
	}

	static void seeYou(ServerPlayer p, ServerPlayer t, int ticks) {
		Visibility.reveal(t, ticks);
		SEEN.put(p.getUUID(), new Seen(t.getUUID(), now(p) + ticks));
		sendSeen(p);
	}

	private static void sendSeen(ServerPlayer p) {
		Seen s = SEEN.get(p.getUUID());
		if (s == null)
			return;
		ServerPlayer t = p.server.getPlayerList().getPlayer(s.target());
		if (t == null || now(p) >= s.until()) {
			SEEN.remove(p.getUUID());
			SensedPlayersMessage.send(p, List.of());
			return;
		}
		AspectType a = AspectData.of(t).getActive();
		SubAspectType sub = KitResolver.formInUse(t);
		String label = (a == null ? "no aspect" : a.displayName() + (sub != null ? " → " + sub.displayName() : ""))
				+ (t.level() != p.level() ? " · other dimension" : "");
		SensedPlayersMessage.send(p, List.of(new SensedPlayersMessage.Entry(t.getGameProfile().getName(), label, t.getX(), t.getZ())));
	}

	// ================================================================== YOU SHALL NOT PASS

	private record Dome(ProjectileShields.Shield shield, ResourceKey<Level> level, Vec3 center) {
	}

	private static final Map<UUID, Dome> NOT_PASS = new HashMap<>();

	static void startNotPass(ServerPlayer p, int ticks) {
		Vec3 c = p.position().add(0, 1, 0);
		double r = LightConfig.SD_AB2_RADIUS.get();
		ProjectileShields.Shield sh = ProjectileShields.sphereByDamage(p, () -> c, r, LightConfig.SD_AB2_CAPACITY.get(), ticks);
		NOT_PASS.put(p.getUUID(), new Dome(sh, p.level().dimension(), c));
		showDome(p, sh, c, r, ticks);
	}

	static void endNotPass(ServerPlayer p) {
		Dome d = NOT_PASS.remove(p.getUUID());
		if (d != null)
			d.shield().end();
	}

	// ================================================================== visuals

	private record Visual(ProjectileShields.Shield shield, ResourceKey<Level> level, Vec3 c, Vec3 normal, double r, long until) {
	}

	private static final List<Visual> VISUALS = new ArrayList<>();

	static void showDome(ServerPlayer p, ProjectileShields.Shield sh, Vec3 c, double r, int ticks) {
		VISUALS.add(new Visual(sh, p.level().dimension(), c, null, r, now(p) + ticks));
	}

	static void showWall(ServerPlayer p, ProjectileShields.Shield sh, Vec3 c, Vec3 normal, int ticks) {
		VISUALS.add(new Visual(sh, p.level().dimension(), c, normal, 0, now(p) + ticks));
	}

	private static void tickVisuals(MinecraftServer server) {
		for (Iterator<Visual> it = VISUALS.iterator(); it.hasNext();) {
			Visual v = it.next();
			ServerLevel level = server.getLevel(v.level());
			if (level == null || !v.shield().alive() || level.getGameTime() >= v.until()) {
				it.remove();
				continue;
			}
			if (v.normal() != null) {
				Vec3 side = new Vec3(-v.normal().z, 0, v.normal().x).normalize();
				double hw = LightConfig.SD_PB1_WIDTH.get() / 2, hh = LightConfig.SD_PB1_HEIGHT.get() / 2;
				for (double a = -hw; a <= hw; a += 0.75)
					for (double b = -hh; b <= hh; b += 0.75) {
						Vec3 at = v.c().add(side.scale(a)).add(0, b, 0);
						level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 1, 0, 0, 0, 0);
					}
				continue;
			}
			int n = (int) Math.min(60, 10 + v.r() * 2);
			for (int i = 0; i < n; i++) {
				double a = level.random.nextDouble() * Math.PI * 2, b = Math.acos(level.random.nextDouble()); // upper half
				level.sendParticles(ParticleTypes.END_ROD, v.c().x + v.r() * Math.sin(b) * Math.cos(a), v.c().y - 1 + v.r() * Math.cos(b),
						v.c().z + v.r() * Math.sin(b) * Math.sin(a), 1, 0, 0, 0, 0);
			}
		}
	}

	// ================================================================== Focused Sunlight / THE SUN IS A DEADLY LASER

	private record Pillar(UUID owner, ResourceKey<Level> level, Vec3 at, long fireAt) {
	}

	private static final List<Pillar> PILLARS = new ArrayList<>();

	static void focused(ServerPlayer p, Vec3 at, int delay) {
		PILLARS.add(new Pillar(p.getUUID(), p.level().dimension(), at, now(p) + delay));
	}

	private static boolean inColumn(Entity e, Vec3 at, double r) {
		double dx = e.getX() - at.x, dz = e.getZ() - at.z;
		return dx * dx + dz * dz <= r * r && e.getY() >= at.y - 4 && e.getY() <= at.y + 16;
	}

	private static List<LivingEntity> inPillar(ServerPlayer p, Vec3 at, double r) {
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : KitHelp.enemies(p, at, r + 16))
			if (inColumn(e, at, r))
				out.add(e);
		return out;
	}

	private static void pillarParticles(ServerLevel level, Vec3 at, double r, int count) {
		for (int i = 0; i < count; i++) {
			double a = level.random.nextDouble() * Math.PI * 2, d = Math.sqrt(level.random.nextDouble()) * r;
			level.sendParticles(ParticleTypes.END_ROD, at.x + Math.cos(a) * d, at.y + level.random.nextDouble() * 12, at.z + Math.sin(a) * d, 1, 0, 0, 0, 0);
		}
	}

	private static void firePillar(MinecraftServer server, Pillar pl) {
		ServerPlayer p = server.getPlayerList().getPlayer(pl.owner());
		if (p == null || !p.isAlive() || p.level().dimension() != pl.level())
			return;
		ServerLevel level = p.serverLevel();
		boolean daylight = KitWorld.directDaylightAt(level, BlockPos.containing(pl.at()).above()) || KitWorld.inDaylightArea(level, pl.at());
		float dmg = (daylight ? LightConfig.SU_PB2_DAYLIGHT : LightConfig.SU_PB2_DAMAGE).get().floatValue();
		for (LivingEntity e : inPillar(p, pl.at(), LightConfig.SU_PB2_RADIUS.get()))
			QiEffects.dealDamage(p, e, dmg);
		pillarParticles(level, pl.at(), LightConfig.SU_PB2_RADIUS.get(), 80);
	}

	private static final class Laser {
		final ResourceKey<Level> level;
		final Vec3 at;
		final long start;
		boolean struck;

		Laser(ServerPlayer p, Vec3 at) {
			level = p.level().dimension();
			this.at = at;
			start = now(p);
		}
	}

	static final Map<UUID, Laser> LASERS = new HashMap<>();

	static void startLaser(ServerPlayer p) {
		BlockPos b = KitHelp.lookedBlock(p, LightConfig.SU_AB2_RANGE.get());
		if (b == null)
			return;
		setNoon(p);
		LASERS.put(p.getUUID(), new Laser(p, Vec3.atBottomCenterOf(b.above())));
	}

	static void laserSecond(ServerPlayer p) {
		Laser l = LASERS.get(p.getUUID());
		if (l == null || p.level().dimension() != l.level)
			return;
		ServerLevel level = p.serverLevel();
		double r = LightConfig.SU_AB2_RADIUS.get();
		long elapsed = now(p) - l.start;
		if (!l.struck) {
			if (elapsed < s(LightConfig.SU_AB2_DELAY.get()) - 5) {
				pillarParticles(level, l.at, r, 15); // warning
				return;
			}
			l.struck = true;
			for (LivingEntity e : inPillar(p, l.at, r)) {
				double dx = e.getX() - l.at.x, dz = e.getZ() - l.at.z;
				QiEffects.dealDamage(p, e, KitHelp.falloff(Math.sqrt(dx * dx + dz * dz), r, LightConfig.SU_AB2_CENTER.get(), LightConfig.SU_AB2_EDGE.get()));
				if (QiEffects.canAffect(e, false))
					e.igniteForSeconds(LightConfig.SU_AB2_FIRE.get());
			}
			level.sendParticles(ParticleTypes.FLASH, l.at.x, l.at.y + 1, l.at.z, 1, 0, 0, 0, 0);
			pillarParticles(level, l.at, r, 150);
			return;
		}
		for (LivingEntity e : inPillar(p, l.at, r))
			QiEffects.dealDamage(p, e, LightConfig.SU_AB2_TICK_DAMAGE.get().floatValue());
		pillarParticles(level, l.at, r, 40);
	}

	// ================================================================== Vitality

	private static final Set<UUID> VITAL_ON = new HashSet<>();
	private static final Map<UUID, Long> LAST_VITAL = new HashMap<>();

	/** Each second while the Vitality passive is on: the first second after it turns on grants absorption (once per gap). */
	static void vitalityOn(ServerPlayer p) {
		if (!VITAL_ON.add(p.getUUID()))
			return;
		long now = now(p);
		Long last = LAST_VITAL.get(p.getUUID());
		if (last != null && now - last < s(LightConfig.VI_PASSIVE_GAP.get()))
			return;
		LAST_VITAL.put(p.getUUID(), now);
		KitWorld.absorb(p, "light_vitality_passive", LightConfig.VI_PASSIVE_ABSORPTION.get().floatValue(), s(LightConfig.VI_PASSIVE_SECONDS.get()));
	}

	private record Boost(double amount, long until) {
	}

	static final Map<UUID, Long> HEAL_CUT = new HashMap<>();
	private static final Map<UUID, Boost> HEAL_BOOST = new HashMap<>();
	/** LIFE FINDS A WAY: target -> until; one refill each. */
	private static final Map<UUID, Long> REFILL = new HashMap<>();
	private static final Map<UUID, Float> ABS_BEFORE = new HashMap<>();

	static void healBoost(ServerPlayer p, double amount, int ticks) {
		long until = now(p) + ticks;
		Boost old = HEAL_BOOST.get(p.getUUID());
		if (old == null || old.until() <= now(p) || amount >= old.amount())
			HEAL_BOOST.put(p.getUUID(), new Boost(amount, until));
	}

	static void armRefill(ServerPlayer p, int ticks) {
		REFILL.put(p.getUUID(), now(p) + ticks);
	}

	@SubscribeEvent
	public static void onHeal(LivingHealEvent event) {
		if (HEAL_CUT.isEmpty() && HEAL_BOOST.isEmpty())
			return;
		LivingEntity e = event.getEntity();
		long now = e.level().getGameTime();
		float amount = event.getAmount();
		Boost b = HEAL_BOOST.get(e.getUUID());
		if (b != null) {
			if (now >= b.until())
				HEAL_BOOST.remove(e.getUUID());
			else
				amount *= (float) (1 + b.amount());
		}
		Long cut = HEAL_CUT.get(e.getUUID());
		if (cut != null) {
			if (now >= cut)
				HEAL_CUT.remove(e.getUUID());
			else
				amount *= (float) (1 - LightConfig.VI_A2_HEAL_CUT.get());
		}
		event.setAmount(amount);
	}

	// ================================================================== effects

	/** Every Light passive: ordinary (non-Qi) Blindness doesn't apply. */
	@SubscribeEvent
	public static void onEffect(MobEffectEvent.Applicable event) {
		if (event.getEntity() instanceof ServerPlayer p && event.getEffectInstance() != null && event.getEffectInstance().is(MobEffects.BLINDNESS)
				&& QiRules.currentSource() == null && LightKits.anyLightPassive(p))
			event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
	}

	// ================================================================== damage

	private static void effect(ServerPlayer attacker, LivingEntity target, Runnable r) {
		QiRules.withSource(attacker, () -> {
			if (QiEffects.canAffect(target, false) && !QiRules.blocksEffect(target, null))
				r.run();
		});
	}

	/** Light "next melee hit" charges. HIGH: before output multipliers (LOW). */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void onHit(LivingDamageEvent.Pre event) {
		LivingEntity target = event.getEntity();
		if (target.level().isClientSide() || !(event.getSource().getEntity() instanceof ServerPlayer attacker) || attacker == target)
			return;
		if (!WaterEvents.isMelee(event.getSource(), attacker))
			return;
		float dmg = event.getNewDamage();
		boolean used = false;
		if (LightKits.FLASHBANG.hit.ready(attacker)) {
			LightKits.FLASHBANG.hit.clear(attacker);
			dmg += LightConfig.A1_DAMAGE.get().floatValue();
			effect(attacker, target, () -> QiEffects.applyEffect(target, MobEffects.BLINDNESS, 1, s(LightConfig.A1_BLIND.get()), false));
			used = true;
		}
		if (LightKits.PERSONAL.hit.ready(attacker)) {
			LightKits.PERSONAL.hit.clear(attacker);
			dmg += LightConfig.SD_A1_DAMAGE.get().floatValue();
			effect(attacker, target, () -> Motion.push(target, attacker.position(), LightConfig.SD_A1_PUSH.get(), 1.0, 0.3, null));
			used = true;
		}
		if (LightKits.BASH.hit.ready(attacker)) {
			LightKits.BASH.hit.clear(attacker);
			dmg += LightConfig.SD_A2_DAMAGE.get().floatValue();
			effect(attacker, target, () -> Stun.apply(target, LightConfig.SD_A2_STUN_TICKS.get()));
			used = true;
		}
		if (LightKits.SOLAR.hit.ready(attacker)) {
			LightKits.SOLAR.hit.clear(attacker);
			dmg += (KitWorld.directDaylight(attacker) ? LightConfig.SU_A1_DAYLIGHT : LightConfig.SU_A1_DAMAGE).get().floatValue();
			used = true;
		}
		if (LightKits.SUNBURN.hit.ready(attacker)) {
			LightKits.SUNBURN.hit.clear(attacker);
			dmg += LightConfig.SU_A2_DAMAGE.get().floatValue();
			effect(attacker, target, () -> target.igniteForSeconds(LightConfig.SU_A2_FIRE.get()));
			used = true;
		}
		if (LightKits.LIFE_TAP.hit.ready(attacker)) {
			LightKits.LIFE_TAP.hit.clear(attacker);
			dmg += LightConfig.VI_A1_DAMAGE.get().floatValue();
			LATER.add(() -> KitWorld.absorb(attacker, "light_life_tap", LightConfig.VI_A1_ABSORPTION.get().floatValue(), s(LightConfig.VI_A1_SECONDS.get())));
			used = true;
		}
		if (LightKits.WITHER.hit.ready(attacker)) {
			LightKits.WITHER.hit.clear(attacker);
			dmg += LightConfig.VI_A2_DAMAGE.get().floatValue();
			effect(attacker, target, () -> HEAL_CUT.put(target.getUUID(), now(attacker) + s(LightConfig.VI_A2_SECONDS.get())));
			used = true;
		}
		if (used) {
			event.setNewDamage(dmg);
			AspectMastery.onAbilityHit(attacker, AspectType.LIGHT, target);
		}
	}

	/** Pocket Sun: Light-active users inside deal bonus direct Qi damage. */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void onQiHit(LivingDamageEvent.Pre event) {
		if (SUN_FIELDS.isEmpty() || !QiEffects.isDealingQiDamage() || !(event.getSource().getEntity() instanceof ServerPlayer a) || a == event.getEntity()
				|| event.getNewDamage() <= 0)
			return;
		if (LightKits.isLight(a) && inPocketSun(a.level(), a.position()))
			event.setNewDamage((float) (event.getNewDamage() * (1 + LightConfig.SU_AB1_BONUS.get())));
	}

	/** YOU SHALL NOT PASS: ordinary melee damage to you / allies inside is cut while the dome has capacity. */
	@SubscribeEvent(priority = EventPriority.LOW)
	public static void onDamaged(LivingDamageEvent.Pre event) {
		if (NOT_PASS.isEmpty() || !(event.getEntity() instanceof ServerPlayer v) || event.getNewDamage() <= 0 || !DarkKitEvents.ordinaryMelee(event.getSource())
				|| QiRules.absoluteBypass(event.getSource()))
			return;
		for (Map.Entry<UUID, Dome> e : NOT_PASS.entrySet()) {
			Dome d = e.getValue();
			if (!d.shield().alive() || v.level().dimension() != d.level() || v.position().distanceTo(d.center()) > LightConfig.SD_AB2_RADIUS.get())
				continue;
			ServerPlayer owner = v.server.getPlayerList().getPlayer(e.getKey());
			if (owner == null || owner != v && !Targeting.isAllied(owner, v))
				continue;
			double prevented = d.shield().consume(event.getNewDamage() * LightConfig.SD_AB2_MELEE_REDUCTION.get());
			event.setNewDamage((float) (event.getNewDamage() - prevented));
			return;
		}
	}

	/** LIFE FINDS A WAY: remember absorption before the hit. */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onBeforeHit(LivingDamageEvent.Pre event) {
		if (!REFILL.isEmpty() && event.getEntity() instanceof ServerPlayer v && REFILL.containsKey(v.getUUID()))
			ABS_BEFORE.put(v.getUUID(), v.getAbsorptionAmount());
	}

	@SubscribeEvent
	public static void onDamagePost(LivingDamageEvent.Post event) {
		if (REFILL.isEmpty() || !(event.getEntity() instanceof ServerPlayer v))
			return;
		Float before = ABS_BEFORE.remove(v.getUUID());
		Long until = REFILL.get(v.getUUID());
		if (until == null || before == null)
			return;
		if (now(v) >= until) {
			REFILL.remove(v.getUUID());
			return;
		}
		DamageSource src = event.getSource();
		Entity from = src.getEntity();
		boolean hostile = from != null && from != v && !(from instanceof ServerPlayer fp && Targeting.isAllied(v, fp));
		if (hostile && before > 0 && v.getAbsorptionAmount() <= 0 && v.isAlive()) {
			REFILL.remove(v.getUUID());
			LATER.add(() -> {
				if (v.isAlive())
					KitWorld.absorb(v, "light_life_refill", LightConfig.VI_AB2_REFILL.get().floatValue(), s(LightConfig.VI_AB2_REFILL_SECONDS.get()));
			});
		}
	}

	// ================================================================== ticks

	@SubscribeEvent
	public static void onServerTick(ServerTickEvent.Post event) {
		if (!LATER.isEmpty()) {
			List<Runnable> run = new ArrayList<>(LATER);
			LATER.clear();
			run.forEach(Runnable::run);
		}
		MinecraftServer server = event.getServer();
		if (!PILLARS.isEmpty()) {
			long t = server.overworld().getGameTime();
			List<Pillar> due = new ArrayList<>();
			for (Iterator<Pillar> it = PILLARS.iterator(); it.hasNext();) {
				Pillar pl = it.next();
				ServerLevel level = server.getLevel(pl.level());
				if (level == null) {
					it.remove();
					continue;
				}
				if (t >= pl.fireAt()) {
					it.remove();
					due.add(pl);
				} else if (t % 5 == 0)
					pillarParticles(level, pl.at(), LightConfig.SU_PB2_RADIUS.get(), 10);
			}
			for (Pillar pl : due)
				firePillar(server, pl);
		}
		if (server.getTickCount() % 10 == 0 && !VISUALS.isEmpty())
			tickVisuals(server);
		if (server.getTickCount() % 20 == 0) {
			if (!SEEN.isEmpty())
				for (UUID id : new ArrayList<>(SEEN.keySet())) {
					ServerPlayer p = server.getPlayerList().getPlayer(id);
					if (p == null)
						SEEN.remove(id);
					else
						sendSeen(p);
				}
			if (!VITAL_ON.isEmpty())
				VITAL_ON.removeIf(id -> {
					ServerPlayer p = server.getPlayerList().getPlayer(id);
					return p == null || !LightKits.passiveOn(p, LightKits.VI_PASSIVE);
				});
		}
	}

	// ================================================================== cleanup

	/** Leaving a Light sub-aspect form. */
	static void leave(ServerPlayer p) {
		VITAL_ON.remove(p.getUUID());
	}

	private static void clear(UUID id) {
		WAKEY_FIELDS.remove(id);
		SUN_FIELDS.remove(id);
		SEEN.remove(id);
		NOT_PASS.remove(id);
		PILLARS.removeIf(pl -> pl.owner().equals(id));
		LASERS.remove(id);
		VITAL_ON.remove(id);
		HEAL_CUT.remove(id);
		HEAL_BOOST.remove(id);
		REFILL.remove(id);
		ABS_BEFORE.remove(id);
	}

	@SubscribeEvent
	public static void onDeath(LivingDeathEvent event) {
		if (event.getEntity() instanceof ServerPlayer p)
			clear(p.getUUID());
		else
			HEAL_CUT.remove(event.getEntity().getUUID());
	}

	@SubscribeEvent
	public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		clear(event.getEntity().getUUID());
	}

	public static void resetAll() {
		LATER.clear();
		WAKEY_FIELDS.clear();
		SUN_FIELDS.clear();
		SEEN.clear();
		NOT_PASS.clear();
		VISUALS.clear();
		PILLARS.clear();
		LASERS.clear();
		VITAL_ON.clear();
		LAST_VITAL.clear();
		HEAL_CUT.clear();
		HEAL_BOOST.clear();
		REFILL.clear();
		ABS_BEFORE.clear();
	}
}
