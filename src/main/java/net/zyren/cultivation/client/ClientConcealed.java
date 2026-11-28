package net.zyren.cultivation.client;

import java.util.List;
import java.util.Set;

/** Client copy of the concealed players (entity ids). No client-only imports, so packet code can reference it. */
public final class ClientConcealed {
	private static Set<Integer> ids = Set.of();

	private ClientConcealed() {
	}

	public static void update(List<Integer> newIds) {
		ids = Set.copyOf(newIds);
	}

	public static boolean isConcealed(int entityId) {
		return !ids.isEmpty() && ids.contains(entityId);
	}

	public static void reset() {
		ids = Set.of();
	}
}
