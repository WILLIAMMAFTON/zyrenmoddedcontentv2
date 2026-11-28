package net.zyren.cultivation.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Qi Network Hearth (MCreator block "qintwrkaltar", user recs 2026-11-28):
 * zyrenmoddedcontent_v2-hearth-server.toml. Authorized = the owner (who placed it) and players on
 * the owner's team. Anyone can break it; it then drops itself with its Qi, owner and on/off state.
 */
public final class HearthConfig {
	public static final ModConfigSpec SPEC;

	public static final ModConfigSpec.DoubleValue CAPACITY, REFILL_PER_SECOND;
	public static final ModConfigSpec.IntValue RADIUS, USE_RANGE;
	public static final ModConfigSpec.BooleanValue OVERFLOW_FEEDS_HEARTH, BLAST_PROOF;

	static {
		ModConfigSpec.Builder b = new ModConfigSpec.Builder();
		CAPACITY = b.comment("Most Qi one hearth holds.").defineInRange("capacity", 50000.0, 0, 1.0E9);
		RADIUS = b.comment("Authorized players this close are refilled (while it's on) and feed it their overflow Qi.").defineInRange("radius", 20, 1, 256);
		REFILL_PER_SECOND = b.comment("PLACEHOLDER: usable Qi given to each player in range per second, until their pool is full.")
				.defineInRange("refill_per_second", 20.0, 0, 1.0E9);
		OVERFLOW_FEEDS_HEARTH = b.comment("Usable Qi gained while your pool is full goes into a hearth in range first (rest still becomes cultivated Qi).")
				.define("overflow_feeds_hearth", true);
		USE_RANGE = b.comment("How close you must be to use the GUI buttons.").defineInRange("button_range", 8, 1, 64);
		BLAST_PROOF = b.comment("Explosions can't destroy the hearth (so its Qi can't be lost).").define("blast_proof", true);
		SPEC = b.build();
	}

	private HearthConfig() {
	}
}
