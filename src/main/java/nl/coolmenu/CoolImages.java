package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/** Pictures in memory and on the graphics card, for the screenshot viewer and editor. */
final class CoolImages {
	private static int next;

	private CoolImages() {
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
			this.id = Identifier.of("coolmenu", "picture/" + next++);
			this.texture = new NativeImageBackedTexture(id::toString, new NativeImage(w, h, true));
			MinecraftClient.getInstance().getTextureManager().registerTexture(id, texture);
		}

		void set(int x, int y, int argb) {
			texture.getImage().setColorArgb(x, y, argb);
		}

		void upload() {
			texture.upload();
		}

		/** Draws the whole picture into the rectangle (layout units). */
		void draw(DrawContext c, float x, float y, float dw, float dh) {
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(Math.round(x * CoolUi.px) / CoolUi.px, Math.round(y * CoolUi.px) / CoolUi.px);
			c.getMatrices().scale(dw / w, dh / h);
			c.drawTexture(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, w, h, w, h, CoolUi.a(0xFFFFFFFF));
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

	/** Reads a picture as ARGB. */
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

	/** Smooth resize, good for making a picture smaller. */
	static BufferedImage scale(BufferedImage in, int w, int h) {
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.drawImage(in.getScaledInstance(w, h, Image.SCALE_AREA_AVERAGING), 0, 0, null);
		g.dispose();
		return out;
	}
}
