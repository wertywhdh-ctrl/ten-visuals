package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.world.World;

/**
 * Weather - current weather, in-game clock and the day counter, drawn as a card.
 *
 * <p>All three values come from the client world, so the card stays correct on any
 * server without listening to packets. The look is styled through the shared HUD
 * settings and the animated accent, hence "custom weather": the colours follow the
 * theme instead of vanilla's grey rain tint.
 */
public class WeatherModule extends AbstractHudModule {

	private final BooleanSetting showClock =
			register(new BooleanSetting("Clock", "Show the in-game time", true));
	private final BooleanSetting showDay =
			register(new BooleanSetting("Day", "Show the day counter", true));
	private final BooleanSetting showGradient =
			register(new BooleanSetting("Accent weather", "Tint the weather row with the accent", true));

	public WeatherModule() {
		super("Weather", "Weather, clock and day counter", Category.HUD);
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.TOP_CENTER;
	}

	@Override
	public void onRender(DrawContext context, float delta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null || client.player == null || client.world == null) {
			return;
		}

		float alpha = HudRenderer.alpha(this);
		if (alpha <= 0.02F) {
			return;
		}

		HudSettings settings = HudSettings.get();
		float scale = settings.getScale();
		float textScale = 0.9F * scale;
		float pad = HudRenderer.pad(scale);

		World world = client.world;
		long timeOfDay = world.getTimeOfDay();
		long ticks = timeOfDay % 24000L;
		long day = timeOfDay / 24000L + 1L;

		int rows = 1;
		if (showClock.get()) {
			rows++;
		}
		if (showDay.get()) {
			rows++;
		}

		String[] labels = new String[rows];
		String[] values = new String[rows];
		int[] colours = new int[rows];

		int index = 0;
		labels[index] = "Weather";
		values[index] = weatherName(world);
		colours[index] = showGradient.get() ? settings.accentColor() : settings.getText();
		index++;

		if (showClock.get()) {
			labels[index] = "Time";
			values[index] = clock(ticks);
			colours[index] = settings.getText();
			index++;
		}

		if (showDay.get()) {
			labels[index] = "Day";
			values[index] = String.valueOf(day);
			colours[index] = settings.getText();
		}

		float contentWidth = 0.0F;
		for (int i = 0; i < rows; i++) {
			float rowWidth = Render2DUtil.textWidth(labels[i]) + Render2DUtil.textWidth(values[i]);
			contentWidth = Math.max(contentWidth, rowWidth);
		}

		float width = contentWidth * textScale + pad * 2.0F + 36.0F * scale;
		float height = cardHeight(scale, rows);
		float[] position = layout(width, height);
		float cardX = position[0];
		float cardY = position[1];

		HudRenderer.card(context, cardX, cardY, width, height, radius(), alpha);
		float y = HudRenderer.header(context, cardX, cardY, width, scale, "Weather", alpha);

		for (int i = 0; i < rows; i++) {
			y = HudRenderer.row(context, cardX, y, width, scale, labels[i], values[i], colours[i], alpha);
		}
	}

	/** Clear, rain or thunder, as the client currently sees it. */
	private static String weatherName(World world) {
		if (world.isThundering()) {
			return "Thunder";
		}
		if (world.isRaining()) {
			return "Rain";
		}
		return "Clear";
	}

	/**
	 * In-game clock in 24h format. Tick 0 is 06:00 in Minecraft, and a full day is
	 * 24000 ticks, so the hour is the tick value divided by 1000 plus six.
	 */
	private static String clock(long ticks) {
		long hours = (ticks / 1000L + 6L) % 24L;
		long minutes = (ticks % 1000L) * 60L / 1000L;
		return String.format(java.util.Locale.ROOT, "%02d:%02d", hours, minutes);
	}
}