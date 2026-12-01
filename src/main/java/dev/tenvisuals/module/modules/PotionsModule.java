package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.effect.StatusEffectInstance;

import java.util.ArrayList;
import java.util.List;

/**
 * Potions - the status effect list on the left of the screen.
 *
 * <p>Reads the local player's active effects and renders one row per effect with its
 * name, amplifier and remaining duration. While the ClickGUI is open it shows demo
 * rows so the card can be positioned.
 */
public class PotionsModule extends AbstractHudModule {

	/** Name shown in the card header. */
	private static final String TITLE = "Potions";

	/** Demo rows used while positioning the card. */
	private static final String[][] DEMO = {
			{"Speed II", "1:24"},
			{"Strength I", "0:48"},
			{"Regeneration II", "0:12"}
	};

	private final BooleanSetting showDuration =
			register(new BooleanSetting("Duration", "Show the remaining time", true));
	private final BooleanSetting showAmplifier =
			register(new BooleanSetting("Amplifier", "Show the effect level", true));
	private final BooleanSetting background =
			register(new BooleanSetting("Background", "Draw the card plate", true));
	private final BooleanSetting sortByDuration =
			register(new BooleanSetting("Sort", "Sort by remaining time", true));

	public PotionsModule() {
		super("Potions", "Active status effects", Category.HUD);
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.LEFT;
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

		List<String[]> rows = new ArrayList<>();
		if (client.player != null) {
			List<StatusEffectInstance> effects = new ArrayList<>(client.player.getStatusEffects());
			if (sortByDuration.get()) {
				effects.sort((a, b) -> Integer.compare(b.getDuration(), a.getDuration()));
			}
			for (StatusEffectInstance effect : effects) {
				rows.add(new String[]{label(effect), duration(effect)});
			}
		}
		if (rows.isEmpty()) {
			if (!previewing()) {
				return;
			}
			rows.addAll(List.of(DEMO));
		}

		float width = 0.0F;
		for (String[] row : rows) {
			float rowWidth = Render2DUtil.textWidth(row[0]) * 0.78F * scale
					+ 22.0F * scale
					+ Render2DUtil.textWidth(row[1]) * 0.78F * scale;
			width = Math.max(width, rowWidth);
		}
		width += HudRenderer.pad(scale) * 2.0F;

		float height = cardHeight(scale, rows.size() + 1);
		float[] position = layout(width, height);
		float x = position[0];
		float y = position[1];

		if (background.get()) {
			HudRenderer.card(context, x, y, width, height, radius(), alpha);
		}
		float rowY = HudRenderer.header(context, x, y, width, scale, TITLE, alpha);

		for (String[] row : rows) {
			rowY = HudRenderer.row(context, x, rowY, width, scale, row[0],
					showDuration.get() ? row[1] : null, settings.getAccentTwo(), alpha);
		}
	}

	/** "Speed II" style label. */
	private String label(StatusEffectInstance effect) {
		String name = effectName(effect);

		if (!showAmplifier.get()) {
			return name;
		}
		int level = effect.getAmplifier() + 1;
		return level <= 1 ? name : name + " " + roman(level);
	}

	/**
	 * Translates the effect through its registry id.
	 *
	 * <p>The registry path is turned into the vanilla {@code effect.minecraft.<path>}
	 * translation key, which avoids depending on the exact accessor the mappings expose
	 * on {@code StatusEffect} and still honours a language pack.
	 */
	private static String effectName(StatusEffectInstance effect) {
		String path = "unknown";
		try {
			var key = effect.getEffectType().getKey();
			if (key.isPresent()) {
				path = key.get().getValue().getPath();
			}
		} catch (Throwable throwable) {
			// Fall through to the generic label below.
		}

		String translated = net.minecraft.text.Text.translatable("effect.minecraft." + path).getString();
		if (translated.startsWith("effect.")) {
			// No translation entry: title case the raw registry path instead.
			String cleaned = path.replace('_', ' ');
			return cleaned.isEmpty()
					? "Effect"
					: Character.toUpperCase(cleaned.charAt(0)) + cleaned.substring(1);
		}
		return translated;
	}

	/** mm:ss remaining time. */
	private String duration(StatusEffectInstance effect) {
		int seconds = Math.max(0, effect.getDuration() / 20);
		return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
	}

	/** Small roman numeral helper for the effect level. */
	private static String roman(int value) {
		String[] numerals = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
		return value > 0 && value < numerals.length ? numerals[value] : String.valueOf(value);
	}
}
