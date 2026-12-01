package dev.tenvisuals.module.settings;

import dev.tenvisuals.module.Setting;
import dev.tenvisuals.render.Bounds;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.gui.DrawContext;

/**
 * ARGB color setting rendered as a swatch that expands into an inline picker.
 *
 * <p>The picker edits hue, saturation, brightness and alpha and stores the result as a
 * packed ARGB int, so the value can be handed straight to {@link Render2DUtil} or to
 * {@link dev.tenvisuals.hud.HudSettings}.
 */
public class ColorSetting extends Setting<Integer> {

	/** Collapsed row height used by the settings modal. */
	public static final int ROW_HEIGHT = 22;

	/** Height of a single picker strip. */
	public static final float STRIP_HEIGHT = 9.0F;

	/** Vertical gap between picker strips. */
	public static final float STRIP_GAP = 5.0F;

	/** Number of picker strips: hue, saturation, brightness, alpha. */
	public static final int STRIP_COUNT = 4;

	/** Whether the inline picker is expanded in the modal. */
	private boolean expanded;

	/** Painted geometry, refreshed every frame and used for hit testing. */
	private final Bounds swatchBounds = new Bounds();
	private final Bounds hueBounds = new Bounds();
	private final Bounds saturationBounds = new Bounds();
	private final Bounds brightnessBounds = new Bounds();
	private final Bounds alphaBounds = new Bounds();

	public ColorSetting(String name, String description, int defaultColor) {
		super(name, description, defaultColor);
	}

	public ColorSetting(String name, int defaultColor) {
		this(name, "", defaultColor);
	}

	public int get() {
		return value;
	}

	public int getAlpha() {
		return (value >>> 24) & 0xFF;
	}

	public int getRed() {
		return (value >>> 16) & 0xFF;
	}

	public int getGreen() {
		return (value >>> 8) & 0xFF;
	}

	public int getBlue() {
		return value & 0xFF;
	}

	/** Rebuilds the color from hue/saturation/brightness, preserving the alpha. */
	public void setHsb(float hue, float saturation, float brightness) {
		int rgb = hsbToRgb(hue, saturation, brightness);
		setValue((getAlpha() << 24) | (rgb & 0x00FFFFFF));
	}

	public void setAlpha(int alpha) {
		int clamped = alpha < 0 ? 0 : (alpha > 255 ? 255 : alpha);
		setValue((clamped << 24) | (value & 0x00FFFFFF));
	}

	/** Restores the default color and collapses the picker. */
	@Override
	public void reset() {
		super.reset();
		setExpanded(false);
	}

	public boolean isExpanded() {
		return expanded;
	}

	public void setExpanded(boolean expanded) {
		this.expanded = expanded;
	}

	public void toggleExpanded() {
		setExpanded(!expanded);
	}

	public float getHue() {
		return rgbToHsb(getRed(), getGreen(), getBlue())[0];
	}

	public float getSaturation() {
		return rgbToHsb(getRed(), getGreen(), getBlue())[1];
	}

	public float getBrightness() {
		return rgbToHsb(getRed(), getGreen(), getBlue())[2];
	}

	/** Height of the collapsed row, plus the picker strips when expanded. */
	@Override
	public int getHeight() {
		if (!expanded) {
			return ROW_HEIGHT;
		}
		return (int) (ROW_HEIGHT + 4.0F + STRIP_COUNT * (STRIP_HEIGHT + STRIP_GAP));
	}

	// ------------------------------------------------------------------
	// Bounds access
	// ------------------------------------------------------------------

	public Bounds getSwatchBounds() {
		return swatchBounds;
	}

	public Bounds getHueBounds() {
		return hueBounds;
	}

	public Bounds getSaturationBounds() {
		return saturationBounds;
	}

	public Bounds getBrightnessBounds() {
		return brightnessBounds;
	}

	public Bounds getAlphaBounds() {
		return alphaBounds;
	}

	/** Maps a channel index (0..3) to the matching strip rectangle. */
	public Bounds getChannelBounds(int channel) {
		return switch (channel) {
			case 0 -> hueBounds;
			case 1 -> saturationBounds;
			case 2 -> brightnessBounds;
			default -> alphaBounds;
		};
	}

	/** Clears every recorded rectangle when the row is scrolled out of view. */
	@Override
	public void clearBounds() {
		super.clearBounds();
		swatchBounds.set(0.0F, 0.0F, 0.0F, 0.0F);
		hueBounds.set(0.0F, 0.0F, 0.0F, 0.0F);
		saturationBounds.set(0.0F, 0.0F, 0.0F, 0.0F);
		brightnessBounds.set(0.0F, 0.0F, 0.0F, 0.0F);
		alphaBounds.set(0.0F, 0.0F, 0.0F, 0.0F);
	}

	// ------------------------------------------------------------------
	// Static color helpers
	// ------------------------------------------------------------------

	/** Draws the hue strip into the given rectangle, used by the picker UI. */
	public static void drawHueStrip(DrawContext context, float x, float y, float width, float height) {
		int steps = Math.max(2, (int) width / 2);
		for (int i = 0; i < steps; i++) {
			float t = i / (float) (steps - 1);
			int color = 0xFF000000 | hsbToRgb(t, 1.0F, 1.0F);
			float segX = x + (width * i) / steps;
			float segW = width / steps + 1.0F;
			context.fill((int) segX, (int) y, (int) (segX + segW), (int) (y + height), color);
		}
	}

	/** Formats a color as {@code #AARRGGBB} for the settings modal. */
	public static String toHex(int color) {
		return String.format(java.util.Locale.ROOT, "#%08X", color);
	}

	/**
	 * Packs hue/saturation/brightness into an RGB int. Implemented locally rather
	 * than through {@code java.awt.Color} so the client never touches AWT.
	 */
	public static int hsbToRgb(float hue, float saturation, float brightness) {
		hue = hue - (float) Math.floor(hue);
		saturation = clamp01(saturation);
		brightness = clamp01(brightness);

		if (saturation == 0.0F) {
			int v = Math.round(brightness * 255.0F);
			return (v << 16) | (v << 8) | v;
		}

		float h = hue * 6.0F;
		int sector = (int) Math.floor(h);
		float f = h - sector;

		float p = brightness * (1.0F - saturation);
		float q = brightness * (1.0F - saturation * f);
		float t = brightness * (1.0F - saturation * (1.0F - f));

		float r;
		float g;
		float b;
		switch (sector % 6) {
			case 0 -> { r = brightness; g = t; b = p; }
			case 1 -> { r = q; g = brightness; b = p; }
			case 2 -> { r = p; g = brightness; b = t; }
			case 3 -> { r = p; g = q; b = brightness; }
			case 4 -> { r = t; g = p; b = brightness; }
			default -> { r = brightness; g = p; b = q; }
		}

		return (Math.round(r * 255.0F) << 16) | (Math.round(g * 255.0F) << 8) | Math.round(b * 255.0F);
	}

	/** Converts RGB (0..255 each) to hue/saturation/brightness, each 0..1. */
	private static float[] rgbToHsb(int red, int green, int blue) {
		float r = red / 255.0F;
		float g = green / 255.0F;
		float b = blue / 255.0F;

		float max = Math.max(r, Math.max(g, b));
		float min = Math.min(r, Math.min(g, b));
		float delta = max - min;

		float hue = 0.0F;
		if (delta > 0.00001F) {
			if (max == r) {
				hue = ((g - b) / delta) % 6.0F;
			} else if (max == g) {
				hue = (b - r) / delta + 2.0F;
			} else {
				hue = (r - g) / delta + 4.0F;
			}
			hue /= 6.0F;
			if (hue < 0.0F) {
				hue += 1.0F;
			}
		}

		float saturation = max <= 0.0F ? 0.0F : delta / max;
		return new float[]{hue, saturation, max};
	}

	private static float clamp01(float v) {
		return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
	}
}
