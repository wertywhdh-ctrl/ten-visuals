package dev.tenvisuals.render;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Low level 2D rendering helper for Ten Visuals (Minecraft 1.21.4 / Yarn).
 *
 * <h2>Pipeline</h2>
 * Geometry is submitted through the vanilla buffer API:
 * {@code Tessellator.getInstance().begin(DrawMode, VertexFormat)} returns a
 * {@link BufferBuilder}; vertices are written through the
 * {@link net.minecraft.client.render.VertexConsumer} contract and the finished buffer
 * is uploaded with {@link BufferRenderer#drawWithGlobalProgram}.
 *
 * <h2>Blending</h2>
 * In 1.21.4 the fixed-function helpers live on {@link RenderSystem}, so translucent
 * UI geometry enables blending explicitly and restores it afterwards. The bound
 * program is the vanilla {@link ShaderProgramKeys#POSITION_COLOR} core shader.
 *
 * <h2>Geometry</h2>
 * Rounded shapes are built from an explicit perimeter path (straight runs plus
 * tessellated arcs) reused for both fills and outlines, so the two always line up
 * pixel for pixel. Glow is produced by stacking progressively larger and fainter
 * rounded rectangles.
 *
 * <h2>Text</h2>
 * {@link #drawText} pushes the matrix, scales it once and draws with a shadow, which
 * keeps glyphs crisp at fractional scales such as {@link #TEXT_SCALE}. Layout code
 * therefore always works in unscaled GUI space.
 */
public final class Render2DUtil {

	private Render2DUtil() {
	}

	/** Segments used per 90-degree corner. */
	private static final int CORNER_SEGMENTS = 8;

	/**
	 * Scale used by body text in the ClickGUI. Drawing at 0.85 keeps the glyph grid
	 * crisp while freeing horizontal room, so labels never run into the widgets on
	 * the right of a row.
	 */
	public static final float TEXT_SCALE = 0.85F;

	/** Horizontal gap between two category tabs. */
	public static final float TAB_SPACING = 18.0F;

	/** A point on a shape perimeter with its outward unit normal. */
	private record PathPoint(float x, float y, float nx, float ny) {
	}

	// ------------------------------------------------------------------
	// Rounded rectangles (fill)
	// ------------------------------------------------------------------

	/** Draws a rounded rectangle filled with one ARGB color. */
	public static void roundedRect(DrawContext context, float x, float y, float width, float height,
								   float radius, int color) {
		roundedRectGradient(context, x, y, width, height, radius, color, color, color, color);
	}

	/** Draws a rounded rectangle with one color per corner. */
	public static void roundedRectGradient(DrawContext context, float x, float y, float width, float height,
										   float radius, int topLeft, int topRight,
										   int bottomRight, int bottomLeft) {
		if (width <= 0.0F || height <= 0.0F) {
			return;
		}

		float r = clampRadius(radius, width, height);
		List<PathPoint> path = buildPath(x, y, width, height, r);

		Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
		beginVanilla2D();
		try {
			// Convex shape: a triangle fan from the centre covers it exactly.
			BufferBuilder buffer = Tessellator.getInstance()
					.begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);

			float cx = x + width / 2.0F;
			float cy = y + height / 2.0F;
			vertex(buffer, matrix, cx, cy, 0.5F, 0.5F,
					topLeft, topRight, bottomRight, bottomLeft);

			for (PathPoint p : path) {
				float fx = width == 0.0F ? 0.5F : (p.x() - x) / width;
				float fy = height == 0.0F ? 0.5F : (p.y() - y) / height;
				vertex(buffer, matrix, p.x(), p.y(), fx, fy,
						topLeft, topRight, bottomRight, bottomLeft);
			}
			// Close the fan.
			PathPoint first = path.get(0);
			vertex(buffer, matrix, first.x(), first.y(),
					width == 0.0F ? 0.5F : (first.x() - x) / width,
					height == 0.0F ? 0.5F : (first.y() - y) / height,
					topLeft, topRight, bottomRight, bottomLeft);

			draw(buffer);
		} finally {
			endVanilla2D();
		}
	}

	/** Horizontal gradient fill. */
	public static void roundedRectHorizontalGradient(DrawContext context, float x, float y, float width, float height,
													 float radius, int left, int right) {
		roundedRectGradient(context, x, y, width, height, radius, left, right, right, left);
	}

	/** Vertical gradient fill. */
	public static void roundedRectVerticalGradient(DrawContext context, float x, float y, float width, float height,
												   float radius, int top, int bottom) {
		roundedRectGradient(context, x, y, width, height, radius, top, top, bottom, bottom);
	}

	// ------------------------------------------------------------------
	// Rounded rectangles (outline)
	// ------------------------------------------------------------------

	/** Draws a rounded outline in a single color. */
	public static void roundedOutline(DrawContext context, float x, float y, float width, float height,
									  float radius, float thickness, int color) {
		roundedOutlineGradient(context, x, y, width, height, radius, thickness, color, color);
	}

	/**
	 * Draws a rounded outline whose color runs from {@code startColor} to
	 * {@code endColor} around the perimeter. The ring is emitted as a triangle strip
	 * of inner/outer vertex pairs, which keeps the thickness uniform.
	 */
	public static void roundedOutlineGradient(DrawContext context, float x, float y, float width, float height,
											  float radius, float thickness, int startColor, int endColor) {
		if (width <= 0.0F || height <= 0.0F || thickness <= 0.0F) {
			return;
		}

		float r = clampRadius(radius, width, height);
		float t = Math.min(thickness, Math.min(width, height) / 2.0F);
		List<PathPoint> path = buildPath(x, y, width, height, r);

		float perimeter = perimeterLength(path);
		if (perimeter <= 0.0F) {
			return;
		}

		Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
		beginVanilla2D();
		try {
			BufferBuilder buffer = Tessellator.getInstance()
					.begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);

			float travelled = 0.0F;
			for (int i = 0; i <= path.size(); i++) {
				PathPoint p = path.get(i % path.size());
				if (i > 0) {
					PathPoint prev = path.get((i - 1) % path.size());
					travelled += (float) Math.hypot(p.x() - prev.x(), p.y() - prev.y());
				}
				int c = lerpColor(startColor, endColor, travelled / perimeter);

				// Inner vertex first, then outer: consecutive pairs form the ring quads.
				vertex(buffer, matrix, p.x() - p.nx() * t, p.y() - p.ny() * t, c);
				vertex(buffer, matrix, p.x(), p.y(), c);
			}

			draw(buffer);
		} finally {
			endVanilla2D();
		}
	}

	// ------------------------------------------------------------------
	// Glow / shadow
	// ------------------------------------------------------------------

	/**
	 * Draws a soft glow around a rectangle by stacking progressively larger and
	 * fainter rounded rectangles.
	 *
	 * @param spread number of stacked layers, 6-12 looks best
	 * @param alpha  peak alpha multiplier, 0..1
	 */
	public static void glow(DrawContext context, float x, float y, float width, float height,
							float radius, int color, int spread, float alpha) {
		if (width <= 0.0F || height <= 0.0F || spread <= 0) {
			return;
		}

		int rgb = color & 0x00FFFFFF;
		float baseAlpha = alpha * (((color >>> 24) & 0xFF) / 255.0F);

		for (int i = spread; i >= 1; i--) {
			float f = i / (float) spread;
			float a = baseAlpha * (1.0F - f) * (1.0F - f) * 0.6F;
			if (a <= 0.004F) {
				continue;
			}
			int argb = ((int) (a * 255.0F) << 24) | rgb;
			roundedRect(context, x - i, y - i, width + i * 2.0F, height + i * 2.0F,
					radius + i, argb);
		}
	}

	/** Glow with the default spread and intensity. */
	public static void glow(DrawContext context, float x, float y, float width, float height,
							float radius, int color) {
		glow(context, x, y, width, height, radius, color, 8, 0.65F);
	}

	/** Downward drop shadow, using the same layered approach as {@link #glow}. */
	public static void shadow(DrawContext context, float x, float y, float width, float height,
							  float radius, int spread, float alpha) {
		glow(context, x, y + 2.0F, width, height, radius, 0x000000, spread, alpha);
	}

	// ------------------------------------------------------------------
	// Text
	// ------------------------------------------------------------------

	/**
	 * Draws text through a scaled matrix with a drop shadow.
	 *
	 * <p>The matrix is pushed, translated to the requested origin, scaled and then
	 * popped, so the caller keeps working in unscaled GUI space and the glyphs stay
	 * sharp instead of being stretched by a fractional descendant transform.
	 *
	 * @param scale {@link #TEXT_SCALE} for body text, 1.0 for titles
	 */
	public static void drawText(DrawContext context, String text, float x, float y, float scale, int color) {
		if (text == null || text.isEmpty() || ((color >>> 24) & 0xFF) == 0) {
			return;
		}

		TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
		MatrixStack matrices = context.getMatrices();

		matrices.push();
		matrices.translate(x, y, 0.0F);
		matrices.scale(scale, scale, 1.0F);
		context.drawTextWithShadow(renderer, text, 0, 0, color);
		matrices.pop();
	}

	/** Draws text centred horizontally on {@code centerX}. */
	public static void drawTextCentered(DrawContext context, String text, float centerX, float y,
										float scale, int color) {
		if (text == null || text.isEmpty()) {
			return;
		}
		float width = textWidth(text) * scale;
		drawText(context, text, centerX - width / 2.0F, y, scale, color);
	}

	/** Draws text centred inside a rectangle, both horizontally and vertically. */
	public static void drawTextCenteredIn(DrawContext context, String text, float x, float y,
										  float width, float height, float scale, int color) {
		if (text == null || text.isEmpty()) {
			return;
		}
		float scaledWidth = textWidth(text) * scale;
		float scaledHeight = fontHeight() * scale;
		drawText(context, text, x + (width - scaledWidth) / 2.0F,
				y + (height - scaledHeight) / 2.0F + 1.0F, scale, color);
	}

	/** Draws text right-aligned so that it ends at {@code right}. */
	public static void drawTextRight(DrawContext context, String text, float right, float y,
									 float scale, int color) {
		if (text == null || text.isEmpty()) {
			return;
		}
		drawText(context, text, right - textWidth(text) * scale, y, scale, color);
	}

	/** Unscaled width of {@code text} in the vanilla font. */
	public static int textWidth(String text) {
		if (text == null || text.isEmpty()) {
			return 0;
		}
		return MinecraftClient.getInstance().textRenderer.getWidth(text);
	}

	/** Unscaled font height. */
	public static int fontHeight() {
		return MinecraftClient.getInstance().textRenderer.fontHeight;
	}

	/** Truncates {@code text} with a trailing ellipsis so it fits {@code maxWidth}. */
	public static String trim(String text, float maxWidth) {
		if (text == null || text.isEmpty() || maxWidth <= 0.0F) {
			return "";
		}
		if (textWidth(text) <= maxWidth) {
			return text;
		}
		String trimmed = text;
		while (trimmed.length() > 1 && textWidth(trimmed + "...") > maxWidth) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		return trimmed + "...";
	}

	// ------------------------------------------------------------------
	// Color helpers
	// ------------------------------------------------------------------

	/** Linear interpolation between two ARGB colors. */
	public static int lerpColor(int from, int to, float t) {
		t = clamp01(t);
		int a = lerpChannel((from >>> 24) & 0xFF, (to >>> 24) & 0xFF, t);
		int r = lerpChannel((from >>> 16) & 0xFF, (to >>> 16) & 0xFF, t);
		int g = lerpChannel((from >>> 8) & 0xFF, (to >>> 8) & 0xFF, t);
		int b = lerpChannel(from & 0xFF, to & 0xFF, t);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	/** Multiplies the alpha channel of an ARGB color by {@code factor}. */
	public static int withAlpha(int color, float factor) {
		int a = (int) (((color >>> 24) & 0xFF) * clamp01(factor));
		return (a << 24) | (color & 0x00FFFFFF);
	}

	/** Replaces the alpha channel of an ARGB color. */
	public static int setAlpha(int color, int alpha) {
		return ((alpha & 0xFF) << 24) | (color & 0x00FFFFFF);
	}

	/** Multiplies all RGB channels, used for hover/press shading. */
	public static int scaleRgb(int color, float factor) {
		int a = (color >>> 24) & 0xFF;
		int r = clampByte((int) (((color >>> 16) & 0xFF) * factor));
		int g = clampByte((int) (((color >>> 8) & 0xFF) * factor));
		int b = clampByte((int) ((color & 0xFF) * factor));
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	// ------------------------------------------------------------------
	// Internals
	// ------------------------------------------------------------------

	private static float clampRadius(float radius, float width, float height) {
		float max = Math.min(width, height) / 2.0F;
		return Math.max(0.0F, Math.min(radius, max));
	}

	private static int lerpChannel(int from, int to, float t) {
		return (int) (from + (to - from) * t + 0.5F);
	}

	private static int clampByte(int v) {
		return v < 0 ? 0 : (v > 255 ? 255 : v);
	}

	private static float clamp01(float v) {
		return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
	}

	/**
	 * Builds the closed perimeter path clockwise, starting at the top-left corner's
	 * arc end. Every point carries its outward unit normal so the same path can be
	 * consumed by fills and outlines alike.
	 */
	private static List<PathPoint> buildPath(float x, float y, float w, float h, float r) {
		List<PathPoint> path = new ArrayList<>();

		// Top edge.
		path.add(new PathPoint(x + r, y, 0.0F, -1.0F));
		path.add(new PathPoint(x + w - r, y, 0.0F, -1.0F));

		// Top-right corner: -90deg -> 0deg.
		addArc(path, x + w - r, y + r, r, (float) (-Math.PI / 2.0), 0.0F);

		// Right edge.
		path.add(new PathPoint(x + w, y + r, 1.0F, 0.0F));
		path.add(new PathPoint(x + w, y + h - r, 1.0F, 0.0F));

		// Bottom-right corner: 0 -> 90deg.
		addArc(path, x + w - r, y + h - r, r, 0.0F, (float) (Math.PI / 2.0));

		// Bottom edge.
		path.add(new PathPoint(x + w - r, y + h, 0.0F, 1.0F));
		path.add(new PathPoint(x + r, y + h, 0.0F, 1.0F));

		// Bottom-left corner: 90 -> 180deg.
		addArc(path, x + r, y + h - r, r, (float) (Math.PI / 2.0), (float) Math.PI);

		// Left edge.
		path.add(new PathPoint(x, y + h - r, -1.0F, 0.0F));
		path.add(new PathPoint(x, y + r, -1.0F, 0.0F));

		// Top-left corner: 180 -> 270deg.
		addArc(path, x + r, y + r, r, (float) Math.PI, (float) (3.0 * Math.PI / 2.0));

		return path;
	}

	private static void addArc(List<PathPoint> path, float cx, float cy, float radius,
							   float startAngle, float endAngle) {
		for (int i = 0; i <= CORNER_SEGMENTS; i++) {
			float a = startAngle + (i / (float) CORNER_SEGMENTS) * (endAngle - startAngle);
			float cos = (float) Math.cos(a);
			float sin = (float) Math.sin(a);
			path.add(new PathPoint(cx + cos * radius, cy + sin * radius, cos, sin));
		}
	}

	private static float perimeterLength(List<PathPoint> path) {
		float total = 0.0F;
		for (int i = 0; i < path.size(); i++) {
			PathPoint a = path.get(i);
			PathPoint b = path.get((i + 1) % path.size());
			total += (float) Math.hypot(b.x() - a.x(), b.y() - a.y());
		}
		return total;
	}

	/** Bilinear mix of the four corner colors for a normalized position. */
	private static int mixCorners(int topLeft, int topRight, int bottomRight, int bottomLeft,
								  float fx, float fy) {
		int top = lerpColor(topLeft, topRight, fx);
		int bottom = lerpColor(bottomLeft, bottomRight, fx);
		return lerpColor(top, bottom, fy);
	}

	/** Emits a vertex for the four-corner gradient fill. */
	private static void vertex(BufferBuilder buffer, Matrix4f matrix, float x, float y,
							   float fx, float fy,
							   int topLeft, int topRight, int bottomRight, int bottomLeft) {
		vertex(buffer, matrix, x, y, mixCorners(topLeft, topRight, bottomRight, bottomLeft, fx, fy));
	}

	/** Emits a single vertex carrying an ARGB color into the POSITION_COLOR stream. */
	private static void vertex(BufferBuilder buffer, Matrix4f matrix, float x, float y, int color) {
		float a = ((color >>> 24) & 0xFF) / 255.0F;
		float r = ((color >>> 16) & 0xFF) / 255.0F;
		float g = ((color >>> 8) & 0xFF) / 255.0F;
		float b = (color & 0xFF) / 255.0F;
		buffer.vertex(matrix, x, y, 0.0F).color(r, g, b, a);
	}

	/** Uploads a finished buffer through the currently bound core shader. */
	private static void draw(BufferBuilder buffer) {
		BufferRenderer.drawWithGlobalProgram(buffer.end());
	}

	/** Binds the vanilla POSITION_COLOR program and enables standard GUI blending. */
	private static void beginVanilla2D() {
		RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
	}

	/** Restores the blend state the rest of the GUI pass expects. */
	private static void endVanilla2D() {
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableBlend();
	}
}
