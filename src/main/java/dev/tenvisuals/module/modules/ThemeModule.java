package dev.tenvisuals.module.modules;

import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.theme.ThemeManager;

/**
 * Theme - the visual identity module of Ten Visuals.
 *
 * <p>Its settings are push-only: every change is written straight into the
 * {@link ThemeManager} singleton that the menu and HUD read while drawing, so a colour
 * edit repaints the whole client on the very next frame.
 *
 * <p>Surfaces are forced opaque because the design is defined by an opaque black
 * window, while the accent colours are free to be animated.
 */
public class ThemeModule extends Module {

	private final ColorSetting accentOne =
			register(new ColorSetting("Accent A", "First gradient stop", 0xFF6C5CE7));
	private final ColorSetting accentTwo =
			register(new ColorSetting("Accent B", "Second gradient stop", 0xFF4D8DFF));
	private final ColorSetting windowColor =
			register(new ColorSetting("Window", "ClickGUI window background", 0xFF0D0E12));
	private final ColorSetting panelColor =
			register(new ColorSetting("Cards", "Card and panel background", 0xFF14151C));
	private final ColorSetting borderColor =
			register(new ColorSetting("Border", "Thin card outline", 0xFF1F212C));
	private final ColorSetting textColor =
			register(new ColorSetting("Text", "Primary text color", 0xFFFFFFFF));
	private final ColorSetting mutedColor =
			register(new ColorSetting("Muted", "Secondary text color", 0xFF9A9CAB));
	private final ColorSetting subtleColor =
			register(new ColorSetting("Inactive", "Inactive tab text", 0xFF5E606E));
	private final NumberSetting speed =
			register(new NumberSetting("Speed", "Gradient travel speed", 0.35D, 0.0D, 2.0D, 0.05D));
	private final BooleanSetting animate =
			register(new BooleanSetting("Animate", "Let the accent gradient travel", true));

	public ThemeModule() {
		super("Theme", "Accent colours, surfaces and gradient speed", Category.UTILITIES);
	}

	@Override
	public void onEnable() {
		apply();
	}

	@Override
	public void onDisable() {
		// Disabling the module restores the stock Ten Visuals palette.
		accentOne.reset();
		accentTwo.reset();
		windowColor.reset();
		panelColor.reset();
		borderColor.reset();
		textColor.reset();
		mutedColor.reset();
		subtleColor.reset();
		speed.reset();
		animate.reset();
		apply();
	}

	@Override
	public void onSettingsChanged() {
		apply();
	}

	/** Pushes every setting into the theme singleton. */
	private void apply() {
		ThemeManager theme = ThemeManager.getInstance();

		theme.setAccents(opaque(accentOne.get()), opaque(accentTwo.get()));
		theme.setBackground(opaque(windowColor.get()));
		theme.setPanelBackground(opaque(panelColor.get()));
		theme.setBorder(opaque(borderColor.get()));
		theme.setTextColor(opaque(textColor.get()));
		theme.setMutedTextColor(opaque(mutedColor.get()));
		theme.setSubtleTextColor(opaque(subtleColor.get()));
		theme.setAnimationSpeed(animate.get() ? speed.getFloat() : 0.0F);
	}

	/** Forces full alpha, keeping only the RGB the user picked. */
	private static int opaque(int color) {
		return 0xFF000000 | (color & 0x00FFFFFF);
	}
}
