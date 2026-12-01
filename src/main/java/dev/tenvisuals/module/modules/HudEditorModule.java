package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudLayout;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;

/**
 * HUD Editor - the colour and layout editor for the floating HUD cards.
 *
 * <p>Its settings are push-only: every change is written straight into the
 * {@link HudSettings} singleton that the cards read while drawing, so an edit is
 * visible on the very next frame. The {@code Move layout} toggle is the drag mode of
 * {@link HudLayout}, which decides whether cards can be dragged with the mouse while
 * the ClickGUI is open.
 */
public class HudEditorModule extends Module {

	private final BooleanSetting moveLayout =
			register(new BooleanSetting("Move layout", "Drag the HUD cards with the mouse", false));
	private final ColorSetting backgroundColor =
			register(new ColorSetting("Background", "Card background color", 0xFF14151C));
	private final ColorSetting borderColor =
			register(new ColorSetting("Border", "Card outline color", 0xFF1F212C));
	private final ColorSetting textColor =
			register(new ColorSetting("Text", "Primary HUD text color", 0xFFFFFFFF));
	private final ColorSetting mutedColor =
			register(new ColorSetting("Muted", "Secondary HUD text color", 0xFFA8AAB8));
	private final BooleanSetting useThemeAccent =
			register(new BooleanSetting("Theme accent", "Follow the animated menu theme", true));
	private final ColorSetting accentColor =
			register(new ColorSetting("Accent", "HUD accent when Theme accent is off", 0xFF6C5CE7));
	private final ColorSetting accentTwoColor =
			register(new ColorSetting("Accent 2", "Second accent stop for bars", 0xFF4D8DFF));
	private final NumberSetting opacity =
			register(new NumberSetting("Opacity", "Card opacity", 0.96D, 0.2D, 1.0D, 0.02D));
	private final NumberSetting scale =
			register(new NumberSetting("Scale", "Card scale", 1.0D, 0.6D, 1.6D, 0.05D));
	private final NumberSetting radius =
			register(new NumberSetting("Radius", "Card corner radius", 6.0D, 0.0D, 14.0D, 1.0D));
	private final BooleanSetting shadow =
			register(new BooleanSetting("Shadow", "Draw a soft shadow behind the cards", true));

	public HudEditorModule() {
		super("HUD Editor", "HUD colours, scale and layout", Category.HUD);
	}

	@Override
	public void onEnable() {
		apply();
	}

	@Override
	public void onDisable() {
		// Switching the editor off restores the stock HUD palette and stops dragging.
		HudLayout.get().setDragMode(false);
		backgroundColor.reset();
		borderColor.reset();
		textColor.reset();
		mutedColor.reset();
		useThemeAccent.reset();
		accentColor.reset();
		accentTwoColor.reset();
		opacity.reset();
		scale.reset();
		radius.reset();
		shadow.reset();
		apply();
	}

	@Override
	public void onSettingsChanged() {
		apply();
	}

	/** Pushes every setting into the shared HUD style. */
	private void apply() {
		HudSettings settings = HudSettings.get();

		settings.setBackground(opaque(backgroundColor.get()));
		settings.setBorder(opaque(borderColor.get()));
		settings.setText(opaque(textColor.get()));
		settings.setMuted(opaque(mutedColor.get()));
		settings.setUseThemeAccent(useThemeAccent.get());
		settings.setAccent(opaque(accentColor.get()));
		settings.setAccentTwo(opaque(accentTwoColor.get()));
		settings.setOpacity(opacity.getFloat());
		settings.setScale(scale.getFloat());
		settings.setRadius(radius.getFloat());
		settings.setShadow(shadow.get());

		// The drag toggle only means something while the GUI is open, so it is applied
		// live and cleared when this module is switched off.
		HudLayout.get().setDragMode(moveLayout.get());
	}

	/** Forces full alpha, keeping only the RGB the user picked. */
	private static int opaque(int color) {
		return 0xFF000000 | (color & 0x00FFFFFF);
	}
}
