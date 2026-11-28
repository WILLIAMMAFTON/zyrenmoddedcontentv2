package net.zyren.cultivation.ability.kits;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import net.zyren.cultivation.ability.core.Ability;
import net.zyren.cultivation.ability.core.AbilityService;
import net.zyren.cultivation.ability.core.AbilitySlot;
import net.zyren.cultivation.ability.core.AbilityState;
import net.zyren.cultivation.ability.core.CastRules;
import net.zyren.cultivation.ability.core.EffectHelper;
import net.zyren.cultivation.ability.core.KitResolver;
import net.zyren.cultivation.ability.core.Motion;
import net.zyren.cultivation.ability.core.QiEffects;
import net.zyren.cultivation.ability.core.QiRules;
import net.zyren.cultivation.ability.core.Targeting;
import net.zyren.cultivation.config.PureConfig;
import net.zyren.cultivation.data.SubAspectType;
import net.zyren.cultivation.system.ActionResult;
import net.zyren.cultivation.system.AspectMastery;
import net.zyren.cultivation.system.QiCoreStorage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Event side of the Pure kits (PureKits). */
@EventBusSubscriber(modid = "zyrenmoddedcontent_v2")
public final class PureKitEvents {
	private PureKitEvents() {
	}

	private static long now(ServerPlayer p) {
		return p.serverLevel().getGameTime();
	}

	private static boolean live(Map<UUID, Long> map, ServerPlayer p) {
		Long u = map.get(p.getUUID());
		if (u == null)
			return false;
		if (now(p) > u) {
			map.remove(p.getUUID());
			return false;
		}
		return true;
	}

	static boolean nonUltimate(Ability a) {
		return a.slot() != AbilitySlot.ABILITY_2 && a.slot() != AbilitySlot.ULTIMATE;
	}

	// ================================================================== cast rules

	/** Not Today: player -> tick until which their Qi theft abilities are locked. */
	static final Map<UUID, Long> THEFT_LOCK = new HashMap<>();
	/** Qi Tuning: player -> tick until which their next paid non-ultimate technique is discounted. */
	static final Map<UUID, Long> TUNED = new HashMap<>();
	private static UUID pendingTune;

	private static boolean isTheft(Ability a) {
		String n = a.name().toLowerCase(Locale.ROOT);
		for (String s : PureConfig.THEFT_ABILITIES.get())
			if (s.toLowerCase(Locale.ROOT).trim().equals(n))
				return true;
		return false;
	}

	static final CastRules.Rule RULES = new CastRules.Rule() {
		@Override
		public ActionResult refuse(ServerPlayer p, Ability a, long now) {
			if (!THEFT_LOCK.isEmpty() && live(THEFT_LOCK, p) && isTheft(a))
				return ActionResult.fail("Your Qi theft is locked (Not Today).");
			return null;
		}

		@Override
		public double discount(ServerPlayer p, Ability a, double cost) {
			if (!nonUltimate(a))
				return 0;
			double best = 0;
			if (!TUNED.isEmpty() && live(TUNED, p)) {
				best = Math.min(cost * PureConfig.EN_PB2_DISCOUNT.get(), PureConfig.EN_PB2_MAX.get());
				pendingTune = p.getUUID();
			}
			if (limitedNow(p))
				best = Math.max(best, Math.min(cost * PureConfig.EN_AB2_DISCOUNT.get(), PureConfig.EN_AB2_MAX.get()));
			return best;
		}

		@Override
		public void used(ServerPlayer p, Ability a, long now) {
			if (p.getUUID().equals(pendingTune)) {
				TUNED.remove(p.getUUID()); // consumed by this paid cast (even if a bigger discount applied)
				p.displayClientMessage(Component.literal("Qi tuning used."), true);
			}
			pendingTune = null;
		}
	};

	// ================================================================== LIMITERS ARE OPTIONAL

	private record Lim(UUID caster, long until) {
	}

	private static final Map<UUID, Lim> LIMITED = new HashMap<>();

	static void startLimiters(ServerPlayer caster, int ticks) {
		long until = now(caster) + ticks;
		for (ServerPlayer a : KitHelp.allies(caster, caster.position(), PureConfig.EN_AB2_RADIUS.get(), true)) {
			LIMITED.put(a.getUUID(), new Lim(caster.getUUID(), until));
			if (a != caster)
				a.displayClientMessage(Component.literal(caster.getGameProfile().getName() + ": LIMITERS ARE OPTIONAL!"), true);
		}
	}

	static List<ServerPlayer> limited(ServerPlayer caster) {
		List<ServerPlayer> out = new ArrayList<>();
		for (Map.Entry<UUID, Lim> e : LIMITED.entrySet())
			if (e.getValue().caster().equals(caster.getUUID())) {
				ServerPlayer a = caster.server.getPlayerList().getPlayer(e.getKey());
				if (a != null && a.isAlive())
					out.add(a);
			}
		return out;
	}

	static void endLimiters(ServerPlayer caster) {
		LIMITED.values().removeIf(l -> l.caster().equals(caster.getUUID()));
	}

	static boolean limitedNow(ServerPlayer p) {
		Lim l = LIMITED.get(p.getUUID());
		if (l == null)
			return false;
		if (now(p) > l.until()) {
			LIMITED.remove(p.getUUID());
			return false;
		}
		return true;
	}

	// ================================================================== ABSOLUTE PURITY

	private record Field(ResourceKey<Level> level, Vec3 center, Set<UUID> done) {
	}

	static final Map<UUID, Field> FIELDS = new HashMap<>();

	static void startPurity(ServerPlayer p) {
		FIELDS.put(p.getUUID(), new Field(p.level().dimension(), p.position(), new HashSet<>()));
		purityTick(p);
	}

	static void purityTick(ServerPlayer p) {
		Field f = FIELDS.get(p.getUUID());
		if (f == null || p.level().dimension() != f.level())
			return;
		double r = PureConfig.AB2_RADIUS.get();
		for (ServerPlayer o : new ArrayList<>(p.serverLevel().players())) {
			if (!o.isAlive() || o.isSpectator() || f.done().contains(o.getUUID()) || o.position().distanceTo(f.center()) > r)
				continue;
			if (o == p || Targeting.isAllied(p, o)) {
				PureKits.cleanse(o);
				f.done().add(o.getUUID());
			} else if (Targeting.isValid(p, o) && QiRules.isCorruptedPlayer(o)) {
				QiEffects.dealDamage(p, o, PureConfig.AB2_ENTRY_DAMAGE.get().floatValue());
				f.done().add(o.getUUID());
			}
		}
		Vec3 c = f.center();
		p.serverLevel().sendParticles(ParticleTypes.END_ROD, c.x, c.y + 0.5, c.z, 20, r / 2, 0.5, r / 2, 0);
	}

	/** Inside an ABSOLUTE PURITY field of yourself or an ally. */
	static boolean inPurity(ServerPlayer v) {
		if (FIELDS.isEmpty())
			return false;
		for (Map.Entry<UUID, Field> e : FIELDS.entrySet()) {
			Field f = e.getValue();
			if (v.level().dimension() != f.level() || v.position().distanceTo(f.center()) > PureConfig.AB2_RADIUS.get())
				continue;
			ServerPlayer owner = v.server.getPlayerList().getPlayer(e.getKey());
			if (owner != null && KitParts.running(owner, PureKits.PURITY) && (owner == v || Targeting.isAllied(owner, v)))
				return true;
		}
		return false;
	}

	// ================================================================== Double Take

	private static final class DT {
		final long until;
		final int armCast;
		int cast = -1;
		final Map<Integer, Float> given = new HashMap<>();

		DT(long until, int armCast) {
			this.until = until;
			this.armCast = armCast;
		}
	}

	private static final Map<UUID, DT> DOUBLE = new HashMap<>();

	static void armDoubleTake(ServerPlayer p) {
		DOUBLE.put(p.getUUID(), new DT(now(p) + PureConfig.EN_A2_WINDOW.get() * 20L, AbilityService.castId(p)));
	}

	static boolean doubleTakeArmed(ServerPlayer p) {
		DT d = DOUBLE.get(p.getUUID());
		return d != null && d.cast == -1 && now(p) <= d.until;
	}

	/** Context of paid Qi damage: the cast that paid for it (also for delayed impacts). */
	private record PaidCtx(ServerPlayer caster, int castId, Ability ability) {
	}

	private static PaidCtx delayed;

	private static PaidCtx paidContext(ServerPlayer attacker) {
		if (delayed != null)
			return delayed.caster() == attacker ? delayed : null;
		Ability a = AbilityService.performing();
		if (a != null && AbilityService.performingPaid() && AbilityService.performer() == attacker)
			return new PaidCtx(attacker, AbilityService.castId(attacker), a);
		return null;
	}

	private static float doubleTakeExtra(ServerPlayer attacker, PaidCtx ctx, LivingEntity target, float dmg) {
		DT d = DOUBLE.get(attacker.getUUID());
		if (d == null || ctx == null)
			return 0;
		if (d.cast == -1) {
			if (now(attacker) > d.until || !KitResolver.isCurrent(attacker, PureKits.DOUBLE_TAKE)) {
				DOUBLE.remove(attacker.getUUID());
				return 0;
			}
			if (ctx.castId() == d.armCast || !nonUltimate(ctx.ability()))
				return 0;
			d.cast = ctx.castId();
		} else if (d.cast != ctx.castId()) {
			DOUBLE.remove(attacker.getUUID()); // that cast is over
			return 0;
		}
		float left = PureConfig.EN_A2_CAP.get().floatValue() - d.given.getOrDefault(target.getId(), 0f);
		return Math.max(0, Math.min(left, dmg * PureConfig.EN_A2_BONUS.get().floatValue()));
	}

	// ================================================================== delayed impacts (Devastation)

	private record Impact(UUID caster, ResourceKey<Level> level, List<Vec3> points, long at, double radius, double center, double edge, int crater, int castId,
			Ability ability) {
	}

	private static final List<Impact> IMPACTS = new ArrayList<>();

	static void impacts(ServerPlayer p, Ability a, List<Vec3> points, int delayTicks, double radius, double center, double edge, int crater) {
		IMPACTS.add(new Impact(p.getUUID(), p.level().dimension(), List.copyOf(points), now(p) + delayTicks, radius, center, edge, crater,
				AbilityService.performingPaid() ? AbilityService.castId(p) : -1, a));
	}

	private static void fire(MinecraftServer server, Impact im) {
		ServerPlayer p = server.getPlayerList().getPlayer(im.caster());
		if (p == null || !p.isAlive() || p.level().dimension() != im.level())
			return;
		ServerLevel level = p.serverLevel();
		Map<LivingEntity, Float> best = new HashMap<>();
		for (Vec3 c : im.points())
			for (LivingEntity e : KitHelp.enemies(p, c, im.radius())) {
				float dmg = KitHelp.falloff(e.position().distanceTo(c), im.radius(), im.center(), im.edge());
				best.merge(e, dmg, Math::max); // each target only takes the strongest impact
			}
		PaidCtx outer = delayed;
		delayed = im.castId() >= 0 ? new PaidCtx(p, im.castId(), im.ability()) : null;
		try {
			for (Map.Entry<LivingEntity, Float> e : best.entrySet())
				if (e.getKey().isAlive())
					QiEffects.dealDamage(p, e.getKey(), e.getValue());
		} finally {
			delayed = outer;
		}
		for (Vec3 c : im.points()) {
			BlockPos bp = BlockPos.containing(c).below();
			KitHelp.crater(p, bp, im.crater(), PureConfig.DV_AB1_MAX_HARDNESS.get());
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0, 0, 0, 0);
			level.playSound(null, bp, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 3f, 0.8f);
		}
	}

	@SubscribeEvent
	public static void onServerTick(ServerTickEvent.Post event) {
		if (IMPACTS.isEmpty())
			return;
		MinecraftServer server = event.getServer();
		List<Impact> due = new ArrayList<>();
		for (Iterator<Impact> it = IMPACTS.iterator(); it.hasNext();) {
			Impact im = it.next();
			ServerLevel level = server.getLevel(im.level());
			if (level == null) {
				it.remove();
				continue;
			}
			long now = level.getGameTime();
			if (now >= im.at()) {
				it.remove();
				due.add(im);
			} else if (now % 5 == 0)
				for (Vec3 c : im.points())
					level.sendParticles(ParticleTypes.FLAME, c.x, c.y + 0.2, c.z, 12, im.radius() / 3, 0.1, im.radius() / 3, 0);
		}
		for (Impact im : due)
			fire(server, im);
	}

	// ================================================================== damage

	/** Corrupted Qi can't hurt a Pure passive user. */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void onIncoming(LivingIncomingDamageEvent event) {
		if (event.getEntity() instanceof ServerPlayer v && PureKits.pureShield(v) && QiRules.corruptedQi(event.getSource()) && !QiRules.absoluteBypass(event.getSource()))
			event.setCanceled(true);
	}

	private static void effect(ServerPlayer attacker, LivingEntity target, Runnable r) {
		QiRules.withSource(attacker, () -> {
			if (QiEffects.canAffect(target, false) && !QiRules.blocksEffect(target, null))
				r.run();
		});
	}

	/** Pure "next melee hit" charges. HIGH: after empowered hits (HIGHEST), before output multipliers (LOW). */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void onHit(LivingDamageEvent.Pre event) {
		LivingEntity target = event.getEntity();
		if (target.level().isClientSide() || !(event.getSource().getEntity() instanceof ServerPlayer attacker) || attacker == target)
			return;
		if (!WaterEvents.isMelee(event.getSource(), attacker))
			return;
		float dmg = event.getNewDamage();
		boolean used = false;
		long now = now(attacker);
		if (PhysicalDefaultKit.unarmed(attacker) && PureKits.FISTS.hit.ready(attacker)) {
			PureKits.FISTS.hit.clear(attacker);
			dmg += PureConfig.A1_DAMAGE.get().floatValue();
			effect(attacker, target, () -> Motion.push(target, attacker.position(), PureConfig.A1_PUSH.get(), 0.8, 0.3, null));
			used = true;
		}
		if (PureKits.CLEAN.hit.ready(attacker)) {
			PureKits.CLEAN.hit.clear(attacker);
			dmg += PureConfig.A2_DAMAGE.get().floatValue();
			if (target instanceof ServerPlayer tp)
				effect(attacker, tp, () -> {
					Ability ended = KitHelp.endRandomRunning(tp);
					if (ended != null)
						tp.displayClientMessage(Component.literal("Clean hit: your " + ended.name() + " was ended."), true);
				});
			used = true;
		}
		if (PureKits.RETURN.hit.ready(attacker)) {
			PureKits.RETURN.hit.clear(attacker);
			double back = Math.min(PureConfig.RS_A1_CAP.get(), recentQiDamage(attacker) * PureConfig.RS_A1_FRACTION.get());
			dmg += (float) (PureConfig.RS_A1_DAMAGE.get() + back);
			used = true;
		}
		if (PureKits.NOT_TODAY.hit.ready(attacker)) {
			PureKits.NOT_TODAY.hit.clear(attacker);
			dmg += PureConfig.RS_A2_DAMAGE.get().floatValue();
			if (target instanceof ServerPlayer tp)
				effect(attacker, tp, () -> {
					THEFT_LOCK.put(tp.getUUID(), now + PureConfig.RS_A2_LOCK.get() * 20L);
					tp.displayClientMessage(Component.literal("Not today: your Qi theft is locked."), true);
				});
			used = true;
		}
		if (PureKits.EXTRA.hit.ready(attacker)) {
			PureKits.EXTRA.hit.clear(attacker);
			dmg += PureConfig.EN_A1_DAMAGE.get().floatValue();
			EffectHelper.apply(attacker, MobEffects.MOVEMENT_SPEED, PureConfig.EN_A1_SPEED.get(), PureConfig.EN_A1_SPEED_SECONDS.get() * 20, true);
			used = true;
		}
		if (PureKits.KNUCKLES.hit.ready(attacker)) {
			PureKits.KNUCKLES.hit.clear(attacker);
			dmg += PureConfig.DV_A1_DAMAGE.get().floatValue();
			effect(attacker, target, () -> Motion.launchUp(target, PureConfig.DV_A1_LAUNCH.get()));
			used = true;
		}
		if (PureKits.VIOLENCE.hit.ready(attacker)) {
			PureKits.VIOLENCE.hit.clear(attacker);
			dmg += PureConfig.DV_A2_DAMAGE.get().floatValue();
			long hitAt = now;
			effect(attacker, target, () -> Motion.push(target, attacker.position(), PureConfig.DV_A2_PUSH.get(), 0.8, 0.2, (e, state) -> {
				if (attacker.isAlive() && e.isAlive() && now(attacker) - hitAt <= PureConfig.DV_A2_TERRAIN_TICKS.get())
					QiEffects.dealDamage(attacker, e, PureConfig.DV_A2_TERRAIN_DAMAGE.get().floatValue());
			}));
			used = true;
		}
		if (used) {
			event.setNewDamage(dmg);
			AspectMastery.onAbilityHit(attacker, PureKits.P, target);
		}
	}

	/** Direct Qi damage amplification: Devastation passive / Double Take / Limiters — only the best one applies. */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void onQiHit(LivingDamageEvent.Pre event) {
		LivingEntity target = event.getEntity();
		DamageSource src = event.getSource();
		if (target.level().isClientSide() || !QiEffects.isDealingQiDamage() || !(src.getEntity() instanceof ServerPlayer attacker) || attacker == target
				|| src.is(DamageTypes.THORNS) || event.getNewDamage() <= 0)
			return;
		float dmg = event.getNewDamage();
		PaidCtx ctx = paidContext(attacker);
		float dev = ctx != null && PureKits.devastationPassiveOn(attacker) ? dmg * PureConfig.DV_PASSIVE_BONUS.get().floatValue() : 0;
		float dt = doubleTakeExtra(attacker, ctx, target, dmg);
		float lim = limitedNow(attacker) ? dmg * PureConfig.EN_AB2_BONUS.get().floatValue() : 0;
		float extra = Math.max(dev, Math.max(dt, lim));
		if (extra <= 0)
			return;
		if (extra == dt) {
			DT d = DOUBLE.get(attacker.getUUID());
			if (d != null)
				d.given.merge(target.getId(), dt, Float::sum);
		}
		event.setNewDamage(dmg + extra);
	}

	/** Incoming reductions (multiply with the passive / buff reductions of the main pipeline). */
	@SubscribeEvent(priority = EventPriority.LOW)
	public static void onDamaged(LivingDamageEvent.Pre event) {
		if (!(event.getEntity() instanceof ServerPlayer v) || event.getNewDamage() <= 0)
			return;
		DamageSource src = event.getSource();
		if (QiRules.absoluteBypass(src))
			return;
		double keep = 1;
		if (QiRules.corruptedQi(src) && inPurity(v))
			keep *= 1 - PureConfig.AB2_CORRUPTED_REDUCTION.get();
		if (QiRules.hostileQi(v, src)) {
			if (inNoEntry(v))
				keep *= 1 - PureConfig.RS_PB2_REDUCTION.get();
			if (KitParts.running(v, PureKits.NOT_FAIL))
				keep *= 1 - PureConfig.RS_AB2_REDUCTION.get();
		}
		if (keep < 1)
			event.setNewDamage((float) (event.getNewDamage() * keep));
	}

	private static boolean inNoEntry(ServerPlayer v) {
		double r = PureConfig.RS_PB2_RADIUS.get();
		for (ServerPlayer o : v.serverLevel().players())
			if (o.distanceTo(v) <= r && (o == v || Targeting.isAllied(o, v)) && KitParts.running(o, PureKits.NO_ENTRY))
				return true;
		return false;
	}

	// ================================================================== after damage: Return to Sender memory, Qi Reclamation

	private record Taken(long tick, float amount) {
	}

	private static final Map<UUID, Deque<Taken>> TAKEN = new HashMap<>();
	/** Victim -> (attacker -> last cast id reclaimed). */
	private static final Map<UUID, Map<UUID, Integer>> RECLAIMED = new HashMap<>();

	private static double recentQiDamage(ServerPlayer p) {
		Deque<Taken> q = TAKEN.get(p.getUUID());
		if (q == null)
			return 0;
		long from = now(p) - PureConfig.RS_A1_MEMORY.get() * 20L;
		while (!q.isEmpty() && q.peekFirst().tick() < from)
			q.pollFirst();
		double sum = 0;
		for (Taken t : q)
			sum += t.amount();
		return sum;
	}

	@SubscribeEvent
	public static void onDamagePost(LivingDamageEvent.Post event) {
		if (!(event.getEntity() instanceof ServerPlayer v) || event.getNewDamage() <= 0 || !QiRules.hostileQi(v, event.getSource()))
			return;
		ServerPlayer attacker = (ServerPlayer) event.getSource().getEntity();
		if (KitResolver.formInUse(v) == SubAspectType.PURE_RESISTANCE) {
			Deque<Taken> q = TAKEN.computeIfAbsent(v.getUUID(), k -> new ArrayDeque<>());
			q.addLast(new Taken(now(v), event.getNewDamage()));
			if (q.size() > 64)
				q.pollFirst();
		}
		if (KitParts.running(v, PureKits.RECLAIM)) {
			int cast = AbilityService.castId(attacker);
			Map<UUID, Integer> seen = RECLAIMED.computeIfAbsent(v.getUUID(), k -> new HashMap<>());
			Integer last = seen.get(attacker.getUUID());
			double paid = AbilityState.of(attacker).lastPaidQi();
			if ((last == null || last != cast) && paid > 0) {
				seen.put(attacker.getUUID(), cast);
				double gain = Math.min(PureConfig.RS_AB1_CAP.get(), paid * PureConfig.RS_AB1_QI_PER_QI.get());
				QiCoreStorage.addQi(v, gain);
				v.displayClientMessage(Component.literal("Reclaimed " + Math.round(gain) + " Qi."), true);
			}
		}
	}

	// ================================================================== cleanup

	static void timerEnded(ServerPlayer p, Ability a) {
		if (a == PureKits.RECLAIM)
			RECLAIMED.remove(p.getUUID());
	}

	/** Leaving a Pure sub-aspect form. */
	static void leave(ServerPlayer p) {
		DOUBLE.remove(p.getUUID());
		TAKEN.remove(p.getUUID());
	}

	private static void clear(UUID id) {
		THEFT_LOCK.remove(id);
		TUNED.remove(id);
		LIMITED.remove(id);
		LIMITED.values().removeIf(l -> l.caster().equals(id));
		FIELDS.remove(id);
		DOUBLE.remove(id);
		TAKEN.remove(id);
		RECLAIMED.remove(id);
		IMPACTS.removeIf(i -> i.caster().equals(id));
		KitHelp.forgetAll(id);
	}

	@SubscribeEvent
	public static void onDeath(LivingDeathEvent event) {
		if (event.getEntity() instanceof ServerPlayer p)
			clear(p.getUUID());
	}

	@SubscribeEvent
	public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		clear(event.getEntity().getUUID());
	}

	public static void resetAll() {
		THEFT_LOCK.clear();
		TUNED.clear();
		pendingTune = null;
		LIMITED.clear();
		FIELDS.clear();
		DOUBLE.clear();
		IMPACTS.clear();
		TAKEN.clear();
		RECLAIMED.clear();
		delayed = null;
		KitHelp.resetAll();
	}
}
