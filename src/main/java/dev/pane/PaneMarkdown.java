package dev.pane;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PaneMarkdown {
	/** A piece of text; url is null when it is not a link. */
	record Span(String text, String url) {
	}

	/**
	 * kind: 0 text, 1 big heading, 2 small heading, 3 bullet, 4 picture (text is its address, link is where a click
	 * goes or null), 5 row of link buttons (spans).
	 */
	record Block(int kind, String text, String link, List<Span> spans) {
	}

	private static final String LABEL = "(?:!\\[[^\\]]*+]\\([^)]*+\\)|[^\\[\\]!]++|!|\\[[^\\[\\]]*+])*+";
	private static final String TARGET = "\\(\\s*<?((?:[^()\\s<>]++|\\([^()\\s]*+\\))*+)>?(?:\\s+[\"'][^\"']*[\"'])?\\s*\\)";
	private static final Pattern IMAGE = Pattern.compile("!\\[([^\\]]*)]" + TARGET);
	/** In order: a picture, a Markdown link, a bare address. */
	private static final Pattern PART = Pattern.compile("!\\[([^\\]]*)]" + TARGET
		+ "|\\[(" + LABEL + ")]" + TARGET
		+ "|(https?://[^\\s<>\\[\\]()\"'`]*[^\\s<>\\[\\]()\"'`.,;:!?*_~|])");
	private static final Pattern ANCHOR = Pattern.compile("(?is)<a\\b[^>]*?\\bhref\\s*=\\s*(?:([\"'])(.*?)\\1|([^\\s>\"']+))[^>]*>(.*?)</a>");
	private static final Pattern IMG = Pattern.compile("(?is)<img\\b[^>]*>");
	private static final Pattern SRC = Pattern.compile("(?is)\\bsrc\\s*=\\s*([\"'])(.*?)\\1");
	private static final Pattern ALT = Pattern.compile("(?is)\\balt\\s*=\\s*([\"'])(.*?)\\1");
	private static final Pattern FRAME = Pattern.compile("(?is)<iframe\\b[^>]*>(?:\\s*</iframe>)?");
	private static final Pattern DEFINITION = Pattern.compile("(?m)^[ \\t]{0,3}\\[([^\\]]+)]:[ \\t]*<?([^\\s>]+)>?.*$");
	private static final Pattern REFERENCE = Pattern.compile("\\[(" + LABEL + ")]\\[([^\\[\\]]*)]");

	/** A link around nothing but pictures, possibly written over several lines. */
	private static final Pattern WRAPPED = Pattern.compile(
		"\\[((?:\\s*+!\\[[^\\]]*+]\\([^)]*+\\))++\\s*+)]\\s*+" + TARGET);

	private PaneMarkdown() {
	}

	static List<Block> parse(String body, boolean curse) {
		String base = curse ? "https://www.curseforge.com" : "https://modrinth.com";
		String s = body.replace("\r", "")
			.replaceAll("(?s)<!--.*?-->", "")
			.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", "");
		s = replace(IMG, s, m -> {
			String src = first(SRC, m.group());
			return src.isEmpty() ? "" : "![" + first(ALT, m.group()).replaceAll("[\\[\\]\\n]", " ") + "](" + safe(src) + ")";
		});
		s = replace(FRAME, s, m -> {
			String src = first(SRC, m.group()).replace("/embed/", "/watch?v=").replaceFirst("(watch\\?v=[^?&]+)\\?.*", "$1");
			return src.isEmpty() ? "" : "\n[Watch video](" + safe(src.startsWith("//") ? "https:" + src : src) + ")\n";
		});
		s = replace(ANCHOR, s, m -> {
			String inner = m.group(4).replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
			String href = m.group(2) != null ? m.group(2) : m.group(3);
			return inner.isEmpty() ? "" : "[" + inner + "](" + (href.isBlank() ? "#" : safe(href)) + ")";
		});
		s = s.replaceAll("<(https?://[^>\\s]+)>", "$1")
			.replaceAll("(?i)<h[12][^>]*>", "\n# ")
			.replaceAll("(?i)<h[3-6][^>]*>", "\n## ")
			.replaceAll("(?i)<li[^>]*>", "\n- ")
			.replaceAll("(?i)<br\\s*/?>|</(p|div|h[1-6]|ul|ol|tr)>", "\n")
			.replaceAll("</?[a-zA-Z][^>]*>", "")
			.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
			.replace("&#39;", "'").replace("&amp;", "&");

		Map<String, String> named = new HashMap<>();
		s = replace(DEFINITION, s, m -> {
			named.put(m.group(1).toLowerCase(Locale.ROOT), m.group(2));
			return "";
		});
		java.util.function.Function<java.util.regex.MatchResult, String> resolve = m -> {
			String name = m.group(2).isEmpty() ? m.group(1) : m.group(2);
			String url = named.get(name.toLowerCase(Locale.ROOT));
			return url == null ? m.group() : "[" + m.group(1) + "](" + safe(url) + ")";
		};
		// a second time for a picture by reference inside a link by reference
		s = replace(REFERENCE, replace(REFERENCE, s, resolve), resolve);
		s = replace(WRAPPED, s, m -> "[" + m.group(1).replaceAll("\\s*\n\\s*", " ").trim() + "]("
			+ m.group(2) + ")");

		List<Block> out = new ArrayList<>();
		for (String raw : s.split("\n")) {
			if (out.size() >= 600) {
				break;
			}
			line(raw.replaceAll("^\\s*>+\\s?", "").trim(), base, out);
		}
		return out;
	}

	private static void line(String line, String base, List<Block> out) {
		int type = 0;
		if (line.startsWith("#")) {
			type = line.startsWith("###") ? 2 : 1;
			line = line.replaceAll("^#+\\s*", "");
		} else if (line.startsWith("- ") || line.startsWith("* ")) {
			type = 3;
			line = line.substring(2).trim();
		}
		List<Span> spans = new ArrayList<>();
		List<Span> buttons = new ArrayList<>();
		Matcher m = PART.matcher(line);
		int done = 0;
		while (m.find()) {
			plain(spans, line.substring(done, m.start()));
			done = m.end();
			if (m.group(2) != null) {
				picture(m.group(1), m.group(2), null, base, out, buttons);
			} else if (m.group(4) != null) {
				String url = address(m.group(4), base);
				String target = url == null ? "" : url;
				Matcher inside = IMAGE.matcher(m.group(3));
				while (inside.find()) {
					picture(inside.group(1), inside.group(2), target, base, out, buttons);
				}
				String label = clean(IMAGE.matcher(m.group(3)).replaceAll("")).trim();
				if (!label.isEmpty()) {
					spans.add(new Span(label, url));
				}
			} else {
				spans.add(new Span(m.group(5), address(m.group(5), base)));
			}
		}
		plain(spans, line.substring(done));
		if (!buttons.isEmpty()) {
			// badges on lines under each other share one row
			Block last = out.isEmpty() ? null : out.get(out.size() - 1);
			if (last != null && last.kind() == 5) {
				last.spans().addAll(buttons);
			} else {
				out.add(new Block(5, "", null, buttons));
			}
		}
		String all = spans.stream().map(Span::text).reduce("", String::concat).trim();
		if (!all.isEmpty() && !all.matches("[-=*_:\\s]+")) {
			out.add(new Block(type, all, null, spans));
		}
	}

	private static void picture(String alt, String source, String link, String base, List<Block> out,
			List<Span> buttons) {
		String url = address(source, base);
		if (url == null) {
			return;
		}
		String low = url.toLowerCase(Locale.ROOT);
		boolean badge = low.contains("shields.io") || low.contains("badge") || low.split("\\?")[0].endsWith(".svg");
		if (!badge) {
			// a link that cannot be opened is kept as "": the picture still counts as linked, so it is never a banner
			out.add(new Block(4, url, link, null));
		} else if (link != null && !link.isEmpty()) {
			buttons.add(new Span(name(alt, link), link));
		}
	}

	private static String name(String alt, String link) {
		String host = URI.create(link).getHost();
		host = host == null ? "" : host.replaceFirst("^www\\.", "");
		String[][] known = {{"discord", "Discord"}, {"github.com", "GitHub"}, {"ko-fi", "Ko-fi"}, {"patreon", "Patreon"},
			{"modrinth", "Modrinth"}, {"curseforge", "CurseForge"}, {"youtu", "YouTube"}, {"paypal", "PayPal"}};
		for (String[] k : known) {
			if (host.contains(k[0])) {
				return k[1];
			}
		}
		String text = clean(alt).trim();
		return !text.isEmpty() && text.length() <= 24 ? text : host.isEmpty() ? "Open link" : host;
	}

	private static void plain(List<Span> spans, String text) {
		String t = clean(text);
		if (!t.isEmpty()) {
			spans.add(new Span(t, null));
		}
	}

	private static String clean(String text) {
		return text.replaceAll("\\*\\*|__|~~|`", "").replace('|', ' ');
	}

	/** A full web address, or null for anything that should not be opened (anchors, files, other schemes). */
	static String address(String raw, String base) {
		String u = raw.trim().replace("&amp;", "&");
		if (u.startsWith("//")) {
			u = "https:" + u;
		} else if (u.startsWith("/")) {
			u = base + u;
		} else if (u.regionMatches(true, 0, "www.", 0, 4)) {
			u = "https://" + u;
		}
		try {
			// CurseForge sends outside links through its own page, with the real address encoded twice
			int wrapped = u.indexOf("/linkout?remoteUrl=");
			if (wrapped >= 0 && u.contains("curseforge.com")) {
				u = URLDecoder.decode(u.substring(wrapped + 19), StandardCharsets.UTF_8);
				if (u.contains("%3a") || u.contains("%3A")) {
					u = URLDecoder.decode(u, StandardCharsets.UTF_8);
				}
			}
			if (!u.regionMatches(true, 0, "https://", 0, 8) && !u.regionMatches(true, 0, "http://", 0, 7)) {
				return null;
			}
			u = safe(u).replace("\"", "%22").replace("|", "%7C").replace("{", "%7B").replace("}", "%7D")
				.replace("^", "%5E").replace("`", "%60").replace("\\", "%5C").replace("<", "%3C").replace(">", "%3E")
				.replace("[", "%5B").replace("]", "%5D").replaceAll("%(?![0-9a-fA-F]{2})", "%25");
			return URI.create(u).toString();
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static String safe(String url) {
		return url.trim().replace(" ", "%20").replace("(", "%28").replace(")", "%29");
	}

	private static String first(Pattern p, String s) {
		Matcher m = p.matcher(s);
		return m.find() ? m.group(2) : "";
	}

	private static String replace(Pattern p, String s, java.util.function.Function<java.util.regex.MatchResult, String> f) {
		return p.matcher(s).replaceAll(m -> Matcher.quoteReplacement(f.apply(m)));
	}
}
