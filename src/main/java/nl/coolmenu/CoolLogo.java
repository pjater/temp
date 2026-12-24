package nl.coolmenu;

import net.minecraft.client.gui.DrawContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** The Ember logo, scaled to exactly the number of screen pixels it is shown at so it stays smooth. */
final class CoolLogo {
	private static final Map<Integer, CoolImages.Tex> SIZES = new HashMap<>();
	private static BufferedImage source;
	private static boolean broken;

	private CoolLogo() {
	}

	static void draw(DrawContext c, float x, float y, float size) {
		int px = Math.max(8, Math.round(size * CoolUi.px));
		CoolImages.Tex tex = SIZES.get(px);
		if (tex == null && !broken) {
			try {
				if (source == null) {
					try (InputStream in = CoolLogo.class.getResourceAsStream("/assets/coolmenu/icon.png")) {
						source = ImageIO.read(in);
					}
				}
				tex = CoolImages.texture(CoolImages.scale(source, px, px));
				SIZES.put(px, tex);
			} catch (Exception e) {
				broken = true;
				System.err.println("[CoolMenu] Could not load the logo: " + e);
			}
		}
		if (tex != null) {
			tex.draw(c, x, y, size, size);
		} else {
			CoolUi.rrect(c, x, y, size, size, size / 3f, 0xFFEC4232);
		}
	}
}
