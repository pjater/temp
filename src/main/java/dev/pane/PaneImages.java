package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

final class PaneImages {
	private static int next;

	private PaneImages() {
	}

	/** A picture as a texture. Only use it on the render thread, and close it when done. */
	static final class Tex {
		final int w;
		final int h;
		private final Identifier id;
		private final NativeImageBackedTexture texture;

		Tex(int w, int h) {
			this.w = w;
			this.h = h;
			this.id = Identifier.of("pane", "picture/" + next++);
			this.texture = new NativeImageBackedTexture(id::toString, new NativeImage(w, h, true));
			MinecraftClient.getInstance().getTextureManager().registerTexture(id, texture);
		}

		void set(int x, int y, int argb) {
			texture.getImage().setColorArgb(x, y, argb);
		}

		void upload() {
			texture.upload();
		}

		void draw(DrawContext c, float x, float y, float dw, float dh) {
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(Math.round(x * PaneUi.px) / PaneUi.px, Math.round(y * PaneUi.px) / PaneUi.px);
			c.getMatrices().scale(dw / w, dh / h);
			c.drawTexture(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, w, h, w, h, PaneUi.a(0xFFFFFFFF));
			c.getMatrices().popMatrix();
		}

		/** A slice of the picture from u, uw wide, one picture pixel per screen pixel. */
		void region(DrawContext c, float x, float y, int u, int uw) {
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(Math.round(x * PaneUi.px) / PaneUi.px, Math.round(y * PaneUi.px) / PaneUi.px);
			c.getMatrices().scale(1f / PaneUi.px, 1f / PaneUi.px);
			c.drawTexture(RenderPipelines.GUI_TEXTURED, id, 0, 0, (float) u, 0f, uw, h, w, h, PaneUi.a(0xFFFFFFFF));
			c.getMatrices().popMatrix();
		}

		void close() {
			MinecraftClient.getInstance().getTextureManager().destroyTexture(id);
		}
	}

	static Tex texture(BufferedImage img) {
		Tex t = new Tex(img.getWidth(), img.getHeight());
		int[] row = new int[t.w];
		for (int y = 0; y < t.h; y++) {
			img.getRGB(0, y, t.w, 1, row, 0, t.w);
			for (int x = 0; x < t.w; x++) {
				t.set(x, y, row[x]);
			}
		}
		t.upload();
		return t;
	}

	/** Makes the corners round, with a smooth edge. */
	static void round(BufferedImage img, float radius) {
		int w = img.getWidth();
		int h = img.getHeight();
		int r = (int) Math.ceil(Math.min(radius, Math.min(w, h) / 2f));
		for (int y = 0; y < r; y++) {
			for (int x = 0; x < r; x++) {
				double far = Math.hypot(r - x - 0.5, r - y - 0.5);
				double keep = Math.max(0, Math.min(1, r - far + 0.5));
				if (keep >= 1) {
					continue;
				}
				for (int[] p : new int[][] {{x, y}, {w - 1 - x, y}, {x, h - 1 - y}, {w - 1 - x, h - 1 - y}}) {
					int argb = img.getRGB(p[0], p[1]);
					int alpha = (int) Math.round((argb >>> 24) * keep);
					img.setRGB(p[0], p[1], alpha << 24 | argb & 0xFFFFFF);
				}
			}
		}
	}

	static BufferedImage read(File file) throws IOException {
		BufferedImage in = ImageIO.read(file);
		if (in == null) {
			throw new IOException("Not a picture: " + file.getName());
		}
		return copy(in);
	}

	static BufferedImage copy(BufferedImage in) {
		BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.drawImage(in, 0, 0, null);
		g.dispose();
		return out;
	}

	static BufferedImage scale(BufferedImage in, int w, int h) {
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		// halving first and then one smooth step looks as good as area averaging and is many times faster
		BufferedImage step = in;
		while (step.getWidth() >= 2 * w && step.getHeight() >= 2 * h) {
			BufferedImage half = new BufferedImage(step.getWidth() / 2, step.getHeight() / 2,
				BufferedImage.TYPE_INT_ARGB);
			Graphics2D hg = half.createGraphics();
			hg.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
				java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			hg.drawImage(step, 0, 0, half.getWidth(), half.getHeight(), null);
			hg.dispose();
			step = half;
		}
		g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
			java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(step, 0, 0, w, h, null);
		g.dispose();
		return out;
	}
}
