package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * Elytra Pitch - a small gauge under the crosshair while gliding.
 *
 * <p>Shows the pitch angle and the glide speed in blocks per second, plus a bar where the
 * marker travels from -90 to +90 degrees. Diving with a high negative pitch is the fastest
 * way to gain speed, so the gauge makes the optimum easy to hold.
 *
 * <p>Nothing is drawn unless the player is actually gliding, so the gauge never clutters
 * the screen during normal play.
 */
public class ElytraPitchModule extends Module {

	private final BooleanSetting showSpeed =
			register(new BooleanSetting("Speed", "Show glide speed in blocks per second", true));
	private final BooleanSetting showGauge =
			register(new BooleanSetting("Gauge", "Draw the pitch bar", true));

	public ElytraPitchModule() {
		super("Elytra Pitch", "Pitch and speed gauge while gliding", Category.HUD);
	}

	@Override
	public void onRender(DrawContext context, float delta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.player == null || client.getWindow() == null) {
			return;
		}
		if (!client.player.isGliding()) {
			return;
		}

		HudSettings settings = HudSettings.get();
		float scale = settings.getScale();

		float width = 118.0F * scale;
		float height = (showSpeed.get() ? 38.0F : 30.0F) * scale;
		float x = (client.getWindow().getScaledWidth() - width) / 2.0F;
		float y = client.getWindow().getScaledHeight() * 0.62F;

		float pitch = client.player.getPitch();
		double speed = client.player.getVelocity().length() * 20.0D;

		Render2DUtil.roundedRect(context, x, y, width, height, 4.0F * scale, settings.getBackground());
		Render2DUtil.roundedOutline(context, x, y, width, height, 4.0F * scale, 1.0F, settings.getBorder());

		float pad = 6.0F * scale;
		float textX = x + pad;

		// Pitch row: label left, value right.
		Render2DUtil.drawText(context, "PITCH", textX, y + 5.0F * scale, 0.78F * scale, settings.getMuted());
		String pitchText = String.format(java.util.Locale.ROOT, "%.0f°", pitch);
		Render2DUtil.drawTextRight(context, pitchText, x + width - pad, y + 5.0F * scale,
				0.78F * scale, settings.getText());

		if (showGauge.get()) {
			float barY = y + 15.0F * scale;
			float barWidth = width - pad * 2.0F;
			float barHeight = 4.0F * scale;

			Render2DUtil.roundedRect(context, textX, barY, barWidth, barHeight, barHeight / 2.0F,
					settings.getBorder());

			// Marker position: -90 deg on the left, +90 on the right.
			float ratio = Math.max(0.0F, Math.min(1.0F, (pitch + 90.0F) / 180.0F));
			float markerX = textX + barWidth * ratio;

			Render2DUtil.roundedRect(context, markerX - 1.5F * scale, barY - 1.5F * scale,
					3.0F * scale, barHeight + 3.0F * scale, 1.5F * scale, settings.accentColor());
		}

		if (showSpeed.get()) {
			float speedY = y + 24.0F * scale;
			Render2DUtil.drawText(context, "SPEED", textX, speedY, 0.78F * scale, settings.getMuted());
			String speedText = String.format(java.util.Locale.ROOT, "%.0f b/s", speed);
			Render2DUtil.drawTextRight(context, speedText, x + width - pad, speedY,
					0.78F * scale, settings.getAccentTwo());
		}
	}
}