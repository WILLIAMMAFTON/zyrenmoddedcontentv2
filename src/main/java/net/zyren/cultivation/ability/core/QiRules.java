package net.zyren.cultivation.ability.core;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import net.zyren.cultivation.data.CoreState;
import net.zyren.cultivation.data.QiData;
import net.zyren.cultivation.data.SubAspectType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * Shared Qi-source rules (Pure / Dark / Light kits, user recs 2026-11-28):
 *  - absolute bypass = the Protection exclusion list: damage tagged zyrenmoddedcontent_v2:divine,
 *    damage that bypasses invulnerability (/kill, void), or any damage from a Space -> Abyssal user;
 *  - hostile Qi damage = Qi ability damage (QiEffects.dealDamage) from an unallied player;
 *  - Corrupted Qi = Qi damage / Qi effects from a player whose core state is CORRUPTED (not Poisoned);
 *  - Divine Qi = damage tagged zyrenmoddedcontent_v2:divine (the Divine aspect isn't written yet).
 * Plus protection registries: Qi drain (Space rift / suction / a slow death), core disruption
 * (hostile nullify, the ERR core reset) and hostile Qi effects. A protection never stops core death.
 */
public final class QiRules {
	private QiRules() {
	}

	public static final TagKey<DamageType> DIVINE = TagKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("zyrenmoddedcontent_v2", "divine"));

	// ------------------------------------------------------------------ the Qi source right now

	private static ServerPlayer tickSource;

	/** Runs with {@code p} as the source of any Qi effect / nullify (timed ability ticks). */
	public static void withSource(ServerPlayer p, Runnable r) {
		ServerPlayer outer = tickSource;
		tickSource = p;
		try {
			r.run();
		} finally {
			tickSource = outer;
		}
	}

	/** Player whose ability is running right now (cast or timed tick), else null. */
	public static ServerPlayer currentSource() {
		return tickSource != null ? tickSource : AbilityService.performer();
	}

	// ------------------------------------------------------------------ source checks

	public static boolean isDivine(DamageSource s) {
		return s.is(DIVINE);
	}

	public static boolean absoluteBypass(DamageSource s) {
		if (s.is(DIVINE) || s.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
			return true;
		return s.getEntity() instanceof ServerPlayer a && KitResolver.formInUse(a) == SubAspectType.SPACE_ABYSSAL;
	}

	public static boolean isCorruptedPlayer(Entity e) {
		return e instanceof ServerPlayer p && QiData.of(p).getCoreState() == CoreState.CORRUPTED;
	}

	static boolean unallied(ServerPlayer victim, Entity source) {
		return source instanceof ServerPlayer a && a != victim && !Targeting.isAllied(a, victim);
	}

	/** Qi ability damage from an unallied player (call inside a damage event). */
	public static boolean hostileQi(ServerPlayer victim, DamageSource s) {
		return QiEffects.isDealingQiDamage() && unallied(victim, s.getEntity());
	}

	/** Qi ability damage from a Corrupted-core player (call inside a damage event). */
	public static boolean corruptedQi(DamageSource s) {
		return QiEffects.isDealingQiDamage() && isCorruptedPlayer(s.getEntity());
	}

	// ------------------------------------------------------------------ protections

	/** (victim, unallied source) -> protected. */
	private static final List<BiPredicate<ServerPlayer, ServerPlayer>> DRAIN = new ArrayList<>(), DISRUPT = new ArrayList<>(), EFFECTS = new ArrayList<>();

	private static void add(List<BiPredicate<ServerPlayer, ServerPlayer>> list, BiPredicate<ServerPlayer, ServerPlayer> r) {
		if (!list.contains(r))
			list.add(r);
	}

	private static boolean test(List<BiPredicate<ServerPlayer, ServerPlayer>> list, ServerPlayer victim, ServerPlayer source) {
		if (list.isEmpty() || victim == null || !unallied(victim, source))
			return false;
		for (BiPredicate<ServerPlayer, ServerPlayer> r : list)
			if (r.test(victim, source))
				return true;
		return false;
	}

	/** Idempotent per rule instance. */
	public static void addDrainProtection(BiPredicate<ServerPlayer, ServerPlayer> r) {
		add(DRAIN, r);
	}

	public static void addDisruptionProtection(BiPredicate<ServerPlayer, ServerPlayer> r) {
		add(DISRUPT, r);
	}

	/** Blocks HARMFUL effects (and Qi knockback) from an unallied Qi source. */
	public static void addEffectProtection(BiPredicate<ServerPlayer, ServerPlayer> r) {
		add(EFFECTS, r);
	}

	/** Ordinary hostile Qi drain on {@code victim} by {@code source} is blocked. */
	public static boolean drainProtected(ServerPlayer victim, ServerPlayer source) {
		return test(DRAIN, victim, source);
	}

	/** Hostile core disruption (nullify, ERR reset) on {@code victim} by {@code source} is blocked. */
	public static boolean disruptionProtected(ServerPlayer victim, ServerPlayer source) {
		return test(DISRUPT, victim, source);
	}

	/** A harmful Qi effect (null = knockback) from the current source can't reach the target. */
	public static boolean blocksEffect(LivingEntity target, Holder<MobEffect> effect) {
		if (EFFECTS.isEmpty() || !(target instanceof ServerPlayer victim))
			return false;
		if (effect != null && effect.value().getCategory() != MobEffectCategory.HARMFUL)
			return false;
		return test(EFFECTS, victim, currentSource());
	}
}
