package net.zyren.cultivation.ability.core;

import net.zyren.cultivation.ability.kits.DarkKit;
import net.zyren.cultivation.ability.kits.LightningKit;
import net.zyren.cultivation.ability.kits.FireKit;
import net.zyren.cultivation.ability.kits.LightKit;
import net.zyren.cultivation.ability.kits.PureKit;
import net.zyren.cultivation.ability.kits.WaterKit;
import net.zyren.cultivation.data.AspectType;

import java.util.EnumMap;
import java.util.Map;

/**
 * Registry of aspect kits. Aspects without a kit yet (not implemented) simply have no
 * abilities or passive. Add a kit with one line in {@link #bootstrap()}.
 */
public final class AspectKits {
	private static final Map<AspectType, AspectKit> KITS = new EnumMap<>(AspectType.class);
	private static boolean bootstrapped;

	private AspectKits() {
	}

	public static synchronized void bootstrap() {
		if (bootstrapped)
			return;
		bootstrapped = true;
		// Warrior is now the sub-aspect Physical -> Warrior (2026-10-27); its old kit is no longer registered.
		// Physical DEFAULT kit (2026-11-06) replaces the old Physical kit (file kept: its Reinforce is reused).
		register(net.zyren.cultivation.ability.kits.PhysicalDefaultKit.create());
		register(net.zyren.cultivation.ability.kits.DarkKits.create()); // replaces DarkKit (only its Reinforce is kept)
		// Earth DEFAULT kit (2026-11-05) replaces the old Earth kit (file kept: Reinforce + helpers are reused).
		register(net.zyren.cultivation.ability.kits.EarthDefaultKit.create());
		// Electric DEFAULT kit (2026-10-29) replaces the old Lightning kit (file kept: Reinforce + strike helpers are reused).
		register(net.zyren.cultivation.ability.kits.ElectricKit.create());
		register(FireKit.create());
		register(net.zyren.cultivation.ability.kits.LightKits.create()); // replaces LightKit (its Reinforce is kept, still the fallback)
		register(net.zyren.cultivation.ability.kits.PureKits.create()); // replaces PureKit (only its Reinforce is kept)
		// Protection DEFAULT kit (2026-11-06) replaces the old Protective kit (file kept: its Reinforce is reused).
		register(net.zyren.cultivation.ability.kits.ProtectionKits.create());
		// Space DEFAULT kit (2026-11-14): its first kit; Space is now offered at breakthrough.
		register(net.zyren.cultivation.ability.kits.SpaceKits.create());
		register(WaterKit.create());
		register(net.zyren.cultivation.ability.kits.AirKit.create());
	}

	private static void register(AspectKit kit) {
		KITS.put(kit.aspect(), kit);
	}

	/** @return the kit, or null if the aspect has none (yet) */
	public static AspectKit get(AspectType aspect) {
		if (!bootstrapped)
			bootstrap();
		return aspect == null ? null : KITS.get(aspect);
	}
}
