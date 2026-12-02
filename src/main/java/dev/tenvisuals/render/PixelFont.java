package dev.tenvisuals.render;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * PixelFont - the client's own 5x7 bitmap font, drawn entirely from quads.
 *
 * <p>This replaces Minecraft's text renderer for the HUD: every glyph is a hand written
 * bitmap, and each lit pixel becomes one quad in a single batched buffer, so a whole row
 * of text costs one draw call instead of one per character.
 *
 * <p>Advantages over the vanilla font: identical look on every system, no font atlas, no
 * shadow, and it can be scaled to any fractional size without blurring, because the pixels
 * are geometry rather than glyphs.
 *
 * <h2>Metrics</h2>
 * A glyph is five columns wide and seven rows tall. The advance is six columns, which
 * leaves a one column gap. All sizes are expressed through {@code pixel}: the side of one
 * font pixel in GUI units.
 *
 * <h2>Supported characters</h2>
 * {@code A-Z}, {@code 0-9}, space and {@code . , : / % - + ! ? ( ) ° > ♥}. Lowercase input
 * is folded to uppercase, which is the usual look for this kind of client.
 */
public final class PixelFont {

	/** Glyph columns. */
	private static final int COLUMNS = 5;
	/** Glyph rows. */
	private static final int ROWS = 7;
	/** Horizontal advance, including the one column gap. */
	private static final int ADVANCE = 6;

	/** Parsed glyphs: bits are stored one row per int, most significant bit on the left. */
	private static final Map<Character, int[]> GLYPHS = new HashMap<>();

	/** Glyph definitions: rows separated by '/', '1' is a lit pixel. */
	private static final String[] DEFINITIONS = {
			"A:01110/10001/10001/11111/10001/10001/10001",
			"B:11110/10001/10001/11110/10001/10001/11110",
			"C:01110/10001/10000/10000/10000/10001/01110",
			"D:11110/10001/10001/10001/10001/10001/11110",
			"E:11111/10000/10000/11110/10000/10000/11111",
			"F:11111/10000/10000/11110/10000/10000/10000",
			"G:01110/10001/10000/10111/10001/10001/01110",
			"H:10001/10001/10001/11111/10001/10001/10001",
			"I:11111/00100/00100/00100/00100/00100/11111",
			"J:00111/00010/00010/00010/00010/10010/01100",
			"K:10001/10010/10100/11000/10100/10010/10001",
			"L:10000/10000/10000/10000/10000/10000/11111",
			"M:10001/11011/10101/10101/10001/10001/10001",
			"N:10001/11001/10101/10011/10001/10001/10001",
			"O:01110/10001/10001/10001/10001/10001/01110",
			"P:11110/10001/10001/11110/10000/10000/10000",
			"Q:01110/10001/10001/10001/10101/10011/01101",
			"R:11110/10001/10001/11110/10100/10010/10001",
			"S:01111/10000/10000/01110/00001/00001/11110",
			"T:11111/00100/00100/00100/00100/00100/00100",
			"U:10001/10001/10001/10001/10001/10001/01110",
			"V:10001/10001/10001/10001/10001/01010/00100",
			"W:10001/10001/10001/10101/10101/11011/10001",
			"X:10001/10001/01010/00100/01010/10001/10001",
			"Y:10001/10001/01010/00100/00100/00100/00100",
			"Z:11111/00001/00010/00100/01000/10000/11111",
			"0:01110/10001/10011/10101/11001/10001/01110",
			"1:00100/01100/00100/00100/00100/00100/01110",
			"2:01110/10001/00001/00010/00100/01000/11111",
			"3:11110/00001/00001/01110/00001/00001/11110",
			"4:00010/00110/01010/10010/11111/00010/00010",
			"5:11111/10000/11110/00001/00001/10001/01110",
			"6:00110/01000/10000/11110/10001/10001/01110",
			"7:11111/00001/00010/00100/01000/01000/01000",
			"8:01110/10001/10001/01110/10001/10001/01110",
			"9:01110/10001/10001/01111/00001/00010/01100",
			".:00000/00000/00000/00000/00000/01100/01100",
			",:00000/00000/00000/00000/00110/00110/01100",
			"::00000/01100/01100/00000/01100/01100/00000",
			"-:00000/00000/00000/11111/00000/00000/00000",
			"+:00000/00100/00100/11111/00100/00100/00000",
			"/:00001/00010/00010/00100/01000/01000/10000",
			"%:11001/11010/00010/00100/01000/01011/10011",
			"!:00100/00100/00100/00100/00100/00000/00100",
			"?:01110/10001/00001/00010/00100/00000/00100",
			"(:00010/00100/01000/01000/01000/00100/00010",
			"):01000/00100/00010/00010/00010/00100/01000",
			"°:01100/10010/01100/00000/00000/00000/00000",
			">:10000/01000/00100/00010/00100/01000/10000",
			"♥:01010/11111/11111/11111/01110/00100/00000",
			" :00000/00000/00000/00000/00000/00000/00000"
	};

	static {
		for (String definition : DEFINITIONS) {
			int separator = definition.indexOf(':');
			if (separator <= 0) {
				continue;
			}
			char glyph = definition.charAt(0);
			String[] rows = definition.substring(separator + 1).split("/");
			int[] bits = new int[ROWS];
			for (int row = 0; row < Math.min(ROWS, rows.length); row++) {
				int value = 0;
				String line = rows[row];
				for (int column = 0; column < Math.min(COLUMNS, line.length()); column++) {
					if (line.charAt(column) == '1') {
						value |= 1 << (COLUMNS - 1 - column);
					}
				}
				bits[row] = value;
			}
			GLYPHS.put(glyph, bits);
		}
	}

	private PixelFont() {
	}

	// ------------------------------------------------------------------
	// Drawing
	// ------------------------------------------------------------------

	/**
	 * Draws {@code text} with the own font.
	 *
	 * @param pixel side of one font pixel in GUI units; 1.0 gives roughly nine pixels of
	 *              line height, close to the vanilla font
	 */
	public static void drawText(DrawContext context, String text, float x, float y,
								float pixel, int color) {
		if (text == null || text.isEmpty() || pixel <= 0.0F) {
			return;
		}

		float alpha = ((color >>> 24) & 0xFF) / 255.0F;
		if (alpha <= 0.0F) {
			return;
		}
		float red = ((color >>> 16) & 0xFF) / 255.0F;
		float green = ((color >>> 8) & 0xFF) / 255.0F;
		float blue = (color & 0xFF) / 255.0F;

		Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();

		BufferBuilder buffer = Tessellator.getInstance()
				.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

		float cursor = x;
		for (int index = 0; index < text.length(); index++) {
			char character = Character.toUpperCase(text.charAt(index));
			int[] glyph = GLYPHS.get(character);
			if (glyph != null) {
				for (int row = 0; row < ROWS; row++) {
					int bits = glyph[row];
					if (bits == 0) {
						continue;
					}
					for (int column = 0; column < COLUMNS; column++) {
						if ((bits & (1 << (COLUMNS - 1 - column))) == 0) {
							continue;
						}
						quad(buffer, matrix,
								cursor + column * pixel, y + row * pixel, pixel,
								red, green, blue, alpha);
					}
				}
			}
			cursor += ADVANCE * pixel;
		}

		RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		BufferRenderer.drawWithGlobalProgram(buffer.end());
		RenderSystem.disableBlend();
	}

	/** Draws text centred horizontally on {@code centerX}. */
	public static void drawCentered(DrawContext context, String text, float centerX, float y,
									float pixel, int color) {
		drawText(context, text, centerX - width(text, pixel) / 2.0F, y, pixel, color);
	}

	/** Draws text right aligned, ending at {@code right}. */
	public static void drawRight(DrawContext context, String text, float right, float y,
								 float pixel, int color) {
		drawText(context, text, right - width(text, pixel), y, pixel, color);
	}

	/** One lit pixel of the font. */
	private static void quad(BufferBuilder buffer, Matrix4f matrix, float x, float y, float size,
							 float red, float green, float blue, float alpha) {
		buffer.vertex(matrix, x, y, 0.0F).color(red, green, blue, alpha);
		buffer.vertex(matrix, x, y + size, 0.0F).color(red, green, blue, alpha);
		buffer.vertex(matrix, x + size, y + size, 0.0F).color(red, green, blue, alpha);
		buffer.vertex(matrix, x + size, y, 0.0F).color(red, green, blue, alpha);
	}

	// ------------------------------------------------------------------
	// Metrics
	// ------------------------------------------------------------------

	/** Width of {@code text} in GUI units, without the trailing gap. */
	public static float width(String text, float pixel) {
		if (text == null || text.isEmpty()) {
			return 0.0F;
		}
		return text.length() * ADVANCE * pixel - pixel;
	}

	/** Line height in GUI units. */
	public static float height(float pixel) {
		return ROWS * pixel;
	}
}