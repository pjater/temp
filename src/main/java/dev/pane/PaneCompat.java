package dev.pane;

/** Set while CheatUtils measures or draws text: its shader cannot draw TTF glyphs. */
public final class PaneCompat {
	public static boolean vanillaFont = false;

	/** Set while a HUD mod in the Vanilla style draws: its sprites are not themed. */
	public static boolean rawSprites = false;

	private PaneCompat() {
	}
}
