package dev.tenvisuals.hud;

/**
 * Implemented by every module that draws a floating card on the in-game HUD.
 *
 * <p>The id is the stable key used for the saved position and for hit testing, and
 * the anchor is the edge of the screen the card is positioned against.
 */
public interface HudElement {

	/** Stable layout id, never localised. */
	String hudId();

	/** Anchor the card is positioned against. */
	HudAnchor hudAnchor();
}
