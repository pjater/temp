package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;

/**
 * A cover for every song. A picture with the song's name next to it wins; otherwise one of the game's paintings is
 * put in music/covers/auto, and when there is no painting to be had a pixel pattern made from the name.
 */
final class PaneCovers {
	private static final int SIZE = 512;
	/** The game's paintings by name, so the covers do not depend on the game being able to list its own files. */
	private static final String[] PAINTINGS = {"alban", "aztec", "aztec2", "backyard", "baroque", "bomb", "bouquet",
		"burning_skull", "bust", "cavebird", "changing", "cotan", "courbet", "creebet", "donkey_kong", "earth",
		"endboss", "fern", "fighters", "finding", "fire", "graham", "humble", "kebab", "lowmist", "match",
		"meditative", "orb", "owlemons", "passage", "pigscene", "plant", "pointer", "pond", "pool", "prairie_ride",
		"sea", "skeleton", "skull_and_roses", "stage", "sunflowers", "sunset", "tides", "unpacked", "void",
		"wanderer", "wasteland", "water", "wind", "wither"};

	private PaneCovers() {
	}

	/**
	 * @param name   the song's file name without its ending
	 * @param number the song's place in the list, so neighbours get different paintings
	 */
	static String find(Path music, String name, int number) {
		for (String type : new String[] {".png", ".jpg", ".jpeg"}) {
			Path own = music.resolve(name + type);
			if (Files.exists(own)) {
				return own.toString();
			}
		}
		Path out = music.resolve("covers").resolve("auto").resolve(name + ".png");
		if (Files.exists(out)) {
			return out.toString();
		}
		BufferedImage cover = painting(number);
		// a pattern is not saved: the painting gets another chance next time
		if (cover == null) {
			out = out.resolveSibling(name + ".pattern.png");
			cover = pattern(name);
		}
		try {
			Files.createDirectories(out.getParent());
			ImageIO.write(cover, "png", out.toFile());
			return out.toString();
		} catch (IOException e) {
			System.err.println("[Pane] Could not save a cover: " + e);
			return "";
		}
	}

	private static BufferedImage painting(int number) {
		ResourceManager resources = MinecraftClient.getInstance().getResourceManager();
		TreeSet<String> paths = new TreeSet<>();
		for (String painting : PAINTINGS) {
			paths.add("textures/painting/" + painting + ".png");
		}
		// paintings added by resource packs or newer versions
		for (Identifier id : resources.findResources("textures/painting",
				id -> id.getNamespace().equals("minecraft") && id.getPath().endsWith(".png")).keySet()) {
			paths.add(id.getPath());
		}
		paths.remove("textures/painting/back.png");
		List<Identifier> ids = new ArrayList<>();
		for (String path : paths) {
			Identifier id = Identifier.of("minecraft", path);
			if (resources.getResource(id).isPresent()) {
				ids.add(id);
			}
		}
		if (ids.isEmpty()) {
			return null;
		}
		// mixed up, but the same way every time
		Collections.shuffle(ids, new Random(7L));
		Identifier pick = ids.get(number % ids.size());
		try (InputStream in = resources.getResource(pick).orElseThrow().getInputStream()) {
			BufferedImage source = ImageIO.read(in);
			int side = Math.min(source.getWidth(), source.getHeight());
			int x = (source.getWidth() - side) / 2;
			int y = (source.getHeight() - side) / 2;
			// more songs than paintings: every next round shows another corner, closer up
			int round = number / ids.size();
			if (round > 0) {
				int small = Math.max(1, side * 5 / 8);
				x = (round - 1) % 2 * (source.getWidth() - small);
				y = (round - 1) / 2 % 2 * (source.getHeight() - small);
				side = small;
			}
			return enlarge(source.getSubimage(x, y, side, side));
		} catch (Exception e) {
			System.err.println("[Pane] Could not make a cover from " + pick + ": " + e);
			return null;
		}
	}

	/** A mirrored 8 by 8 pattern in a colour of its own. */
	private static BufferedImage pattern(String name) {
		Random random = new Random(name.hashCode());
		float hue = random.nextFloat();
		BufferedImage small = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 8; y++) {
			for (int x = 0; x < 4; x++) {
				boolean on = random.nextBoolean();
				int color = java.awt.Color.HSBtoRGB(hue, on ? 0.55f : 0.65f,
					(on ? 0.85f : 0.3f) + random.nextFloat() * 0.1f);
				small.setRGB(x, y, color);
				small.setRGB(7 - x, y, color);
			}
		}
		return enlarge(small);
	}

	/** Pixel art stays sharp. */
	private static BufferedImage enlarge(BufferedImage source) {
		BufferedImage large = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = large.createGraphics();
		g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
			java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		g.drawImage(source, 0, 0, SIZE, SIZE, null);
		g.dispose();
		return large;
	}
}
