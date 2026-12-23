package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.Iterator;
import java.util.LinkedHashMap;

/**
 * Cache of white anti-aliased shape masks. A rounded corner or circle is rasterised once and then drawn
 * as ONE tinted textured quad per frame, instead of hundreds of small fills.
 */
final class CoolShapes {
	private static final int MAX = 512;
	private static final LinkedHashMap<String, Identifier> CACHE = new LinkedHashMap<>(64, 0.75f, true);
	private static int next = 0;
	/** Non-null while a mask is being rasterised; CoolUi then writes here instead of to the screen. */
	static NativeImage target;

	private CoolShapes() {
	}

	static void plot(int x1, int y1, int x2, int y2, int color) {
		for (int y = Math.max(0, y1); y < Math.min(target.getHeight(), y2); y++) {
			for (int x = Math.max(0, x1); x < Math.min(target.getWidth(), x2); x++) {
				target.setColorArgb(x, y, color);
			}
		}
	}

	static void draw(DrawContext c, String key, int x, int y, int w, int h, int color, Runnable raster) {
		if (w <= 0 || h <= 0 || w > 2048 || h > 2048) {
			return;
		}
		Identifier id = CACHE.get(key);
		if (id == null) {
			MinecraftClient mc = MinecraftClient.getInstance();
			NativeImage img = new NativeImage(w, h, true); // true = start fully transparent
			target = img;
			try {
				raster.run();
			} finally {
				target = null;
			}
			Identifier made = Identifier.of("coolmenu", "shape/" + next++);
			mc.getTextureManager().registerTexture(made, new NativeImageBackedTexture(made::toString, img));
			CACHE.put(key, made);
			id = made;
			if (CACHE.size() > MAX) {
				Iterator<Identifier> oldest = CACHE.values().iterator();
				mc.getTextureManager().destroyTexture(oldest.next());
				oldest.remove();
			}
		}
		c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, w, h, w, h, color);
	}
}
