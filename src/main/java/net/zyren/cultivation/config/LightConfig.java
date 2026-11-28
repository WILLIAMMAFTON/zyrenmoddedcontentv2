package net.zyren.cultivation.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Light DEFAULT kit + Shielding / Sun / Vitality sub-aspects (ASPECT GUIDE attachment, user "rec"
 * 2026-11-28): zyrenmoddedcontent_v2-light-server.toml. Replaces the old Light kit; only its
 * Reinforce Body is kept (abilities.toml). It also stays the Reinforce fallback for aspects without one.
 *
 * Values from the guide are the defaults. PLACEHOLDER = not given by the guide. Damage / absorption /
 * capacity in health points (2 = 1 heart). Times in seconds. Bright = light level >= bright_light_level,
 * or daytime under open sky, or inside a Pocket Sun. Direct daylight = daytime + open sky + not
 * raining, or inside a Pocket Sun. "Ordinary" Blindness / Poison = not applied by a Qi ability.
 */
public final class LightConfig {
	public static final ModConfigSpec SPEC;

	public static final ModConfigSpec.IntValue BRIGHT_LIGHT;

	// DEFAULT
	public static final ModConfigSpec.DoubleValue PASSIVE_QI_PER_MINUTE, A1_COST, A1_DAMAGE, A2_COST, PB1_COST, PB1_DAMAGE, PB2_COST, AB1_COST, AB2_COST;
	public static final ModConfigSpec.IntValue PASSIVE_SPEED, A1_COOLDOWN, A1_WINDOW, A1_BLIND, A2_COOLDOWN, A2_SECONDS, A2_RANGE, PB1_COOLDOWN, PB1_LENGTH, PB1_GLOW,
			PB2_COOLDOWN, PB2_RADIUS, PB2_REVEAL, PB2_NULLIFY, AB1_COOLDOWN, AB1_RANGE, AB1_ALLY_RADIUS, AB1_SPEED, AB1_SPEED_SECONDS, AB2_COOLDOWN, AB2_SECONDS,
			AB2_RADIUS, AB2_SPEED, AB2_HASTE, AB2_WEAKNESS;

	// SHIELDING
	public static final ModConfigSpec.DoubleValue SD_PASSIVE_QI_PER_MINUTE, SD_PROJECTILE_REDUCTION, SD_A1_COST, SD_A1_DAMAGE, SD_A1_PUSH, SD_A2_COST, SD_A2_DAMAGE,
			SD_PB1_COST, SD_PB1_CAPACITY, SD_PB1_WIDTH, SD_PB1_HEIGHT, SD_PB2_COST, SD_PB2_ABSORPTION, SD_AB1_COST, SD_AB1_CAPACITY, SD_AB2_COST, SD_AB2_CAPACITY,
			SD_AB2_MELEE_REDUCTION;
	public static final ModConfigSpec.IntValue SD_A1_COOLDOWN, SD_A1_WINDOW, SD_A2_COOLDOWN, SD_A2_WINDOW, SD_A2_STUN_TICKS, SD_PB1_COOLDOWN, SD_PB1_SECONDS, SD_PB1_RANGE,
			SD_PB2_COOLDOWN, SD_PB2_SECONDS, SD_PB2_RANGE, SD_AB1_COOLDOWN, SD_AB1_SECONDS, SD_AB1_RADIUS, SD_AB2_COOLDOWN, SD_AB2_SECONDS, SD_AB2_RADIUS;

	// SUN
	public static final ModConfigSpec.DoubleValue SU_PASSIVE_QI_PER_MINUTE, SU_A1_COST, SU_A1_DAMAGE, SU_A1_DAYLIGHT, SU_A2_COST, SU_A2_DAMAGE, SU_PB1_COST, SU_PB1_DAMAGE,
			SU_PB2_COST, SU_PB2_DAMAGE, SU_PB2_DAYLIGHT, SU_AB1_COST, SU_AB1_BONUS, SU_AB2_COST, SU_AB2_CENTER, SU_AB2_EDGE, SU_AB2_TICK_DAMAGE;
	public static final ModConfigSpec.IntValue SU_PASSIVE_STRENGTH, SU_PASSIVE_SPEED, SU_A1_COOLDOWN, SU_A1_WINDOW, SU_A2_COOLDOWN, SU_A2_WINDOW, SU_A2_FIRE, SU_PB1_COOLDOWN,
			SU_PB1_RADIUS, SU_PB1_BLIND, SU_PB1_REVEAL, SU_PB2_COOLDOWN, SU_PB2_RANGE, SU_PB2_DELAY, SU_PB2_RADIUS, SU_AB1_COOLDOWN, SU_AB1_SECONDS, SU_AB1_RADIUS,
			SU_AB2_COOLDOWN, SU_AB2_SECONDS, SU_AB2_RANGE, SU_AB2_DELAY, SU_AB2_RADIUS, SU_AB2_FIRE;

	// VITALITY
	public static final ModConfigSpec.DoubleValue VI_PASSIVE_QI_PER_MINUTE, VI_PASSIVE_ABSORPTION, VI_A1_COST, VI_A1_DAMAGE, VI_A1_ABSORPTION, VI_A2_COST, VI_A2_DAMAGE,
			VI_A2_HEAL_CUT, VI_PB1_COST, VI_PB1_ABSORPTION, VI_PB2_COST, VI_PB2_ABSORPTION, VI_AB1_COST, VI_AB1_ABSORPTION, VI_AB1_HEAL_BOOST, VI_AB2_COST,
			VI_AB2_ABSORPTION, VI_AB2_HEAL_BOOST, VI_AB2_REFILL;
	public static final ModConfigSpec.IntValue VI_PASSIVE_GAP, VI_PASSIVE_SECONDS, VI_A1_COOLDOWN, VI_A1_WINDOW, VI_A1_SECONDS, VI_A2_COOLDOWN, VI_A2_WINDOW, VI_A2_SECONDS,
			VI_PB1_COOLDOWN, VI_PB1_SECONDS, VI_PB1_SPEED, VI_PB2_COOLDOWN, VI_PB2_SECONDS, VI_PB2_RANGE, VI_AB1_COOLDOWN, VI_AB1_SECONDS, VI_AB1_RADIUS,
			VI_AB2_COOLDOWN, VI_AB2_SECONDS, VI_AB2_RADIUS, VI_AB2_REFILL_SECONDS;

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

		BRIGHT_LIGHT = b.comment("Light level (0-15) at or above which a spot counts as bright.").defineInRange("bright_light_level", 10, 0, 15);

		b.push("default_kit");
		PASSIVE_QI_PER_MINUTE = c(b, "passive_qi_per_minute", 5, "Passive: Speed when bright; immune to ordinary Blindness (every Light passive has this immunity).");
		PASSIVE_SPEED = i(b, "passive_speed_level", 2);
		A1_COST = c(b, "attack1_cost", 20, "Attack 1 'Flashbang': next melee hit within the window adds damage and Blindness.");
		A1_COOLDOWN = i(b, "attack1_cooldown_seconds", 25);
		A1_WINDOW = i(b, "attack1_window_seconds", 10);
		A1_DAMAGE = d(b, "attack1_bonus_damage", 4);
		A1_BLIND = i(b, "attack1_blindness_seconds", 5);
		A2_COST = c(b, "attack2_cost", 45, "Attack 2 'I See You': the looked-at unallied player in range is revealed (Glowing, ends Shadow concealment; not Space",
				"dimentional shift) and shown on your HUD with name, aspect and location.");
		A2_COOLDOWN = i(b, "attack2_cooldown_seconds", 80);
		A2_SECONDS = i(b, "attack2_seconds", 30);
		A2_RANGE = i(b, "attack2_range", 40);
		PB1_COST = c(b, "powerblast1_cost", 65, "Powerblast 1 'Ray of Light': beam, the first unallied target takes damage + Glowing. Stops at solid blocks.");
		PB1_COOLDOWN = i(b, "powerblast1_cooldown_seconds", 200);
		PB1_LENGTH = i(b, "powerblast1_length", 45);
		PB1_DAMAGE = d(b, "powerblast1_damage", 9);
		PB1_GLOW = i(b, "powerblast1_glowing_seconds", 15);
		PB2_COST = c(b, "powerblast2_cost", 90, "Powerblast 2 'May the Light Bless Your Soul': concealed unallied players in the radius are revealed; unallied Dark-active",
				"players are nullified (Dark) unless Reinforced.");
		PB2_COOLDOWN = i(b, "powerblast2_cooldown_seconds", 320);
		PB2_RADIUS = i(b, "powerblast2_radius", 20);
		PB2_REVEAL = i(b, "powerblast2_reveal_seconds", 20);
		PB2_NULLIFY = i(b, "powerblast2_nullify_seconds", 15);
		AB1_COST = c(b, "ability1_cost", 130, "Ability 1 'Guiding Light': teleport to the looked-at safe bright spot in range; allies near you at cast get Speed.");
		AB1_COOLDOWN = i(b, "ability1_cooldown_seconds", 420);
		AB1_RANGE = i(b, "ability1_range", 50);
		AB1_ALLY_RADIUS = i(b, "ability1_ally_radius", 5);
		AB1_SPEED = i(b, "ability1_speed_level", 3);
		AB1_SPEED_SECONDS = i(b, "ability1_speed_seconds", 20);
		AB2_COST = c(b, "ability2_cost", 260, "Ability 2 'WAKey WAKey': sets morning (day-cycle dimensions); field anchored where cast: concealed unallied players",
				"are revealed, every Light-active player gets Speed + Haste, unallied Dark users get Weakness unless Reinforced.");
		AB2_COOLDOWN = i(b, "ability2_cooldown_seconds", 900);
		AB2_SECONDS = i(b, "ability2_seconds", 90);
		AB2_RADIUS = i(b, "ability2_radius", 50);
		AB2_SPEED = i(b, "ability2_speed_level", 3);
		AB2_HASTE = i(b, "ability2_haste_level", 3);
		AB2_WEAKNESS = i(b, "ability2_weakness_level", 2);
		b.pop();

		b.push("shielding");
		SD_PASSIVE_QI_PER_MINUTE = c(b, "passive_qi_per_minute", 5, "Passive: while sneaking, ordinary projectile damage reduced.");
		SD_PROJECTILE_REDUCTION = f(b, "passive_sneak_projectile_reduction", 0.2);
		SD_A1_COST = c(b, "attack1_cost", 20, "Attack 1 'Personal Space': next melee hit adds damage and pushes the target away.");
		SD_A1_COOLDOWN = i(b, "attack1_cooldown_seconds", 25);
		SD_A1_WINDOW = i(b, "attack1_window_seconds", 10);
		SD_A1_DAMAGE = d(b, "attack1_bonus_damage", 3);
		SD_A1_PUSH = d(b, "attack1_push_blocks", 6);
		SD_A2_COST = c(b, "attack2_cost", 45, "Attack 2 'Shield Bash': next melee hit adds damage and stuns.");
		SD_A2_COOLDOWN = i(b, "attack2_cooldown_seconds", 80);
		SD_A2_WINDOW = i(b, "attack2_window_seconds", 10);
		SD_A2_DAMAGE = d(b, "attack2_bonus_damage", 6);
		SD_A2_STUN_TICKS = i(b, "attack2_stun_ticks", 20);
		SD_PB1_COST = c(b, "powerblast1_cost", 65, "Powerblast 1 'Hard Light': stationary wall at the looked-at spot in range, facing you; stops hostile projectiles up to a",
				"damage capacity. Players and mobs walk through it.");
		SD_PB1_COOLDOWN = i(b, "powerblast1_cooldown_seconds", 220);
		SD_PB1_SECONDS = i(b, "powerblast1_seconds", 30);
		SD_PB1_RANGE = i(b, "powerblast1_range", 8);
		SD_PB1_WIDTH = d(b, "powerblast1_width", 5);
		SD_PB1_HEIGHT = d(b, "powerblast1_height", 4);
		SD_PB1_CAPACITY = d(b, "powerblast1_capacity", 30);
		SD_PB2_COST = c(b, "powerblast2_cost", 95, "Powerblast 2 'Cover Me': the looked-at ally in range gets temporary absorption health (absorbs everything except absolute bypasses).");
		SD_PB2_COOLDOWN = i(b, "powerblast2_cooldown_seconds", 320);
		SD_PB2_SECONDS = i(b, "powerblast2_seconds", 40);
		SD_PB2_RANGE = i(b, "powerblast2_range", 30);
		SD_PB2_ABSORPTION = d(b, "powerblast2_absorption", 20);
		SD_AB1_COST = c(b, "ability1_cost", 160, "Ability 1 'Safe Haven': dome anchored where cast; stops hostile projectiles crossing in (damage capacity); allies shoot out freely.");
		SD_AB1_COOLDOWN = i(b, "ability1_cooldown_seconds", 550);
		SD_AB1_SECONDS = i(b, "ability1_seconds", 45);
		SD_AB1_RADIUS = i(b, "ability1_radius", 10);
		SD_AB1_CAPACITY = d(b, "ability1_capacity", 60);
		SD_AB2_COST = c(b, "ability2_cost", 320, "Ability 2 'YOU SHALL NOT PASS': dome anchored where cast with one shared capacity: stops hostile projectiles and cuts",
				"ordinary melee damage to you and allies inside; prevented melee damage uses capacity.");
		SD_AB2_COOLDOWN = i(b, "ability2_cooldown_seconds", 1000);
		SD_AB2_SECONDS = i(b, "ability2_seconds", 60);
		SD_AB2_RADIUS = i(b, "ability2_radius", 20);
		SD_AB2_CAPACITY = d(b, "ability2_capacity", 150);
		SD_AB2_MELEE_REDUCTION = f(b, "ability2_melee_reduction", 0.5);
		b.pop();

		b.push("sun");
		SU_PASSIVE_QI_PER_MINUTE = c(b, "passive_qi_per_minute", 5, "Passive: daytime under open sky (or in a Pocket Sun): Strength + Speed.");
		SU_PASSIVE_STRENGTH = i(b, "passive_strength_level", 2);
		SU_PASSIVE_SPEED = i(b, "passive_speed_level", 2);
		SU_A1_COST = c(b, "attack1_cost", 25, "Attack 1 'Solar Knuckle': next melee hit adds damage (more under direct daylight).");
		SU_A1_COOLDOWN = i(b, "attack1_cooldown_seconds", 30);
		SU_A1_WINDOW = i(b, "attack1_window_seconds", 10);
		SU_A1_DAMAGE = d(b, "attack1_bonus_damage", 6);
		SU_A1_DAYLIGHT = d(b, "attack1_daylight_damage", 9);
		SU_A2_COST = c(b, "attack2_cost", 50, "Attack 2 'Sunburn': next melee hit adds damage and sets the target on fire (fire immunity blocks the fire only).");
		SU_A2_COOLDOWN = i(b, "attack2_cooldown_seconds", 80);
		SU_A2_WINDOW = i(b, "attack2_window_seconds", 10);
		SU_A2_DAMAGE = d(b, "attack2_bonus_damage", 8);
		SU_A2_FIRE = i(b, "attack2_fire_seconds", 6);
		SU_PB1_COST = c(b, "powerblast1_cost", 75, "Powerblast 1 'Solar Flare': unallied targets in the radius: damage + Blindness; players are revealed.");
		SU_PB1_COOLDOWN = i(b, "powerblast1_cooldown_seconds", 220);
		SU_PB1_RADIUS = i(b, "powerblast1_radius", 15);
		SU_PB1_DAMAGE = d(b, "powerblast1_damage", 8);
		SU_PB1_BLIND = i(b, "powerblast1_blindness_seconds", 10);
		SU_PB1_REVEAL = i(b, "powerblast1_reveal_seconds", 20);
		SU_PB2_COST = c(b, "powerblast2_cost", 110, "Powerblast 2 'Focused Sunlight': looked-at ground in range; after the delay a pillar hits unallied targets once (more under direct daylight).");
		SU_PB2_COOLDOWN = i(b, "powerblast2_cooldown_seconds", 350);
		SU_PB2_RANGE = i(b, "powerblast2_range", 50);
		SU_PB2_DELAY = i(b, "powerblast2_delay_seconds", 2);
		SU_PB2_RADIUS = i(b, "powerblast2_radius", 5);
		SU_PB2_DAMAGE = d(b, "powerblast2_damage", 16);
		SU_PB2_DAYLIGHT = d(b, "powerblast2_daylight_damage", 22);
		SU_AB1_COST = c(b, "ability1_cost", 170, "Ability 1 'Pocket Sun': artificial daylight field anchored where cast: counts as daylight for Light Sun and Dark",
				"darkness checks only; Light-active users inside deal bonus direct Qi damage. No fire, no weather change.");
		SU_AB1_COOLDOWN = i(b, "ability1_cooldown_seconds", 550);
		SU_AB1_SECONDS = i(b, "ability1_seconds", 60);
		SU_AB1_RADIUS = i(b, "ability1_radius", 25);
		SU_AB1_BONUS = f(b, "ability1_damage_bonus", 0.25);
		SU_AB2_COST = c(b, "ability2_cost", 350, "Ability 2 'THE SUN IS A DEADLY LASER': sets noon (day-cycle dimensions); after the delay the looked-at ground is struck:",
				"damage center -> edge, then damage every second for the rest of the time to unallied targets inside. Sets them on fire.");
		SU_AB2_COOLDOWN = i(b, "ability2_cooldown_seconds", 1100);
		SU_AB2_SECONDS = i(b, "ability2_seconds", 11);
		SU_AB2_RANGE = i(b, "ability2_range", 60);
		SU_AB2_DELAY = i(b, "ability2_delay_seconds", 3);
		SU_AB2_RADIUS = i(b, "ability2_radius", 15);
		SU_AB2_CENTER = d(b, "ability2_center_damage", 32);
		SU_AB2_EDGE = d(b, "ability2_edge_damage", 8);
		SU_AB2_TICK_DAMAGE = d(b, "ability2_damage_per_second", 2);
		SU_AB2_FIRE = b.comment("PLACEHOLDER: ignition seconds (the guide only says fire immunity blocks ignition).").defineInRange("ability2_fire_seconds", 5, 0, 1000);
		b.pop();

		b.push("vitality");
		VI_PASSIVE_QI_PER_MINUTE = c(b, "passive_qi_per_minute", 5, "Passive: absorption health when the passive turns on, at most once per gap (switching doesn't refill it).");
		VI_PASSIVE_ABSORPTION = d(b, "passive_absorption", 8);
		VI_PASSIVE_GAP = i(b, "passive_gap_seconds", 120);
		VI_PASSIVE_SECONDS = b.comment("PLACEHOLDER: how long the passive absorption lasts.").defineInRange("passive_absorption_seconds", 120, 1, 100000);
		VI_A1_COST = c(b, "attack1_cost", 20, "Attack 1 'Life Tap': next melee hit adds damage; you get absorption health.");
		VI_A1_COOLDOWN = i(b, "attack1_cooldown_seconds", 30);
		VI_A1_WINDOW = i(b, "attack1_window_seconds", 10);
		VI_A1_DAMAGE = d(b, "attack1_bonus_damage", 4);
		VI_A1_ABSORPTION = d(b, "attack1_absorption", 4);
		VI_A1_SECONDS = b.comment("PLACEHOLDER: how long Life Tap's absorption lasts.").defineInRange("attack1_absorption_seconds", 30, 1, 100000);
		VI_A2_COST = c(b, "attack2_cost", 45, "Attack 2 'Wither Away': next melee hit adds damage and cuts the target's healing received.");
		VI_A2_COOLDOWN = i(b, "attack2_cooldown_seconds", 80);
		VI_A2_WINDOW = i(b, "attack2_window_seconds", 10);
		VI_A2_DAMAGE = d(b, "attack2_bonus_damage", 5);
		VI_A2_HEAL_CUT = f(b, "attack2_healing_cut", 0.5);
		VI_A2_SECONDS = i(b, "attack2_seconds", 15);
		VI_PB1_COST = c(b, "powerblast1_cost", 65, "Powerblast 1 'Second Wind': absorption health + Speed.");
		VI_PB1_COOLDOWN = i(b, "powerblast1_cooldown_seconds", 220);
		VI_PB1_SECONDS = i(b, "powerblast1_seconds", 45);
		VI_PB1_ABSORPTION = d(b, "powerblast1_absorption", 12);
		VI_PB1_SPEED = i(b, "powerblast1_speed_level", 2);
		VI_PB2_COST = c(b, "powerblast2_cost", 90, "Powerblast 2 'Share the Spark': the looked-at ally in range gets absorption health; their healing cut is removed.");
		VI_PB2_COOLDOWN = i(b, "powerblast2_cooldown_seconds", 320);
		VI_PB2_SECONDS = i(b, "powerblast2_seconds", 60);
		VI_PB2_RANGE = i(b, "powerblast2_range", 30);
		VI_PB2_ABSORPTION = d(b, "powerblast2_absorption", 20);
		VI_AB1_COST = c(b, "ability1_cost", 150, "Ability 1 'Life Overflow': you and allies in the radius: absorption health + more healing received (not Qi gain).");
		VI_AB1_COOLDOWN = i(b, "ability1_cooldown_seconds", 500);
		VI_AB1_SECONDS = i(b, "ability1_seconds", 60);
		VI_AB1_RADIUS = i(b, "ability1_radius", 20);
		VI_AB1_ABSORPTION = d(b, "ability1_absorption", 30);
		VI_AB1_HEAL_BOOST = d(b, "ability1_healing_boost", 0.25);
		VI_AB2_COST = c(b, "ability2_cost", 300, "Ability 2 'LIFE FINDS A WAY': you and allies in the radius: absorption health + more healing received; once per target,",
				"when hostile damage empties their absorption, they get a refill. Never prevents core death.");
		VI_AB2_COOLDOWN = i(b, "ability2_cooldown_seconds", 950);
		VI_AB2_SECONDS = i(b, "ability2_seconds", 90);
		VI_AB2_RADIUS = i(b, "ability2_radius", 30);
		VI_AB2_ABSORPTION = d(b, "ability2_absorption", 50);
		VI_AB2_HEAL_BOOST = d(b, "ability2_healing_boost", 0.5);
		VI_AB2_REFILL = d(b, "ability2_refill_absorption", 10);
		VI_AB2_REFILL_SECONDS = b.comment("PLACEHOLDER: how long the refill lasts.").defineInRange("ability2_refill_seconds", 30, 1, 100000);
		b.pop();

		SPEC = b.build();
	}

	private LightConfig() {
	}
}
