package dev.tenvisuals.module.settings;

import dev.tenvisuals.module.Setting;

/**
 * On/off setting rendered as a Ten Visuals style pill switch.
 *
 * <p>The knob position is animated, so toggling slides smoothly instead of snapping.
 */
public class BooleanSetting extends Setting<Boolean> {

	/** Row height used by the settings modal. */
	public static final int ROW_HEIGHT = 22;

	/** Smooth 0..1 knob position, 0 = off, 1 = on. */
	private float knobAnimation;
	private long lastKnobNanos;

	public BooleanSetting(String name, String description, boolean defaultValue) {
		super(name, description, defaultValue);
		this.knobAnimation = defaultValue ? 1.0F : 0.0F;
	}

	public BooleanSetting(String name, boolean defaultValue) {
		this(name, "", defaultValue);
	}

	public boolean get() {
		return value;
	}

	public void toggle() {
		setValue(!value);
	}

	/** Advances the knob slide animation. */
	public float updateKnob() {
		long now = System.nanoTime();
		float target = value ? 1.0F : 0.0F;

		if (lastKnobNanos == 0L) {
			lastKnobNanos = now;
			knobAnimation = target;
			return knobAnimation;
		}

		float delta = Math.min((now - lastKnobNanos) / 1_000_000_000.0F, 0.1F);
		lastKnobNanos = now;

		knobAnimation += (target - knobAnimation) * Math.min(1.0F, 18.0F * delta);
		if (Math.abs(target - knobAnimation) < 0.002F) {
			knobAnimation = target;
		}
		return knobAnimation;
	}

	public float getKnobAnimation() {
		return knobAnimation;
	}

	@Override
	public int getHeight() {
		return ROW_HEIGHT;
	}
}
