package dev.pane;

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

	private static final Map<Integer, PaneImages.Tex> WORD = new HashMap<>();

	/** Only the P, used as the first letter of the name. */
	static void drawP(DrawContext c, float x, float y, float width) {
		int w = Math.max(8, Math.round(width * PaneUi.px));
		int h = Math.round(w * 657f / 513f);
		PaneImages.Tex tex = WORD.get(w);
		if (tex == null) {
			try (InputStream in = PaneLogo.class.getResourceAsStream("/assets/pane/wordmark_p.png")) {
				tex = PaneImages.texture(PaneImages.scale(ImageIO.read(in), w, h));
				WORD.put(w, tex);
			} catch (Exception e) {
				draw(c, x, y, width);
				return;
			}
		}
		tex.draw(c, x, y, width, width * 657f / 513f);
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
