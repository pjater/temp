package dev.pane;

import java.util.Collection;
import java.util.List;

/** Finds a player name in a chat message. Plain Java, so it can be checked without Minecraft. */
final class PaneAvatarMatch {
	private PaneAvatarMatch() {
	}

	/** Where a name starts: which piece of the message, how far into it, and which name. */
	record Spot(int piece, int offset, String name) {
	}

	/**
	 * The first whole-word name in the pieces, the longest one when two start at the same place. Colour codes
	 * (the section sign and one character) do not count, so a name in many colours is still found.
	 */
	static Spot find(List<String> pieces, Collection<String> names) {
		StringBuilder plain = new StringBuilder();
		java.util.ArrayList<int[]> from = new java.util.ArrayList<>();
		for (int p = 0; p < pieces.size(); p++) {
			String s = pieces.get(p);
			for (int i = 0; i < s.length(); i++) {
				if (s.charAt(i) == '\u00a7') {
					i++;
					continue;
				}
				plain.append(s.charAt(i));
				from.add(new int[] {p, i});
			}
		}
		String text = plain.toString();
		int best = Integer.MAX_VALUE;
		String found = null;
		for (String name : names) {
			if (name.length() < 2) {
				continue;
			}
			for (int at = text.indexOf(name); at >= 0 && at <= best; at = text.indexOf(name, at + 1)) {
				if (whole(text, at, name)) {
					if (at < best || name.length() > found.length()) {
						best = at;
						found = name;
					}
					break;
				}
			}
		}
		return found == null ? null : new Spot(from.get(best)[0], from.get(best)[1], found);
	}

	/** "tom" is not in "tomato" or "atom". */
	private static boolean whole(String text, int at, String name) {
		int end = at + name.length();
		return !(word(name.charAt(0)) && at > 0 && word(text.charAt(at - 1)))
			&& !(word(name.charAt(name.length() - 1)) && end < text.length() && word(text.charAt(end)));
	}

	private static boolean word(char c) {
		return Character.isLetterOrDigit(c) || c == '_';
	}

	/** The colour codes still in force after this text, to repeat when it is cut in two. */
	static String codes(String before) {
		String active = "";
		for (int i = 0; i + 1 < before.length(); i++) {
			if (before.charAt(i) == '\u00a7') {
				char code = Character.toLowerCase(before.charAt(++i));
				// a colour or reset ends the bold, italic and so on that came before it
				boolean colour = code >= '0' && code <= '9' || code >= 'a' && code <= 'f' || code == 'r';
				active = (colour ? "" : active) + "\u00a7" + code;
			}
		}
		return active;
	}
}
