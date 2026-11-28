package net.zyren.cultivation.ability.kits;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import net.zyren.cultivation.ability.core.AbilitySlot;
import net.zyren.cultivation.ability.core.AbilityState;
import net.zyren.cultivation.ability.core.AspectKit;
import net.zyren.cultivation.ability.core.AspectPassive;
import net.zyren.cultivation.ability.core.CastRules;
import net.zyren.cultivation.ability.core.EffectHelper;
import net.zyren.cultivation.ability.core.KitResolver;
import net.zyren.cultivation.ability.core.ProjectileShields;
import net.zyren.cultivation.ability.core.QiEffects;
import net.zyren.cultivation.ability.core.QiRules;
import net.zyren.cultivation.ability.core.Stun;
import net.zyren.cultivation.ability.core.SubAspectKit;
import net.zyren.cultivation.ability.core.Targeting;
import net.zyren.cultivation.config.DarkConfig;
import net.zyren.cultivation.data.AspectType;
import net.zyren.cultivation.data.SubAspectType;
import net.zyren.cultivation.system.ActionResult;
import net.zyren.cultivation.system.Corruption;

import java.util.function.Supplier;

/**
 * DARK — DEFAULT kit + Void / Shadow / Resistance (ASPECT GUIDE attachment, user "rec" 2026-11-28).
 * Replaces the old Dark kit; only its Reinforce Body is kept. Values: dark-server.toml. Event side:
 * DarkKitEvents. Darkness: KitWorld.dark.
 */
public final class DarkKits {
	static final AspectType D = AspectType.DARK;

	private DarkKits() {
	}

	private static boolean registered;

	static void register() {
		if (registered)
			return;
		registered = true;
		CastRules.register(DarkKitEvents.RULES);
		// Resistance: environmental corruption in the End / cities halved by the passive; none at all during refuse the rot.
		Corruption.addEnvironmentModifier((p, endOrCity) -> {
			if (KitParts.running(p, ROT))
				return 0.0;
			return endOrCity && passiveOn(p, RS_PASSIVE) ? 1 - DarkConfig.RS_ENV_REDUCTION.get() : 1.0;
		});
	}

	static boolean passiveOn(Player p, AspectPassive passive) {
		return AbilityState.of(p).passiveActive() && KitResolver.passiveFor(p) == passive;
	}

	static int s(Supplier<? extends Number> seconds) {
		return seconds.get().intValue() * 20;
	}

	/** Night Vision while on (every Dark passive). */
	static class DarkPassive extends AspectPassive {
		private final Supplier<Double> perMinute;

		DarkPassive(Supplier<Double> perMinute) {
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
		public void refreshEffects(ServerPlayer p) {
			EffectHelper.applyPassive(p, MobEffects.NIGHT_VISION, 1);
		}
	}

	static final class Charge extends KitHelp.Charge {
		Charge(AbilitySlot slot, String name, SubAspectType sub, Supplier<? extends Number> cost, Supplier<? extends Number> cd, Supplier<? extends Number> window,
				String ready) {
			super(D, slot, name, sub, cost, cd, window, ready);
		}
	}

	/** Timed ability whose effect lives in DarkKitEvents (checked with KitParts.running). */
	static final class Timer extends KitParts.Timed {
		Timer(AbilitySlot slot, String name, SubAspectType sub, Supplier<? extends Number> cost, Supplier<? extends Number> cd, Supplier<? extends Number> seconds,
				boolean breaksCore) {
			super(D, slot, name, sub, cost, cd, seconds, breaksCore);
		}

		@Override
		void end(ServerPlayer p) {
			DarkKitEvents.timerEnded(p, this);
		}
	}

	// ================================================================== DEFAULT

	static final DefaultPassive PASSIVE = new DefaultPassive();
	static final Charge LIGHTS_OUT = new Charge(AbilitySlot.ATTACK_1, "Lights Out", null, DarkConfig.A1_COST, DarkConfig.A1_COOLDOWN, DarkConfig.A1_WINDOW,
			"your next melee hit blinds.");
	static final Charge NIGHTMARE = new Charge(AbilitySlot.HEAVY, "Nightmare", null, DarkConfig.A2_COST, DarkConfig.A2_COOLDOWN, DarkConfig.A2_WINDOW,
			"your next melee hit is a nightmare.");
	static final Night NIGHT = new Night();

	public static AspectKit create() {
		register();
		return new AspectKit(D, PASSIVE, LIGHTS_OUT, NIGHTMARE, new DarkKit.Reinforce(), new Pulse(), new Essence(), new ShadowWalk(), NIGHT);
	}

	static final class DefaultPassive extends DarkPassive {
		DefaultPassive() {
			super(DarkConfig.PASSIVE_QI_PER_MINUTE);
		}

		@Override
		public void refreshEffects(ServerPlayer p) {
			super.refreshEffects(p);
			if (KitWorld.dark(p))
				EffectHelper.applyPassive(p, MobEffects.MOVEMENT_SPEED, DarkConfig.PASSIVE_SPEED.get());
		}
	}

	static final class Pulse extends KitParts.Cfg {
		Pulse() {
			super(D, AbilitySlot.POWERBLAST_1, "Dark Pulse", null, DarkConfig.PB1_COST, DarkConfig.PB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			int n = 0;
			for (LivingEntity e : KitHelp.enemies(p, p.position(), DarkConfig.PB1_RADIUS.get())) {
				if (QiEffects.dealDamage(p, e, DarkConfig.PB1_DAMAGE.get().floatValue()))
					n++;
				QiEffects.applyEffect(e, MobEffects.BLINDNESS, 1, s(DarkConfig.PB1_BLIND), false);
			}
			double r = DarkConfig.PB1_RADIUS.get();
			p.serverLevel().sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1, p.getZ(), 80, r / 3, 0.5, r / 3, 0.05);
			return ActionResult.ok("Dark pulse: " + n + " hit.");
		}
	}

	static final class Essence extends KitParts.Cfg {
		Essence() {
			super(D, AbilitySlot.POWERBLAST_2, "Shadow Essence", null, DarkConfig.PB2_COST, DarkConfig.PB2_COOLDOWN, false);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return KitWorld.dark(p) ? ActionResult.ok("") : ActionResult.fail(name() + " only works in darkness.");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			int t = s(DarkConfig.PB2_SECONDS);
			KitWorld.absorb(p, "dark_shadow_essence", DarkConfig.PB2_ABSORPTION.get().floatValue(), t);
			EffectHelper.apply(p, MobEffects.DAMAGE_BOOST, DarkConfig.PB2_STRENGTH.get(), t, true);
			return ActionResult.ok("Shadow essence.");
		}
	}

	static final class ShadowWalk extends KitParts.Cfg {
		ShadowWalk() {
			super(D, AbilitySlot.ABILITY_1, "Shadow Walk", null, DarkConfig.AB1_COST, DarkConfig.AB1_COOLDOWN, false);
		}

		static Vec3 spot(ServerPlayer p) {
			return KitWorld.selectedSpot(p, DarkConfig.AB1_RANGE.get(), bp -> KitWorld.darkAt(p.level(), bp));
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return spot(p) == null ? ActionResult.fail("Look at a safe dark spot within " + DarkConfig.AB1_RANGE.get() + " blocks.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			Vec3 to = spot(p);
			if (to == null)
				return ActionResult.ok("The shadows shifted.");
			DarkKitEvents.cloud(p, p.position());
			DarkKitEvents.teleport(p, to);
			return ActionResult.ok("Shadow walk.");
		}
	}

	static final class Night extends KitParts.Timed {
		Night() {
			super(D, AbilitySlot.ABILITY_2, "THE NIGHT HAS NO END", null, DarkConfig.AB2_COST, DarkConfig.AB2_COOLDOWN, DarkConfig.AB2_SECONDS, true);
		}

		@Override
		void start(ServerPlayer p) {
			KitWorld.setMidnight(p.serverLevel());
			DarkKitEvents.startNight(p);
		}

		@Override
		void half(ServerPlayer p) {
			DarkKitEvents.nightTick(p);
		}

		@Override
		void end(ServerPlayer p) {
			DarkKitEvents.NIGHTS.remove(p.getUUID());
		}
	}

	// ================================================================== VOID

	static final SubAspectType VOID = SubAspectType.DARK_VOID;
	static final VoidPassive VO_PASSIVE = new VoidPassive();
	static final Charge HOLLOW = new Charge(AbilitySlot.ATTACK_1, "Hollow Strike", VOID, DarkConfig.VO_A1_COST, DarkConfig.VO_A1_COOLDOWN, DarkConfig.VO_A1_WINDOW,
			"your next melee hit hollows out absorption.");
	static final Charge EMPTY = new Charge(AbilitySlot.HEAVY, "Empty Handed", VOID, DarkConfig.VO_A2_COST, DarkConfig.VO_A2_COOLDOWN, DarkConfig.VO_A2_WINDOW,
			"your next melee hit cancels the target's armed hits.");
	static final Timer NOTHING = new Timer(AbilitySlot.POWERBLAST_2, "Nothing Comes Through", VOID, DarkConfig.VO_PB2_COST, DarkConfig.VO_PB2_COOLDOWN,
			DarkConfig.VO_PB2_SECONDS, false);

	public static SubAspectKit voidKit() {
		register();
		return new SubAspectKit(VOID, VO_PASSIVE, HOLLOW, EMPTY, new BlackScreen(), NOTHING, new DeadAir(), new ReturnToNothing()).onLeave(DarkKitEvents::leave);
	}

	static final class VoidPassive extends DarkPassive {
		VoidPassive() {
			super(DarkConfig.VO_PASSIVE_QI_PER_MINUTE);
		}

		@Override
		public double incomingReduction(ServerPlayer p, DamageSource source) {
			return source.getDirectEntity() instanceof Projectile && !QiEffects.isDealingQiDamage() && !QiRules.absoluteBypass(source)
					? DarkConfig.VO_PROJECTILE_REDUCTION.get() : 0;
		}
	}

	static final class BlackScreen extends KitParts.Cfg {
		BlackScreen() {
			super(D, AbilitySlot.POWERBLAST_1, "Black Screen", VOID, DarkConfig.VO_PB1_COST, DarkConfig.VO_PB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			double range = Math.min(DarkConfig.VO_PB1_RANGE.get(), KitHelp.clearLength(p, DarkConfig.VO_PB1_RANGE.get()));
			Vec3 c = p.getEyePosition().add(p.getLookAngle().normalize().scale(Math.max(0, range - 0.5)));
			ProjectileShields.Shield sh = ProjectileShields.sphere(p, () -> c, DarkConfig.VO_PB1_RADIUS.get(), false, DarkConfig.VO_PB1_MAX.get(), s(DarkConfig.VO_PB1_SECONDS));
			DarkKitEvents.showSphere(p, sh, c, DarkConfig.VO_PB1_RADIUS.get(), s(DarkConfig.VO_PB1_SECONDS));
			return ActionResult.ok("Black screen.");
		}
	}

	static final class DeadAir extends KitParts.Cfg {
		DeadAir() {
			super(D, AbilitySlot.ABILITY_1, "Dead Air", VOID, DarkConfig.VO_AB1_COST, DarkConfig.VO_AB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			Vec3 c = p.position().add(0, 1, 0);
			ProjectileShields.Shield sh = ProjectileShields.sphere(p, () -> c, DarkConfig.VO_AB1_RADIUS.get(), false, DarkConfig.VO_AB1_MAX.get(), s(DarkConfig.VO_AB1_SECONDS));
			DarkKitEvents.showSphere(p, sh, c, DarkConfig.VO_AB1_RADIUS.get(), s(DarkConfig.VO_AB1_SECONDS));
			return ActionResult.ok("Dead air.");
		}
	}

	static final class ReturnToNothing extends KitParts.Cfg {
		ReturnToNothing() {
			super(D, AbilitySlot.ABILITY_2, "RETURN TO NOTHING", VOID, DarkConfig.VO_AB2_COST, DarkConfig.VO_AB2_COOLDOWN, true);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			double r = DarkConfig.VO_AB2_RADIUS.get();
			int n = 0;
			for (ServerPlayer o : p.serverLevel().players()) {
				if (!Targeting.isValid(p, o) || Targeting.isAllied(p, o) || o.distanceTo(p) > r || QiEffects.isReinforced(o) || QiRules.blocksEffect(o, null))
					continue;
				int ended = KitHelp.endAllRunning(o);
				boolean armed = KitHelp.clearArmed(o);
				if (ended > 0 || armed) {
					n++;
					o.displayClientMessage(net.minecraft.network.chat.Component.literal("RETURN TO NOTHING: your techniques were undone."), true);
				}
			}
			Vec3 c = p.position().add(0, 1, 0);
			ProjectileShields.Shield sh = ProjectileShields.sphere(p, () -> c, r, true, DarkConfig.VO_AB2_MAX.get(), s(DarkConfig.VO_AB2_SECONDS));
			DarkKitEvents.showSphere(p, sh, c, r, s(DarkConfig.VO_AB2_SECONDS));
			return ActionResult.ok("Return to nothing: " + n + " undone.");
		}
	}

	// ================================================================== SHADOW

	static final SubAspectType SHADOW = SubAspectType.DARK_SHADOW;
	static final DarkPassive SH_PASSIVE = new DarkPassive(DarkConfig.SH_PASSIVE_QI_PER_MINUTE);
	static final Charge BEHIND = new Charge(AbilitySlot.ATTACK_1, "Behind You", SHADOW, DarkConfig.SH_A1_COST, DarkConfig.SH_A1_COOLDOWN, DarkConfig.SH_A1_WINDOW,
			"your next melee hit is worse from behind.");
	static final WrongDirection WRONG = new WrongDirection();
	static final ShadowStep STEP = new ShadowStep();
	static final NotAlone NOT_ALONE = new NotAlone();
	/** YOU ARE NOT ALONE: bonus after each free step. */
	static final KitHelp.NextHit NOT_ALONE_HIT = new KitHelp.NextHit("dark_not_alone_hit", D, () -> NOT_ALONE);

	public static SubAspectKit shadow() {
		register();
		return new SubAspectKit(SHADOW, SH_PASSIVE, BEHIND, WRONG, new WasThatMe(), STEP, new NobodySaw(), NOT_ALONE).onLeave(DarkKitEvents::leave);
	}

	static final class WrongDirection extends KitHelp.Charge {
		WrongDirection() {
			super(D, AbilitySlot.HEAVY, "Wrong Direction", SHADOW, DarkConfig.SH_A2_COST, DarkConfig.SH_A2_COOLDOWN, DarkConfig.SH_A2_WINDOW, "");
		}

		static ServerPlayer target(ServerPlayer p) {
			return KitHelp.lookedPlayer(p, DarkConfig.SH_A2_RANGE.get(), false);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			ServerPlayer t = target(p);
			if (t == null)
				return ActionResult.fail("Look at an unallied player within " + DarkConfig.SH_A2_RANGE.get() + " blocks.");
			return DarkKitEvents.behind(p, t) == null ? ActionResult.fail("No safe spot behind them.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			ServerPlayer t = target(p);
			Vec3 to = t == null ? null : DarkKitEvents.behind(p, t);
			if (to == null)
				return ActionResult.ok("They moved.");
			DarkKitEvents.teleport(p, to);
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, t.getEyePosition());
			hit.start(p, s(DarkConfig.SH_A2_WINDOW));
			return ActionResult.ok("Wrong direction.");
		}
	}

	static final class WasThatMe extends KitParts.Cfg {
		WasThatMe() {
			super(D, AbilitySlot.POWERBLAST_1, "Was That Me?", SHADOW, DarkConfig.SH_PB1_COST, DarkConfig.SH_PB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			DarkKitEvents.decoy(p);
			return ActionResult.ok("Was that me?");
		}
	}

	static final class ShadowStep extends KitParts.Cfg {
		ShadowStep() {
			super(D, AbilitySlot.POWERBLAST_2, "Shadow Step", SHADOW, DarkConfig.SH_PB2_COST, DarkConfig.SH_PB2_COOLDOWN, false);
		}

		static Vec3 spot(ServerPlayer p) {
			return KitWorld.selectedSpot(p, DarkConfig.SH_PB2_RANGE.get(), bp -> KitWorld.darkAt(p.level(), bp));
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			if (Stun.isStunned(p))
				return ActionResult.fail("You can't move.");
			return spot(p) == null ? ActionResult.fail("Look at a safe dark spot within " + DarkConfig.SH_PB2_RANGE.get() + " blocks.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			Vec3 to = spot(p);
			if (to == null)
				return ActionResult.ok("The shadows shifted.");
			DarkKitEvents.teleport(p, to);
			DarkKitEvents.stepped(p);
			return ActionResult.ok("Shadow step.");
		}
	}

	static final class NobodySaw extends KitParts.Cfg {
		NobodySaw() {
			super(D, AbilitySlot.ABILITY_1, "Nobody Saw That", SHADOW, DarkConfig.SH_AB1_COST, DarkConfig.SH_AB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			int n = 0;
			for (ServerPlayer a : KitHelp.allies(p, p.position(), DarkConfig.SH_AB1_RADIUS.get(), true)) {
				DarkKitEvents.hide(a, s(DarkConfig.SH_AB1_SECONDS));
				n++;
			}
			return ActionResult.ok("Nobody saw that: " + n + " hidden.");
		}
	}

	static final class NotAlone extends KitParts.Timed {
		NotAlone() {
			super(D, AbilitySlot.ABILITY_2, "YOU ARE NOT ALONE", SHADOW, DarkConfig.SH_AB2_COST, DarkConfig.SH_AB2_COOLDOWN, DarkConfig.SH_AB2_SECONDS, true);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return KitWorld.dark(p) ? ActionResult.ok("") : ActionResult.fail(name() + " must be cast in darkness.");
		}

		@Override
		void start(ServerPlayer p) {
			DarkKitEvents.startNotAlone(p);
		}

		@Override
		void end(ServerPlayer p) {
			DarkKitEvents.endNotAlone(p);
		}
	}

	// ================================================================== RESISTANCE

	static final SubAspectType RESISTANCE = SubAspectType.DARK_RESISTANCE;
	static final ResistancePassive RS_PASSIVE = new ResistancePassive();
	static final Charge STILL = new Charge(AbilitySlot.ATTACK_1, "Still Standing", RESISTANCE, DarkConfig.RS_A1_COST, DarkConfig.RS_A1_COOLDOWN, DarkConfig.RS_A1_WINDOW,
			"your next melee hit steels you.");
	static final Charge PAIN = new Charge(AbilitySlot.HEAVY, "Pain Is Temporary", RESISTANCE, DarkConfig.RS_A2_COST, DarkConfig.RS_A2_COOLDOWN, DarkConfig.RS_A2_WINDOW,
			"your next melee hit returns your pain.");
	static final Timer BLACKENED = new Timer(AbilitySlot.POWERBLAST_1, "Blackened Skin", RESISTANCE, DarkConfig.RS_PB1_COST, DarkConfig.RS_PB1_COOLDOWN,
			DarkConfig.RS_PB1_SECONDS, false);
	static final Timer SPITE = new Timer(AbilitySlot.POWERBLAST_2, "Spite", RESISTANCE, DarkConfig.RS_PB2_COST, DarkConfig.RS_PB2_COOLDOWN, DarkConfig.RS_PB2_SECONDS, false);
	static final Timer ROT = new Timer(AbilitySlot.ABILITY_1, "Refuse the Rot", RESISTANCE, DarkConfig.RS_AB1_COST, DarkConfig.RS_AB1_COOLDOWN, DarkConfig.RS_AB1_SECONDS, false);
	static final Timer WORSE = new Timer(AbilitySlot.ABILITY_2, "I HAVE HAD WORSE", RESISTANCE, DarkConfig.RS_AB2_COST, DarkConfig.RS_AB2_COOLDOWN, DarkConfig.RS_AB2_SECONDS, true);

	public static SubAspectKit resistance() {
		register();
		return new SubAspectKit(RESISTANCE, RS_PASSIVE, STILL, PAIN, BLACKENED, SPITE, ROT, WORSE).onLeave(DarkKitEvents::leave);
	}

	static final class ResistancePassive extends DarkPassive {
		ResistancePassive() {
			super(DarkConfig.RS_PASSIVE_QI_PER_MINUTE);
		}

		@Override
		public double incomingReduction(ServerPlayer p, DamageSource source) {
			return QiRules.corruptedQi(source) && !QiRules.absoluteBypass(source) ? DarkConfig.RS_CORRUPTED_REDUCTION.get() : 0;
		}
	}
}
