package dev.pane;

/** The sums of Health Bars, without anything of the game so they are easy to check. */
final class PaneVitalsMath {
	private PaneVitalsMath() {
	}

	/**
	 * Where a point shows on the screen: x, y and the depth in blocks, or null when it is behind the camera.
	 * (dx, dy, dz) is the point seen from the camera, fov is the vertical field of view in degrees.
	 */
	static double[] project(double dx, double dy, double dz, float yaw, float pitch, double fov, int width,
			int height) {
		double y = Math.toRadians(yaw);
		double p = Math.toRadians(pitch);
		double sy = Math.sin(y);
		double cy = Math.cos(y);
		double sp = Math.sin(p);
		double cp = Math.cos(p);
		double depth = -dx * sy * cp - dy * sp + dz * cy * cp;
		if (depth < 0.1) {
			return null;
		}
		double right = -dx * cy - dz * sy;
		double up = -dx * sy * sp + dy * cp + dz * cy * sp;
		double focal = height / 2.0 / Math.tan(Math.toRadians(fov) / 2.0);
		return new double[] {width / 2.0 + right / depth * focal, height / 2.0 - up / depth * focal, depth};
	}

	static float fraction(float health, float max) {
		return max <= 0f ? 0f : Math.max(0f, Math.min(1f, health / max));
	}

	/** Green when full, yellow halfway, red when empty. */
	static int healthColor(float fraction) {
		int red = fraction > 0.5f ? Math.round(510f * (1f - fraction)) : 255;
		int green = fraction > 0.5f ? 210 : Math.round(420f * fraction);
		return 0xFF000000 | red << 16 | green << 8 | 40;
	}
}
