package dev.tenvisuals.hud;

import dev.tenvisuals.render.Render2DUtil;
import dev.tenvisuals.theme.ThemeManager;

/**
 * Shared look of every floating HUD card: the "HUD colour editor" values.
 *
 * <p>The {@code HUD Editor} module writes these fields the moment one of its
 * settings is edited in the ClickGUI, and {@link HudRenderer} reads them while
 * drawing, so a colour change is visible on the next frame.
 */
public final class HudSettings {

	private static final HudSettings INSTANCE = new HudSettings();

	public static HudSettings get() {
		return INSTANCE;
	}

	/** Card background: solid black, no transparency. */
	private int background = 0xFF000000;

	/** Thin card outline. */
	private int border = 0xFF2B2B2B;

	/** Titles and primary HUD text. */
	private int text = 0xFFFFFFFF;

	/** Secondary row text. */
	private int muted = 0xFF9FA3AA;

	/** Accent used for icons, badges and progress fills when the theme is not used. */
	private int accent = 0xFF6C5CE7;

	/** Second accent stop for gradients. */
	private int accentTwo = 0xFF4D8DFF;

	/** When true the cards follow the animated theme gradient instead of {@link #accent}. */
	private boolean useThemeAccent = true;

	/** Card opacity, 0..1. */
	private float opacity = 1.0F;

	/** Global HUD scale. */
	private float scale = 1.0F;

	/** Corner radius of the cards. */
	private float radius = 3.0F;

	/** Whether a soft drop shadow is drawn behind the cards. */
	private boolean shadow = false;

	/** Whether floating cards also get an accent glow behind them. */
	private boolean glow = false;

	private HudSettings() {
	}

	// ------------------------------------------------------------------
	// Resolved colors
	// ------------------------------------------------------------------

	/** Accent actually used for drawing. */
	public int accentColor() {
		return useThemeAccent ? ThemeManager.getInstance().accentAt(0.0F) : accent;
	}

	/** Legacy alias for {@link #accentColor()}, kept for older call sites. */
	public int getAccentColor() {
		return accentColor();
	}

	/** Second accent stop, used for HP bars and gradient fills. */
	public int accentTwo() {
		return useThemeAccent
				? ThemeManager.getInstance().accentAt(0.35F)
				: Render2DUtil.lerpColor(accent, accentTwo, 0.5F);
	}

	// ------------------------------------------------------------------
	// Accessors
	// ------------------------------------------------------------------

	public int getBackground() {
		return background;
	}

	public void setBackground(int background) {
		this.background = background;
	}

	public int getBorder() {
		return border;
	}

	public void setBorder(int border) {
		this.border = border;
	}

	public int getText() {
		return text;
	}

	public void setText(int text) {
		this.text = text;
	}

	public int getMuted() {
		return muted;
	}

	public void setMuted(int muted) {
		this.muted = muted;
	}

	public int getAccent() {
		return accent;
	}

	public void setAccent(int accent) {
		this.accent = accent;
	}

	public int getAccentTwo() {
		return accentTwo;
	}

	public void setAccentTwo(int accentTwo) {
		this.accentTwo = accentTwo;
	}

	public boolean isUseThemeAccent() {
		return useThemeAccent;
	}

	public void setUseThemeAccent(boolean useThemeAccent) {
		this.useThemeAccent = useThemeAccent;
	}

	public float getOpacity() {
		return opacity;
	}

	public void setOpacity(float opacity) {
		this.opacity = Math.max(0.0F, Math.min(1.0F, opacity));
	}

	public float getScale() {
		return scale;
	}

	public void setScale(float scale) {
		this.scale = Math.max(0.5F, Math.min(2.0F, scale));
	}

	public float getRadius() {
		return radius;
	}

	public void setRadius(float radius) {
		this.radius = Math.max(0.0F, Math.min(20.0F, radius));
	}

	public boolean isShadow() {
		return shadow;
	}

	public void setShadow(boolean shadow) {
		this.shadow = shadow;
	}

	public boolean isGlow() {
		return glow;
	}

	public void setGlow(boolean glow) {
		this.glow = glow;
	}
}
