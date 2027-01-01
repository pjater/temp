package dev.pane;

/** Where things go on the locator bar, without anything of the game so it is easy to check. */
final class PaneRadarMath {
	private PaneRadarMath() {
	}

	static double wrap(double degrees) {
		double d = degrees % 360.0;
		return d >= 180.0 ? d - 360.0 : d < -180.0 ? d + 360.0 : d;
	}

	static boolean onBar(double relative) {
		return relative > -61.0 && relative <= 60.0;
	}

	/** Pixels from the middle of the bar, the same way the game places its dots. */
	static int offset(double relative) {
		return (int) Math.floor(relative * 173.0 / 2.0 / 60.0);
	}
}
