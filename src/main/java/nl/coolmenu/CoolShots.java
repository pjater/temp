package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Screenshot thumbnails for the Screenshots tab, loaded one by one in the background. */
final class CoolShots {
	private static final int W = 192;
	private static final int H = 108;
	/** Key: file path and time. Value: null while loading. */
	private static final Map<String, Identifier> THUMBS = new HashMap<>();
	private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "CoolMenu screenshots");
		t.setDaemon(true);
		return t;
	});
	private static int next;

	private CoolShots() {
	}

	static File folder() {
		return new File(MinecraftClient.getInstance().runDirectory, "screenshots");
	}

	/** Newest first. */
	static List<File> list() {
		File[] files = folder().listFiles((dir, name) -> name.toLowerCase().endsWith(".png"));
		if (files == null) {
			return new ArrayList<>();
		}
		Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
		return Arrays.asList(files);
	}

	static void draw(DrawContext c, File file, float x, float y, float w, float h) {
		String key = file.getPath() + ":" + file.lastModified();
		if (!THUMBS.containsKey(key)) {
			THUMBS.put(key, null);
			LOADER.execute(() -> load(file, key));
		}
		Identifier id = THUMBS.get(key);
		if (id == null) {
			CoolUi.rrect(c, x, y, w, h, 4f, 0xFF2A3044);
			return;
		}
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x, y);
		c.getMatrices().scale(w / W, h / H);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, W, H, W, H, CoolUi.a(0xFFFFFFFF));
		c.getMatrices().popMatrix();
	}

	private static void load(File file, String key) {
		try {
			BufferedImage in = ImageIO.read(file);
			if (in == null) {
				return;
			}
			BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D g = out.createGraphics();
			g.drawImage(in.getScaledInstance(W, H, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null);
			g.dispose();
			MinecraftClient mc = MinecraftClient.getInstance();
			mc.execute(() -> {
				NativeImage img = new NativeImage(W, H, true);
				for (int y = 0; y < H; y++) {
					for (int x = 0; x < W; x++) {
						img.setColorArgb(x, y, out.getRGB(x, y));
					}
				}
				Identifier id = Identifier.of("coolmenu", "shot/" + next++);
				mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(id::toString, img));
				THUMBS.put(key, id);
			});
		} catch (Exception e) {
			System.err.println("[CoolMenu] Could not load a screenshot: " + e);
		}
	}
}
