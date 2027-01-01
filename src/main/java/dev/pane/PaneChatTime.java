package dev.pane;

import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Chat Timestamps: the time before each message, and repeated messages on one line. */
public final class PaneChatTime {
	private PaneChatTime() {
	}

	private static final String[] FORMATS = {"HH:mm", "HH:mm:ss", "h:mm a"};
	private static String lastText = "";
	private static int repeats = 1;
	/** The line our last message became, so only that one is ever replaced. */
	private static ChatHudLine lastLine;

	private static boolean on() {
		PaneConfig cfg = PaneConfig.get();
		return cfg.enabled && cfg.chatTime;
	}

	/** The message as it goes into the chat. remove is set when the line before it has to go. */
	public static Text decorate(Text message, List<ChatHudLine> lines, Runnable refresh) {
		if (!on()) {
			lastLine = null;
			return message;
		}
		PaneConfig cfg = PaneConfig.get();
		String text = message.getString();
		if (cfg.chatStack && !text.isBlank() && text.equals(lastText) && !lines.isEmpty() && lines.get(0) == lastLine) {
			repeats++;
			lines.remove(0);
			refresh.run();
		} else {
			repeats = 1;
		}
		lastText = text;
		MutableText out = Text.empty();
		int format = Math.floorMod(cfg.chatFormat, FORMATS.length);
		String time = LocalTime.now().format(DateTimeFormatter.ofPattern(FORMATS[format], Locale.ROOT));
		int color = Math.floorMod(cfg.chatColor, PaneHud.COLORS.length);
		int rgb = (color == 1 ? PaneUi.accent() : PaneHud.COLORS[color]) & 0xFFFFFF;
		out.append(Text.literal(cfg.chatBrackets ? "[" + time + "] " : time + " ")
			.styled(s -> s.withColor(rgb)));
		out.append(message);
		if (repeats > 1) {
			out.append(Text.literal(" (x" + repeats + ")").formatted(Formatting.GRAY));
		}
		return out;
	}

	/** Called once the message is in the list; before is what was on top until then. */
	public static void added(List<ChatHudLine> lines, ChatHudLine before) {
		ChatHudLine top = lines.isEmpty() ? null : lines.get(0);
		lastLine = top == before ? null : top;
	}

	public static int history(int vanilla) {
		return on() ? Math.max(vanilla, PaneConfig.get().chatHistory) : vanilla;
	}
}
