package net.zyren.cultivation.client;

import net.zyren.cultivation.network.HearthStatusMessage;

/** Client copy of the open Qi Network Hearth's state. No client-only imports (packet code references it). */
public final class ClientHearth {
	private static HearthStatusMessage last;

	private ClientHearth() {
	}

	public static void update(HearthStatusMessage msg) {
		last = msg;
	}

	public static HearthStatusMessage last() {
		return last;
	}

	public static void reset() {
		last = null;
	}
}
