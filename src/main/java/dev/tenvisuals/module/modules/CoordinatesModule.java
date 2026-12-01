package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * Coordinates - a live position readout in the bottom left corner.
 *
 * <p>Reads the local player position every frame and renders it onto an optional plate,
 * so it doubles as a demonstration of the floating card helpers.
 */
public class CoordinatesModule extends AbstractHudModule {

	private final BooleanSetting showHeight =
			register(new BooleanSetting("Height", "Include the Y coordinate", true));
	private final BooleanSetting background =
			register(new BooleanSetting("Background", "Draw the card plate", true));
	private final BooleanSetting useAccent =
			register(new BooleanSetting("Accent", "Tint with the HUD accent", true));
	private final ColorSetting textColor =
			register(new ColorSetting("Color", "Text color when Accent is off", 0xFFFFFFFF));

	public CoordinatesModule() {
		super("Coordinates", "Position readout on the HUD", Category.HUD);
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.BOTTOM_LEFT;
	}

	@Override
	public void onRender(DrawContext context, float delta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null || client.player == null) {
			return;
		}

		float alpha = HudRenderer.alpha(this);
		if (alpha <= 0.02F) {
			return;
		}

		HudSettings settings = HudSettings.get();
		float scale = settings.getScale();

		String x = String.valueOf((int) Math.floor(client.player.getX()));
		String z = String.valueOf((int) Math.floor(client.player.getZ()));
		String text = showHeight.get()
				? "XYZ  " + x + " / " + (int) Math.floor(client.player.getY()) + " / " + z
				: "XZ  " + x + " / " + z;

		float textScale = 0.85F * scale;
		float pad = HudRenderer.pad(scale);
		float width = Render2DUtil.textWidth(text) * textScale + pad * 2.0F;
		float height = 16.0F * scale;

		float[] position = layout(width, height);
		float cardX = position[0];
		float cardY = position[1];

		if (background.get()) {
			HudRenderer.card(context, cardX, cardY, width, height, radius(), alpha);
		}

		int color = useAccent.get() ? settings.accentColor() : textColor.get();
		Render2DUtil.drawText(context, text, cardX + pad,
				cardY + (height - Render2DUtil.fontHeight() * textScale) / 2.0F + 1.0F, textScale,
				HudRenderer.alpha(color, alpha));
	}
}