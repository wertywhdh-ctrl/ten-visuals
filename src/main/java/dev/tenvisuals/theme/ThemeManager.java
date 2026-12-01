package dev.tenvisuals.theme;

import dev.tenvisuals.render.Render2DUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * Central theme and color manager for Ten Visuals.
 *
 * <p>The palette follows the reference design: an opaque near-black window
 * ({@code #0D0E12}), dark cards ({@code #14151C}) with a thin outline
 * ({@code #1F212C}), dim grey inactive text ({@code #5E606E}) and a purple-blue
 * accent ({@code #6C5CE7} to {@code #4D8DFF}) that travels back and forth over time.
 *
 * <p>Colors used by the floating HUD cards live in
 * {@link dev.tenvisuals.hud.HudSettings} instead, so the HUD can be themed separately
 * from the menu.
 *
 * <p>Every value here is written by the {@code Theme} module the moment its settings
 * are edited in the ClickGUI, so a change applies on the next frame.
 */
public final class ThemeManager {

	private static final ThemeManager INSTANCE = new ThemeManager();

	public static ThemeManager getInstance() {
		return INSTANCE;
	}

	// ------------------------------------------------------------------
	// Base palette
	// ------------------------------------------------------------------

	/** Window background. */
	private int background = 0xFF0D0E12;

	/** Card / panel background. */
	private int panelBackground = 0xFF14151C;

	/** Thin outline drawn around the window and cards. */
	private int border = 0xFF1F212C;

	/** Hover overlay. */
	private int hover = 0x14FFFFFF;

	/** Primary text. */
	private int textColor = 0xFFFFFFFF;

	/** Secondary text. */
	private int mutedTextColor = 0xFF9A9CAB;

	/** Inactive tab / hint text. */
	private int subtleTextColor = 0xFF5E606E;

	/** Off state of switches and slider tracks. */
	private int disabled = 0xFF252734;

	/** Accent gradient endpoints. */
	private int accentOne = 0xFF6C5CE7;
	private int accentTwo = 0xFF4D8DFF;

	// ------------------------------------------------------------------
	// Animation
	// ------------------------------------------------------------------

	/** Full cycles per second of the accent gradient. */
	private float animationSpeed = 0.35F;

	/** Current animation phase in the range [0, 1). */
	private float phase = 0.0F;

	private long lastUpdateNanos = 0L;

	private final List<Runnable> listeners = new ArrayList<>();

	private ThemeManager() {
	}

	/**
	 * Advances the animation. Called once per frame from the HUD/GUI render hook so
	 * every widget samples the same phase.
	 */
	public void update() {
		long now = System.nanoTime();
		if (lastUpdateNanos == 0L) {
			lastUpdateNanos = now;
			return;
		}
		float deltaSeconds = (now - lastUpdateNanos) / 1_000_000_000.0F;
		lastUpdateNanos = now;

		// Guard against huge deltas after a pause or a debugger break.
		deltaSeconds = Math.min(deltaSeconds, 0.25F);

		phase += deltaSeconds * animationSpeed;
		phase -= (float) Math.floor(phase);
	}

	/** Resets the animation clock, used when the GUI opens. */
	public void resetClock() {
		lastUpdateNanos = 0L;
	}

	// ------------------------------------------------------------------
	// Gradient sampling
	// ------------------------------------------------------------------

	/** Samples the accent gradient at a normalized offset, wrapping outside 0..1. */
	public int accentAt(float offset) {
		return Render2DUtil.lerpColor(accentOne, accentTwo, triangleWave(wrap(phase + offset)));
	}

	/** Samples the gradient using the current phase only. */
	public int accent() {
		return accentAt(0.0F);
	}

	/** First stop of the accent gradient. */
	public int accentStart() {
		return accentAt(0.0F);
	}

	/** Second stop of the accent gradient, one quarter phase ahead. */
	public int accentEnd() {
		return accentAt(0.25F);
	}

	/** Accent color with a custom alpha multiplier. */
	public int accentWithAlpha(float alpha) {
		return Render2DUtil.withAlpha(accent(), alpha);
	}

	/** The raw phase, exposed so widgets can build their own offsets. */
	public float phase() {
		return phase;
	}

	private static float wrap(float v) {
		v -= (float) Math.floor(v);
		return v;
	}

	private static float triangleWave(float t) {
		return t < 0.5F ? t * 2.0F : (1.0F - t) * 2.0F;
	}

	// ------------------------------------------------------------------
	// Accessors
	// ------------------------------------------------------------------

	public int getBackground() {
		return background;
	}

	public void setBackground(int background) {
		this.background = background;
		notifyListeners();
	}

	public int getPanelBackground() {
		return panelBackground;
	}

	public void setPanelBackground(int panelBackground) {
		this.panelBackground = panelBackground;
		notifyListeners();
	}

	public int getBorder() {
		return border;
	}

	public void setBorder(int border) {
		this.border = border;
		notifyListeners();
	}

	public int getHover() {
		return hover;
	}

	public void setHover(int hover) {
		this.hover = hover;
		notifyListeners();
	}

	public int getTextColor() {
		return textColor;
	}

	public void setTextColor(int textColor) {
		this.textColor = textColor;
		notifyListeners();
	}

	public int getMutedTextColor() {
		return mutedTextColor;
	}

	public void setMutedTextColor(int mutedTextColor) {
		this.mutedTextColor = mutedTextColor;
		notifyListeners();
	}

	public int getSubtleTextColor() {
		return subtleTextColor;
	}

	public void setSubtleTextColor(int subtleTextColor) {
		this.subtleTextColor = subtleTextColor;
		notifyListeners();
	}

	public int getDisabled() {
		return disabled;
	}

	public void setDisabled(int disabled) {
		this.disabled = disabled;
		notifyListeners();
	}

	public int getAccentOne() {
		return accentOne;
	}

	public void setAccentOne(int accentOne) {
		this.accentOne = accentOne;
		notifyListeners();
	}

	public int getAccentTwo() {
		return accentTwo;
	}

	public void setAccentTwo(int accentTwo) {
		this.accentTwo = accentTwo;
		notifyListeners();
	}

	/** Sets both gradient endpoints with a single change notification. */
	public void setAccents(int accentOne, int accentTwo) {
		this.accentOne = accentOne;
		this.accentTwo = accentTwo;
		notifyListeners();
	}

	/** Animation cycles per second. */
	public float getAnimationSpeed() {
		return animationSpeed;
	}

	public void setAnimationSpeed(float animationSpeed) {
		// Clamped so the UI never becomes a strobe.
		this.animationSpeed = Math.max(0.0F, Math.min(animationSpeed, 3.0F));
	}

	// ------------------------------------------------------------------
	// Listeners
	// ------------------------------------------------------------------

	public void addListener(Runnable listener) {
		listeners.add(listener);
	}

	private void notifyListeners() {
		for (Runnable listener : listeners) {
			listener.run();
		}
	}
}
