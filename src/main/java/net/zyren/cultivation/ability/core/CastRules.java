package net.zyren.cultivation.ability.core;

import net.minecraft.server.level.ServerPlayer;

import net.zyren.cultivation.system.ActionResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Extra cast rules kits can plug into {@link AbilityService} (first used by Physical):
 * a rule may refuse a cast (locks), or make it free (no Qi, no cooldown). Also holds
 * "can't be picked as a target" windows used by {@link Targeting#isValid}.
 */
public final class CastRules {
	private CastRules() {
	}

	public interface Rule {
		/** Non-null = this cast is refused with that message. Checked before the cooldown. */
		default ActionResult refuse(ServerPlayer p, Ability a, long now) {
			return null;
		}

		/** True = no Qi cost and no cooldown for this cast (cooldown already running is ignored). */
		default boolean free(ServerPlayer p, Ability a, long now) {
			return false;
		}

		/** After a successful cast. */
		default void used(ServerPlayer p, Ability a, long now) {
		}

		/** Qi taken off a paid cast's cost (0 = none). Only the largest discount of all rules applies (no stacking). */
		default double discount(ServerPlayer p, Ability a, double cost) {
			return 0;
		}
	}

	private static final List<Rule> RULES = new ArrayList<>();

	/** Idempotent per rule instance. */
	public static void register(Rule r) {
		if (!RULES.contains(r))
			RULES.add(r);
	}

	static ActionResult refuse(ServerPlayer p, Ability a, long now) {
		for (Rule r : RULES) {
			ActionResult res = r.refuse(p, a, now);
			if (res != null)
				return res;
		}
		return null;
	}

	static boolean free(ServerPlayer p, Ability a, long now) {
		for (Rule r : RULES)
			if (r.free(p, a, now))
				return true;
		return false;
	}

	static double discount(ServerPlayer p, Ability a, double cost) {
		double best = 0;
		for (Rule r : RULES)
			best = Math.max(best, r.discount(p, a, cost));
		return Math.min(best, cost);
	}

	static void used(ServerPlayer p, Ability a, long now) {
		for (Rule r : RULES)
			r.used(p, a, now);
	}

	// ------------------------------------------------------------------ untargetable windows

	private static final Map<UUID, Long> HIDDEN_UNTIL = new HashMap<>();
	/** Hidden players a Light reveal can expose (Shadow concealment); others (Space dimentional shift) can't be. */
	private static final java.util.Set<UUID> REVEALABLE = new java.util.HashSet<>();

	/** The player can't be picked by player targeting (nearest / looked-at / "valid player") for this long. */
	public static void hideFromTargeting(ServerPlayer p, int ticks) {
		HIDDEN_UNTIL.put(p.getUUID(), p.serverLevel().getGameTime() + ticks);
		REVEALABLE.remove(p.getUUID());
	}

	/** Like {@link #hideFromTargeting} but a Light reveal (Visibility.reveal) exposes the player. */
	public static void hideRevealable(ServerPlayer p, int ticks) {
		Long cur = HIDDEN_UNTIL.get(p.getUUID());
		if (cur != null && !REVEALABLE.contains(p.getUUID()) && cur > p.serverLevel().getGameTime())
			return; // an unrevealable hide (dimentional shift) is already running
		HIDDEN_UNTIL.put(p.getUUID(), p.serverLevel().getGameTime() + ticks);
		REVEALABLE.add(p.getUUID());
	}

	public static boolean hiddenFromTargeting(ServerPlayer p) {
		if (HIDDEN_UNTIL.isEmpty())
			return false;
		Long until = HIDDEN_UNTIL.get(p.getUUID());
		if (until == null)
			return false;
		if (p.serverLevel().getGameTime() >= until) {
			HIDDEN_UNTIL.remove(p.getUUID());
			REVEALABLE.remove(p.getUUID());
			return false;
		}
		return !(REVEALABLE.contains(p.getUUID()) && Visibility.revealed(p));
	}

	/** Hidden by something a Light reveal can't expose (Space dimentional shift, Warrior sidestep...). */
	public static boolean hiddenUnrevealably(ServerPlayer p) {
		return hiddenFromTargeting(p) && !REVEALABLE.contains(p.getUUID());
	}

	/** Ends a revealable hide (Shadow concealment) only; an unrevealable one keeps running. */
	public static void clearRevealable(ServerPlayer p) {
		if (REVEALABLE.remove(p.getUUID()))
			HIDDEN_UNTIL.remove(p.getUUID());
	}

	public static void clear(UUID id) {
		HIDDEN_UNTIL.remove(id);
		REVEALABLE.remove(id);
	}

	public static void resetAll() {
		HIDDEN_UNTIL.clear();
		REVEALABLE.clear();
	}
}
