package net.zyren.cultivation.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/**
 * Pure DEFAULT kit + Resistance / Enhancements / Devastation sub-aspects (ASPECT GUIDE attachment,
 * user "rec" 2026-11-28): zyrenmoddedcontent_v2-pure-server.toml. Replaces the old Pure kit; only its
 * Reinforce Body (Protect Ye, abilities.toml) is kept.
 *
 * Values from the guide are the defaults. PLACEHOLDER = not given by the guide. Damage is in health
 * points (2 = 1 heart). Times in seconds. "Hostile Qi" = Qi ability damage from an unallied player;
 * "Corrupted Qi" = Qi damage / effects from a player with a CORRUPTED core; "Divine" = damage tagged
 * zyrenmoddedcontent_v2:divine. Absolute bypasses (divine tag, /kill & void, Space -> Abyssal) ignore
 * every Pure reduction.
 */
public final class PureConfig {
	public static final ModConfigSpec SPEC;

	// DEFAULT
	public static final ModConfigSpec.DoubleValue PASSIVE_QI_PER_MINUTE, PASSIVE_DIVINE_REDUCTION, A1_COST, A1_DAMAGE, A1_PUSH, A2_COST, A2_DAMAGE, PB1_COST,
			PB1_DAMAGE, PB1_WIDTH, PB2_COST, AB1_COST, AB1_DAMAGE, AB2_COST, AB2_CORRUPTED_REDUCTION, AB2_ENTRY_DAMAGE;
	public static final ModConfigSpec.IntValue A1_COOLDOWN, A1_WINDOW, A2_COOLDOWN, A2_WINDOW, PB1_COOLDOWN, PB1_LENGTH, PB2_COOLDOWN, AB1_COOLDOWN, AB1_RADIUS,
			AB2_COOLDOWN, AB2_SECONDS, AB2_RADIUS;

	// RESISTANCE
	public static final ModConfigSpec.DoubleValue RS_PASSIVE_QI_PER_MINUTE, RS_PASSIVE_REDUCTION, RS_A1_COST, RS_A1_DAMAGE, RS_A1_FRACTION, RS_A1_CAP, RS_A2_COST,
			RS_A2_DAMAGE, RS_PB1_COST, RS_PB2_COST, RS_PB2_REDUCTION, RS_AB1_COST, RS_AB1_QI_PER_QI, RS_AB1_CAP, RS_AB2_COST, RS_AB2_REDUCTION;
	public static final ModConfigSpec.IntValue RS_A1_COOLDOWN, RS_A1_WINDOW, RS_A1_MEMORY, RS_A2_COOLDOWN, RS_A2_WINDOW, RS_A2_LOCK, RS_PB1_COOLDOWN, RS_PB1_SECONDS,
			RS_PB2_COOLDOWN, RS_PB2_SECONDS, RS_PB2_RADIUS, RS_AB1_COOLDOWN, RS_AB1_SECONDS, RS_AB2_COOLDOWN, RS_AB2_SECONDS;
	public static final ModConfigSpec.ConfigValue<List<? extends String>> THEFT_ABILITIES;

	// ENHANCEMENTS
	public static final ModConfigSpec.DoubleValue EN_PASSIVE_QI_PER_MINUTE, EN_A1_COST, EN_A1_DAMAGE, EN_A2_COST, EN_A2_BONUS, EN_A2_CAP, EN_PB1_COST, EN_PB2_COST,
			EN_PB2_DISCOUNT, EN_PB2_MAX, EN_AB1_COST, EN_AB1_FRACTION, EN_AB2_COST, EN_AB2_BONUS, EN_AB2_DISCOUNT, EN_AB2_MAX;
	public static final ModConfigSpec.IntValue EN_PASSIVE_RADIUS, EN_PASSIVE_HASTE, EN_A1_COOLDOWN, EN_A1_WINDOW, EN_A1_SPEED, EN_A1_SPEED_SECONDS, EN_A2_COOLDOWN,
			EN_A2_WINDOW, EN_PB1_COOLDOWN, EN_PB1_SECONDS, EN_PB1_RANGE, EN_PB1_STRENGTH, EN_PB1_HASTE, EN_PB2_COOLDOWN, EN_PB2_WINDOW, EN_PB2_RANGE,
			EN_AB1_COOLDOWN, EN_AB1_RADIUS, EN_AB1_CAP_SECONDS, EN_AB2_COOLDOWN, EN_AB2_SECONDS, EN_AB2_RADIUS, EN_AB2_STRENGTH, EN_AB2_SPEED;

	// DEVASTATION
	public static final ModConfigSpec.DoubleValue DV_PASSIVE_QI_PER_MINUTE, DV_PASSIVE_BONUS, DV_A1_COST, DV_A1_DAMAGE, DV_A1_LAUNCH, DV_A2_COST, DV_A2_DAMAGE,
			DV_A2_PUSH, DV_A2_TERRAIN_DAMAGE, DV_PB1_COST, DV_PB1_DAMAGE, DV_PB2_COST, DV_PB2_DAMAGE, DV_PB2_WIDTH, DV_AB1_COST, DV_AB1_CENTER, DV_AB1_EDGE,
			DV_AB1_MAX_HARDNESS, DV_AB2_COST, DV_AB2_CENTER, DV_AB2_EDGE;
	public static final ModConfigSpec.IntValue DV_A1_COOLDOWN, DV_A1_WINDOW, DV_A2_COOLDOWN, DV_A2_WINDOW, DV_A2_TERRAIN_TICKS, DV_PB1_COOLDOWN, DV_PB1_LENGTH,
			DV_PB1_ANGLE, DV_PB1_KNOCKBACK, DV_PB2_COOLDOWN, DV_PB2_LENGTH, DV_AB1_COOLDOWN, DV_AB1_RANGE, DV_AB1_DELAY, DV_AB1_RADIUS, DV_AB1_BREAK_RADIUS,
			DV_AB2_COOLDOWN, DV_AB2_DELAY, DV_AB2_RANGE, DV_AB2_RADIUS, DV_AB2_CRATER, DV_AB2_EXTRA_TARGETS;

	private static ModConfigSpec.DoubleValue d(ModConfigSpec.Builder b, String n, double v) {
		return b.defineInRange(n, v, 0, 1_000_000);
	}

	private static ModConfigSpec.DoubleValue f(ModConfigSpec.Builder b, String n, double v) {
		return b.defineInRange(n, v, 0, 1);
	}

	private static ModConfigSpec.IntValue i(ModConfigSpec.Builder b, String n, int v) {
		return b.defineInRange(n, v, 0, 1_000_000);
	}

	static {
		ModConfigSpec.Builder b = new ModConfigSpec.Builder();

		b.comment("DEFAULT passive (also inherited by every Pure sub-aspect passive): immune to damage and hostile effects from Corrupted Qi;",
				"Divine damage reduced (not Divine effects). Ordinary non-Qi attacks are unaffected.").push("passive");
		PASSIVE_QI_PER_MINUTE = d(b, "qi_per_minute", 4);
		PASSIVE_DIVINE_REDUCTION = f(b, "divine_damage_reduction", 0.5);
		b.pop();

		b.push("default_kit");
		A1_COST = b.comment("Attack 1 'Qi Infused Fists': the next UNARMED hit within the window adds damage and knocks the target back.").defineInRange("attack1_cost", 15.0, 0, 100000);
		A1_COOLDOWN = i(b, "attack1_cooldown_seconds", 20);
		A1_WINDOW = i(b, "attack1_window_seconds", 10);
		A1_DAMAGE = d(b, "attack1_bonus_damage", 6);
		A1_PUSH = d(b, "attack1_knockback_blocks", 3);
		A2_COST = b.comment("Attack 2 'Clean Hit': the next melee hit adds damage and ends one random running timed ability of the target (Reinforce Body is not one).")
				.defineInRange("attack2_cost", 35.0, 0, 100000);
		A2_COOLDOWN = i(b, "attack2_cooldown_seconds", 60);
		A2_WINDOW = i(b, "attack2_window_seconds", 10);
		A2_DAMAGE = d(b, "attack2_bonus_damage", 8);
		PB1_COST = b.comment("Powerblast 1 'Unfiltered Qi': piercing beam (passes through blocks), damage once per unallied target.")
				.defineInRange("powerblast1_cost", 60.0, 0, 100000);
		PB1_COOLDOWN = i(b, "powerblast1_cooldown_seconds", 180);
		PB1_LENGTH = i(b, "powerblast1_length", 40);
		PB1_WIDTH = d(b, "powerblast1_width", 2);
		PB1_DAMAGE = d(b, "powerblast1_damage", 10);
		PB2_COST = b.comment("Powerblast 2 'Get That Out of Me': removes your harmful potion effects and ordinary nullification (by others). Core condition unchanged.")
				.defineInRange("powerblast2_cost", 85.0, 0, 100000);
		PB2_COOLDOWN = i(b, "powerblast2_cooldown_seconds", 280);
		AB1_COST = b.comment("Ability 1 'Purification Pulse': unallied Corrupted-core players in the radius take damage; allies lose harmful effects + nullification.")
				.defineInRange("ability1_cost", 140.0, 0, 100000);
		AB1_COOLDOWN = i(b, "ability1_cooldown_seconds", 480);
		AB1_RADIUS = i(b, "ability1_radius", 20);
		AB1_DAMAGE = d(b, "ability1_damage", 6);
		AB2_COST = b.comment("Ability 2 'ABSOLUTE PURITY': field anchored where cast. Allies inside: Corrupted Qi damage reduced, can't be Qi-drained, harmful",
				"effects + nullification cleared once per cast on entry. Unallied Corrupted-core players: damage once per cast on entry.").defineInRange("ability2_cost", 260.0, 0, 100000);
		AB2_COOLDOWN = i(b, "ability2_cooldown_seconds", 900);
		AB2_SECONDS = i(b, "ability2_seconds", 60);
		AB2_RADIUS = i(b, "ability2_radius", 40);
		AB2_CORRUPTED_REDUCTION = f(b, "ability2_corrupted_damage_reduction", 0.75);
		AB2_ENTRY_DAMAGE = d(b, "ability2_entry_damage", 4);
		b.pop();

		b.push("resistance");
		RS_PASSIVE_QI_PER_MINUTE = b.comment("Passive: hostile Qi damage reduced (physical unaffected), plus the DEFAULT passive.").defineInRange("passive_qi_per_minute", 4.0, 0, 100000);
		RS_PASSIVE_REDUCTION = f(b, "passive_hostile_qi_reduction", 0.25);
		RS_A1_COST = b.comment("Attack 1 'Return to Sender': next melee hit adds damage + a fraction of the hostile Qi damage you took in the memory window (capped).")
				.defineInRange("attack1_cost", 20.0, 0, 100000);
		RS_A1_COOLDOWN = i(b, "attack1_cooldown_seconds", 30);
		RS_A1_WINDOW = i(b, "attack1_window_seconds", 10);
		RS_A1_DAMAGE = d(b, "attack1_bonus_damage", 4);
		RS_A1_FRACTION = f(b, "attack1_returned_fraction", 0.5);
		RS_A1_CAP = d(b, "attack1_returned_cap", 8);
		RS_A1_MEMORY = i(b, "attack1_memory_seconds", 5);
		RS_A2_COST = b.comment("Attack 2 'Not Today': next hit adds damage and locks the target's Qi theft abilities (list below).").defineInRange("attack2_cost", 40.0, 0, 100000);
		RS_A2_COOLDOWN = i(b, "attack2_cooldown_seconds", 80);
		RS_A2_WINDOW = i(b, "attack2_window_seconds", 10);
		RS_A2_DAMAGE = d(b, "attack2_bonus_damage", 5);
		RS_A2_LOCK = i(b, "attack2_lock_seconds", 10);
		THEFT_ABILITIES = b.comment("Qi theft abilities (exact ability names, any case) locked by 'Not Today'.")
				.defineListAllowEmpty("qi_theft_abilities", List.of("a slow death", "qi suction", "a abyssal rift in reality"), () -> "qi suction", o -> o instanceof String);
		RS_PB1_COST = b.comment("Powerblast 1 'Stable Core': ordinary hostile Qi drain and core disruption (hostile nullify, ERR reset) can't reach you.",
				"Self-break and core death are not prevented.").defineInRange("powerblast1_cost", 65.0, 0, 100000);
		RS_PB1_COOLDOWN = i(b, "powerblast1_cooldown_seconds", 220);
		RS_PB1_SECONDS = i(b, "powerblast1_seconds", 30);
		RS_PB2_COST = b.comment("Powerblast 2 'No Entry': moving aura; you and allies in it take less hostile Qi damage (physical unaffected).")
				.defineInRange("powerblast2_cost", 90.0, 0, 100000);
		RS_PB2_COOLDOWN = i(b, "powerblast2_cooldown_seconds", 350);
		RS_PB2_SECONDS = i(b, "powerblast2_seconds", 30);
		RS_PB2_RADIUS = i(b, "powerblast2_radius", 8);
		RS_PB2_REDUCTION = f(b, "powerblast2_reduction", 0.5);
		RS_AB1_COST = b.comment("Ability 1 'Qi Reclamation': unallied Qi damage that lands on you gives you Qi = the Qi the attacker paid for that cast x ratio,",
				"capped per cast, once per paid cast. Your own costs are never refunded.").defineInRange("ability1_cost", 100.0, 0, 100000);
		RS_AB1_COOLDOWN = i(b, "ability1_cooldown_seconds", 480);
		RS_AB1_SECONDS = i(b, "ability1_seconds", 60);
		RS_AB1_QI_PER_QI = f(b, "ability1_qi_per_qi_spent", 0.5);
		RS_AB1_CAP = d(b, "ability1_cap_per_cast", 50);
		RS_AB2_COST = b.comment("Ability 2 'Thou Shall Not Fail': hostile Qi damage reduced; immune to ordinary hostile Qi effects, corruption gain, Qi theft and",
				"hostile core disruption. Physical damage and absolute bypasses still work.").defineInRange("ability2_cost", 250.0, 0, 100000);
		RS_AB2_COOLDOWN = i(b, "ability2_cooldown_seconds", 900);
		RS_AB2_SECONDS = i(b, "ability2_seconds", 60);
		RS_AB2_REDUCTION = f(b, "ability2_reduction", 0.9);
		b.pop();

		b.push("enhancements");
		EN_PASSIVE_QI_PER_MINUTE = b.comment("Passive: you and allied players in the radius get Haste, plus the DEFAULT passive.").defineInRange("passive_qi_per_minute", 5.0, 0, 100000);
		EN_PASSIVE_RADIUS = i(b, "passive_radius", 8);
		EN_PASSIVE_HASTE = i(b, "passive_haste_level", 2);
		EN_A1_COST = b.comment("Attack 1 'A Little Extra': next melee hit adds damage and gives you Speed.").defineInRange("attack1_cost", 20.0, 0, 100000);
		EN_A1_COOLDOWN = i(b, "attack1_cooldown_seconds", 30);
		EN_A1_WINDOW = i(b, "attack1_window_seconds", 10);
		EN_A1_DAMAGE = d(b, "attack1_bonus_damage", 5);
		EN_A1_SPEED = i(b, "attack1_speed_level", 2);
		EN_A1_SPEED_SECONDS = i(b, "attack1_speed_seconds", 10);
		EN_A2_COST = b.comment("Attack 2 'Double Take': your next PAID damaging technique (not Ability 2 / ultimates, not free casts) within the window deals",
				"bonus direct damage, capped per target. Doesn't stack with other amplifications (the best one applies).").defineInRange("attack2_cost", 45.0, 0, 100000);
		EN_A2_COOLDOWN = i(b, "attack2_cooldown_seconds", 90);
		EN_A2_WINDOW = i(b, "attack2_window_seconds", 30);
		EN_A2_BONUS = f(b, "attack2_bonus_fraction", 0.5);
		EN_A2_CAP = d(b, "attack2_cap_per_target", 10);
		EN_PB1_COST = b.comment("Powerblast 1 'Borrow My Strength': the looked-at ally gets Strength + Haste.").defineInRange("powerblast1_cost", 65.0, 0, 100000);
		EN_PB1_COOLDOWN = i(b, "powerblast1_cooldown_seconds", 220);
		EN_PB1_SECONDS = i(b, "powerblast1_seconds", 45);
		EN_PB1_RANGE = i(b, "powerblast1_range", 30);
		EN_PB1_STRENGTH = i(b, "powerblast1_strength_level", 3);
		EN_PB1_HASTE = i(b, "powerblast1_haste_level", 3);
		EN_PB2_COST = b.comment("Powerblast 2 'Qi Tuning': the looked-at ally's next paid non-ultimate technique within the window costs less (capped).")
				.defineInRange("powerblast2_cost", 90.0, 0, 100000);
		EN_PB2_COOLDOWN = i(b, "powerblast2_cooldown_seconds", 320);
		EN_PB2_WINDOW = i(b, "powerblast2_window_seconds", 60);
		EN_PB2_RANGE = i(b, "powerblast2_range", 30);
		EN_PB2_DISCOUNT = f(b, "powerblast2_discount", 0.25);
		EN_PB2_MAX = d(b, "powerblast2_max_discount_qi", 60);
		EN_AB1_COST = b.comment("Ability 1 'Everyone Gets a Turn': allies in the radius (not you): the longest remaining non-ultimate cooldown of their current kit is cut",
				"(capped). Not this slot.").defineInRange("ability1_cost", 150.0, 0, 100000);
		EN_AB1_COOLDOWN = i(b, "ability1_cooldown_seconds", 550);
		EN_AB1_RADIUS = i(b, "ability1_radius", 25);
		EN_AB1_FRACTION = f(b, "ability1_cut_fraction", 0.3);
		EN_AB1_CAP_SECONDS = i(b, "ability1_cap_seconds", 120);
		EN_AB2_COST = b.comment("Ability 2 'LIMITERS ARE OPTIONAL': you and allies in the radius AT CAST: bonus direct Qi damage, non-ultimate cost discount (capped),",
				"Strength + Speed. No stacking with other discounts / amplifications (the best one applies).").defineInRange("ability2_cost", 300.0, 0, 100000);
		EN_AB2_COOLDOWN = i(b, "ability2_cooldown_seconds", 1000);
		EN_AB2_SECONDS = i(b, "ability2_seconds", 90);
		EN_AB2_RADIUS = i(b, "ability2_radius", 30);
		EN_AB2_BONUS = f(b, "ability2_damage_bonus", 0.25);
		EN_AB2_DISCOUNT = f(b, "ability2_discount", 0.25);
		EN_AB2_MAX = d(b, "ability2_max_discount_qi", 60);
		EN_AB2_STRENGTH = i(b, "ability2_strength_level", 2);
		EN_AB2_SPEED = i(b, "ability2_speed_level", 2);
		b.pop();

		b.push("devastation");
		DV_PASSIVE_QI_PER_MINUTE = b.comment("Passive: your direct paid Qi damage is increased (not reflected damage), plus the DEFAULT passive.")
				.defineInRange("passive_qi_per_minute", 5.0, 0, 100000);
		DV_PASSIVE_BONUS = f(b, "passive_damage_bonus", 0.15);
		DV_A1_COST = b.comment("Attack 1 'Cracked Knuckles': next melee hit adds damage and launches the target up.").defineInRange("attack1_cost", 30.0, 0, 100000);
		DV_A1_COOLDOWN = i(b, "attack1_cooldown_seconds", 35);
		DV_A1_WINDOW = i(b, "attack1_window_seconds", 10);
		DV_A1_DAMAGE = d(b, "attack1_bonus_damage", 8);
		DV_A1_LAUNCH = d(b, "attack1_launch_blocks", 5);
		DV_A2_COST = b.comment("Attack 2 'Concentrated Violence': next melee hit adds damage and pushes the target; extra damage if it hits solid terrain in time.")
				.defineInRange("attack2_cost", 60.0, 0, 100000);
		DV_A2_COOLDOWN = i(b, "attack2_cooldown_seconds", 100);
		DV_A2_WINDOW = i(b, "attack2_window_seconds", 10);
		DV_A2_DAMAGE = d(b, "attack2_bonus_damage", 14);
		DV_A2_PUSH = b.comment("PLACEHOLDER (the guide gives no push distance)").defineInRange("attack2_push_blocks", 3.0, 0, 64);
		DV_A2_TERRAIN_DAMAGE = d(b, "attack2_terrain_damage", 5);
		DV_A2_TERRAIN_TICKS = b.comment("Ticks (20 = 1 s) after the hit in which hitting terrain counts.").defineInRange("attack2_terrain_window_ticks", 30, 0, 1000);
		DV_PB1_COST = b.comment("Powerblast 1 'Point Blank': cone in front of you, damage + knockback to unallied targets.").defineInRange("powerblast1_cost", 90.0, 0, 100000);
		DV_PB1_COOLDOWN = i(b, "powerblast1_cooldown_seconds", 240);
		DV_PB1_LENGTH = i(b, "powerblast1_length", 12);
		DV_PB1_ANGLE = b.comment("Full cone angle in degrees.").defineInRange("powerblast1_angle_degrees", 60, 1, 180);
		DV_PB1_DAMAGE = d(b, "powerblast1_damage", 14);
		DV_PB1_KNOCKBACK = i(b, "powerblast1_knockback_level", 6);
		DV_PB2_COST = b.comment("Powerblast 2 'Qi Railgun': beam, damage once per unallied target, stops at the first solid block.").defineInRange("powerblast2_cost", 120.0, 0, 100000);
		DV_PB2_COOLDOWN = i(b, "powerblast2_cooldown_seconds", 380);
		DV_PB2_LENGTH = i(b, "powerblast2_length", 70);
		DV_PB2_WIDTH = d(b, "powerblast2_width", 2);
		DV_PB2_DAMAGE = d(b, "powerblast2_damage", 20);
		DV_AB1_COST = b.comment("Ability 1 'Crater Delivery Service': looked-at ground in range; blast after the delay, damage falls off from center to edge;",
				"ordinary blocks in the break radius are destroyed (no drops; blocks with contents / block entities are kept).").defineInRange("ability1_cost", 200.0, 0, 100000);
		DV_AB1_COOLDOWN = i(b, "ability1_cooldown_seconds", 650);
		DV_AB1_RANGE = i(b, "ability1_range", 40);
		DV_AB1_DELAY = i(b, "ability1_delay_seconds", 2);
		DV_AB1_RADIUS = i(b, "ability1_radius", 8);
		DV_AB1_CENTER = d(b, "ability1_center_damage", 24);
		DV_AB1_EDGE = d(b, "ability1_edge_damage", 6);
		DV_AB1_BREAK_RADIUS = i(b, "ability1_break_radius", 4);
		DV_AB1_MAX_HARDNESS = b.comment("PLACEHOLDER: blocks harder than this aren't 'ordinary' (obsidian = 50). Unbreakable blocks are never broken. Also used by ability 2.")
				.defineInRange("ability1_max_block_hardness", 49.0, 0, 1_000_000);
		DV_AB2_COST = b.comment("Ability 2 'THE SKY IS NOT SAFE': after the delay, impacts on the looked-at ground plus up to N nearest visible unallied players",
				"in range (else random spots near the first). Each target takes only the strongest impact. Craters are permanent.").defineInRange("ability2_cost", 450.0, 0, 100000);
		DV_AB2_COOLDOWN = i(b, "ability2_cooldown_seconds", 1300);
		DV_AB2_DELAY = i(b, "ability2_delay_seconds", 4);
		DV_AB2_RANGE = i(b, "ability2_range", 60);
		DV_AB2_RADIUS = i(b, "ability2_radius", 12);
		DV_AB2_CENTER = d(b, "ability2_center_damage", 30);
		DV_AB2_EDGE = d(b, "ability2_edge_damage", 8);
		DV_AB2_CRATER = i(b, "ability2_crater_radius", 6);
		DV_AB2_EXTRA_TARGETS = b.comment("Impacts besides the looked-at one (the guide says three in total).").defineInRange("ability2_extra_impacts", 2, 0, 16);
		b.pop();

		SPEC = b.build();
	}

	private PureConfig() {
	}
}
