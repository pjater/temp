package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The pictures of Food Info. A resource pack made for AppleSkin brings its own sheet, which is used as it is.
 * Otherwise the saturation outline is cut from the hunger icon of whatever pack is on, so it always fits.
 */
final class PaneFoodIcons {
	private static final Identifier SHEET = Identifier.of("appleskin", "textures/icons.png");
	private static final Identifier FULL = Identifier.ofVanilla("textures/gui/sprites/hud/food_full.png");
	private static final Identifier EMPTY = Identifier.ofVanilla("textures/gui/sprites/hud/food_empty.png");

	private static final Map<String, Identifier> MADE = new HashMap<>();
	private static boolean[] shape;
	private static int size = 9;
	private static boolean sheet;
	private static int print;
	private static long checkedAt;
	private static int next;

	private PaneFoodIcons() {
	}

	/** Looks every two seconds whether the packs changed, and starts over when they did. */
	private static void check() {
		long now = System.currentTimeMillis();
		if (shape != null && now - checkedAt < 2000L) {
			return;
		}
		checkedAt = now;
		byte[] full = bytes(FULL);
		byte[] empty = bytes(EMPTY);
		boolean own = MinecraftClient.getInstance().getResourceManager().getResource(SHEET).isPresent();
		int found = 31 * (31 * Arrays.hashCode(full) + Arrays.hashCode(empty)) + (own ? 1 : 0);
		if (shape != null && found == print) {
			return;
		}
		print = found;
		sheet = own;
		MADE.values().forEach(id -> MinecraftClient.getInstance().getTextureManager().destroyTexture(id));
		MADE.clear();
		read(full, empty);
	}

	private static byte[] bytes(Identifier file) {
		try {
			Optional<Resource> resource = MinecraftClient.getInstance().getResourceManager().getResource(file);
			if (resource.isPresent()) {
				try (InputStream in = resource.get().getInputStream()) {
					return in.readAllBytes();
				}
			}
		} catch (Exception e) {
			System.err.println("[Pane] Could not read " + file + ": " + e);
		}
		return new byte[0];
	}

	/** The silhouette of the hunger icon: every pixel that is filled in the full or the empty sprite. */
	private static void read(byte[] full, byte[] empty) {
		List<NativeImage> images = new ArrayList<>();
		for (byte[] file : new byte[][] {full, empty}) {
			try {
				if (file.length > 0) {
					images.add(NativeImage.read(new java.io.ByteArrayInputStream(file)));
				}
			} catch (Exception e) {
				System.err.println("[Pane] Unreadable hunger icon: " + e);
			}
		}
		size = 9;
		for (NativeImage image : images) {
			size = Math.max(size, Math.min(256, image.getWidth()));
		}
		shape = new boolean[size * size];
		for (NativeImage image : images) {
			// an animated sprite has its frames under each other: the first one will do
			int width = image.getWidth();
			int height = Math.min(image.getHeight(), width);
			for (int y = 0; y < size; y++) {
				for (int x = 0; x < size; x++) {
					shape[y * size + x] |= (image.getColorArgb(x * width / size, y * height / size) >>> 24) > 25;
				}
			}
			image.close();
		}
	}

	private static Identifier register(NativeImage image) {
		Identifier id = Identifier.of("pane", "food/" + next++);
		MinecraftClient.getInstance().getTextureManager()
			.registerTexture(id, new NativeImageBackedTexture(id::toString, image));
		return id;
	}

	private static boolean useSheet() {
		check();
		return sheet && PaneConfig.get().foodPackIcons;
	}

	/** Size of one saturation icon in a tooltip. */
	static int tooltipSize() {
		return useSheet() ? 7 : 9;
	}

	/** The yellow outline over a hunger icon; quarter is 1 to 4. */
	static void outline(DrawContext c, int x, int y, int quarter, int color) {
		if (useSheet()) {
			c.drawTexture(RenderPipelines.GUI_TEXTURED, SHEET, x, y, (quarter - 1) * 9f, 0f, 9, 9, 256, 256, color);
			return;
		}
		int ink = PaneHud.COLORS[Math.floorMod(PaneConfig.get().foodColor, PaneHud.COLORS.length)];
		if (ink == 0) {
			ink = PaneUi.accent();
		}
		int tone = 0xFF000000 | ink;
		Identifier id = MADE.computeIfAbsent(quarter + "/" + tone, key -> {
			boolean[] rim = PaneFoodMath.rim(shape, size, quarter);
			NativeImage image = new NativeImage(size, size, true);
			for (int py = 0; py < size; py++) {
				for (int px = 0; px < size; px++) {
					// a little darker towards the bottom, so it does not look flat
					int shade = py < size / 2 ? tone : PaneRender.lerp(tone, 0xFF000000, 0.22f);
					image.setColorArgb(px, py, rim[py * size + px] ? shade : 0);
				}
			}
			return register(image);
		});
		c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, 9, 9, 9, 9, color);
	}

	/** The 7x7 icon of a tooltip, only there in a sheet made for AppleSkin. */
	static boolean sheetTooltip(DrawContext c, int x, int y, int column, int color) {
		if (!useSheet()) {
			return false;
		}
		c.drawTexture(RenderPipelines.GUI_TEXTURED, SHEET, x, y, column * 7f, 27f, 7, 7, 256, 256, color);
		return true;
	}

	/** The dotted strip behind the hunger bar, width pixels from the right end. */
	static void exhaustion(DrawContext c, int right, int top, int width, int color) {
		if (useSheet()) {
			c.drawTexture(RenderPipelines.GUI_TEXTURED, SHEET, right - width, top, 81f - width, 18f, width, 9, 256,
				256, color);
			return;
		}
		Identifier id = MADE.computeIfAbsent("exhaustion", key -> {
			NativeImage image = new NativeImage(81, 9, true);
			for (int y = 0; y < 9; y++) {
				for (int x = 0; x < 81; x++) {
					image.setColorArgb(x, y, (x + y) % 2 == 0 ? 0xFF2A2A2A : 0);
				}
			}
			return register(image);
		});
		c.drawTexture(RenderPipelines.GUI_TEXTURED, id, right - width, top, 81f - width, 0f, width, 9, 81, 9, color);
	}
}
