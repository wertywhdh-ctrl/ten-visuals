package dev.tenvisuals.module;

import dev.tenvisuals.render.Bounds;

import java.util.function.Consumer;

/**
 * A single configurable value belonging to a {@link Module}.
 *
 * <p>Subclasses describe the widget the ClickGUI draws inside the module settings
 * modal (switch, slider, color picker) and the value type it edits. Because the GUI
 * paints first and handles input afterwards, each setting records the rectangle it
 * painted into ({@link #getBounds()}), which the input handlers test against.
 */
public abstract class Setting<T> {

	private final String name;
	private final String description;
	private final T defaultValue;
	protected T value;

	/** Rectangle painted by the ClickGUI, refreshed every frame. */
	private final Bounds bounds = new Bounds();

	/** Notified whenever the value changes, so modules can react immediately. */
	private Consumer<T> onChange;

	/** Smooth 0..1 hover highlight, advanced by the ClickGUI. */
	private float hoverAnimation;
	private long lastHoverNanos;

	protected Setting(String name, String description, T defaultValue) {
		this.name = name;
		this.description = description;
		this.defaultValue = defaultValue;
		this.value = defaultValue;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public T getValue() {
		return value;
	}

	public void setValue(T value) {
		if (value != null && value.equals(this.value)) {
			// Nothing changed, but re-notify so a module can re-apply derived state.
			if (onChange != null) {
				onChange.accept(value);
			}
			return;
		}
		this.value = value;
		if (onChange != null) {
			onChange.accept(value);
		}
	}

	public T getDefaultValue() {
		return defaultValue;
	}

	/** Restores the value this setting was created with. */
	public void reset() {
		setValue(defaultValue);
	}

	public Setting<T> onChange(Consumer<T> listener) {
		this.onChange = listener;
		return this;
	}

	/** Painted rectangle, used for hit testing. */
	public Bounds getBounds() {
		return bounds;
	}

	public void setBounds(float x, float y, float width, float height) {
		bounds.set(x, y, width, height);
	}

	/** Blanks the recorded rectangle, so a widget that was not painted is not hittable. */
	public void clearBounds() {
		bounds.set(0.0F, 0.0F, 0.0F, 0.0F);
	}

	public boolean isBoundsHovered(double mouseX, double mouseY) {
		return bounds.contains(mouseX, mouseY);
	}

	/** Advances the hover highlight for this widget. */
	public float updateHover(boolean hovered) {
		long now = System.nanoTime();
		float target = hovered ? 1.0F : 0.0F;

		if (lastHoverNanos == 0L) {
			lastHoverNanos = now;
			hoverAnimation = target;
			return hoverAnimation;
		}

		float delta = Math.min((now - lastHoverNanos) / 1_000_000_000.0F, 0.1F);
		lastHoverNanos = now;

		hoverAnimation += (target - hoverAnimation) * Math.min(1.0F, 16.0F * delta);
		if (Math.abs(target - hoverAnimation) < 0.002F) {
			hoverAnimation = target;
		}
		return hoverAnimation;
	}

	public float getHoverAnimation() {
		return hoverAnimation;
	}

	/** Height this setting needs in the ClickGUI. */
	public abstract int getHeight();
}
