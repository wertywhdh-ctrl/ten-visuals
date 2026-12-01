package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Render2DUtil;
import dev.tenvisuals.theme.ThemeManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * Crosshair - a customizable cross drawn at the centre of the screen.
 *
 * <p>Rendered from the HUD hook, so size, thickness, gap, outline and colour all take
 * effect live.
 */
public class CrosshairModule extends Module {

	private final NumberSetting size =
			register(new NumberSetting("Size", "Arm length in pixels", 5.0D, 1.0D, 16.0D, 1.0D));
	private final NumberSetting thickness =
			register(new NumberSetting("Thickness", "Line thickness", 1.0D, 1.0D, 4.0D, 1.0D));
	private final NumberSetting gap =
			register(new NumberSetting("Gap", "Space around the centre", 3.0D, 0.0D, 8.0D, 1.0D));
	private final BooleanSetting outline =
			register(new BooleanSetting("Outline", "Dark outline for contrast", true));
	private final BooleanSetting useAccent =
			register(new BooleanSetting("Accent", "Tint with the menu theme", false));
	private final ColorSetting color =
			register(new ColorSetting("Color", "Crosshair color", 0xFFFFFFFF));

	public CrosshairModule() {
		super("Crosshair", "Custom centre cross", Category.VISUALS);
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

		float centerX = client.getWindow().getScaledWidth() / 2.0F;
		float centerY = client.getWindow().getScaledHeight() / 2.0F;

		float arm = size.getFloat();
		float thick = thickness.getFloat();
		float space = gap.getFloat();

		int base = useAccent.get() ? ThemeManager.getInstance().accentAt(0.1F) : color.get();
		int line = HudRenderer.alpha(base, alpha);

		if (outline.get()) {
			drawArms(context, centerX, centerY, arm, thick + 2.0F, Math.max(0.0F, space - 1.0F),
					HudRenderer.alpha(0xFF000000, 0.7F * alpha));
		}
		drawArms(context, centerX, centerY, arm, thick, space, line);

		// Centre pixel keeps the cross readable at small sizes.
		Render2DUtil.roundedRect(context, centerX - thick / 2.0F, centerY - thick / 2.0F, thick,
				thick, thick / 2.0F, line);
	}

	/** Draws the four arms of the cross. */
	private void drawArms(DrawContext context, float centerX, float centerY, float arm, float thick,
						  float space, int color) {
		float half = thick / 2.0F;

		Render2DUtil.roundedRect(context, centerX - half, centerY - space - arm, thick, arm, half, color);
		Render2DUtil.roundedRect(context, centerX - half, centerY + space, thick, arm, half, color);
		Render2DUtil.roundedRect(context, centerX - space - arm, centerY - half, arm, thick, half, color);
		Render2DUtil.roundedRect(context, centerX + space, centerY - half, arm, thick, half, color);
	}
}
