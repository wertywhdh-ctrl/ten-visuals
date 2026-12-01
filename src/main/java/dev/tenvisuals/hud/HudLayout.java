package dev.tenvisuals.hud;

import dev.tenvisuals.render.Bounds;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Position store for the floating Ten Visuals HUD cards.
 *
 * <p>Each card registers an {@link HudAnchor} and keeps a pixel offset from it.
 * {@link #resolve} turns the anchor plus the offset into a concrete position for the
 * current frame, which means the layout adapts to any resolution while still
 * honouring whatever the user dragged in the HUD editor.
 *
 * <p>The store also owns the drag mode flag and the per-card rectangles recorded
 * while drawing, so the ClickGUI can hit test the cards that are actually on screen
 * this frame. {@link #beginFrame()} blanks every rectangle before a HUD pass, which
 * is what stops a card that was not drawn from reacting to a click.
 */
public final class HudLayout {

	private static final HudLayout INSTANCE = new HudLayout();

	public static HudLayout get() {
		return INSTANCE;
	}

	/** Gap kept between a card and the screen edge. */
	private static final float MARGIN = 6.0F;

	private final Map<String, float[]> offsets = new LinkedHashMap<>();
	private final Map<String, Bounds> bounds = new LinkedHashMap<>();

	private boolean dragMode;

	private HudLayout() {
	}

	/** Registers a card id with its anchor. Safe to call repeatedly. */
	public void register(String id, HudAnchor anchor) {
		offsets.computeIfAbsent(id, key -> new float[2]);
		bounds.computeIfAbsent(id, key -> new Bounds());
		// The anchor itself is resolved by the card every frame, so only the slot has
		// to exist here.
		if (anchor == null) {
			throw new IllegalArgumentException("anchor");
		}
	}

	/** Resolves the top-left corner of a card of the given size. */
	public float[] resolve(String id, HudAnchor anchor, float width, float height,
						   float screenWidth, float screenHeight) {
		register(id, anchor);
		float[] offset = offsets.get(id);

		float x;
		float y;
		switch (anchor) {
			case TOP_LEFT -> {
				x = MARGIN;
				y = MARGIN;
			}
			case TOP_CENTER -> {
				x = (screenWidth - width) / 2.0F;
				y = MARGIN;
			}
			case TOP_RIGHT -> {
				x = screenWidth - width - MARGIN;
				y = MARGIN;
			}
			case LEFT -> {
				x = MARGIN;
				y = (screenHeight - height) / 2.0F;
			}
			case CENTER -> {
				x = (screenWidth - width) / 2.0F;
				y = (screenHeight - height) / 2.0F;
			}
			case BOTTOM_LEFT -> {
				x = MARGIN;
				y = screenHeight - height - MARGIN;
			}
			case BOTTOM_RIGHT -> {
				x = screenWidth - width - MARGIN;
				y = screenHeight - height - MARGIN;
			}
			default -> {
				x = MARGIN;
				y = MARGIN;
			}
		}
		return new float[]{x + offset[0], y + offset[1]};
	}

	/** Moves a card by a screen-space delta, e.g. from a mouse drag. */
	public void moveBy(String id, float dx, float dy) {
		float[] offset = offsets.computeIfAbsent(id, key -> new float[2]);
		offset[0] += dx;
		offset[1] += dy;
	}

	/** Sets an absolute offset, used when loading the saved layout. */
	public void apply(String id, float dx, float dy) {
		float[] offset = offsets.computeIfAbsent(id, key -> new float[2]);
		offset[0] = dx;
		offset[1] = dy;
	}

	/** Restores every card to its anchor. */
	public void resetPositions() {
		for (float[] offset : offsets.values()) {
			offset[0] = 0.0F;
			offset[1] = 0.0F;
		}
	}

	/** Live offsets, keyed by card id, for the config writer. */
	public Map<String, float[]> snapshot() {
		return offsets;
	}

	/** Blanks every recorded rectangle before a HUD pass. */
	public void beginFrame() {
		for (Bounds rectangle : bounds.values()) {
			rectangle.set(0.0F, 0.0F, 0.0F, 0.0F);
		}
	}

	public void setBounds(String id, float x, float y, float width, float height) {
		bounds.computeIfAbsent(id, key -> new Bounds()).set(x, y, width, height);
	}

	public Bounds getBounds(String id) {
		return bounds.computeIfAbsent(id, key -> new Bounds());
	}

	public boolean isDragMode() {
		return dragMode;
	}

	public void setDragMode(boolean dragMode) {
		this.dragMode = dragMode;
	}

	public void toggleDragMode() {
		dragMode = !dragMode;
	}
}
