package net.zyren.cultivation.ability.kits;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import net.zyren.cultivation.ability.core.Ability;
import net.zyren.cultivation.ability.core.AbilitySlot;
import net.zyren.cultivation.ability.core.AbilityState;
import net.zyren.cultivation.ability.core.AspectKit;
import net.zyren.cultivation.ability.core.AspectPassive;
import net.zyren.cultivation.ability.core.CastRules;
import net.zyren.cultivation.ability.core.EffectHelper;
import net.zyren.cultivation.ability.core.KitResolver;
import net.zyren.cultivation.ability.core.QiEffects;
import net.zyren.cultivation.ability.core.QiRules;
import net.zyren.cultivation.ability.core.SubAspectKit;
import net.zyren.cultivation.ability.core.Targeting;
import net.zyren.cultivation.config.PureConfig;
import net.zyren.cultivation.data.AspectType;
import net.zyren.cultivation.data.SubAspectType;
import net.zyren.cultivation.system.ActionResult;
import net.zyren.cultivation.system.Corruption;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * PURE — DEFAULT kit + Resistance / Enhancements / Devastation (ASPECT GUIDE attachment, user "rec"
 * 2026-11-28). Replaces the old Pure kit; only its Reinforce Body (Protect Ye) is kept. Pure now
 * unlocks on the standard schedule. Values: pure-server.toml. Event side: PureKitEvents.
 */
public final class PureKits {
	static final AspectType P = AspectType.PURE;

	private PureKits() {
	}

	// ================================================================== DEFAULT

	static final Passive PASSIVE = new Passive(PureConfig.PASSIVE_QI_PER_MINUTE);
	static final Charge FISTS = new Charge(AbilitySlot.ATTACK_1, "Qi Infused Fists", null, PureConfig.A1_COST, PureConfig.A1_COOLDOWN, PureConfig.A1_WINDOW,
			"your next unarmed hit is Qi infused.");
	static final Charge CLEAN = new Charge(AbilitySlot.HEAVY, "Clean Hit", null, PureConfig.A2_COST, PureConfig.A2_COOLDOWN, PureConfig.A2_WINDOW,
			"your next melee hit ends one of the target's techniques.");
	static final Purity PURITY = new Purity();

	public static AspectKit create() {
		register();
		return new AspectKit(P, PASSIVE, FISTS, CLEAN, new PureKit.ProtectYe(), new Unfiltered(), new GetItOut(), new Pulse(), PURITY);
	}

	private static boolean registered;

	/** Cast rules + Qi protections (idempotent). */
	static void register() {
		if (registered)
			return;
		registered = true;
		CastRules.register(PureKitEvents.RULES);
		// Corrupted Qi can't put hostile effects (or a nullify) on a Pure passive user.
		QiRules.addEffectProtection((v, s) -> pureShield(v) && QiRules.isCorruptedPlayer(s));
		QiRules.addDisruptionProtection((v, s) -> pureShield(v) && QiRules.isCorruptedPlayer(s));
		// ABSOLUTE PURITY: allies inside can't be Qi-drained.
		QiRules.addDrainProtection((v, s) -> PureKitEvents.inPurity(v));
		// Resistance: stable core / thou shall not fail.
		QiRules.addDrainProtection((v, s) -> KitParts.running(v, STABLE) || KitParts.running(v, NOT_FAIL));
		QiRules.addDisruptionProtection((v, s) -> KitParts.running(v, STABLE) || KitParts.running(v, NOT_FAIL));
		QiRules.addEffectProtection((v, s) -> KitParts.running(v, NOT_FAIL));
		Corruption.addProtection(v -> KitParts.running(v, NOT_FAIL));
	}

	/** The DEFAULT passive (or a sub-aspect passive inheriting it) is on. */
	static boolean pureShield(Player p) {
		return AbilityState.of(p).passiveActive() && KitResolver.passiveFor(p) instanceof Passive;
	}

	/** DEFAULT passive; sub-aspect passives extend it (they inherit its Corrupted immunity + Divine reduction). */
	static class Passive extends AspectPassive {
		private final Supplier<Double> perMinute;

		Passive(Supplier<Double> perMinute) {
			this.perMinute = perMinute;
		}

		@Override
		public boolean conditionMet(ServerPlayer p) {
			return !KitParts.passiveDisabled(p);
		}

		@Override
		public double upkeepPerTick(ServerPlayer p) {
			return perSeconds(perMinute.get(), 60);
		}

		@Override
		public double incomingReduction(ServerPlayer p, DamageSource source) {
			return QiRules.isDivine(source) ? PureConfig.PASSIVE_DIVINE_REDUCTION.get() : 0;
		}
	}

	/** "Next hit within N seconds" (the hit itself: PureKitEvents). */
	static final class Charge extends KitParts.Cfg {
		final KitHelp.NextHit hit;
		private final Supplier<? extends Number> window;
		private final String ready;

		Charge(AbilitySlot slot, String name, SubAspectType sub, Supplier<? extends Number> cost, Supplier<? extends Number> cd, Supplier<? extends Number> window,
				String ready) {
			super(P, slot, name, sub, cost, cd, false);
			this.window = window;
			this.ready = ready;
			this.hit = new KitHelp.NextHit("pure_charge:" + name, P, () -> this);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return hit.ready(p) ? ActionResult.fail(name() + " is already ready.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			hit.start(p, window.get().intValue() * 20);
			return ActionResult.ok(name() + ": " + ready);
		}
	}

	static void cleanse(ServerPlayer p) {
		List<MobEffectInstance> bad = new ArrayList<>();
		for (MobEffectInstance i : p.getActiveEffects())
			if (i.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
				bad.add(i);
		bad.forEach(i -> p.removeEffect(i.getEffect()));
		AbilityState.of(p).clearNullify(p.serverLevel().getGameTime());
	}

	static void beamParticles(ServerPlayer p, double length) {
		Vec3 from = p.getEyePosition(), dir = p.getLookAngle().normalize();
		for (double d = 1; d <= length; d += 1.5) {
			Vec3 at = from.add(dir.scale(d));
			p.serverLevel().sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 1, 0.1, 0.1, 0.1, 0);
		}
	}

	static final class Unfiltered extends KitParts.Cfg {
		Unfiltered() {
			super(P, AbilitySlot.POWERBLAST_1, "Unfiltered Qi", null, PureConfig.PB1_COST, PureConfig.PB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			int n = 0;
			for (LivingEntity e : KitHelp.beam(p, PureConfig.PB1_LENGTH.get(), PureConfig.PB1_WIDTH.get()))
				if (QiEffects.dealDamage(p, e, PureConfig.PB1_DAMAGE.get().floatValue()))
					n++;
			beamParticles(p, PureConfig.PB1_LENGTH.get());
			return ActionResult.ok("Unfiltered Qi: " + n + " hit.");
		}
	}

	static final class GetItOut extends KitParts.Cfg {
		GetItOut() {
			super(P, AbilitySlot.POWERBLAST_2, "Get That Out of Me", null, PureConfig.PB2_COST, PureConfig.PB2_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			cleanse(p);
			return ActionResult.ok("Harmful effects and nullification removed.");
		}
	}

	static final class Pulse extends KitParts.Cfg {
		Pulse() {
			super(P, AbilitySlot.ABILITY_1, "Purification Pulse", null, PureConfig.AB1_COST, PureConfig.AB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			double r = PureConfig.AB1_RADIUS.get();
			int hit = 0, helped = 0;
			for (ServerPlayer o : new ArrayList<>(p.serverLevel().players())) {
				if (o == p || !o.isAlive() || o.isSpectator() || o.distanceTo(p) > r)
					continue;
				if (Targeting.isAllied(p, o)) {
					cleanse(o);
					helped++;
				} else if (Targeting.isValid(p, o) && QiRules.isCorruptedPlayer(o) && QiEffects.dealDamage(p, o, PureConfig.AB1_DAMAGE.get().floatValue()))
					hit++;
			}
			p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 80, r / 3, 1, r / 3, 0.05);
			return ActionResult.ok("Purification pulse: " + hit + " corrupted hit, " + helped + " allies cleansed.");
		}
	}

	/** Anchored field (PureKitEvents tracks entries + the field rules). */
	static final class Purity extends KitParts.Timed {
		Purity() {
			super(P, AbilitySlot.ABILITY_2, "ABSOLUTE PURITY", null, PureConfig.AB2_COST, PureConfig.AB2_COOLDOWN, PureConfig.AB2_SECONDS, true);
		}

		@Override
		void start(ServerPlayer p) {
			PureKitEvents.startPurity(p);
		}

		@Override
		void half(ServerPlayer p) {
			PureKitEvents.purityTick(p);
		}

		@Override
		void end(ServerPlayer p) {
			PureKitEvents.FIELDS.remove(p.getUUID());
		}
	}

	// ================================================================== RESISTANCE

	static final SubAspectType RESISTANCE = SubAspectType.PURE_RESISTANCE;
	static final ResistancePassive RS_PASSIVE = new ResistancePassive();
	static final Charge RETURN = new Charge(AbilitySlot.ATTACK_1, "Return to Sender", RESISTANCE, PureConfig.RS_A1_COST, PureConfig.RS_A1_COOLDOWN,
			PureConfig.RS_A1_WINDOW, "your next melee hit returns the Qi damage you just took.");
	static final Charge NOT_TODAY = new Charge(AbilitySlot.HEAVY, "Not Today", RESISTANCE, PureConfig.RS_A2_COST, PureConfig.RS_A2_COOLDOWN, PureConfig.RS_A2_WINDOW,
			"your next hit locks the target's Qi theft.");
	static final Timer STABLE = new Timer(AbilitySlot.POWERBLAST_1, "Stable Core", RESISTANCE, PureConfig.RS_PB1_COST, PureConfig.RS_PB1_COOLDOWN, PureConfig.RS_PB1_SECONDS, false);
	static final Timer NO_ENTRY = new Timer(AbilitySlot.POWERBLAST_2, "No Entry", RESISTANCE, PureConfig.RS_PB2_COST, PureConfig.RS_PB2_COOLDOWN, PureConfig.RS_PB2_SECONDS, false);
	static final Timer RECLAIM = new Timer(AbilitySlot.ABILITY_1, "Qi Reclamation", RESISTANCE, PureConfig.RS_AB1_COST, PureConfig.RS_AB1_COOLDOWN, PureConfig.RS_AB1_SECONDS, false);
	static final Timer NOT_FAIL = new Timer(AbilitySlot.ABILITY_2, "Thou Shall Not Fail", RESISTANCE, PureConfig.RS_AB2_COST, PureConfig.RS_AB2_COOLDOWN, PureConfig.RS_AB2_SECONDS, true);

	public static SubAspectKit resistance() {
		register();
		return new SubAspectKit(RESISTANCE, RS_PASSIVE, RETURN, NOT_TODAY, STABLE, NO_ENTRY, RECLAIM, NOT_FAIL).onLeave(PureKitEvents::leave);
	}

	static final class ResistancePassive extends Passive {
		ResistancePassive() {
			super(PureConfig.RS_PASSIVE_QI_PER_MINUTE);
		}

		@Override
		public double incomingReduction(ServerPlayer p, DamageSource source) {
			double base = super.incomingReduction(p, source);
			if (!QiRules.hostileQi(p, source) || QiRules.absoluteBypass(source))
				return base;
			return 1 - (1 - base) * (1 - PureConfig.RS_PASSIVE_REDUCTION.get());
		}
	}

	/** Timed ability whose effect lives in PureKitEvents (checked with KitParts.running). */
	static final class Timer extends KitParts.Timed {
		Timer(AbilitySlot slot, String name, SubAspectType sub, Supplier<? extends Number> cost, Supplier<? extends Number> cd, Supplier<? extends Number> seconds,
				boolean breaksCore) {
			super(P, slot, name, sub, cost, cd, seconds, breaksCore);
		}

		@Override
		void end(ServerPlayer p) {
			PureKitEvents.timerEnded(p, this);
		}
	}

	// ================================================================== ENHANCEMENTS

	static final SubAspectType ENHANCEMENTS = SubAspectType.PURE_ENHANCEMENTS;
	static final EnhancementsPassive EN_PASSIVE = new EnhancementsPassive();
	static final Charge EXTRA = new Charge(AbilitySlot.ATTACK_1, "A Little Extra", ENHANCEMENTS, PureConfig.EN_A1_COST, PureConfig.EN_A1_COOLDOWN, PureConfig.EN_A1_WINDOW,
			"your next melee hit hits harder and speeds you up.");
	static final DoubleTake DOUBLE_TAKE = new DoubleTake();
	static final Limiters LIMITERS = new Limiters();

	public static SubAspectKit enhancements() {
		register();
		return new SubAspectKit(ENHANCEMENTS, EN_PASSIVE, EXTRA, DOUBLE_TAKE, new Borrow(), new Tuning(), new EveryoneTurn(), LIMITERS).onLeave(PureKitEvents::leave);
	}

	static final class EnhancementsPassive extends Passive {
		EnhancementsPassive() {
			super(PureConfig.EN_PASSIVE_QI_PER_MINUTE);
		}

		@Override
		public void refreshEffects(ServerPlayer p) {
			for (ServerPlayer a : KitHelp.allies(p, p.position(), PureConfig.EN_PASSIVE_RADIUS.get(), true))
				EffectHelper.applyPassive(a, MobEffects.DIG_SPEED, PureConfig.EN_PASSIVE_HASTE.get());
		}
	}

	static final class DoubleTake extends KitParts.Cfg {
		DoubleTake() {
			super(P, AbilitySlot.HEAVY, "Double Take", ENHANCEMENTS, PureConfig.EN_A2_COST, PureConfig.EN_A2_COOLDOWN, false);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return PureKitEvents.doubleTakeArmed(p) ? ActionResult.fail(name() + " is already armed.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			PureKitEvents.armDoubleTake(p);
			return ActionResult.ok("Double take: your next paid damaging technique hits harder.");
		}
	}

	static final class Borrow extends KitParts.Cfg {
		Borrow() {
			super(P, AbilitySlot.POWERBLAST_1, "Borrow My Strength", ENHANCEMENTS, PureConfig.EN_PB1_COST, PureConfig.EN_PB1_COOLDOWN, false);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return KitHelp.lookedPlayer(p, PureConfig.EN_PB1_RANGE.get(), true) == null
					? ActionResult.fail("Look at an ally within " + PureConfig.EN_PB1_RANGE.get() + " blocks.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			ServerPlayer a = KitHelp.lookedPlayer(p, PureConfig.EN_PB1_RANGE.get(), true);
			if (a == null)
				return ActionResult.ok("Your ally slipped out of sight.");
			int t = PureConfig.EN_PB1_SECONDS.get() * 20;
			EffectHelper.apply(a, MobEffects.DAMAGE_BOOST, PureConfig.EN_PB1_STRENGTH.get(), t, true);
			EffectHelper.apply(a, MobEffects.DIG_SPEED, PureConfig.EN_PB1_HASTE.get(), t, true);
			a.displayClientMessage(Component.literal(p.getGameProfile().getName() + " lent you their strength."), true);
			return ActionResult.ok("Strength lent to " + a.getGameProfile().getName() + ".");
		}
	}

	static final class Tuning extends KitParts.Cfg {
		Tuning() {
			super(P, AbilitySlot.POWERBLAST_2, "Qi Tuning", ENHANCEMENTS, PureConfig.EN_PB2_COST, PureConfig.EN_PB2_COOLDOWN, false);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return KitHelp.lookedPlayer(p, PureConfig.EN_PB2_RANGE.get(), true) == null
					? ActionResult.fail("Look at an ally within " + PureConfig.EN_PB2_RANGE.get() + " blocks.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			ServerPlayer a = KitHelp.lookedPlayer(p, PureConfig.EN_PB2_RANGE.get(), true);
			if (a == null)
				return ActionResult.ok("Your ally slipped out of sight.");
			PureKitEvents.TUNED.put(a.getUUID(), KitHelp.now(p) + PureConfig.EN_PB2_WINDOW.get() * 20L);
			a.displayClientMessage(Component.literal(p.getGameProfile().getName() + " tuned your Qi: your next technique costs less."), true);
			return ActionResult.ok("Qi tuned for " + a.getGameProfile().getName() + ".");
		}
	}

	static final class EveryoneTurn extends KitParts.Cfg {
		EveryoneTurn() {
			super(P, AbilitySlot.ABILITY_1, "Everyone Gets a Turn", ENHANCEMENTS, PureConfig.EN_AB1_COST, PureConfig.EN_AB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			long now = KitHelp.now(p);
			long cap = PureConfig.EN_AB1_CAP_SECONDS.get() * 20L;
			int n = 0;
			for (ServerPlayer a : KitHelp.allies(p, p.position(), PureConfig.EN_AB1_RADIUS.get(), false)) {
				AbilityState st = AbilityState.of(a);
				Ability best = null;
				long bestLeft = 0;
				for (Ability ab : KitResolver.abilities(a).values()) {
					if (ab.slot() == AbilitySlot.ABILITY_2 || ab.slot() == AbilitySlot.ULTIMATE || ab instanceof EveryoneTurn)
						continue;
					long left = st.cooldownRemaining(ab, now);
					if (left > bestLeft) {
						bestLeft = left;
						best = ab;
					}
				}
				if (best == null)
					continue;
				long cut = Math.min(cap, Math.round(bestLeft * PureConfig.EN_AB1_FRACTION.get()));
				st.startCooldown(best, now, (int) Math.max(1, bestLeft - cut));
				st.markDirty();
				a.displayClientMessage(Component.literal(best.name() + " cooldown cut by " + Math.round(cut / 20.0) + "s."), true);
				n++;
			}
			return ActionResult.ok("Everyone gets a turn: " + n + " allies.");
		}
	}

	static final class Limiters extends KitParts.Timed {
		Limiters() {
			super(P, AbilitySlot.ABILITY_2, "LIMITERS ARE OPTIONAL", ENHANCEMENTS, PureConfig.EN_AB2_COST, PureConfig.EN_AB2_COOLDOWN, PureConfig.EN_AB2_SECONDS, true);
		}

		@Override
		void start(ServerPlayer p) {
			PureKitEvents.startLimiters(p, sustainTicks());
		}

		@Override
		void second(ServerPlayer p) {
			for (ServerPlayer a : PureKitEvents.limited(p)) {
				EffectHelper.applyPassive(a, MobEffects.DAMAGE_BOOST, PureConfig.EN_AB2_STRENGTH.get());
				EffectHelper.applyPassive(a, MobEffects.MOVEMENT_SPEED, PureConfig.EN_AB2_SPEED.get());
			}
		}

		@Override
		void end(ServerPlayer p) {
			PureKitEvents.endLimiters(p);
		}
	}

	// ================================================================== DEVASTATION

	static final SubAspectType DEVASTATION = SubAspectType.PURE_DEVASTATION;
	static final Passive DV_PASSIVE = new Passive(PureConfig.DV_PASSIVE_QI_PER_MINUTE);
	static final Charge KNUCKLES = new Charge(AbilitySlot.ATTACK_1, "Cracked Knuckles", DEVASTATION, PureConfig.DV_A1_COST, PureConfig.DV_A1_COOLDOWN,
			PureConfig.DV_A1_WINDOW, "your next melee hit launches the target.");
	static final Charge VIOLENCE = new Charge(AbilitySlot.HEAVY, "Concentrated Violence", DEVASTATION, PureConfig.DV_A2_COST, PureConfig.DV_A2_COOLDOWN,
			PureConfig.DV_A2_WINDOW, "your next melee hit is concentrated violence.");

	public static SubAspectKit devastation() {
		register();
		return new SubAspectKit(DEVASTATION, DV_PASSIVE, KNUCKLES, VIOLENCE, new PointBlank(), new Railgun(), new Crater(), new Sky()).onLeave(PureKitEvents::leave);
	}

	static boolean devastationPassiveOn(Player p) {
		return AbilityState.of(p).passiveActive() && KitResolver.passiveFor(p) == DV_PASSIVE;
	}

	static final class PointBlank extends KitParts.Cfg {
		PointBlank() {
			super(P, AbilitySlot.POWERBLAST_1, "Point Blank", DEVASTATION, PureConfig.DV_PB1_COST, PureConfig.DV_PB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			int n = 0;
			for (LivingEntity e : KitHelp.cone(p, PureConfig.DV_PB1_LENGTH.get(), PureConfig.DV_PB1_ANGLE.get())) {
				if (QiEffects.dealDamage(p, e, PureConfig.DV_PB1_DAMAGE.get().floatValue()))
					n++;
				QiEffects.knockback(e, p, PureConfig.DV_PB1_KNOCKBACK.get(), false);
			}
			Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(2));
			p.serverLevel().sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 3, 0.5, 0.5, 0.5, 0);
			return ActionResult.ok("Point blank: " + n + " hit.");
		}
	}

	static final class Railgun extends KitParts.Cfg {
		Railgun() {
			super(P, AbilitySlot.POWERBLAST_2, "Qi Railgun", DEVASTATION, PureConfig.DV_PB2_COST, PureConfig.DV_PB2_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			double len = KitHelp.clearLength(p, PureConfig.DV_PB2_LENGTH.get());
			int n = 0;
			for (LivingEntity e : KitHelp.beam(p, len, PureConfig.DV_PB2_WIDTH.get()))
				if (QiEffects.dealDamage(p, e, PureConfig.DV_PB2_DAMAGE.get().floatValue()))
					n++;
			beamParticles(p, len);
			return ActionResult.ok("Qi railgun: " + n + " hit.");
		}
	}

	static final class Crater extends KitParts.Cfg {
		Crater() {
			super(P, AbilitySlot.ABILITY_1, "Crater Delivery Service", DEVASTATION, PureConfig.DV_AB1_COST, PureConfig.DV_AB1_COOLDOWN, true);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return KitHelp.lookedBlock(p, PureConfig.DV_AB1_RANGE.get()) == null
					? ActionResult.fail("Look at the ground within " + PureConfig.DV_AB1_RANGE.get() + " blocks.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			BlockPos b = KitHelp.lookedBlock(p, PureConfig.DV_AB1_RANGE.get());
			if (b == null)
				return ActionResult.ok("Lost the spot.");
			List<Vec3> at = List.of(Vec3.atBottomCenterOf(b.above()));
			PureKitEvents.impacts(p, this, at, PureConfig.DV_AB1_DELAY.get() * 20, PureConfig.DV_AB1_RADIUS.get(), PureConfig.DV_AB1_CENTER.get(), PureConfig.DV_AB1_EDGE.get(),
					PureConfig.DV_AB1_BREAK_RADIUS.get());
			return ActionResult.ok("Crater incoming.");
		}
	}

	static final class Sky extends KitParts.Cfg {
		Sky() {
			super(P, AbilitySlot.ABILITY_2, "THE SKY IS NOT SAFE", DEVASTATION, PureConfig.DV_AB2_COST, PureConfig.DV_AB2_COOLDOWN, true);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return KitHelp.lookedBlock(p, PureConfig.DV_AB2_RANGE.get()) == null
					? ActionResult.fail("Look at the ground within " + PureConfig.DV_AB2_RANGE.get() + " blocks.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			BlockPos b = KitHelp.lookedBlock(p, PureConfig.DV_AB2_RANGE.get());
			if (b == null)
				return ActionResult.ok("Lost the spot.");
			int range = PureConfig.DV_AB2_RANGE.get(), extra = PureConfig.DV_AB2_EXTRA_TARGETS.get(), radius = PureConfig.DV_AB2_RADIUS.get();
			List<Vec3> at = new ArrayList<>();
			Vec3 first = Vec3.atBottomCenterOf(b.above());
			at.add(first);
			List<ServerPlayer> seen = new ArrayList<>();
			for (ServerPlayer o : p.serverLevel().players())
				if (Targeting.isValid(p, o) && !Targeting.isAllied(p, o) && o.distanceTo(p) <= range && p.hasLineOfSight(o))
					seen.add(o);
			seen.sort((x, y) -> Double.compare(x.distanceToSqr(p), y.distanceToSqr(p)));
			for (ServerPlayer o : seen) {
				if (at.size() > extra)
					break;
				at.add(ground(p.serverLevel(), o.position()));
			}
			while (at.size() <= extra) {
				double ang = p.getRandom().nextDouble() * Math.PI * 2, dist = radius * (0.75 + p.getRandom().nextDouble());
				at.add(ground(p.serverLevel(), first.add(Math.cos(ang) * dist, 2, Math.sin(ang) * dist)));
			}
			PureKitEvents.impacts(p, this, at, PureConfig.DV_AB2_DELAY.get() * 20, radius, PureConfig.DV_AB2_CENTER.get(), PureConfig.DV_AB2_EDGE.get(),
					PureConfig.DV_AB2_CRATER.get());
			return ActionResult.ok("The sky is not safe: " + at.size() + " impacts incoming.");
		}

		/** First solid ground at or below (up to 16 blocks). */
		private static Vec3 ground(ServerLevel level, Vec3 from) {
			BlockPos bp = BlockPos.containing(from);
			for (int i = 0; i < 16 && level.getBlockState(bp.below()).getCollisionShape(level, bp.below()).isEmpty(); i++)
				bp = bp.below();
			return Vec3.atBottomCenterOf(bp);
		}
	}
}
