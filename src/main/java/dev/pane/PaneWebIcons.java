package dev.pane;

import com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi;

import net.minecraft.client.MinecraftClient;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class PaneWebIcons {
	private static final Map<String, PaneImages.Tex> DONE = new HashMap<>();
	private static final Map<String, Boolean> ASKED = new HashMap<>();
	/** Gallery pictures for the browser; the ones not seen for longest are thrown away. */
	private static final Map<String, PaneImages.Tex> BANNERS = new java.util.LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, PaneImages.Tex> eldest) {
			if (size() <= 120) {
				return false;
			}
			eldest.getValue().close();
			ASKED.remove("banner " + eldest.getKey());
			return true;
		}
	};
	private static final ExecutorService POOL = Executors.newFixedThreadPool(4, r -> {
		Thread t = new Thread(r, "pane-icons");
		t.setDaemon(true);
		return t;
	});
	private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(10)).build();

	private PaneWebIcons() {
	}

	/** Null while loading or when there is no usable picture. Render thread only. */
	static PaneImages.Tex get(String url) {
		if (url == null || !url.startsWith("https://")) {
			return null;
		}
		if (ASKED.putIfAbsent(url, true) == null) {
			POOL.execute(() -> load(url));
		}
		return DONE.get(url);
	}

	/** A 16:9 cut from the middle of the picture. Null while loading. Render thread only. */
	static PaneImages.Tex banner(String url) {
		if (url == null || !url.startsWith("https://")) {
			return null;
		}
		PaneImages.Tex found = BANNERS.get(url);
		if (found == null && ASKED.putIfAbsent("banner " + url, true) == null) {
			picture(url, 16f / 9f, tex -> BANNERS.put(url, tex));
		}
		return found;
	}

	private static final Map<String, PaneImages.Tex> BACKDROPS = new HashMap<>();

	/** A very soft gradient in the main colours of the icon; null until the icon has loaded. */
	static PaneImages.Tex backdrop(String url) {
		return url == null ? null : BACKDROPS.get(url);
	}

	/** The three colours that fill most of the icon, blended into one another. */
	private static BufferedImage backdrop(BufferedImage icon) {
		// per colour bucket: weight, red, green, blue
		Map<Integer, double[]> buckets = new HashMap<>();
		for (int y = 0; y < icon.getHeight(); y++) {
			for (int x = 0; x < icon.getWidth(); x++) {
				int p = icon.getRGB(x, y);
				if ((p >>> 24) < 128) {
					continue;
				}
				int r = p >> 16 & 255;
				int g = p >> 8 & 255;
				int b = p & 255;
				// colourful pixels count for more than black, white and grey
				double weight = 1 + 2.5 * (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b))) / 255.0;
				double[] sum = buckets.computeIfAbsent((r >> 5) << 6 | (g >> 5) << 3 | b >> 5, k -> new double[4]);
				sum[0] += weight;
				sum[1] += r * weight;
				sum[2] += g * weight;
				sum[3] += b * weight;
			}
		}
		java.util.List<double[]> all = new java.util.ArrayList<>(buckets.values());
		all.sort((a, b) -> Double.compare(b[0], a[0]));
		java.util.List<double[]> picked = new java.util.ArrayList<>();
		for (double[] sum : all) {
			double[] colour = {sum[1] / sum[0], sum[2] / sum[0], sum[3] / sum[0]};
			if (picked.stream().allMatch(o -> Math.abs(o[0] - colour[0]) + Math.abs(o[1] - colour[1])
					+ Math.abs(o[2] - colour[2]) > 80)) {
				picked.add(colour);
			}
			if (picked.size() == 3) {
				break;
			}
		}
		if (picked.isEmpty()) {
			picked.add(new double[] {60, 64, 76});
		}
		double[][] spots = {{0.15, 0.2}, {0.9, 0.35}, {0.4, 1.05}};
		int w = 96;
		int h = 54;
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				double total = 0;
				double[] mix = new double[3];
				for (int i = 0; i < 3; i++) {
					double[] colour = picked.get(i % picked.size());
					double dx = x / (double) w - spots[i][0];
					double dy = y / (double) h - spots[i][1];
					double near = Math.exp(-(dx * dx + dy * dy) * 4.5);
					total += near;
					for (int k = 0; k < 3; k++) {
						mix[k] += colour[k] * near;
					}
				}
				// a bit darker, so the icon stands out on it
				out.setRGB(x, y, 0xFF000000 | (int) (mix[0] / total * 0.72) << 16
					| (int) (mix[1] / total * 0.72) << 8 | (int) (mix[2] / total * 0.72));
			}
		}
		return out;
	}

	private static void picture(String url, float shape, java.util.function.Consumer<PaneImages.Tex> done) {
		POOL.execute(() -> {
			try {
				HttpRequest request = HttpRequest.newBuilder(URI.create(url.replace(" ", "%20")))
					.header("User-Agent", "pjater/pane (Minecraft mod)").timeout(Duration.ofSeconds(30)).build();
				HttpResponse<byte[]> r = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
				BufferedImage img = r.statusCode() != 200 || r.body().length > 8_000_000 ? null : decode(r.body());
				if (img == null) {
					return;
				}
				int w = Math.min(img.getWidth(), Math.max(1, Math.round(img.getHeight() * shape)));
				int h = Math.min(img.getHeight(), Math.max(1, Math.round(img.getWidth() / shape)));
				BufferedImage cut = PaneImages.scale(
					img.getSubimage((img.getWidth() - w) / 2, (img.getHeight() - h) / 2, w, h), 384, 216);
				// drawn about 145 units wide, so this is the 6 units of the card behind it
				PaneImages.round(cut, 16f);
				MinecraftClient.getInstance().execute(() -> done.accept(PaneImages.texture(cut)));
			} catch (Exception ignored) {
				// the placeholder stays
			}
		});
	}

	/** A bigger picture in its own shape, for project pages. The caller closes the texture. */
	static void picture(String url, boolean rounded, java.util.function.Consumer<PaneImages.Tex> done) {
		if (url == null || !url.startsWith("https://")) {
			return;
		}
		POOL.execute(() -> {
			try {
				HttpRequest request = HttpRequest.newBuilder(URI.create(url.replace(" ", "%20")))
					.header("User-Agent", "pjater/pane (Minecraft mod)").timeout(Duration.ofSeconds(30)).build();
				HttpResponse<byte[]> r = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
				BufferedImage img = r.statusCode() != 200 || r.body().length > 8_000_000 ? null : decode(r.body());
				if (img == null) {
					return;
				}
				int w = Math.min(800, img.getWidth());
				int h = Math.max(1, Math.round(img.getHeight() * (w / (float) img.getWidth())));
				BufferedImage sized = PaneImages.scale(img, w, Math.min(h, 1600));
				if (rounded) {
					PaneImages.round(sized, w / 30f);
				}
				MinecraftClient.getInstance().execute(() -> done.accept(PaneImages.texture(sized)));
			} catch (Exception ignored) {
				// the page simply goes without this picture
			}
		});
	}

	private static void load(String url) {
		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(url.replace(" ", "%20")))
				.header("User-Agent", "pjater/pane (Minecraft mod)").timeout(Duration.ofSeconds(20)).build();
			HttpResponse<byte[]> r = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
			if (r.statusCode() != 200 || r.body().length > 4_000_000) {
				return;
			}
			BufferedImage img = decode(r.body());
			if (img == null) {
				return;
			}
			BufferedImage small = PaneImages.scale(img, 64, 64);
			// as big as a banner, so its corners are just as smooth
			BufferedImage back = PaneImages.scale(backdrop(small), 384, 216);
			PaneImages.round(back, 16f);
			MinecraftClient.getInstance().execute(() -> {
				DONE.put(url, PaneImages.texture(small));
				BACKDROPS.put(url, PaneImages.texture(back));
			});
		} catch (Exception ignored) {
			// a letter tile is shown instead
		}
	}

	private static BufferedImage decode(byte[] data) throws IOException {
		boolean webp = data.length > 12 && data[0] == 'R' && data[1] == 'I' && data[8] == 'W' && data[9] == 'E';
		if (!webp) {
			return ImageIO.read(new ByteArrayInputStream(data));
		}
		// made directly: the game's class loader does not always register ImageIO plugins
		ImageReader reader = new WebPImageReaderSpi().createReaderInstance();
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
			reader.setInput(in);
			return reader.read(0);
		} finally {
			reader.dispose();
		}
	}
}
