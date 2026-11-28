package net.zyren.cultivation.ability.kits;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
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
import net.zyren.cultivation.ability.core.SubAspectKit;
import net.zyren.cultivation.ability.core.Visibility;
import net.zyren.cultivation.config.LightConfig;
import net.zyren.cultivation.data.AspectData;
import net.zyren.cultivation.data.AspectType;
import net.zyren.cultivation.data.SubAspectType;
import net.zyren.cultivation.system.ActionResult;

import java.util.function.Supplier;

/**
 * LIGHT — DEFAULT kit + Shielding / Sun / Vitality (ASPECT GUIDE attachment, user "rec" 2026-11-28).
 * Replaces the old Light kit; only its Reinforce Body is kept (it stays the Reinforce fallback).
 * Values: light-server.toml. Event side: LightKitEvents. Brightness: KitWorld.bright / directDaylight.
 */
public final class LightKits {
	static final AspectType L = AspectType.LIGHT;

	private LightKits() {
	}

	private static boolean registered;

	static void register() {
		if (registered)
			return;
		registered = true;
		KitWorld.DAYLIGHT_AREAS.add(LightKitEvents::inPocketSun);
	}

	static int s(Supplier<? extends Number> seconds) {
		return seconds.get().intValue() * 20;
	}

	static boolean passiveOn(Player p, AspectPassive passive) {
		return AbilityState.of(p).passiveActive() && KitResolver.passiveFor(p) == passive;
	}

	/** Any Light passive is on (they all make you immune to ordinary Blindness). */
	static boolean anyLightPassive(Player p) {
		return AbilityState.of(p).passiveActive() && KitResolver.passiveFor(p) instanceof LightPassive;
	}

	static boolean isLight(Player p) {
		return AspectData.of(p).getActive() == L;
	}

	static class LightPassive extends AspectPassive {
		private final Supplier<Double> perMinute;

		LightPassive(Supplier<Double> perMinute) {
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

		// Immunity to ordinary Blindness: LightKitEvents.onEffect.
	}

	static final class Charge extends KitHelp.Charge {
		Charge(AbilitySlot slot, String name, SubAspectType sub, Supplier<? extends Number> cost, Supplier<? extends Number> cd, Supplier<? extends Number> window,
				String ready) {
			super(L, slot, name, sub, cost, cd, window, ready);
		}
	}

	static final class Timer extends KitParts.Timed {
		Timer(AbilitySlot slot, String name, SubAspectType sub, Supplier<? extends Number> cost, Supplier<? extends Number> cd, Supplier<? extends Number> seconds,
				boolean breaksCore) {
			super(L, slot, name, sub, cost, cd, seconds, breaksCore);
		}
	}

	// ================================================================== DEFAULT

	static final DefaultPassive PASSIVE = new DefaultPassive();
	static final Charge FLASHBANG = new Charge(AbilitySlot.ATTACK_1, "Flashbang", null, LightConfig.A1_COST, LightConfig.A1_COOLDOWN, LightConfig.A1_WINDOW,
			"your next melee hit blinds.");
	static final Wakey WAKEY = new Wakey();

	public static AspectKit create() {
		register();
		return new AspectKit(L, PASSIVE, FLASHBANG, new SeeYou(), new LightKit.Reinforce(), new Ray(), new Bless(), new Guiding(), WAKEY);
	}

	static final class DefaultPassive extends LightPassive {
		DefaultPassive() {
			super(LightConfig.PASSIVE_QI_PER_MINUTE);
		}

		@Override
		public void refreshEffects(ServerPlayer p) {
			super.refreshEffects(p);
			if (KitWorld.bright(p))
				EffectHelper.applyPassive(p, MobEffects.MOVEMENT_SPEED, LightConfig.PASSIVE_SPEED.get());
		}
	}

	static final class SeeYou extends KitParts.Cfg {
		SeeYou() {
			super(L, AbilitySlot.HEAVY, "I See You", null, LightConfig.A2_COST, LightConfig.A2_COOLDOWN, false);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return LightKitEvents.lookedUnallied(p, LightConfig.A2_RANGE.get()) == null
					? ActionResult.fail("Look at an unallied player within " + LightConfig.A2_RANGE.get() + " blocks.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			ServerPlayer t = LightKitEvents.lookedUnallied(p, LightConfig.A2_RANGE.get());
			if (t == null)
				return ActionResult.ok("They slipped away.");
			LightKitEvents.seeYou(p, t, s(LightConfig.A2_SECONDS));
			return ActionResult.ok("I see you, " + t.getGameProfile().getName() + ".");
		}
	}

	static final class Ray extends KitParts.Cfg {
		Ray() {
			super(L, AbilitySlot.POWERBLAST_1, "Ray of Light", null, LightConfig.PB1_COST, LightConfig.PB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			double len = KitHelp.clearLength(p, LightConfig.PB1_LENGTH.get());
			LivingEntity first = null;
			double best = Double.MAX_VALUE;
			for (LivingEntity e : KitHelp.beam(p, len, 1)) {
				double d = e.distanceToSqr(p);
				if (d < best) {
					best = d;
					first = e;
				}
			}
			PureKits.beamParticles(p, first == null ? len : Math.sqrt(best));
			if (first == null)
				return ActionResult.ok("Ray of light: nothing hit.");
			QiEffects.dealDamage(p, first, LightConfig.PB1_DAMAGE.get().floatValue());
			QiEffects.applyEffect(first, MobEffects.GLOWING, 1, s(LightConfig.PB1_GLOW), false);
			return ActionResult.ok("Ray of light hit " + first.getName().getString() + ".");
		}
	}

	static final class Bless extends KitParts.Cfg {
		Bless() {
			super(L, AbilitySlot.POWERBLAST_2, "May the Light Bless Your Soul", null, LightConfig.PB2_COST, LightConfig.PB2_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			double r = LightConfig.PB2_RADIUS.get();
			int revealed = 0, nullified = 0;
			for (ServerPlayer o : p.serverLevel().players()) {
				if (o == p || !o.isAlive() || o.isSpectator() || o.distanceTo(p) > r || net.zyren.cultivation.ability.core.Targeting.isAllied(p, o))
					continue;
				if (Visibility.concealed(o)) {
					Visibility.reveal(o, s(LightConfig.PB2_REVEAL));
					revealed++;
				}
				if (AspectData.of(o).getActive() == AspectType.DARK && !QiEffects.isReinforced(o)) {
					QiEffects.nullify(o, AspectType.DARK, s(LightConfig.PB2_NULLIFY));
					nullified++;
				}
			}
			p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 100, r / 3, 1, r / 3, 0.05);
			return ActionResult.ok("Blessed: " + revealed + " revealed, " + nullified + " nullified.");
		}
	}

	static final class Guiding extends KitParts.Cfg {
		Guiding() {
			super(L, AbilitySlot.ABILITY_1, "Guiding Light", null, LightConfig.AB1_COST, LightConfig.AB1_COOLDOWN, false);
		}

		static Vec3 spot(ServerPlayer p) {
			return KitWorld.selectedSpot(p, LightConfig.AB1_RANGE.get(),
					bp -> KitWorld.brightAt(p.level(), bp) || KitWorld.inDaylightArea(p.level(), Vec3.atBottomCenterOf(bp)));
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return spot(p) == null ? ActionResult.fail("Look at a safe bright spot within " + LightConfig.AB1_RANGE.get() + " blocks.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			Vec3 to = spot(p);
			if (to == null)
				return ActionResult.ok("The light moved.");
			for (ServerPlayer a : KitHelp.allies(p, p.position(), LightConfig.AB1_ALLY_RADIUS.get(), false))
				EffectHelper.apply(a, MobEffects.MOVEMENT_SPEED, LightConfig.AB1_SPEED.get(), s(LightConfig.AB1_SPEED_SECONDS), true);
			p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 30, 0.3, 0.8, 0.3, 0.05);
			DarkKitEvents.teleport(p, to);
			return ActionResult.ok("Guiding light.");
		}
	}

	static final class Wakey extends KitParts.Timed {
		Wakey() {
			super(L, AbilitySlot.ABILITY_2, "WAKey WAKey", null, LightConfig.AB2_COST, LightConfig.AB2_COOLDOWN, LightConfig.AB2_SECONDS, true);
		}

		@Override
		void start(ServerPlayer p) {
			LightKitEvents.setMorning(p);
			LightKitEvents.startField(LightKitEvents.WAKEY_FIELDS, p);
		}

		@Override
		void half(ServerPlayer p) {
			LightKitEvents.wakeyTick(p);
		}

		@Override
		void end(ServerPlayer p) {
			LightKitEvents.WAKEY_FIELDS.remove(p.getUUID());
		}
	}

	// ================================================================== SHIELDING

	static final SubAspectType SHIELDING = SubAspectType.LIGHT_SHIELDING;
	static final ShieldingPassive SD_PASSIVE = new ShieldingPassive();
	static final Charge PERSONAL = new Charge(AbilitySlot.ATTACK_1, "Personal Space", SHIELDING, LightConfig.SD_A1_COST, LightConfig.SD_A1_COOLDOWN, LightConfig.SD_A1_WINDOW,
			"your next melee hit pushes them away.");
	static final Charge BASH = new Charge(AbilitySlot.HEAVY, "Shield Bash", SHIELDING, LightConfig.SD_A2_COST, LightConfig.SD_A2_COOLDOWN, LightConfig.SD_A2_WINDOW,
			"your next melee hit stuns.");
	static final NotPass NOT_PASS = new NotPass();

	public static SubAspectKit shielding() {
		register();
		return new SubAspectKit(SHIELDING, SD_PASSIVE, PERSONAL, BASH, new HardLight(), new CoverMe(), new SafeHaven(), NOT_PASS).onLeave(LightKitEvents::leave);
	}

	static final class ShieldingPassive extends LightPassive {
		ShieldingPassive() {
			super(LightConfig.SD_PASSIVE_QI_PER_MINUTE);
		}

		@Override
		public double incomingReduction(ServerPlayer p, DamageSource source) {
			return p.isShiftKeyDown() && source.getDirectEntity() instanceof Projectile && !QiEffects.isDealingQiDamage() && !QiRules.absoluteBypass(source)
					? LightConfig.SD_PROJECTILE_REDUCTION.get() : 0;
		}
	}

	static final class HardLight extends KitParts.Cfg {
		HardLight() {
			super(L, AbilitySlot.POWERBLAST_1, "Hard Light", SHIELDING, LightConfig.SD_PB1_COST, LightConfig.SD_PB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			double range = LightConfig.SD_PB1_RANGE.get();
			Vec3 look = p.getLookAngle().normalize();
			Vec3 at = p.getEyePosition().add(look.scale(Math.max(1, Math.min(range, KitHelp.clearLength(p, range)) - 0.5)));
			Vec3 face = new Vec3(look.x, 0, look.z);
			if (face.lengthSqr() < 1.0E-4)
				face = Vec3.directionFromRotation(0, p.getYRot());
			ProjectileShields.Shield sh = ProjectileShields.wall(p, at, face, LightConfig.SD_PB1_WIDTH.get(), LightConfig.SD_PB1_HEIGHT.get(), LightConfig.SD_PB1_CAPACITY.get(),
					s(LightConfig.SD_PB1_SECONDS));
			LightKitEvents.showWall(p, sh, at, face.normalize(), s(LightConfig.SD_PB1_SECONDS));
			return ActionResult.ok("Hard light.");
		}
	}

	static final class CoverMe extends KitParts.Cfg {
		CoverMe() {
			super(L, AbilitySlot.POWERBLAST_2, "Cover Me", SHIELDING, LightConfig.SD_PB2_COST, LightConfig.SD_PB2_COOLDOWN, false);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return KitHelp.lookedPlayer(p, LightConfig.SD_PB2_RANGE.get(), true) == null
					? ActionResult.fail("Look at an ally within " + LightConfig.SD_PB2_RANGE.get() + " blocks.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			ServerPlayer a = KitHelp.lookedPlayer(p, LightConfig.SD_PB2_RANGE.get(), true);
			if (a == null)
				return ActionResult.ok("Your ally slipped out of sight.");
			KitWorld.absorb(a, "light_cover_me", LightConfig.SD_PB2_ABSORPTION.get().floatValue(), s(LightConfig.SD_PB2_SECONDS));
			a.displayClientMessage(Component.literal(p.getGameProfile().getName() + " covers you."), true);
			return ActionResult.ok("Covering " + a.getGameProfile().getName() + ".");
		}
	}

	static final class SafeHaven extends KitParts.Cfg {
		SafeHaven() {
			super(L, AbilitySlot.ABILITY_1, "Safe Haven", SHIELDING, LightConfig.SD_AB1_COST, LightConfig.SD_AB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			Vec3 c = p.position().add(0, 1, 0);
			ProjectileShields.Shield sh = ProjectileShields.sphereByDamage(p, () -> c, LightConfig.SD_AB1_RADIUS.get(), LightConfig.SD_AB1_CAPACITY.get(),
					s(LightConfig.SD_AB1_SECONDS));
			LightKitEvents.showDome(p, sh, c, LightConfig.SD_AB1_RADIUS.get(), s(LightConfig.SD_AB1_SECONDS));
			return ActionResult.ok("Safe haven.");
		}
	}

	static final class NotPass extends KitParts.Timed {
		NotPass() {
			super(L, AbilitySlot.ABILITY_2, "YOU SHALL NOT PASS", SHIELDING, LightConfig.SD_AB2_COST, LightConfig.SD_AB2_COOLDOWN, LightConfig.SD_AB2_SECONDS, true);
		}

		@Override
		void start(ServerPlayer p) {
			LightKitEvents.startNotPass(p, sustainTicks());
		}

		@Override
		void end(ServerPlayer p) {
			LightKitEvents.endNotPass(p);
		}
	}

	// ================================================================== SUN

	static final SubAspectType SUN = SubAspectType.LIGHT_SUN;
	static final SunPassive SU_PASSIVE = new SunPassive();
	static final Charge SOLAR = new Charge(AbilitySlot.ATTACK_1, "Solar Knuckle", SUN, LightConfig.SU_A1_COST, LightConfig.SU_A1_COOLDOWN, LightConfig.SU_A1_WINDOW,
			"your next melee hit burns with sunlight.");
	static final Charge SUNBURN = new Charge(AbilitySlot.HEAVY, "Sunburn", SUN, LightConfig.SU_A2_COST, LightConfig.SU_A2_COOLDOWN, LightConfig.SU_A2_WINDOW,
			"your next melee hit sets them alight.");
	static final PocketSun POCKET_SUN = new PocketSun();
	static final Laser LASER = new Laser();

	public static SubAspectKit sun() {
		register();
		return new SubAspectKit(SUN, SU_PASSIVE, SOLAR, SUNBURN, new Flare(), new Focused(), POCKET_SUN, LASER).onLeave(LightKitEvents::leave);
	}

	static final class SunPassive extends LightPassive {
		SunPassive() {
			super(LightConfig.SU_PASSIVE_QI_PER_MINUTE);
		}

		@Override
		public void refreshEffects(ServerPlayer p) {
			super.refreshEffects(p);
			if (KitWorld.openSkyDay(p)) {
				EffectHelper.applyPassive(p, MobEffects.DAMAGE_BOOST, LightConfig.SU_PASSIVE_STRENGTH.get());
				EffectHelper.applyPassive(p, MobEffects.MOVEMENT_SPEED, LightConfig.SU_PASSIVE_SPEED.get());
			}
		}
	}

	static final class Flare extends KitParts.Cfg {
		Flare() {
			super(L, AbilitySlot.POWERBLAST_1, "Solar Flare", SUN, LightConfig.SU_PB1_COST, LightConfig.SU_PB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			int n = 0;
			for (LivingEntity e : KitHelp.enemies(p, p.position(), LightConfig.SU_PB1_RADIUS.get())) {
				if (QiEffects.dealDamage(p, e, LightConfig.SU_PB1_DAMAGE.get().floatValue()))
					n++;
				QiEffects.applyEffect(e, MobEffects.BLINDNESS, 1, s(LightConfig.SU_PB1_BLIND), false);
			}
			double r = LightConfig.SU_PB1_RADIUS.get();
			for (ServerPlayer o : p.serverLevel().players())
				if (o != p && o.isAlive() && !o.isSpectator() && o.distanceTo(p) <= r && !net.zyren.cultivation.ability.core.Targeting.isAllied(p, o))
					Visibility.reveal(o, s(LightConfig.SU_PB1_REVEAL));
			p.serverLevel().sendParticles(ParticleTypes.FLASH, p.getX(), p.getY() + 1, p.getZ(), 1, 0, 0, 0, 0);
			return ActionResult.ok("Solar flare: " + n + " hit.");
		}
	}

	static final class Focused extends KitParts.Cfg {
		Focused() {
			super(L, AbilitySlot.POWERBLAST_2, "Focused Sunlight", SUN, LightConfig.SU_PB2_COST, LightConfig.SU_PB2_COOLDOWN, false);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return KitHelp.lookedBlock(p, LightConfig.SU_PB2_RANGE.get()) == null
					? ActionResult.fail("Look at the ground within " + LightConfig.SU_PB2_RANGE.get() + " blocks.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			BlockPos b = KitHelp.lookedBlock(p, LightConfig.SU_PB2_RANGE.get());
			if (b == null)
				return ActionResult.ok("Lost the spot.");
			LightKitEvents.focused(p, Vec3.atBottomCenterOf(b.above()), s(LightConfig.SU_PB2_DELAY));
			return ActionResult.ok("Focusing sunlight.");
		}
	}

	static final class PocketSun extends KitParts.Timed {
		PocketSun() {
			super(L, AbilitySlot.ABILITY_1, "Pocket Sun", SUN, LightConfig.SU_AB1_COST, LightConfig.SU_AB1_COOLDOWN, LightConfig.SU_AB1_SECONDS, false);
		}

		@Override
		void start(ServerPlayer p) {
			LightKitEvents.startField(LightKitEvents.SUN_FIELDS, p);
		}

		@Override
		void half(ServerPlayer p) {
			LightKitEvents.sunParticles(p);
		}

		@Override
		void end(ServerPlayer p) {
			LightKitEvents.SUN_FIELDS.remove(p.getUUID());
		}
	}

	static final class Laser extends KitParts.Timed {
		Laser() {
			super(L, AbilitySlot.ABILITY_2, "THE SUN IS A DEADLY LASER", SUN, LightConfig.SU_AB2_COST, LightConfig.SU_AB2_COOLDOWN, LightConfig.SU_AB2_SECONDS, true);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return KitHelp.lookedBlock(p, LightConfig.SU_AB2_RANGE.get()) == null
					? ActionResult.fail("Look at the ground within " + LightConfig.SU_AB2_RANGE.get() + " blocks.") : ActionResult.ok("");
		}

		@Override
		void start(ServerPlayer p) {
			LightKitEvents.startLaser(p);
		}

		@Override
		void second(ServerPlayer p) {
			LightKitEvents.laserSecond(p);
		}

		@Override
		void end(ServerPlayer p) {
			LightKitEvents.LASERS.remove(p.getUUID());
		}
	}

	// ================================================================== VITALITY

	static final SubAspectType VITALITY = SubAspectType.LIGHT_VITALITY;
	static final VitalityPassive VI_PASSIVE = new VitalityPassive();
	static final Charge LIFE_TAP = new Charge(AbilitySlot.ATTACK_1, "Life Tap", VITALITY, LightConfig.VI_A1_COST, LightConfig.VI_A1_COOLDOWN, LightConfig.VI_A1_WINDOW,
			"your next melee hit taps their life.");
	static final Charge WITHER = new Charge(AbilitySlot.HEAVY, "Wither Away", VITALITY, LightConfig.VI_A2_COST, LightConfig.VI_A2_COOLDOWN, LightConfig.VI_A2_WINDOW,
			"your next melee hit withers their healing.");

	public static SubAspectKit vitality() {
		register();
		return new SubAspectKit(VITALITY, VI_PASSIVE, LIFE_TAP, WITHER, new SecondWind(), new Spark(), new Overflow(), new FindsAWay()).onLeave(LightKitEvents::leave);
	}

	static final class VitalityPassive extends LightPassive {
		VitalityPassive() {
			super(LightConfig.VI_PASSIVE_QI_PER_MINUTE);
		}

		@Override
		public void refreshEffects(ServerPlayer p) {
			super.refreshEffects(p);
			LightKitEvents.vitalityOn(p);
		}
	}

	static final class SecondWind extends KitParts.Cfg {
		SecondWind() {
			super(L, AbilitySlot.POWERBLAST_1, "Second Wind", VITALITY, LightConfig.VI_PB1_COST, LightConfig.VI_PB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			int t = s(LightConfig.VI_PB1_SECONDS);
			KitWorld.absorb(p, "light_second_wind", LightConfig.VI_PB1_ABSORPTION.get().floatValue(), t);
			EffectHelper.apply(p, MobEffects.MOVEMENT_SPEED, LightConfig.VI_PB1_SPEED.get(), t, true);
			return ActionResult.ok("Second wind.");
		}
	}

	static final class Spark extends KitParts.Cfg {
		Spark() {
			super(L, AbilitySlot.POWERBLAST_2, "Share the Spark", VITALITY, LightConfig.VI_PB2_COST, LightConfig.VI_PB2_COOLDOWN, false);
		}

		@Override
		public ActionResult checkUse(ServerPlayer p) {
			return KitHelp.lookedPlayer(p, LightConfig.VI_PB2_RANGE.get(), true) == null
					? ActionResult.fail("Look at an ally within " + LightConfig.VI_PB2_RANGE.get() + " blocks.") : ActionResult.ok("");
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			ServerPlayer a = KitHelp.lookedPlayer(p, LightConfig.VI_PB2_RANGE.get(), true);
			if (a == null)
				return ActionResult.ok("Your ally slipped out of sight.");
			KitWorld.absorb(a, "light_share_spark", LightConfig.VI_PB2_ABSORPTION.get().floatValue(), s(LightConfig.VI_PB2_SECONDS));
			LightKitEvents.HEAL_CUT.remove(a.getUUID());
			a.displayClientMessage(Component.literal(p.getGameProfile().getName() + " shared their spark with you."), true);
			return ActionResult.ok("Spark shared with " + a.getGameProfile().getName() + ".");
		}
	}

	static final class Overflow extends KitParts.Cfg {
		Overflow() {
			super(L, AbilitySlot.ABILITY_1, "Life Overflow", VITALITY, LightConfig.VI_AB1_COST, LightConfig.VI_AB1_COOLDOWN, false);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			int t = s(LightConfig.VI_AB1_SECONDS), n = 0;
			for (ServerPlayer a : KitHelp.allies(p, p.position(), LightConfig.VI_AB1_RADIUS.get(), true)) {
				KitWorld.absorb(a, "light_life_overflow", LightConfig.VI_AB1_ABSORPTION.get().floatValue(), t);
				LightKitEvents.healBoost(a, LightConfig.VI_AB1_HEAL_BOOST.get(), t);
				n++;
			}
			return ActionResult.ok("Life overflow: " + n + ".");
		}
	}

	static final class FindsAWay extends KitParts.Cfg {
		FindsAWay() {
			super(L, AbilitySlot.ABILITY_2, "LIFE FINDS A WAY", VITALITY, LightConfig.VI_AB2_COST, LightConfig.VI_AB2_COOLDOWN, true);
		}

		@Override
		public ActionResult perform(ServerPlayer p) {
			int t = s(LightConfig.VI_AB2_SECONDS), n = 0;
			for (ServerPlayer a : KitHelp.allies(p, p.position(), LightConfig.VI_AB2_RADIUS.get(), true)) {
				KitWorld.absorb(a, "light_life_finds_a_way", LightConfig.VI_AB2_ABSORPTION.get().floatValue(), t);
				LightKitEvents.healBoost(a, LightConfig.VI_AB2_HEAL_BOOST.get(), t);
				LightKitEvents.armRefill(a, t);
				n++;
			}
			return ActionResult.ok("Life finds a way: " + n + ".");
		}
	}
}
