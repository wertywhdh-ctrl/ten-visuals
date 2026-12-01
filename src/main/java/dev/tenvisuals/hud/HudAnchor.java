package dev.tenvisuals.hud;

/**
 * Screen anchor a floating HUD card is positioned against.
 *
 * <p>The anchor is applied every frame from the current screen size, so a card
 * keeps its place across resolutions and GUI scale changes; the per-card offset
 * stored in {@link HudLayout} only records how far the user dragged it away from
 * that anchor.
 */
public enum HudAnchor {
	TOP_LEFT,
	TOP_CENTER,
	TOP_RIGHT,
	LEFT,
	CENTER,
	BOTTOM_LEFT,
	BOTTOM_RIGHT
}
