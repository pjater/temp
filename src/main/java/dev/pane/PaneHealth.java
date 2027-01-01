package dev.pane;

import java.util.Set;
import java.util.TreeSet;

/** Features whose hook into Minecraft did not take. Plain Java: it is filled while Minecraft is still loading. */
public final class PaneHealth {
	private static final Set<String> BROKEN = new TreeSet<>();

	private PaneHealth() {
	}

	public static synchronized void broken(String feature) {
		BROKEN.add(feature);
	}

	static synchronized String summary() {
		return String.join(", ", BROKEN);
	}
}
