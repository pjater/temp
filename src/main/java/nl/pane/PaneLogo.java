package nl.pane;

import net.minecraft.client.gui.DrawContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** The Pane logo, scaled to exactly the number of screen pixels it is shown at so it stays smooth. */
final class PaneLogo {
	private static final Map<Integer, PaneImages.Tex> SIZES = new HashMap<>();
	private static BufferedImage source;
	private static boolean broken;

	private PaneLogo() {
	}

	static void draw(DrawContext c, float x, float y, float size) {
		int px = Math.max(8, Math.round(size * PaneUi.px));
		PaneImages.Tex tex = SIZES.get(px);
		if (tex == null && !broken) {
			try {
				if (source == null) {
					try (InputStream in = PaneLogo.class.getResourceAsStream("/assets/pane/icon.png")) {
						source = ImageIO.read(in);
					}
				}
				tex = PaneImages.texture(PaneImages.scale(source, px, px));
				SIZES.put(px, tex);
			} catch (Exception e) {
				broken = true;
				System.err.println("[Pane] Could not load the logo: " + e);
			}
		}
		if (tex != null) {
			tex.draw(c, x, y, size, size);
		} else {
			PaneUi.rrect(c, x, y, size, size, size / 3f, 0xFF7AA2FF);
		}
	}
}
