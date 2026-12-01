package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * HitMarker - a combat feedback flash around the crosshair.
 *
 * <p>The client tick handler reports the attack key through {@link #onAttack()}; each
 * hit restarts a short animation that expands a ring of ticks outwards.
 */
public class HitMarkerModule extends Module {

	private final NumberSetting duration =
			register(new NumberSetting("Duration", "How long the marker stays (ms)", 320.0D,
					80.0D, 900.0D, 20.0D));
	private final NumberSetting size =
			register(new NumberSetting("Size", "Marker reach in pixels", 9.0D, 4.0D, 20.0D, 1.0D));
	private final NumberSetting thickness =
			register(new NumberSetting("Thickness", "Tick thickness", 2.0D, 1.0D, 4.0D, 1.0D));
	private final BooleanSetting useAccent =
			register(new BooleanSetting("Accent", "Tint with the HUD accent", true));
	private final ColorSetting color =
			register(new ColorSetting("Color", "Marker color when Accent is off", 0xFFFF4D4D));

	/** Timestamp of the last hit, in nanoseconds. */
	private long lastHitNanos;

	public HitMarkerModule() {
		super("HitMarker", "Flash confirmation on every attack", Category.VISUALS);
	}

	@Override
	public void onAttack() {
		lastHitNanos = System.nanoTime();
	}

	@Override
	public void onDisable() {
		lastHitNanos = 0L;
	}

	@Override
	public void onRender(DrawContext context, float delta) {
		if (lastHitNanos == 0L) {
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null) {
			return;
		}

		long elapsedNanos = System.nanoTime() - lastHitNanos;
		float progress = elapsedNanos / (duration.getFloat() * 1_000_000.0F);
		if (progress >= 1.0F) {
			lastHitNanos = 0L;
			return;
		}

		float fade = (1.0F - progress) * HudRenderer.alpha(this);
		if (fade <= 0.01F) {
			return;
		}

		float cx = client.getWindow().getScaledWidth() / 2.0F;
		float cy = client.getWindow().getScaledHeight() / 2.0F;

		int base = useAccent.get() ? HudSettings.get().accentColor() : color.get();
		int line = HudRenderer.alpha(base, fade);

		// The ticks travel outwards while fading, which reads as a "pop".
		float reach = size.getFloat() + 5.0F * progress;
		float thick = thickness.getFloat();
		float gap = 3.0F + 2.0F * progress;

		drawTick(context, cx, cy, reach, gap, thick, line, -1.0F, -1.0F);
		drawTick(context, cx, cy, reach, gap, thick, line, 1.0F, -1.0F);
		drawTick(context, cx, cy, reach, gap, thick, line, -1.0F, 1.0F);
		drawTick(context, cx, cy, reach, gap, thick, line, 1.0F, 1.0F);
	}

	/** Draws one diagonal tick in the given direction. */
	private void drawTick(DrawContext context, float cx, float cy, float reach, float gap,
						  float thick, int color, float dirX, float dirY) {
		float step = 0.7071F;
		float x = cx + dirX * (gap + reach * step);
		float y = cy + dirY * (gap + reach * step);
		Render2DUtil.roundedRect(context, x - thick / 2.0F, y - thick / 2.0F, thick, thick,
				thick / 2.0F, color);
	}
}
