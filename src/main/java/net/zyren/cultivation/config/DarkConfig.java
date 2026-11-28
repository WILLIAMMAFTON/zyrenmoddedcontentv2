package net.zyren.cultivation.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Dark DEFAULT kit + Void / Shadow / Resistance sub-aspects (ASPECT GUIDE attachment, user "rec"
 * 2026-11-28): zyrenmoddedcontent_v2-dark-server.toml. Replaces the old Dark kit; only its Reinforce
 * Body is kept (abilities.toml).
 *
 * Values from the guide are the defaults. PLACEHOLDER = not given by the guide. Damage / absorption
 * in health points (2 = 1 heart). Times in seconds. Darkness = light level at the player (sky + block
 * light) at or below dark_light_level, and not inside a Light -> Sun pocket sun. "Physical" damage =
 * anything that isn't Qi ability damage; absolute bypasses (divine tag, /kill & void, Space ->
 * Abyssal) ignore every Dark reduction. Projectiles = ordinary projectile entities (arrows, tridents,
 * fireballs...); hostile = not shot by you or an ally.
 */
public final class DarkConfig {
	public static final ModConfigSpec SPEC;

	public static final ModConfigSpec.IntValue DARK_LIGHT;

	// DEFAULT
	public static final ModConfigSpec.DoubleValue PASSIVE_QI_PER_MINUTE, PASSIVE_MELEE_BONUS, A1_COST, A1_DAMAGE, A2_COST, A2_DAMAGE, PB1_COST, PB1_DAMAGE, PB2_COST,
			PB2_ABSORPTION, AB1_COST, AB2_COST, AB2_DISCOUNT, AB2_MAX;
	public static final ModConfigSpec.IntValue PASSIVE_SPEED, A1_COOLDOWN, A1_WINDOW, A1_BLIND, A2_COOLDOWN, A2_WINDOW, A2_WEAKNESS, A2_FATIGUE, A2_SECONDS,
			PB1_COOLDOWN, PB1_RADIUS, PB1_BLIND, PB2_COOLDOWN, PB2_SECONDS, PB2_STRENGTH, AB1_COOLDOWN, AB1_RANGE, AB1_CLOUD_RADIUS, AB1_CLOUD_SECONDS, AB1_BLIND,
			AB2_COOLDOWN, AB2_SECONDS, AB2_RADIUS, AB2_WEAKNESS, AB2_SPEED;

	// VOID
	public static final ModConfigSpec.DoubleValue VO_PASSIVE_QI_PER_MINUTE, VO_PROJECTILE_REDUCTION, VO_A1_COST, VO_A1_DAMAGE, VO_A1_ABSORPTION, VO_A2_COST, VO_A2_DAMAGE,
			VO_PB1_COST, VO_PB2_COST, VO_AB1_COST, VO_AB2_COST;
	public static final ModConfigSpec.IntValue VO_A1_COOLDOWN, VO_A1_WINDOW, VO_A2_COOLDOWN, VO_A2_WINDOW, VO_PB1_COOLDOWN, VO_PB1_SECONDS, VO_PB1_RANGE, VO_PB1_RADIUS,
			VO_PB1_MAX, VO_PB2_COOLDOWN, VO_PB2_SECONDS, VO_AB1_COOLDOWN, VO_AB1_SECONDS, VO_AB1_RADIUS, VO_AB1_MAX, VO_AB2_COOLDOWN, VO_AB2_SECONDS, VO_AB2_RADIUS,
			VO_AB2_MAX;

	// SHADOW
	public static final ModConfigSpec.DoubleValue SH_PASSIVE_QI_PER_MINUTE, SH_A1_COST, SH_A1_BEHIND, SH_A1_FRONT, SH_A2_COST, SH_A2_DAMAGE, SH_PB1_COST, SH_PB2_COST,
			SH_AB1_COST, SH_AB2_COST, SH_AB2_DAMAGE;
	public static final ModConfigSpec.IntValue SH_A1_COOLDOWN, SH_A1_WINDOW, SH_A1_BEHIND_ANGLE, SH_A2_COOLDOWN, SH_A2_WINDOW, SH_A2_RANGE, SH_PB1_COOLDOWN, SH_PB1_DECOY,
			SH_PB1_INVISIBLE, SH_PB1_MOB_RADIUS, SH_PB2_COOLDOWN, SH_PB2_RANGE, SH_AB1_COOLDOWN, SH_AB1_SECONDS, SH_AB1_RADIUS, SH_AB2_COOLDOWN, SH_AB2_SECONDS,
			SH_AB2_STEPS, SH_AB2_STEP_GAP, SH_AB2_BLIND;

	// RESISTANCE
	public static final ModConfigSpec.DoubleValue RS_PASSIVE_QI_PER_MINUTE, RS_CORRUPTED_REDUCTION, RS_ENV_REDUCTION, RS_A1_COST, RS_A1_DAMAGE, RS_A2_COST, RS_A2_DAMAGE,
			RS_A2_FRACTION, RS_A2_CAP, RS_PB1_COST, RS_PB1_REDUCTION, RS_PB2_COST, RS_PB2_FRACTION, RS_PB2_HIT_CAP, RS_PB2_TOTAL_CAP, RS_AB1_COST,
			RS_AB1_REDUCTION, RS_AB2_COST, RS_AB2_REDUCTION, RS_AB2_THRESHOLD, RS_AB2_DAMAGE;
	public static final ModConfigSpec.IntValue RS_A1_COOLDOWN, RS_A1_WINDOW, RS_A1_RESISTANCE, RS_A1_SECONDS, RS_A2_COOLDOWN, RS_A2_WINDOW, RS_A2_MEMORY, RS_PB1_COOLDOWN,
			RS_PB1_SECONDS, RS_PB2_COOLDOWN, RS_PB2_SECONDS, RS_AB1_COOLDOWN, RS_AB1_SECONDS, RS_AB2_COOLDOWN, RS_AB2_SECONDS, RS_AB2_RADIUS, RS_AB2_PULSES;

	private static ModConfigSpec.DoubleValue d(ModConfigSpec.Builder b, String n, double v) {
		return b.defineInRange(n, v, 0, 1_000_000);
	}

	private static ModConfigSpec.DoubleValue f(ModConfigSpec.Builder b, String n, double v) {
		return b.defineInRange(n, v, 0, 1);
	}

	private static ModConfigSpec.DoubleValue c(ModConfigSpec.Builder b, String n, double v, String... what) {
		return b.comment(what).defineInRange(n, v, 0, 100000);
	}

	private static ModConfigSpec.IntValue i(ModConfigSpec.Builder b, String n, int v) {
		return b.defineInRange(n, v, 0, 1_000_000);
	}

	static {
		ModConfigSpec.Builder b = new ModConfigSpec.Builder();

		DARK_LIGHT = b.comment("Light level (0-15, sky + block light) at or below which a spot counts as darkness.").defineInRange("dark_light_level", 5, 0, 15);

		b.push("default_kit");
		PASSIVE_QI_PER_MINUTE = b.comment("Passive: Night Vision; in darkness Speed and bonus direct melee damage.").defineInRange("passive_qi_per_minute", 5.0, 0, 100000);
		PASSIVE_SPEED = i(b, "passive_speed_level", 2);
		PASSIVE_MELEE_BONUS = f(b, "passive_melee_bonus", 0.25);
		A1_COST = c(b, "attack1_cost", 20, "Attack 1 'Lights Out': next melee hit within the window adds damage and Blindness.");
		A1_COOLDOWN = i(b, "attack1_cooldown_seconds", 25);
		A1_WINDOW = i(b, "attack1_window_seconds", 10);
		A1_DAMAGE = d(b, "attack1_bonus_damage", 4);
		A1_BLIND = i(b, "attack1_blindness_seconds", 8);
		A2_COST = c(b, "attack2_cost", 45, "Attack 2 'Nightmare': next melee hit adds damage, Weakness and Mining Fatigue.");
		A2_COOLDOWN = i(b, "attack2_cooldown_seconds", 75);
		A2_WINDOW = i(b, "attack2_window_seconds", 10);
		A2_DAMAGE = d(b, "attack2_bonus_damage", 8);
		A2_WEAKNESS = i(b, "attack2_weakness_level", 2);
		A2_FATIGUE = i(b, "attack2_mining_fatigue_level", 2);
		A2_SECONDS = i(b, "attack2_effect_seconds", 15);
		PB1_COST = c(b, "powerblast1_cost", 65, "Powerblast 1 'Dark Pulse': damage + Blindness to unallied targets in the radius.");
		PB1_COOLDOWN = i(b, "powerblast1_cooldown_seconds", 200);
		PB1_RADIUS = i(b, "powerblast1_radius", 12);
		PB1_DAMAGE = d(b, "powerblast1_damage", 7);
		PB1_BLIND = i(b, "powerblast1_blindness_seconds", 10);
		PB2_COST = c(b, "powerblast2_cost", 85, "Powerblast 2 'Shadow Essence': only in darkness: temporary absorption (health points) + Strength.");
		PB2_COOLDOWN = i(b, "powerblast2_cooldown_seconds", 300);
		PB2_SECONDS = i(b, "powerblast2_seconds", 60);
		PB2_ABSORPTION = d(b, "powerblast2_absorption", 40);
		PB2_STRENGTH = i(b, "powerblast2_strength_level", 2);
		AB1_COST = c(b, "ability1_cost", 130, "Ability 1 'Shadow Walk': teleport to the looked-at safe dark spot in range; a cloud left behind blinds unallied players entering it.");
		AB1_COOLDOWN = i(b, "ability1_cooldown_seconds", 420);
		AB1_RANGE = i(b, "ability1_range", 50);
		AB1_CLOUD_RADIUS = i(b, "ability1_cloud_radius", 6);
		AB1_CLOUD_SECONDS = i(b, "ability1_cloud_seconds", 20);
		AB1_BLIND = i(b, "ability1_blindness_seconds", 5);
		AB2_COST = c(b, "ability2_cost", 280, "Ability 2 'THE NIGHT HAS NO END': sets midnight (day-cycle dimensions); field anchored where cast: unallied non-Dark players inside",
				"get Blindness + Weakness; every Dark user inside gets Speed and a non-ultimate cost discount (capped).");
		AB2_COOLDOWN = i(b, "ability2_cooldown_seconds", 950);
		AB2_SECONDS = i(b, "ability2_seconds", 90);
		AB2_RADIUS = i(b, "ability2_radius", 50);
		AB2_WEAKNESS = i(b, "ability2_weakness_level", 2);
		AB2_SPEED = i(b, "ability2_speed_level", 3);
		AB2_DISCOUNT = f(b, "ability2_discount", 0.25);
		AB2_MAX = d(b, "ability2_max_discount_qi", 60);
		b.pop();

		b.push("void");
		VO_PASSIVE_QI_PER_MINUTE = c(b, "passive_qi_per_minute", 5, "Passive: Night Vision; ordinary projectile damage reduced.");
		VO_PROJECTILE_REDUCTION = f(b, "passive_projectile_reduction", 0.25);
		VO_A1_COST = c(b, "attack1_cost", 25, "Attack 1 'Hollow Strike': next melee hit adds damage and removes the target's temporary absorption health (capped).");
		VO_A1_COOLDOWN = i(b, "attack1_cooldown_seconds", 35);
		VO_A1_WINDOW = i(b, "attack1_window_seconds", 10);
		VO_A1_DAMAGE = d(b, "attack1_bonus_damage", 5);
		VO_A1_ABSORPTION = d(b, "attack1_absorption_removed", 10);
		VO_A2_COST = c(b, "attack2_cost", 50, "Attack 2 'Empty Handed': next melee hit adds damage and cancels the target's armed hits (no refund).");
		VO_A2_COOLDOWN = i(b, "attack2_cooldown_seconds", 90);
		VO_A2_WINDOW = i(b, "attack2_window_seconds", 10);
		VO_A2_DAMAGE = d(b, "attack2_bonus_damage", 7);
		VO_PB1_COST = c(b, "powerblast1_cost", 75, "Powerblast 1 'Black Screen': stationary sphere at the looked-at spot in range; stops hostile projectiles entering it (max count).");
		VO_PB1_COOLDOWN = i(b, "powerblast1_cooldown_seconds", 240);
		VO_PB1_SECONDS = i(b, "powerblast1_seconds", 25);
		VO_PB1_RANGE = i(b, "powerblast1_range", 20);
		VO_PB1_RADIUS = i(b, "powerblast1_radius", 4);
		VO_PB1_MAX = i(b, "powerblast1_max_projectiles", 8);
		VO_PB2_COST = c(b, "powerblast2_cost", 100, "Powerblast 2 'Nothing Comes Through': the next unallied Powerblast hit on you in the time is cancelled.");
		VO_PB2_COOLDOWN = i(b, "powerblast2_cooldown_seconds", 350);
		VO_PB2_SECONDS = i(b, "powerblast2_seconds", 30);
		VO_AB1_COST = c(b, "ability1_cost", 160, "Ability 1 'Dead Air': field anchored where cast; stops hostile projectiles crossing into it (max count).");
		VO_AB1_COOLDOWN = i(b, "ability1_cooldown_seconds", 550);
		VO_AB1_SECONDS = i(b, "ability1_seconds", 45);
		VO_AB1_RADIUS = i(b, "ability1_radius", 15);
		VO_AB1_MAX = i(b, "ability1_max_projectiles", 20);
		VO_AB2_COST = c(b, "ability2_cost", 320, "Ability 2 'RETURN TO NOTHING': unallied players in the radius who aren't Reinforced lose their running timed abilities and armed",
				"hits; then hostile projectiles in the area are stopped for the time (max count).");
		VO_AB2_COOLDOWN = i(b, "ability2_cooldown_seconds", 1050);
		VO_AB2_SECONDS = i(b, "ability2_seconds", 30);
		VO_AB2_RADIUS = i(b, "ability2_radius", 25);
		VO_AB2_MAX = i(b, "ability2_max_projectiles", 40);
		b.pop();

		b.push("shadow");
		SH_PASSIVE_QI_PER_MINUTE = c(b, "passive_qi_per_minute", 5, "Passive: Night Vision; sneaking in darkness hides your name tag and keeps you off HUD sensing lists.");
		SH_A1_COST = c(b, "attack1_cost", 20, "Attack 1 'Behind You': next melee hit adds more damage from behind the target.");
		SH_A1_COOLDOWN = i(b, "attack1_cooldown_seconds", 25);
		SH_A1_WINDOW = i(b, "attack1_window_seconds", 10);
		SH_A1_BEHIND = d(b, "attack1_behind_damage", 7);
		SH_A1_FRONT = d(b, "attack1_other_damage", 3);
		SH_A1_BEHIND_ANGLE = b.comment("PLACEHOLDER: 'behind' = within this many degrees of straight behind the target's facing.").defineInRange("attack1_behind_angle", 60, 1, 180);
		SH_A2_COST = c(b, "attack2_cost", 45, "Attack 2 'Wrong Direction': teleport behind the looked-at unallied player in range (safe spot only); next melee hit adds damage.");
		SH_A2_COOLDOWN = i(b, "attack2_cooldown_seconds", 80);
		SH_A2_WINDOW = i(b, "attack2_window_seconds", 5);
		SH_A2_RANGE = i(b, "attack2_range", 15);
		SH_A2_DAMAGE = d(b, "attack2_bonus_damage", 6);
		SH_PB1_COST = c(b, "powerblast1_cost", 65, "Powerblast 1 'Was That Me?': a decoy (armor stand with your name + armor look) where you stand; mobs nearby target it;",
				"you're invisible until it ends or you attack.");
		SH_PB1_COOLDOWN = i(b, "powerblast1_cooldown_seconds", 220);
		SH_PB1_DECOY = i(b, "powerblast1_decoy_seconds", 15);
		SH_PB1_INVISIBLE = i(b, "powerblast1_invisible_seconds", 8);
		SH_PB1_MOB_RADIUS = b.comment("PLACEHOLDER").defineInRange("powerblast1_mob_retarget_radius", 32, 0, 256);
		SH_PB2_COST = c(b, "powerblast2_cost", 85, "Powerblast 2 'Shadow Step': blink to the looked-at safe dark spot in sight; not while stunned.");
		SH_PB2_COOLDOWN = i(b, "powerblast2_cooldown_seconds", 300);
		SH_PB2_RANGE = i(b, "powerblast2_range", 35);
		SH_AB1_COST = c(b, "ability1_cost", 140, "Ability 1 'Nobody Saw That': you and allies in the radius: Invisibility + can't be picked by targeting; ends for each on",
				"their attack or paid ability. A Light reveal exposes them.");
		SH_AB1_COOLDOWN = i(b, "ability1_cooldown_seconds", 480);
		SH_AB1_SECONDS = i(b, "ability1_seconds", 40);
		SH_AB1_RADIUS = i(b, "ability1_radius", 10);
		SH_AB2_COST = c(b, "ability2_cost", 270, "Ability 2 'YOU ARE NOT ALONE': cast in darkness; free Shadow Steps (one per gap); the first melee hit after each adds damage + Blindness.",
				"While a Light reveal is on you, no bonus.");
		SH_AB2_COOLDOWN = i(b, "ability2_cooldown_seconds", 900);
		SH_AB2_SECONDS = i(b, "ability2_seconds", 60);
		SH_AB2_STEPS = i(b, "ability2_free_steps", 3);
		SH_AB2_STEP_GAP = i(b, "ability2_step_gap_seconds", 5);
		SH_AB2_DAMAGE = d(b, "ability2_bonus_damage", 10);
		SH_AB2_BLIND = i(b, "ability2_blindness_seconds", 5);
		b.pop();

		b.push("resistance");
		RS_PASSIVE_QI_PER_MINUTE = c(b, "passive_qi_per_minute", 5, "Passive: Night Vision; immune to ordinary Poison; Corrupted Qi damage and environmental corruption gain in the End /",
				"End & Ancient Cities reduced.");
		RS_CORRUPTED_REDUCTION = f(b, "passive_corrupted_reduction", 0.5);
		RS_ENV_REDUCTION = f(b, "passive_environment_corruption_reduction", 0.5);
		RS_A1_COST = c(b, "attack1_cost", 20, "Attack 1 'Still Standing': next melee hit adds damage; you get Resistance.");
		RS_A1_COOLDOWN = i(b, "attack1_cooldown_seconds", 30);
		RS_A1_WINDOW = i(b, "attack1_window_seconds", 10);
		RS_A1_DAMAGE = d(b, "attack1_bonus_damage", 4);
		RS_A1_RESISTANCE = i(b, "attack1_resistance_level", 2);
		RS_A1_SECONDS = i(b, "attack1_resistance_seconds", 8);
		RS_A2_COST = c(b, "attack2_cost", 45, "Attack 2 'Pain Is Temporary': next melee hit adds damage + a fraction of the physical damage you took in the memory window (capped).");
		RS_A2_COOLDOWN = i(b, "attack2_cooldown_seconds", 80);
		RS_A2_WINDOW = i(b, "attack2_window_seconds", 10);
		RS_A2_DAMAGE = d(b, "attack2_bonus_damage", 5);
		RS_A2_FRACTION = f(b, "attack2_fraction", 0.25);
		RS_A2_CAP = d(b, "attack2_cap", 10);
		RS_A2_MEMORY = i(b, "attack2_memory_seconds", 10);
		RS_PB1_COST = c(b, "powerblast1_cost", 70, "Powerblast 1 'Blackened Skin': physical damage reduced (no Qi effect immunity).");
		RS_PB1_COOLDOWN = i(b, "powerblast1_cooldown_seconds", 240);
		RS_PB1_SECONDS = i(b, "powerblast1_seconds", 30);
		RS_PB1_REDUCTION = f(b, "powerblast1_reduction", 0.5);
		RS_PB2_COST = c(b, "powerblast2_cost", 95, "Powerblast 2 'Spite': part of the ordinary melee damage you actually take goes back to the attacker (capped per hit and in total);",
				"reflected damage is never reflected again.");
		RS_PB2_COOLDOWN = i(b, "powerblast2_cooldown_seconds", 340);
		RS_PB2_SECONDS = i(b, "powerblast2_seconds", 30);
		RS_PB2_FRACTION = f(b, "powerblast2_fraction", 0.25);
		RS_PB2_HIT_CAP = d(b, "powerblast2_cap_per_hit", 6);
		RS_PB2_TOTAL_CAP = d(b, "powerblast2_cap_total", 30);
		RS_AB1_COST = c(b, "ability1_cost", 150, "Ability 1 'Refuse the Rot': no environmental corruption gain, immune to ordinary Poison; physical damage reduced like",
				"Resistance III (60%).");
		RS_AB1_COOLDOWN = i(b, "ability1_cooldown_seconds", 500);
		RS_AB1_SECONDS = i(b, "ability1_seconds", 60);
		RS_AB1_REDUCTION = f(b, "ability1_physical_reduction", 0.6);
		RS_AB2_COST = c(b, "ability2_cost", 300, "Ability 2 'I HAVE HAD WORSE': physical damage reduced; every <threshold> physical damage taken releases a pulse",
				"(damage to unallied targets in the radius), up to N pulses per cast.");
		RS_AB2_COOLDOWN = i(b, "ability2_cooldown_seconds", 950);
		RS_AB2_SECONDS = i(b, "ability2_seconds", 60);
		RS_AB2_REDUCTION = f(b, "ability2_reduction", 0.75);
		RS_AB2_THRESHOLD = d(b, "ability2_damage_threshold", 20);
		RS_AB2_RADIUS = i(b, "ability2_radius", 10);
		RS_AB2_DAMAGE = d(b, "ability2_pulse_damage", 10);
		RS_AB2_PULSES = i(b, "ability2_max_pulses", 3);
		b.pop();

		SPEC = b.build();
	}

	private DarkConfig() {
	}
}
