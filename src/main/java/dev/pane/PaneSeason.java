package dev.pane;

import java.time.LocalDate;
import java.time.MonthDay;

/**
 * Winter runs from 25 November up to and including 5 March, by the computer's clock. Start the game with
 * -Dpane.season=winter or -Dpane.season=summer to look at the other one.
 */
public final class PaneSeason {
	private static final MonthDay FIRST = MonthDay.of(11, 25);
	private static final MonthDay LAST = MonthDay.of(3, 5);
	private static boolean winter;
	private static long checkedAt;

	private PaneSeason() {
	}

	public static boolean winter() {
		long now = System.currentTimeMillis();
		// asked every frame; the date changes far less often
		if (checkedAt == 0L || now - checkedAt > 60_000L) {
			checkedAt = now;
			String forced = System.getProperty("pane.season", "");
			winter = forced.equals("winter") || !forced.equals("summer") && winter(LocalDate.now());
		}
		return winter;
	}

	static boolean winter(LocalDate date) {
		MonthDay day = MonthDay.from(date);
		return !day.isBefore(FIRST) || !day.isAfter(LAST);
	}
}
