package dev.tenvisuals.hud;

import dev.tenvisuals.module.Module;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.gui.DrawContext;

/**
 * Drawing kit shared by the floating HUD cards.
 *
 * <p>Cards are built from three pieces: {@link #card} paints the plate, {@link
 * #header} paints the title row with its accent icon, and {@link #row} /
 * {@link #barRow} paint the data lines. Every colour comes from
 * {@link HudSettings}, so the HUD editor restyles all of them at once.
 *
 * <p>{@link #beginPreview()} marks a frame as "drawn behind the ClickGUI", which is
 * what makes cards show demo rows and stretch their fade to full opacity while the
 * user positions them.
 */
public final class HudRenderer {

	private HudRenderer() {
	}

	private static boolean previewing;

	public static void beginPreview() {
		previewing = true;
	}

	public static void endPreview() {
		previewing = false;
	}

	public static boolean isPreviewing() {
		return previewing;
	}

	/**
	 * Effective fade of a card: its own enable animation, floored while the HUD
	 * editor is open so disabled cards stay visible for positioning.
	 */
	public static float alpha(Module module) {
		float animation = module.getAnimation();
		if (previewing && HudLayout.get().isDragMode() && animation < 0.9F) {
			return 0.9F;
		}
		return animation;
	}

	// ------------------------------------------------------------------
	// Metrics
	// ------------------------------------------------------------------

	public static float pad(float scale) {
		return 6.0F * scale;
	}

	public static float headerHeight(float scale) {
		return 17.0F * scale;
	}

	public static float rowHeight(float scale) {
		return 13.0F * scale;
	}

	// ------------------------------------------------------------------
	// Plate
	// ------------------------------------------------------------------

	public static void card(DrawContext context, float x, float y, float width, float height,
							float radius, float alpha) {
		HudSettings settings = HudSettings.get();

		if (settings.isShadow()) {
			Render2DUtil.shadow(context, x, y, width, height, radius, 6, 0.45F * alpha);
		}
		Render2DUtil.roundedRect(context, x, y, width, height, radius,
				alpha(settings.getBackground(), settings.getOpacity() * alpha));
		Render2DUtil.roundedOutline(context, x, y, width, height, radius, 1.0F,
				alpha(settings.getBorder(), alpha));

		// HUD editor: a bright outline marks every card that can be dragged.
		if (previewing && HudLayout.get().isDragMode()) {
			Render2DUtil.roundedOutline(context, x - 1.0F, y - 1.0F, width + 2.0F, height + 2.0F,
					radius + 1.0F, 1.0F, alpha(settings.accentColor(), 0.8F * alpha));
		}
	}

	// ------------------------------------------------------------------
	// Rows
	// ------------------------------------------------------------------

	/** Paints the title row: accent icon, title, and the hairline underneath. */
	public static float header(DrawContext context, float x, float y, float width, float scale,
							   String title, float alpha) {
		HudSettings settings = HudSettings.get();
		float pad = pad(scale);
		float iconSize = 8.0F * scale;
		float centerY = y + headerHeight(scale) / 2.0F;

		Render2DUtil.roundedRect(context, x + pad, centerY - iconSize / 2.0F, iconSize, iconSize,
				iconSize * 0.32F, alpha(settings.accentColor(), alpha));

		float textScale = 0.95F * scale;
		Render2DUtil.drawText(context, title, x + pad + iconSize + 4.0F * scale,
				centerY - Render2DUtil.fontHeight() * textScale / 2.0F + 0.5F, textScale,
				alpha(settings.getText(), alpha));

		float lineY = y + headerHeight(scale) - 0.5F;
		context.fill((int) (x + pad), (int) lineY, (int) (x + width - pad), (int) (lineY + 1.0F),
				alpha(settings.getBorder(), 0.9F * alpha));

		return y + headerHeight(scale);
	}

	/** Paints one "label ... value" row. */
	public static float row(DrawContext context, float x, float y, float width, float scale,
							String left, String right, int rightColor, float alpha) {
		HudSettings settings = HudSettings.get();
		float pad = pad(scale);
		float textScale = 0.9F * scale;
		float textY = y + (rowHeight(scale) - Render2DUtil.fontHeight() * textScale) / 2.0F + 1.0F;

		Render2DUtil.drawText(context, left, x + pad, textY, textScale,
				alpha(settings.getMuted(), alpha));

		if (right != null && !right.isEmpty()) {
			float rightWidth = Render2DUtil.textWidth(right) * textScale;
			Render2DUtil.drawText(context, right, x + width - pad - rightWidth, textY, textScale,
					alpha(rightColor, alpha));
		}
		return y + rowHeight(scale);
	}

	/** Row with a thin progress bar underneath, used for cooldowns. */
	public static float barRow(DrawContext context, float x, float y, float width, float scale,
							   String left, String right, int color, float progress, float alpha) {
		float next = row(context, x, y, width, scale, left, right, color, alpha);
		HudSettings settings = HudSettings.get();
		float pad = pad(scale);
		float barHeight = 2.0F * scale;
		float barY = next - 2.0F * scale;
		float barWidth = width - pad * 2.0F;

		Render2DUtil.roundedRect(context, x + pad, barY, barWidth, barHeight, barHeight / 2.0F,
				alpha(settings.getBorder(), alpha));

		float filled = barWidth * clamp01(progress);
		if (filled > 1.0F) {
			Render2DUtil.roundedRect(context, x + pad, barY, filled, barHeight, barHeight / 2.0F,
					alpha(color, alpha));
		}
		return next;
	}

	/** Purple-to-blue HP bar. */
	public static void hpBar(DrawContext context, float x, float y, float width, float height,
							 float ratio, float alpha) {
		HudSettings settings = HudSettings.get();
		Render2DUtil.roundedRect(context, x, y, width, height, height / 2.0F,
				alpha(settings.getBorder(), alpha));

		float filled = width * clamp01(ratio);
		if (filled > 0.5F) {
			Render2DUtil.roundedRectHorizontalGradient(context, x, y, filled, height, height / 2.0F,
					alpha(settings.accentColor(), alpha), alpha(settings.accentTwo(), alpha));
		}
	}

	/** Filled circle, used for status dots and avatars. */
	public static void circle(DrawContext context, float cx, float cy, float radius, int color) {
		if (radius <= 0.0F) {
			return;
		}
		Render2DUtil.roundedRect(context, cx - radius, cy - radius, radius * 2.0F, radius * 2.0F,
				radius, color);
	}

	/** Multiplies the alpha channel of {@code color} by {@code factor}. */
	public static int alpha(int color, float factor) {
		return Render2DUtil.setAlpha(color, (int) (((color >>> 24) & 0xFF) * clamp01(factor)));
	}

	private static float clamp01(float value) {
		return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
	}
}
