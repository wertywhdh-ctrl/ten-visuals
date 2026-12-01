package dev.tenvisuals.module.modules;

import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import net.minecraft.client.MinecraftClient;

/**
 * Fullbright - lifts the world light level instead of patching the renderer.
 *
 * <p>Vanilla clamps the gamma option to 0..1; raising the field beyond that is picked
 * up by the lightmap and brightens every block without any mixin. The original value
 * is restored when the module is switched off.
 */
public class FullbrightModule extends Module {

	private final BooleanSetting remember =
			register(new BooleanSetting("Remember", "Restore the previous brightness", true));
	private final NumberSetting brightness =
			register(new NumberSetting("Level", "World brightness multiplier", 10.0D, 1.0D, 16.0D, 0.5D));

	/** Gamma value saved when the module was enabled. */
	private Double previousGamma;

	public FullbrightModule() {
		super("Fullbright", "See in the dark", Category.VISUALS);
	}

	@Override
	public void onEnable() {
		apply();
	}

	@Override
	public void onSettingsChanged() {
		if (isEnabled()) {
			apply();
		}
	}

	@Override
	public void onDisable() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.options == null) {
			return;
		}
		if (remember.get() && previousGamma != null) {
			client.options.getGamma().setValue(previousGamma);
		} else {
			client.options.getGamma().setValue(1.0D);
		}
		previousGamma = null;
	}

	/** Pushes the configured brightness into the gamma option. */
	private void apply() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.options == null) {
			return;
		}
		if (previousGamma == null) {
			previousGamma = client.options.getGamma().getValue();
		}
		client.options.getGamma().setValue(brightness.get());
	}
}
