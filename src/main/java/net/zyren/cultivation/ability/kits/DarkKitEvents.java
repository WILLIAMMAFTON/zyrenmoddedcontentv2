package net.zyren.cultivation.ability.kits;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import net.zyren.cultivation.ability.core.Ability;
import net.zyren.cultivation.ability.core.AbilityService;
import net.zyren.cultivation.ability.core.AbilitySlot;
import net.zyren.cultivation.ability.core.AbilityState;
import net.zyren.cultivation.ability.core.CastRules;
import net.zyren.cultivation.ability.core.EffectHelper;
import net.zyren.cultivation.ability.core.KitResolver;
import net.zyren.cultivation.ability.core.Motion;
import net.zyren.cultivation.ability.core.ProjectileShields;
import net.zyren.cultivation.ability.core.QiEffects;
import net.zyren.cultivation.ability.core.QiRules;
import net.zyren.cultivation.ability.core.Targeting;
import net.zyren.cultivation.ability.core.Visibility;
import net.zyren.cultivation.config.DarkConfig;
import net.zyren.cultivation.data.AspectData;
import net.zyren.cultivation.data.AspectType;
import net.zyren.cultivation.data.SubAspectType;
import net.zyren.cultivation.system.AspectMastery;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Event side of the Dark kits (DarkKits). */
@EventBusSubscriber(modid = "zyrenmoddedcontent_v2")
public final class DarkKitEvents {
	private DarkKitEvents() {
	}

	private static long now(ServerPlayer p) {
		return p.serverLevel().getGameTime();
	}

	private static int s(int seconds) {
		return seconds * 20;
	}

	private static final List<Runnable> LATER = new ArrayList<>();

	static boolean isDark(Entity e) {
		return e instanceof ServerPlayer p && AspectData.of(p).getActive() == AspectType.DARK;
	}

	// ================================================================== cast rules

	private record Steps(int left, long last) {
	}

	/** YOU ARE NOT ALONE: free Shadow Steps left. */
	private static final Map<UUID, Steps> STEPS = new HashMap<>();
	private static UUID pendingFree;

	static final CastRules.Rule RULES = new CastRules.Rule() {
		@Override
		public boolean free(ServerPlayer p, Ability a, long now) {
			if (p.getUUID().equals(pendingFree))
				pendingFree = null; // a refused earlier cast left it set
			if (a != DarkKits.STEP || !KitParts.running(p, DarkKits.NOT_ALONE))
				return false;
			Steps st = STEPS.get(p.getUUID());
			if (st == null || st.left() <= 0 || now - st.last() < s(DarkConfig.SH_AB2_STEP_GAP.get()))
				return false;
			pendingFree = p.getUUID();
			return true;
		}

		@Override
		public double discount(ServerPlayer p, Ability a, double cost) {
			if (a.slot() == AbilitySlot.ABILITY_2 || a.slot() == AbilitySlot.ULTIMATE || !inNight(p))
				return 0;
			return Math.min(cost * DarkConfig.AB2_DISCOUNT.get(), DarkConfig.AB2_MAX.get());
		}

		@Override
		public void used(ServerPlayer p, Ability a, long now) {
			if (p.getUUID().equals(pendingFree) && a == DarkKits.STEP) {
				Steps st = STEPS.get(p.getUUID());
				if (st != null) {
					STEPS.put(p.getUUID(), new Steps(st.left() - 1, now));
					p.displayClientMessage(Component.literal("Free shadow steps left: " + (st.left() - 1)), true);
				}
			}
			pendingFree = null;
		}
	};

	// ================================================================== movement

	static void teleport(ServerPlayer p, Vec3 to) {
		ServerLevel level = p.serverLevel();
		level.sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1, p.getZ(), 25, 0.3, 0.6, 0.3, 0.02);
		Motion.cancel(p);
		p.teleportTo(to.x, to.y, to.z);
		p.resetFallDistance();
		level.sendParticles(ParticleTypes.SQUID_INK, to.x, to.y + 1, to.z, 25, 0.3, 0.6, 0.3, 0.02);
	}

	/** Safe spot just behind the target (by its facing), or null. */
	static Vec3 behind(ServerPlayer p, ServerPlayer t) {
		Vec3 face = Vec3.directionFromRotation(0, t.getYRot());
		Vec3 at = t.position().subtract(face.scale(1.5));
		BlockPos feet = BlockPos.containing(at);
		for (BlockPos bp : new BlockPos[] { feet, feet.above(), feet.below() })
			if (KitWorld.standable(p, bp))
				return new Vec3(at.x, bp.getY(), at.z);
		return null;
	}

	// ================================================================== THE NIGHT HAS NO END

	private record Night(ResourceKey<Level> level, Vec3 center) {
	}

	static final Map<UUID, Night> NIGHTS = new HashMap<>();

	static void startNight(ServerPlayer p) {
		NIGHTS.put(p.getUUID(), new Night(p.level().dimension(), p.position()));
	}

	static void nightTick(ServerPlayer owner) {
		Night n = NIGHTS.get(owner.getUUID());
		if (n == null || owner.level().dimension() != n.level())
			return;
		double r = DarkConfig.AB2_RADIUS.get();
		for (ServerPlayer o : owner.serverLevel().players()) {
			if (!o.isAlive() || o.isSpectator() || o.position().distanceTo(n.center()) > r)
				continue;
			if (isDark(o))
				EffectHelper.applyPassive(o, MobEffects.MOVEMENT_SPEED, DarkConfig.AB2_SPEED.get());
			else if (o != owner && !Targeting.isAllied(owner, o) && Targeting.isValid(owner, o)) {
				QiEffects.applyEffect(o, MobEffects.BLINDNESS, 1, 40, false);
				QiEffects.applyEffect(o, MobEffects.WEAKNESS, DarkConfig.AB2_WEAKNESS.get(), 40, false);
			}
		}
		Vec3 c = n.center();
		owner.serverLevel().sendParticles(ParticleTypes.SQUID_INK, c.x, c.y + 1, c.z, 20, r / 3, 1, r / 3, 0);
	}

	/** A Dark user inside a running night field (anyone's). */
	static boolean inNight(ServerPlayer p) {
		if (NIGHTS.isEmpty() || !isDark(p))
			return false;
		for (Map.Entry<UUID, Night> e : NIGHTS.entrySet()) {
			Night n = e.getValue();
			if (p.level().dimension() != n.level() || p.position().distanceTo(n.center()) > DarkConfig.AB2_RADIUS.get())
				continue;
			ServerPlayer owner = p.server.getPlayerList().getPlayer(e.getKey());
			if (owner != null && KitParts.running(owner, DarkKits.NIGHT))
				return true;
		}
		return false;
	}

	// ================================================================== Shadow Walk cloud

	private static final class Cloud {
		final UUID owner;
		final ResourceKey<Level> level;
		final Vec3 center;
		final long until;
		final Set<UUID> inside = new HashSet<>();

		Cloud(ServerPlayer p, Vec3 c) {
			owner = p.getUUID();
			level = p.level().dimension();
			center = c;
			until = now(p) + s(DarkConfig.AB1_CLOUD_SECONDS.get());
		}
	}

	private static final List<Cloud> CLOUDS = new ArrayList<>();

	static void cloud(ServerPlayer p, Vec3 c) {
		CLOUDS.add(new Cloud(p, c));
	}

	private static void tickClouds(MinecraftServer server) {
		for (Iterator<Cloud> it = CLOUDS.iterator(); it.hasNext();) {
			Cloud c = it.next();
			ServerLevel level = server.getLevel(c.level);
			ServerPlayer owner = server.getPlayerList().getPlayer(c.owner);
			if (level == null || owner == null || level.getGameTime() >= c.until) {
				it.remove();
				continue;
			}
			double r = DarkConfig.AB1_CLOUD_RADIUS.get();
			level.sendParticles(ParticleTypes.LARGE_SMOKE, c.center.x, c.center.y + 1, c.center.z, 15, r / 2, 0.8, r / 2, 0.01);
			Set<UUID> now = new HashSet<>();
			for (ServerPlayer o : level.players()) {
				if (!o.isAlive() || o.isSpectator() || o == owner || Targeting.isAllied(owner, o) || o.position().distanceTo(c.center) > r)
					continue;
				now.add(o.getUUID());
				if (!c.inside.contains(o.getUUID()))
					QiRules.withSource(owner, () -> QiEffects.applyEffect(o, MobEffects.BLINDNESS, 1, s(DarkConfig.AB1_BLIND.get()), false));
			}
			c.inside.clear();
			c.inside.addAll(now);
		}
	}

	// ================================================================== sphere visuals (Void shields)

	private record Visual(ProjectileShields.Shield shield, ResourceKey<Level> level, Vec3 c, double r, long until) {
	}

	private static final List<Visual> VISUALS = new ArrayList<>();

	static void showSphere(ServerPlayer p, ProjectileShields.Shield sh, Vec3 c, double r, int ticks) {
		VISUALS.add(new Visual(sh, p.level().dimension(), c, r, now(p) + ticks));
	}

	private static void tickVisuals(MinecraftServer server) {
		for (Iterator<Visual> it = VISUALS.iterator(); it.hasNext();) {
			Visual v = it.next();
			ServerLevel level = server.getLevel(v.level());
			if (level == null || !v.shield().alive() || level.getGameTime() >= v.until()) {
				it.remove();
				continue;
			}
			int n = (int) Math.min(48, 8 + v.r() * 2);
			for (int i = 0; i < n; i++) {
				double a = level.random.nextDouble() * Math.PI * 2, b = Math.acos(2 * level.random.nextDouble() - 1);
				level.sendParticles(ParticleTypes.SMOKE, v.c().x + v.r() * Math.sin(b) * Math.cos(a), v.c().y + v.r() * Math.cos(b),
						v.c().z + v.r() * Math.sin(b) * Math.sin(a), 1, 0, 0, 0, 0);
			}
		}
	}

	// ================================================================== hiding (Nobody Saw That, Was That Me?, Shadow passive)

	private record Hide(int castId, long until, boolean concealed) {
	}

	/** Invisible until attack / paid cast (castId changes) / time. */
	private static final Map<UUID, Hide> HIDDEN = new HashMap<>();
	/** Concealed by the Shadow passive (sneaking in darkness). */
	private static final Set<UUID> SNEAK_HIDDEN = new HashSet<>();

	/** Nobody Saw That: invisible + can't be picked by targeting + concealed. */
	static void hide(ServerPlayer p, int ticks) {
		EffectHelper.apply(p, MobEffects.INVISIBILITY, 1, ticks, false);
		CastRules.hideRevealable(p, ticks);
		Visibility.conceal(p, ticks);
		HIDDEN.put(p.getUUID(), new Hide(AbilityService.castId(p), now(p) + ticks, true));
	}

	/** Was That Me?: invisible only. */
	private static void invisible(ServerPlayer p, int ticks) {
		EffectHelper.apply(p, MobEffects.INVISIBILITY, 1, ticks, false);
		Hide old = HIDDEN.get(p.getUUID());
		if (old == null || !old.concealed() || old.until() <= now(p) + ticks)
			HIDDEN.put(p.getUUID(), new Hide(AbilityService.castId(p), now(p) + ticks, old != null && old.concealed()));
	}

	static void unhide(ServerPlayer p) {
		Hide h = HIDDEN.remove(p.getUUID());
		if (h == null)
			return;
		p.removeEffect(MobEffects.INVISIBILITY);
		if (h.concealed()) {
			CastRules.clearRevealable(p);
			if (!SNEAK_HIDDEN.contains(p.getUUID()))
				Visibility.unconceal(p);
		}
	}

	// ================================================================== decoy

	private record Decoy(UUID stand, UUID owner, ResourceKey<Level> level, long until) {
	}

	private static final Map<UUID, Decoy> DECOYS = new HashMap<>();
	private static final String DECOY_TAG = "zyrenmoddedcontent_v2_decoy";

	static void decoy(ServerPlayer p) {
		ServerLevel level = p.serverLevel();
		ArmorStand stand = new ArmorStand(EntityType.ARMOR_STAND, level);
		stand.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0);
		stand.setCustomName(p.getName());
		stand.setCustomNameVisible(true);
		stand.setInvulnerable(true);
		stand.addTag(DECOY_TAG);
		for (EquipmentSlot slot : new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND })
			stand.setItemSlot(slot, p.getItemBySlot(slot).copy());
		CompoundTag t = new CompoundTag();
		stand.addAdditionalSaveData(t);
		t.putInt("DisabledSlots", 0x1F1F1F); // nothing can be taken from or put on it
		t.putBoolean("ShowArms", true);
		stand.readAdditionalSaveData(t);
		DECOYS.put(stand.getUUID(), new Decoy(stand.getUUID(), p.getUUID(), level.dimension(), now(p) + s(DarkConfig.SH_PB1_DECOY.get())));
		level.addFreshEntity(stand);
		retarget(p, stand);
		invisible(p, s(DarkConfig.SH_PB1_INVISIBLE.get()));
	}

	private static void retarget(ServerPlayer owner, ArmorStand stand) {
		double r = DarkConfig.SH_PB1_MOB_RADIUS.get();
		for (Mob m : owner.serverLevel().getEntitiesOfClass(Mob.class, new AABB(owner.blockPosition()).inflate(r), m -> m.getTarget() == owner))
			m.setTarget(stand);
	}

	private static void tickDecoys(MinecraftServer server) {
		for (Iterator<Decoy> it = DECOYS.values().iterator(); it.hasNext();) {
			Decoy d = it.next();
			ServerLevel level = server.getLevel(d.level());
			Entity e = level == null ? null : level.getEntity(d.stand());
			ServerPlayer owner = server.getPlayerList().getPlayer(d.owner());
			if (e == null || owner == null || level.getGameTime() >= d.until()) {
				if (e != null)
					e.discard();
				it.remove();
				continue;
			}
			if (e instanceof ArmorStand st && owner.level() == level)
				retarget(owner, st);
		}
	}

	/** A decoy left over from a stop / crash is removed when loaded. */
	@SubscribeEvent
	public static void onJoin(EntityJoinLevelEvent event) {
		if (event.getEntity() instanceof ArmorStand st && st.getTags().contains(DECOY_TAG) && !DECOYS.containsKey(st.getUUID())) {
			event.setCanceled(true);
			st.discard();
		}
	}

	// ================================================================== YOU ARE NOT ALONE

	static void startNotAlone(ServerPlayer p) {
		STEPS.put(p.getUUID(), new Steps(DarkConfig.SH_AB2_STEPS.get(), Long.MIN_VALUE / 2));
	}

	static void endNotAlone(ServerPlayer p) {
		STEPS.remove(p.getUUID());
		DarkKits.NOT_ALONE_HIT.clear(p);
	}

	/** After a Shadow Step: a free one (YOU ARE NOT ALONE) arms the bonus hit. */
	static void stepped(ServerPlayer p) {
		if (p.getUUID().equals(pendingFree) && KitParts.running(p, DarkKits.NOT_ALONE))
			DarkKits.NOT_ALONE_HIT.start(p, s(DarkConfig.SH_AB2_SECONDS.get()));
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
		if (server.getTickCount() % 5 != 0)
			return;
		if (!CLOUDS.isEmpty())
			tickClouds(server);
		if (server.getTickCount() % 10 == 0) {
			if (!VISUALS.isEmpty())
				tickVisuals(server);
			if (!DECOYS.isEmpty())
				tickDecoys(server);
		}
	}

	@SubscribeEvent
	public static void onPlayerTick(PlayerTickEvent.Post event) {
		if (!(event.getEntity() instanceof ServerPlayer p) || (p.tickCount + p.getId()) % 5 != 0)
			return;
		Hide h = HIDDEN.get(p.getUUID());
		if (h != null && (now(p) >= h.until() || AbilityService.castId(p) != h.castId()))
			unhide(p); // time up, or a paid ability was used
		boolean sneakHide = DarkKits.passiveOn(p, DarkKits.SH_PASSIVE) && p.isShiftKeyDown() && KitWorld.dark(p);
		if (sneakHide) {
			Visibility.conceal(p, 15);
			SNEAK_HIDDEN.add(p.getUUID());
		} else if (SNEAK_HIDDEN.remove(p.getUUID())) {
			Hide still = HIDDEN.get(p.getUUID());
			if (still == null || !still.concealed())
				Visibility.unconceal(p);
		}
	}

	// ================================================================== effects

	/** Resistance passive / refuse the rot: ordinary (non-Qi) Poison doesn't apply. */
	@SubscribeEvent
	public static void onEffect(MobEffectEvent.Applicable event) {
		if (!(event.getEntity() instanceof ServerPlayer p) || event.getEffectInstance() == null || !event.getEffectInstance().is(MobEffects.POISON))
			return;
		if (QiRules.currentSource() == null && (DarkKits.passiveOn(p, DarkKits.RS_PASSIVE) || KitParts.running(p, DarkKits.ROT)))
			event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
	}

	// ================================================================== damage

	private record Blocked(UUID attacker, int castId, long tick) {
	}

	private static final Map<UUID, Blocked> BLOCKED = new HashMap<>();

	/** Nothing Comes Through: the next unallied Powerblast hit is cancelled (the rest of that same cast too). */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void onIncoming(LivingIncomingDamageEvent event) {
		if (!(event.getEntity() instanceof ServerPlayer v) || !QiRules.hostileQi(v, event.getSource()) || QiRules.absoluteBypass(event.getSource()))
			return;
		ServerPlayer a = (ServerPlayer) event.getSource().getEntity();
		Blocked b = BLOCKED.get(v.getUUID());
		if (b != null && b.attacker().equals(a.getUUID()) && b.castId() == AbilityService.castId(a) && b.tick() == now(v)) {
			event.setCanceled(true);
			return;
		}
		Ability hitting = AbilityService.performing();
		if (hitting == null || AbilityService.performer() != a || hitting.slot() != AbilitySlot.POWERBLAST_1 && hitting.slot() != AbilitySlot.POWERBLAST_2)
			return;
		if (!KitParts.running(v, DarkKits.NOTHING))
			return;
		AbilityState.of(v).endSustained(DarkKits.NOTHING, now(v));
		BLOCKED.put(v.getUUID(), new Blocked(a.getUUID(), AbilityService.castId(a), now(v)));
		event.setCanceled(true);
		v.displayClientMessage(Component.literal("Nothing comes through: " + hitting.name() + " cancelled."), true);
	}

	private static void effect(ServerPlayer attacker, LivingEntity target, Runnable r) {
		QiRules.withSource(attacker, () -> {
			if (QiEffects.canAffect(target, false) && !QiRules.blocksEffect(target, null))
				r.run();
		});
	}

	private static boolean fromBehind(ServerPlayer attacker, LivingEntity target) {
		Vec3 face = Vec3.directionFromRotation(0, target.getYRot());
		Vec3 to = attacker.position().subtract(target.position()).multiply(1, 0, 1);
		if (to.lengthSqr() < 1.0E-6)
			return false;
		return face.dot(to.normalize()) <= -Math.cos(Math.toRadians(DarkConfig.SH_A1_BEHIND_ANGLE.get()));
	}

	/** Dark "next melee hit" charges + the DEFAULT passive's darkness bonus. HIGH: before output multipliers (LOW). */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void onHit(LivingDamageEvent.Pre event) {
		LivingEntity target = event.getEntity();
		if (target.level().isClientSide() || !(event.getSource().getEntity() instanceof ServerPlayer attacker) || attacker == target)
			return;
		if (HIDDEN.containsKey(attacker.getUUID()))
			LATER.add(() -> unhide(attacker)); // attacking ends invisibility
		if (!WaterEvents.isMelee(event.getSource(), attacker))
			return;
		float dmg = event.getNewDamage();
		float base = dmg;
		boolean used = false;
		if (DarkKits.passiveOn(attacker, DarkKits.PASSIVE) && KitWorld.dark(attacker))
			dmg += base * DarkConfig.PASSIVE_MELEE_BONUS.get().floatValue();
		if (DarkKits.LIGHTS_OUT.hit.ready(attacker)) {
			DarkKits.LIGHTS_OUT.hit.clear(attacker);
			dmg += DarkConfig.A1_DAMAGE.get().floatValue();
			effect(attacker, target, () -> QiEffects.applyEffect(target, MobEffects.BLINDNESS, 1, s(DarkConfig.A1_BLIND.get()), false));
			used = true;
		}
		if (DarkKits.NIGHTMARE.hit.ready(attacker)) {
			DarkKits.NIGHTMARE.hit.clear(attacker);
			dmg += DarkConfig.A2_DAMAGE.get().floatValue();
			int t = s(DarkConfig.A2_SECONDS.get());
			effect(attacker, target, () -> {
				QiEffects.applyEffect(target, MobEffects.WEAKNESS, DarkConfig.A2_WEAKNESS.get(), t, false);
				QiEffects.applyEffect(target, MobEffects.DIG_SLOWDOWN, DarkConfig.A2_FATIGUE.get(), t, false);
			});
			used = true;
		}
		if (DarkKits.HOLLOW.hit.ready(attacker)) {
			DarkKits.HOLLOW.hit.clear(attacker);
			dmg += DarkConfig.VO_A1_DAMAGE.get().floatValue();
			effect(attacker, target, () -> KitWorld.removeAbsorption(target, DarkConfig.VO_A1_ABSORPTION.get().floatValue()));
			used = true;
		}
		if (DarkKits.EMPTY.hit.ready(attacker)) {
			DarkKits.EMPTY.hit.clear(attacker);
			dmg += DarkConfig.VO_A2_DAMAGE.get().floatValue();
			if (target instanceof ServerPlayer tp)
				effect(attacker, tp, () -> {
					if (KitHelp.clearArmed(tp))
						tp.displayClientMessage(Component.literal("Empty handed: your armed hit was cancelled."), true);
				});
			used = true;
		}
		if (DarkKits.BEHIND.hit.ready(attacker)) {
			DarkKits.BEHIND.hit.clear(attacker);
			dmg += (fromBehind(attacker, target) ? DarkConfig.SH_A1_BEHIND : DarkConfig.SH_A1_FRONT).get().floatValue();
			used = true;
		}
		if (DarkKits.WRONG.hit.ready(attacker)) {
			DarkKits.WRONG.hit.clear(attacker);
			dmg += DarkConfig.SH_A2_DAMAGE.get().floatValue();
			used = true;
		}
		if (!Visibility.revealed(attacker) && DarkKits.NOT_ALONE_HIT.ready(attacker)) {
			DarkKits.NOT_ALONE_HIT.clear(attacker);
			dmg += DarkConfig.SH_AB2_DAMAGE.get().floatValue();
			effect(attacker, target, () -> QiEffects.applyEffect(target, MobEffects.BLINDNESS, 1, s(DarkConfig.SH_AB2_BLIND.get()), false));
			used = true;
		}
		if (DarkKits.STILL.hit.ready(attacker)) {
			DarkKits.STILL.hit.clear(attacker);
			dmg += DarkConfig.RS_A1_DAMAGE.get().floatValue();
			EffectHelper.apply(attacker, MobEffects.DAMAGE_RESISTANCE, DarkConfig.RS_A1_RESISTANCE.get(), s(DarkConfig.RS_A1_SECONDS.get()), true);
			used = true;
		}
		if (DarkKits.PAIN.hit.ready(attacker)) {
			DarkKits.PAIN.hit.clear(attacker);
			double back = Math.min(DarkConfig.RS_A2_CAP.get(), recentPhysical(attacker) * DarkConfig.RS_A2_FRACTION.get());
			dmg += (float) (DarkConfig.RS_A2_DAMAGE.get() + back);
			used = true;
		}
		if (dmg != base)
			event.setNewDamage(dmg);
		if (used)
			AspectMastery.onAbilityHit(attacker, AspectType.DARK, target);
	}

	private static boolean physical(DamageSource src) {
		return !QiEffects.isDealingQiDamage() && !QiRules.absoluteBypass(src);
	}

	/** Resistance: physical reductions (multiply with the main pipeline's reductions). */
	@SubscribeEvent(priority = EventPriority.LOW)
	public static void onDamaged(LivingDamageEvent.Pre event) {
		if (!(event.getEntity() instanceof ServerPlayer v) || event.getNewDamage() <= 0 || !physical(event.getSource()))
			return;
		double keep = 1;
		if (KitParts.running(v, DarkKits.BLACKENED))
			keep *= 1 - DarkConfig.RS_PB1_REDUCTION.get();
		if (KitParts.running(v, DarkKits.ROT))
			keep *= 1 - DarkConfig.RS_AB1_REDUCTION.get();
		if (KitParts.running(v, DarkKits.WORSE))
			keep *= 1 - DarkConfig.RS_AB2_REDUCTION.get();
		if (keep < 1)
			event.setNewDamage((float) (event.getNewDamage() * keep));
	}

	private record Taken(long tick, float amount) {
	}

	private static final Map<UUID, Deque<Taken>> PHYSICAL = new HashMap<>();
	private static final Map<UUID, Double> SPITE_TOTAL = new HashMap<>(), WORSE_ACC = new HashMap<>();
	private static final Map<UUID, Integer> WORSE_PULSES = new HashMap<>();
	private static boolean reflecting;

	private static double recentPhysical(ServerPlayer p) {
		Deque<Taken> q = PHYSICAL.get(p.getUUID());
		if (q == null)
			return 0;
		long from = now(p) - s(DarkConfig.RS_A2_MEMORY.get());
		while (!q.isEmpty() && q.peekFirst().tick() < from)
			q.pollFirst();
		double sum = 0;
		for (Taken t : q)
			sum += t.amount();
		return sum;
	}

	private static boolean ordinaryMelee(DamageSource src) {
		return !QiEffects.isDealingQiDamage() && src.getEntity() instanceof LivingEntity && src.getDirectEntity() == src.getEntity()
				&& (src.is(DamageTypes.PLAYER_ATTACK) || src.is(DamageTypes.MOB_ATTACK) || src.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
	}

	@SubscribeEvent
	public static void onDamagePost(LivingDamageEvent.Post event) {
		if (!(event.getEntity() instanceof ServerPlayer v) || event.getNewDamage() <= 0)
			return;
		DamageSource src = event.getSource();
		if (!physical(src))
			return;
		float dmg = event.getNewDamage();
		UUID id = v.getUUID();
		if (KitResolver.formInUse(v) == SubAspectType.DARK_RESISTANCE) {
			Deque<Taken> q = PHYSICAL.computeIfAbsent(id, k -> new ArrayDeque<>());
			q.addLast(new Taken(now(v), dmg));
			if (q.size() > 64)
				q.pollFirst();
		}
		if (!reflecting && KitParts.running(v, DarkKits.SPITE) && ordinaryMelee(src) && src.getEntity() != v) {
			double left = DarkConfig.RS_PB2_TOTAL_CAP.get() - SPITE_TOTAL.getOrDefault(id, 0.0);
			float back = (float) Math.min(Math.min(dmg * DarkConfig.RS_PB2_FRACTION.get(), DarkConfig.RS_PB2_HIT_CAP.get()), left);
			if (back > 0) {
				SPITE_TOTAL.merge(id, (double) back, Double::sum);
				LivingEntity attacker = (LivingEntity) src.getEntity();
				LATER.add(() -> {
					if (!attacker.isAlive())
						return;
					reflecting = true;
					try {
						attacker.hurt(v.damageSources().thorns(v), back);
					} finally {
						reflecting = false;
					}
				});
			}
		}
		if (KitParts.running(v, DarkKits.WORSE)) {
			double acc = WORSE_ACC.getOrDefault(id, 0.0) + dmg;
			int pulses = WORSE_PULSES.getOrDefault(id, 0);
			double th = Math.max(0.001, DarkConfig.RS_AB2_THRESHOLD.get());
			while (acc >= th && pulses < DarkConfig.RS_AB2_PULSES.get()) {
				acc -= th;
				pulses++;
				LATER.add(() -> worsePulse(v));
			}
			WORSE_ACC.put(id, acc);
			WORSE_PULSES.put(id, pulses);
		}
	}

	private static void worsePulse(ServerPlayer v) {
		if (!v.isAlive())
			return;
		for (LivingEntity e : KitHelp.enemies(v, v.position(), DarkConfig.RS_AB2_RADIUS.get()))
			QiEffects.dealDamage(v, e, DarkConfig.RS_AB2_DAMAGE.get().floatValue());
		double r = DarkConfig.RS_AB2_RADIUS.get();
		v.serverLevel().sendParticles(ParticleTypes.SONIC_BOOM, v.getX(), v.getY() + 1, v.getZ(), 1, 0, 0, 0, 0);
		v.serverLevel().sendParticles(ParticleTypes.SQUID_INK, v.getX(), v.getY() + 1, v.getZ(), 40, r / 3, 0.5, r / 3, 0.05);
	}

	// ================================================================== cleanup

	static void timerEnded(ServerPlayer p, Ability a) {
		if (a == DarkKits.SPITE)
			SPITE_TOTAL.remove(p.getUUID());
		else if (a == DarkKits.WORSE) {
			WORSE_ACC.remove(p.getUUID());
			WORSE_PULSES.remove(p.getUUID());
		}
	}

	/** Leaving a Dark sub-aspect form. */
	static void leave(ServerPlayer p) {
		PHYSICAL.remove(p.getUUID());
		STEPS.remove(p.getUUID());
		if (SNEAK_HIDDEN.remove(p.getUUID())) {
			Hide h = HIDDEN.get(p.getUUID());
			if (h == null || !h.concealed())
				Visibility.unconceal(p);
		}
	}

	private static void clear(ServerPlayer p) {
		UUID id = p.getUUID();
		unhide(p);
		SNEAK_HIDDEN.remove(id);
		Visibility.unconceal(p);
		STEPS.remove(id);
		NIGHTS.remove(id);
		CLOUDS.removeIf(c -> c.owner.equals(id));
		PHYSICAL.remove(id);
		SPITE_TOTAL.remove(id);
		WORSE_ACC.remove(id);
		WORSE_PULSES.remove(id);
		BLOCKED.remove(id);
		ProjectileShields.removeAll(id);
		KitHelp.forgetAll(id);
		DECOYS.values().removeIf(d -> {
			if (!d.owner().equals(id))
				return false;
			ServerLevel level = p.server.getLevel(d.level());
			Entity e = level == null ? null : level.getEntity(d.stand());
			if (e != null)
				e.discard();
			return true;
		});
	}

	@SubscribeEvent
	public static void onDeath(LivingDeathEvent event) {
		if (event.getEntity() instanceof ServerPlayer p)
			clear(p);
	}

	@SubscribeEvent
	public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		if (event.getEntity() instanceof ServerPlayer p)
			clear(p);
	}

	public static void resetAll() {
		LATER.clear();
		STEPS.clear();
		pendingFree = null;
		NIGHTS.clear();
		CLOUDS.clear();
		VISUALS.clear();
		HIDDEN.clear();
		SNEAK_HIDDEN.clear();
		DECOYS.clear();
		BLOCKED.clear();
		PHYSICAL.clear();
		SPITE_TOTAL.clear();
		WORSE_ACC.clear();
		WORSE_PULSES.clear();
		reflecting = false;
	}
}
