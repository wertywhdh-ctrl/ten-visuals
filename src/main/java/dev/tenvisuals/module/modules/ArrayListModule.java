package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.ModuleManager;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * ArrayList - the classic list of enabled modules in the top right corner.
 *
 * <p>Every enabled module is one row; an optional accent bar marks the newest entry so
 * the list reads like an activity feed. The card is drawn directly rather than through
 * the floating layout, so it keeps hugging the corner as the list grows.
 */
public class ArrayListModule extends Module {

	private final BooleanSetting showBar =
			register(new BooleanSetting("Bar", "Accent bar next to each row", true));
	private final BooleanSetting background =
			register(new BooleanSetting("Background", "Draw a plate behind the list", true));
	private final BooleanSetting useAccent =
			register(new BooleanSetting("Accent", "Tint with the HUD accent", true));
	private final ColorSetting color =
			register(new ColorSetting("Color", "Row color when Accent is off", 0xFFFFFFFF));

	/** Smooth per-entry fade, one slot per module index. */
	private final float[] fades = new float[32];

	public ArrayListModule() {
		super("ArrayList", "List of enabled modules", Category.VISUALS);
	}

	@Override
	public void onRender(DrawContext context, float delta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null) {
			return;
		}

		float alpha = HudRenderer.alpha(this);
		if (alpha <= 0.02F) {
			return;
		}

		HudSettings settings = HudSettings.get();
		float scale = settings.getScale();
		float textScale = 0.85F * scale;
		float pad = 5.0F * scale;
		float rowHeight = 12.0F * scale;

		java.util.List<Module> enabled = new java.util.ArrayList<>();
		for (Module module : ModuleManager.getInstance().getModules()) {
			if (module.isEnabled() && !(module instanceof AbstractHudModule)) {
				enabled.add(module);
			}
		}
		if (enabled.isEmpty()) {
			return;
		}

		float width = 0.0F;
		for (Module module : enabled) {
			width = Math.max(width, Render2DUtil.textWidth(module.getName()) * textScale);
		}
		width += pad * 2.0F + (showBar.get() ? 3.0F * scale : 0.0F);

		float height = enabled.size() * rowHeight + pad * 2.0F;
		int screenWidth = client.getWindow().getScaledWidth();

		float x = screenWidth - width - 6.0F;
		float y = 6.0F;

		if (background.get()) {
			HudRenderer.card(context, x, y, width, height, radius(settings), alpha);
		}

		for (int i = 0; i < enabled.size(); i++) {
			Module module = enabled.get(i);

			// Ease each row in so the list does not pop when a module toggles.
			float target = 1.0F;
			int slot = i % fades.length;
			fades[slot] += (target - fades[slot]) * Math.min(1.0F, 10.0F * Math.max(delta, 0.001F));
			float rowAlpha = alpha * Math.min(1.0F, Math.max(0.0F, fades[slot]));

			float rowY = y + pad + i * rowHeight;
			float textX = x + pad + (showBar.get() ? 3.0F * scale : 0.0F);

			if (showBar.get()) {
				Render2DUtil.roundedRect(context, x + pad - 2.0F * scale, rowY + 1.0F,
						2.0F * scale, rowHeight - 2.0F * scale, 1.0F * scale,
						HudRenderer.alpha(settings.accentColor(), rowAlpha));
			}

			int rowColor = useAccent.get() ? settings.getText() : color.get();
			Render2DUtil.drawText(context, module.getName(), textX,
					rowY + (rowHeight - Render2DUtil.fontHeight() * textScale) / 2.0F + 1.0F,
					textScale, HudRenderer.alpha(rowColor, rowAlpha));
		}
	}

	private static float radius(HudSettings settings) {
		return settings.getRadius();
	}
}
