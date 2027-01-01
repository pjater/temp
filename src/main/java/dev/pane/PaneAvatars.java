package dev.pane;

import com.mojang.authlib.GameProfile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.text.MutableText;
import net.minecraft.text.ObjectTextContent;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.object.PlayerTextObjectContents;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Chat Avatars: the face of the sender in front of their chat message. The face is a piece of text the game
 * draws itself, so it wraps, fades and scrolls with the message.
 */
public final class PaneAvatars {
	/** Message with a face, to the message as it came in; for the log file. */
	private static final Map<Text, Text> BEFORE = new WeakHashMap<>();
	private static boolean player;
	private static boolean server;
	private static UUID sender;

	private PaneAvatars() {
	}

	static boolean otherMod() {
		return FabricLoader.getInstance().isModLoaded("chat_heads");
	}

	/** A message of a player is about to be shown; who it is from, or null. */
	public static void fromPlayer(UUID from) {
		player = true;
		sender = from;
	}

	/** A message of the server is about to be shown. */
	public static void fromServer() {
		server = true;
	}

	public static void done() {
		player = false;
		server = false;
		sender = null;
	}

	/** The message as the chat should show it. Messages of the game and of other mods stay as they are. */
	public static Text decorate(Text message) {
		PaneConfig cfg = PaneConfig.get();
		MinecraftClient mc = MinecraftClient.getInstance();
		ClientPlayNetworkHandler network = mc.getNetworkHandler();
		if (!cfg.enabled || !cfg.chatAvatars || otherMod() || network == null || mc.player == null
				|| !player && !(server && cfg.avatarServer) || hasObject(message)) {
			return message;
		}
		PlayerListEntry entry = sender == null ? null : network.getPlayerListEntry(sender);
		List<Style> styles = new ArrayList<>();
		List<String> pieces = new ArrayList<>();
		message.visit((style, s) -> {
			styles.add(style);
			pieces.add(s);
			return Optional.empty();
		}, Style.EMPTY);
		// with a known sender only their names count, otherwise anyone who is online
		Map<String, PlayerListEntry> names = new LinkedHashMap<>();
		if (entry != null) {
			addNames(names, entry);
		} else {
			network.getPlayerList().forEach(e -> addNames(names, e));
		}
		PaneAvatarMatch.Spot spot = PaneAvatarMatch.find(pieces, names.keySet());
		if (entry == null && spot != null) {
			entry = names.get(spot.name());
		}
		if (entry == null || !cfg.avatarOwn && entry.getProfile().id().equals(mc.player.getUuid())) {
			return message;
		}
		MutableText out = Text.empty();
		if (cfg.avatarAtStart || spot == null) {
			out.append(face(entry)).append(message);
		} else {
			for (int i = 0; i < pieces.size(); i++) {
				String s = pieces.get(i);
				if (i != spot.piece()) {
					out.append(Text.literal(s).setStyle(styles.get(i)));
					continue;
				}
				String before = s.substring(0, spot.offset());
				out.append(Text.literal(before).setStyle(styles.get(i)));
				out.append(face(entry));
				out.append(Text.literal(PaneAvatarMatch.codes(before) + s.substring(spot.offset()))
					.setStyle(styles.get(i)));
			}
		}
		BEFORE.put(out, message);
		return out;
	}

	/** The log file gets the message without the face, which would read as "[name head]" there. */
	public static String logged(Text message) {
		return BEFORE.getOrDefault(message, message).getString();
	}

	private static void addNames(Map<String, PlayerListEntry> names, PlayerListEntry entry) {
		GameProfile profile = entry.getProfile();
		// some tab list plugins add made-up players
		if (profile.name().startsWith("|slot_")) {
			return;
		}
		names.put(profile.name(), entry);
		Text shown = entry.getDisplayName();
		if (shown != null) {
			String plain = shown.getString().replaceAll("\u00a7.", "").trim();
			if (!plain.isEmpty()) {
				names.putIfAbsent(plain, entry);
			}
		}
	}

	/** True when the server already put a face or icon in the message. */
	private static boolean hasObject(Text text) {
		if (text.getContent() instanceof ObjectTextContent) {
			return true;
		}
		for (Text part : text.getSiblings()) {
			if (hasObject(part)) {
				return true;
			}
		}
		return false;
	}

	private static Text face(PlayerListEntry entry) {
		PaneConfig cfg = PaneConfig.get();
		MutableText head = Text.object(new PlayerTextObjectContents(ProfileComponent.ofStatic(entry.getProfile()),
			cfg.avatarHat && entry.shouldShowHat()));
		// white, or the text colour would tint the face
		Style style = Style.EMPTY.withColor(0xFFFFFF);
		head.setStyle(cfg.avatarShadow ? style : style.withShadowColor(0));
		return cfg.avatarSpace ? Text.empty().append(head).append(Text.literal(" ")) : head;
	}
}
