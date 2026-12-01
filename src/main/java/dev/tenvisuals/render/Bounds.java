package dev.tenvisuals.render;

/**
 * A simple mutable screen-space rectangle used for hit testing.
 *
 * <p>The ClickGUI and the HUD editor record the rectangle each widget painted into
 * during render, then test mouse positions against it during input handling. This
 * keeps layout maths in one place and avoids duplicating coordinates.
 */
public final class Bounds {

	public float x;
	public float y;
	public float width;
	public float height;

	public Bounds() {
	}

	public Bounds(float x, float y, float width, float height) {
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = height;
	}

	public void set(float x, float y, float width, float height) {
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = height;
	}

	/** @return true when the rectangle has a real area and the point lies inside it. */
	public boolean contains(double px, double py) {
		return width > 0.0F && height > 0.0F
				&& px >= x && px <= x + width && py >= y && py <= y + height;
	}

	/** @return true when this rectangle overlaps the other one. */
	public boolean intersects(Bounds other) {
		return other != null
				&& width > 0.0F && height > 0.0F
				&& other.width > 0.0F && other.height > 0.0F
				&& x < other.x + other.width && x + width > other.x
				&& y < other.y + other.height && y + height > other.y;
	}

	/** @return 0..1 horizontal ratio of {@code px} across this rectangle. */
	public float ratioX(double px) {
		if (width <= 0.0F) {
			return 0.0F;
		}
		float r = (float) ((px - x) / width);
		return r < 0.0F ? 0.0F : (r > 1.0F ? 1.0F : r);
	}
}
