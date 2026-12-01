package dev.tenvisuals.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Cooldown source for the HUD.
 *
 * <p>Combat and utility modules push an entry with {@link #push(String, long, int)}
 * when they start a cooldown; the {@code Cooldowns} HUD card then renders every entry
 * that has not expired yet with a draining progress bar. The tracker is intentionally
 * empty until those modules exist, which is why the card falls back to demo rows
 * while the ClickGUI is open.
 */
public final class CooldownTracker {

	private CooldownTracker() {
	}

	/** One running cooldown. */
	public static final class Entry {

		private final String name;
		private final long startNanos;
		private final long totalNanos;
		private final int color;

		Entry(String name, long startNanos, long totalNanos, int color) {
			this.name = name;
			this.startNanos = startNanos;
			this.totalNanos = totalNanos;
			this.color = color;
		}

		public String name() {
			return name;
		}

		public int color() {
			return color;
		}

		/** 1 right after the push, draining to 0 when the cooldown ends. */
		public float progress() {
			if (totalNanos <= 0L) {
				return 0.0F;
			}
			float elapsed = (System.nanoTime() - startNanos) / (float) totalNanos;
			return elapsed < 0.0F ? 1.0F : (elapsed > 1.0F ? 0.0F : 1.0F - elapsed);
		}

		public long remainingMillis() {
			long remaining = (startNanos + totalNanos - System.nanoTime()) / 1_000_000L;
			return Math.max(0L, remaining);
		}

		public boolean expired() {
			return remainingMillis() <= 0L;
		}

		public String remainingText() {
			long millis = remainingMillis();
			if (millis >= 1000L) {
				return String.format(Locale.ROOT, "%.1fs", millis / 1000.0D);
			}
			return millis + "ms";
		}
	}

	private static final List<Entry> ENTRIES = new ArrayList<>();

	/** Starts (or restarts) a cooldown under the given name. */
	public static void push(String name, long millis, int color) {
		ENTRIES.removeIf(entry -> entry.name().equalsIgnoreCase(name));
		ENTRIES.add(new Entry(name, System.nanoTime(), millis * 1_000_000L, color));
	}

	/** Every cooldown that is still running, oldest first. */
	public static List<Entry> active() {
		ENTRIES.removeIf(Entry::expired);
		return ENTRIES;
	}

	public static boolean isEmpty() {
		return active().isEmpty();
	}

	public static void clear() {
		ENTRIES.clear();
	}
}
