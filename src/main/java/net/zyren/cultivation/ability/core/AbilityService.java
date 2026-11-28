package net.zyren.cultivation.ability.core;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import net.zyren.cultivation.config.AbilityConfig;
import net.zyren.cultivation.data.AspectData;
import net.zyren.cultivation.data.AspectType;
import net.zyren.cultivation.data.QiData;
import net.zyren.cultivation.system.ActionResult;
import net.zyren.cultivation.system.QiCoreStorage;

import java.util.List;

/**
 * The single entry point for using an ability. Order of checks:
 *  core formed -> an aspect is active -> it has this ability -> ability finalized ->
 *  aspect not nullified -> off cooldown -> ability's own checks -> enough Qi -> pay -> perform
 *
 * Qi is paid from the one shared pool (qi_core_amount); paying interrupts an aspect switch.
 */
public final class AbilityService {
	private AbilityService() {
	}

	/** The ability whose perform() is running right now (server thread), else null. Lets buffs remember their origin. */
	private static Ability performing;

	/** The player whose ability is being performed right now (Qi source for QiRules), else null. */
	private static ServerPlayer performer;
	/** True while the ability being performed was paid for with Qi (not a free cast). */
	private static boolean performingPaid;
	/** Per player: number of paid casts so far (identifies "one cast" for once-per-cast rules). */
	private static final java.util.Map<java.util.UUID, Integer> CAST_COUNT = new java.util.HashMap<>();

	public static boolean performingPaid() {
		return performing != null && performingPaid;
	}

	/** Changes with every paid cast of this player. */
	public static int castId(Player p) {
		return CAST_COUNT.getOrDefault(p.getUUID(), 0);
	}

	public static void resetCasts() {
		CAST_COUNT.clear();
	}

	/** Public so incoming-damage handlers can tell which ability is hitting them (Electric automatic defense). */
	public static Ability performing() {
		return performing;
	}

	public static ServerPlayer performer() {
		return performer;
	}

	/** The ability in this slot of the player's ACTIVE aspect (sub-aspect form included), or null. */
	public static Ability activeAbility(Player player, AbilitySlot slot) {
		return KitResolver.abilityFor(player, slot);
	}

	public static ActionResult use(ServerPlayer player, AbilitySlot slot) {
		return use(player, slot, false);
	}

	/**
	 * Uses an ability WITHOUT paying Qi (e.g. Air -> Storm "Cat 5 storm" casting an ally's ability for
	 * free). Every other rule still applies: unlocked, not nullified, off cooldown (and the cooldown
	 * starts), the ability's own checks.
	 */
	public static ActionResult useFree(ServerPlayer player, AbilitySlot slot) {
		return use(player, slot, true);
	}

	private static ActionResult use(ServerPlayer player, AbilitySlot slot, boolean free) {
		if (slot == null)
			return ActionResult.fail("Unknown ability.");
		if (!player.isAlive() || player.isSpectator())
			return ActionResult.fail("You can't use abilities right now.");
		if (QiData.of(player).getCoreLevel() < 1 && !net.zyren.cultivation.system.EmergencyCore.inGrace(player))
			return ActionResult.fail("You have no Qi Core.");
		AspectType active = AspectData.of(player).getActive();
		if (active == null)
			return ActionResult.fail("No aspect is active.");
		Ability ability = activeAbility(player, slot);
		if (ability == null)
			return ActionResult.fail(active.displayName() + " has no " + slot.displayName() + ".");
		if (!ability.isUnlocked(player))
			return ActionResult.fail(ability.requiredLevel() < 0 ? ability.name() + " is disabled on this server."
					: "Locked: needs " + active.displayName() + " level " + ability.requiredLevel() + ".");
		List<String> missing = ability.missingValues();
		if (!missing.isEmpty())
			return ActionResult.fail(ability.name() + " is not finalized (" + String.join(", ", missing) + ").");

		AbilityState state = AbilityState.of(player);
		long now = player.serverLevel().getGameTime();
		if (state.isNullified(active, now))
			return ActionResult.fail(active.displayName() + " is nullified.");
		ActionResult recast = ability.onRecast(player);
		if (recast != null) {
			state.markDirty();
			return recast;
		}
		ActionResult refused = CastRules.refuse(player, ability, now);
		if (refused != null)
			return refused;
		boolean ruleFree = CastRules.free(player, ability, now); // e.g. Physical "enhanced reflexes": no cost, no cooldown
		if (ruleFree)
			free = true;
		long cd = ruleFree ? 0 : state.cooldownRemaining(ability, now);
		if (cd > 0)
			return ActionResult.fail(ability.name() + " is on cooldown (" + (cd + 19) / 20 + "s).");

		if (ability.kind() == Ability.Kind.SUSTAINED && state.isSustained(ability))
			return ActionResult.fail(ability.name() + " is already active.");
		if (ability.kind() == Ability.Kind.LETHAL_GUARD && state.lethalGuard() == ability)
			return ActionResult.fail(ability.name() + " is already armed.");

		ActionResult pre = ability.checkUse(player);
		if (!pre.success())
			return pre;

		double base = ability.baseCost(player);
		if (base < 0)
			return ActionResult.fail(ability.name() + " is not finalized (cost).");
		double cost = free ? 0 : QiCosts.effective(player, base);
		if (!free && cost > 0)
			cost -= CastRules.discount(player, ability, cost); // e.g. Pure Enhancements qi tuning / limiters
		if (ability.costCappedAtCurrentQi())
			cost = Math.min(cost, QiData.of(player).getCoreAmount());
		if (!free && !QiCoreStorage.trySpendQi(player, cost)) {
			// Emergency Core Breakdown (Ability 1 / Ability 2 only, toggle ON): restores Qi, then retry.
			// Ability 1/2 slots incl. the Ultimate (user 2026-10-08: ultimates sit in the ability 1/2 positions).
			// Only abilities marked "can break core on use" (default: the Ability 1/2 slots).
			boolean rescued = ability.canBreakCore() && net.zyren.cultivation.system.EmergencyCore.tryEmergency(player, cost);
			if (rescued && !player.isAlive())
				return ActionResult.fail("Your Core was annihilated.");
			if (rescued) {
				cost = QiCosts.effective(player, base); // the core state may have changed
				if (ability.costCappedAtCurrentQi())
					cost = Math.min(cost, QiData.of(player).getCoreAmount());
			}
			if (!rescued || !QiCoreStorage.trySpendQi(player, cost)) {
				net.zyren.cultivation.system.CultivationAdvancements.onOutOfQi(player);
				return ActionResult.fail("Not enough Qi (" + fmt(cost) + " needed).");
			}
		}

		state.recordPaid(cost);
		net.zyren.cultivation.system.AspectMastery.onQiSpent(player, ability.aspect(), cost);
		state.startCooldown(ability, now, ruleFree ? 0 : ability.cooldownTicks());
		switch (ability.kind()) {
			case EMPOWER -> state.arm(ability, now, AbilityConfig.EMPOWER_WINDOW_TICKS.get());
			case SUSTAINED -> state.startSustained(ability, now + ability.sustainTicks());
			case LETHAL_GUARD -> state.setLethalGuard(ability);
			default -> {
			}
		}
		ActionResult result;
		Ability outer = performing; // an ability may cast another player's ability (nested)
		boolean outerPaid = performingPaid;
		ServerPlayer outerPerformer = performer;
		performing = ability;
		performer = player;
		performingPaid = !free && cost > 0;
		if (performingPaid)
			CAST_COUNT.merge(player.getUUID(), 1, Integer::sum);
		try {
			result = ability.perform(player);
		} finally {
			performing = outer;
			performingPaid = outerPaid;
			performer = outerPerformer;
		}
		CastRules.used(player, ability, now);
		net.zyren.cultivation.system.CultivationAdvancements.onAbilityUsed(player, ability.aspect());
		state.markDirty();
		return result;
	}

	public static String fmt(double v) {
		return v == Math.floor(v) ? String.valueOf((long) v) : String.format("%.1f", v);
	}
}
