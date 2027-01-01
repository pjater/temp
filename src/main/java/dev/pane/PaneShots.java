package dev.pane;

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
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Screenshot thumbnails with rounded corners, made at exactly the number of screen pixels they are
 * shown at (so they stay sharp) and loaded one by one in the background.
 */
final class PaneShots {
	private static final int MAX = 96;
	/** Value: null while loading. Oldest used thumbnails are thrown away. */
	private static final LinkedHashMap<String, Identifier> THUMBS = new LinkedHashMap<>(64, 0.75f, true);
	private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Pane screenshots");
		t.setDaemon(true);
		return t;
	});
	private static int next;
	private record Thumb(Identifier id, int w, int h) {
	}

	private static final Map<String, Thumb> LAST = new HashMap<>();

	private PaneShots() {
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

	static void draw(DrawContext c, File file, float x, float y, float w, float h, float radius) {
		draw(c, file, x, y, w, h, w, h, radius);
	}

	/**
	 * Draws at (w, h) a thumbnail made for (madeW, madeH), so a card can change size smoothly without a new
	 * thumbnail for every frame in between.
	 */
	static void draw(DrawContext c, File file, float x, float y, float w, float h, float madeW, float madeH,
			float radius) {
		int pw = Math.max(8, Math.round(madeW * PaneUi.px));
		int ph = Math.max(8, Math.round(madeH * PaneUi.px));
		int corner = Math.round(radius * PaneUi.px);
		String key = file.getPath() + ":" + file.lastModified() + ":" + pw + "x" + ph;
		if (!THUMBS.containsKey(key)) {
			THUMBS.put(key, null);
			LOADER.execute(() -> load(file, key, pw, ph, corner));
		}
		Identifier id = THUMBS.get(key);
		int tw = pw;
		int th = ph;
		if (id == null) {
			// show the previous size of this picture until the new one is ready
			Thumb old = LAST.get(file.getPath());
			if (old == null || !THUMBS.containsValue(old.id())) {
				PaneUi.rrect(c, x, y, w, h, radius, 0xFF2A3044);
				return;
			}
			id = old.id();
			tw = old.w();
			th = old.h();
		} else {
			LAST.put(file.getPath(), new Thumb(id, pw, ph));
		}
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(Math.round(x * PaneUi.px) / PaneUi.px, Math.round(y * PaneUi.px) / PaneUi.px);
		c.getMatrices().scale(w / tw, h / th);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, tw, th, tw, th, PaneUi.a(0xFFFFFFFF));
		c.getMatrices().popMatrix();
	}

	/** The thumbnail this picture was last shown with, without loading anything. False when there is none. */
	static boolean drawLast(DrawContext c, File file, float x, float y, float w, float h) {
		Thumb old = LAST.get(file.getPath());
		if (old == null || !THUMBS.containsValue(old.id())) {
			return false;
		}
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x, y);
		c.getMatrices().scale(w / old.w(), h / old.h());
		c.drawTexture(RenderPipelines.GUI_TEXTURED, old.id(), 0, 0, 0f, 0f, old.w(), old.h(), old.w(), old.h(),
			PaneUi.a(0xFFFFFFFF));
		c.getMatrices().popMatrix();
		return true;
	}

	private static void load(File file, String key, int w, int h, int corner) {
		try {
			BufferedImage in = ImageIO.read(file);
			if (in == null) {
				return;
			}
			// fill the card without stretching: cut the sides or the top and bottom off
			double scale = Math.max((double) w / in.getWidth(), (double) h / in.getHeight());
			int sw = Math.max(1, (int) Math.round(w / scale));
			int sh = Math.max(1, (int) Math.round(h / scale));
			BufferedImage cut = in.getSubimage((in.getWidth() - sw) / 2, (in.getHeight() - sh) / 2,
				Math.min(sw, in.getWidth()), Math.min(sh, in.getHeight()));
			BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D g = out.createGraphics();
			g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
			g.fill(new java.awt.geom.RoundRectangle2D.Float(0, 0, w, h, 2f * corner, 2f * corner));
			g.setComposite(java.awt.AlphaComposite.SrcIn);
			g.drawImage(cut.getScaledInstance(w, h, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null);
			g.dispose();
			MinecraftClient mc = MinecraftClient.getInstance();
			mc.execute(() -> upload(mc, key, out));
		} catch (Exception e) {
			System.err.println("[Pane] Could not load a screenshot: " + e);
		}
	}

	private static void upload(MinecraftClient mc, String key, BufferedImage out) {
		NativeImage img = new NativeImage(out.getWidth(), out.getHeight(), true);
		for (int y = 0; y < out.getHeight(); y++) {
			for (int x = 0; x < out.getWidth(); x++) {
				img.setColorArgb(x, y, out.getRGB(x, y));
			}
		}
		Identifier id = Identifier.of("pane", "shot/" + next++);
		mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(id::toString, img));
		THUMBS.put(key, id);
		Iterator<Identifier> oldest = THUMBS.values().iterator();
		while (THUMBS.size() > MAX && oldest.hasNext()) {
			Identifier old = oldest.next();
			if (old != null) {
				mc.getTextureManager().destroyTexture(old);
				oldest.remove();
			}
		}
	}
}
