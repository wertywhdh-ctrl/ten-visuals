package dev.tenvisuals.module.modules;

import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.Random;

/**
 * Speed Lines - radial streaks that appear while the player moves fast.
 *
 * <p>Speed is read from the player's velocity, so it reacts to sprinting, falling and
 * elytra flight alike without any extra packets. The streaks are drawn as chains of
 * shrinking dots running outwards from the centre of the screen: a dot chain reads as a
 * motion streak on any GUI scale and never needs rotated quads.
 *
 * <p>The whole overlay fades in with speed and is skipped entirely while a screen is open,
 * so it never sits on top of the ClickGUI.
 */
public class SpeedLinesModule extends Module {

	private static final Random RANDOM = new Random();

	/** Slowest speed that still produces lines. */
	private static final double MIN_SPEED = 0.14D;
	/** Speed at which the effect is at full strength. */
	private static final double FULL_SPEED = 0.55D;

	private final NumberSetting count =
			register(new NumberSetting("Count", "Maximum number of streaks", 26.0D, 6.0D, 60.0D, 1.0D));
	private final NumberSetting length =
			register(new NumberSetting("Length", "Streak length in pixels", 110.0D, 20.0D, 260.0D, 5.0D));
	private final BooleanSetting onlyWhenSprinting =
			register(new BooleanSetting("Sprint only", "Ignore falls and elytra speed", false));

	private final ColorSetting color =
			register(new ColorSetting("Color", "Streak colour", 0xFFFFFFFF));

	private final NumberSetting opacity =
			register(new NumberSetting("Opacity", "Peak opacity", 0.55D, 0.05D, 1.0D, 0.05D));

	/** Per-streak random offsets so the pattern does not look tiled. */
	private final double[] seeds = new double[64];

	/** Smoothed intensity, so the effect fades instead of popping. */
	private float intensity;
	private long lastNanos;

	public SpeedLinesModule() {
		super("Speed Lines", "Radial streaks while moving fast", Category.VISUALS);
		for (int i = 0; i < seeds.length; i++) {
			seeds[i] = RANDOM.nextDouble();
		}
	}

	@Override
	public void onDisable() {
		intensity = 0.0F;
	}

	@Override
	public void onRender(DrawContext context, float delta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.player == null || client.getWindow() == null) {
			return;
		}
		// Never draw over menus or the HUD editor.
		if (client.currentScreen != null || client.options.hudHidden) {
			intensity = 0.0F;
			return;
		}

		double horizontal = Math.hypot(client.player.getVelocity().x, client.player.getVelocity().z);
		double speed = onlyWhenSprinting.get()
				? (client.player.isSprinting() ? Math.max(horizontal, MIN_SPEED) : 0.0D)
				: Math.max(horizontal, Math.abs(client.player.getVelocity().y) * 0.6D);

		float target = (float) Math.max(0.0D, Math.min(1.0D,
				(speed - MIN_SPEED) / (FULL_SPEED - MIN_SPEED)));

		intensity = approach(intensity, target, 8.0F);

		if (intensity <= 0.02F) {
			return;
		}

		float centerX = client.getWindow().getScaledWidth() / 2.0F;
		float centerY = client.getWindow().getScaledHeight() / 2.0F;
		double seconds = (System.currentTimeMillis() % 100_000L) / 1000.0D;

		float peak = (float) opacity.get() * intensity;
		int base = color.get();
		int streaks = count.getInt();

		for (int i = 0; i < streaks; i++) {
			double seed = seeds[i % seeds.length];

			// Angle drifts slowly, so streaks breathe instead of freezing.
			double angle = seed * Math.PI * 2.0D + seconds * (0.25D + seed * 0.5D);
			double dirX = Math.cos(angle);
			double dirY = Math.sin(angle);

			// Start radius varies per streak and pulses with time.
			double start = 70.0D + seed * 140.0D + Math.sin(seconds * 3.0D + seed * 9.0D) * 25.0D;
			double streakLength = length.get() * (0.6D + seed * 0.8D) * intensity;

			int dots = 7;
			for (int d = 0; d < dots; d++) {
				double t = d / (double) (dots - 1);
				double distance = start + streakLength * t;

				float dotSize = (2.6F - 1.4F * (float) t) * (0.7F + 0.3F * intensity);
				float alpha = peak * (1.0F - (float) t) * (0.55F + 0.45F * (float) seed);

				int tinted = Render2DUtil.setAlpha(base, (int) (((base >>> 24) & 0xFF) * alpha));
				float x = centerX + (float) (dirX * distance);
				float y = centerY + (float) (dirY * distance);

				Render2DUtil.roundedRect(context, x - dotSize / 2.0F, y - dotSize / 2.0F,
						dotSize, dotSize, dotSize / 2.0F, tinted);
			}
		}
	}

	/** Frame-rate independent approach towards the target intensity. */
	private float approach(float current, float target, float speed) {
		long now = System.nanoTime();
		float delta = lastNanos == 0L ? 0.016F
				: Math.min((now - lastNanos) / 1_000_000_000.0F, 0.1F);
		lastNanos = now;
		return current + (target - current) * Math.min(1.0F, speed * delta);
	}
}