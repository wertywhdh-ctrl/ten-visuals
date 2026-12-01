package dev.tenvisuals.module.settings;

import dev.tenvisuals.module.Setting;
import dev.tenvisuals.render.Bounds;

/**
 * Numeric setting rendered as a draggable Ten Visuals style slider.
 *
 * <p>The drawn fill and knob follow a smoothed copy of the value, so a drag or a
 * programmatic change animates into place while hit testing uses the exact value.
 */
public class NumberSetting extends Setting<Double> {

	/** Row height used by the settings modal (label row plus track area). */
	public static final int ROW_HEIGHT = 30;

	private final double min;
	private final double max;
	private final double step;

	/** Track geometry, recorded during rendering for hit testing. */
	private final Bounds trackBounds = new Bounds();

	/** Smooth 0..1 fill position used for drawing. */
	private float fillAnimation;
	private long lastFillNanos;

	public NumberSetting(String name, String description, double defaultValue,
						 double min, double max, double step) {
		super(name, description, clamp(defaultValue, min, max));
		this.min = min;
		this.max = max;
		this.step = step;
		this.fillAnimation = (float) getRatio();
	}

	public NumberSetting(String name, double defaultValue, double min, double max, double step) {
		this(name, "", defaultValue, min, max, step);
	}

	public double get() {
		return value;
	}

	public float getFloat() {
		return value.floatValue();
	}

	public int getInt() {
		return (int) Math.round(value);
	}

	public void set(double newValue) {
		double clamped = clamp(newValue, min, max);
		if (step > 0.0D) {
			clamped = Math.round(clamped / step) * step;
			clamped = clamp(clamped, min, max);
		}
		setValue(clamped);
	}

	/** Sets the value from a 0..1 slider position. */
	public void setFromRatio(double ratio) {
		set(min + clamp(ratio, 0.0D, 1.0D) * (max - min));
	}

	/** Current 0..1 slider position. */
	public double getRatio() {
		double range = max - min;
		return range == 0.0D ? 0.0D : (value - min) / range;
	}

	/** Smoothed 0..1 position used for drawing the fill and the knob. */
	public float updateFill() {
		long now = System.nanoTime();
		float target = (float) getRatio();

		if (lastFillNanos == 0L) {
			lastFillNanos = now;
			fillAnimation = target;
			return fillAnimation;
		}

		float delta = Math.min((now - lastFillNanos) / 1_000_000_000.0F, 0.1F);
		lastFillNanos = now;

		fillAnimation += (target - fillAnimation) * Math.min(1.0F, 22.0F * delta);
		if (Math.abs(target - fillAnimation) < 0.002F) {
			fillAnimation = target;
		}
		return fillAnimation;
	}

	public double getMin() {
		return min;
	}

	public double getMax() {
		return max;
	}

	/** Formats the value for display, without trailing zeros for integer steps. */
	public String getDisplayValue() {
		if (step >= 1.0D) {
			return String.valueOf((long) Math.round(value));
		}
		return String.format(java.util.Locale.ROOT, "%.2f", value);
	}

	/** Painted slider track, used for hit testing drags. */
	public Bounds getTrackBounds() {
		return trackBounds;
	}

	public void setTrackBounds(float x, float y, float width, float height) {
		trackBounds.set(x, y, width, height);
	}

	public boolean isTrackHovered(double mouseX, double mouseY) {
		return trackBounds.contains(mouseX, mouseY);
	}

	@Override
	public void clearBounds() {
		super.clearBounds();
		trackBounds.set(0.0F, 0.0F, 0.0F, 0.0F);
	}

	private static double clamp(double v, double min, double max) {
		return v < min ? min : (v > max ? max : v);
	}

	@Override
	public int getHeight() {
		return ROW_HEIGHT;
	}
}
