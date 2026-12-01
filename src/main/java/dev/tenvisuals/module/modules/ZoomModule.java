package dev.tenvisuals.module.modules;

import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import net.minecraft.client.MinecraftClient;

/**
 * Zoom - narrows the field of view while enabled and restores it afterwards.
 *
 * <p>Like Fullbright this works through an existing vanilla option, so it needs no
 * renderer hooks: the FOV saved on enable is put back on disable, and the transition is
 * eased one step per client tick. The vanilla field of view option is an integer, so
 * the interpolation runs in whole degrees.
 */
public class ZoomModule extends Module {

	private final NumberSetting zoomFov =
			register(new NumberSetting("Zoom FOV", "Field of view while zoomed", 25.0D, 5.0D, 90.0D, 1.0D));
	private final NumberSetting speed =
			register(new NumberSetting("Speed", "Transition speed", 0.35D, 0.05D, 1.0D, 0.05D));
	private final BooleanSetting restore =
			register(new BooleanSetting("Restore", "Restore the previous FOV on disable", true));

	/** FOV saved when the module was enabled. */
	private Integer previousFov;

	/** Current interpolated FOV. */
	private double currentFov = 70.0D;

	public ZoomModule() {
		super("Zoom", "Smooth field of view zoom", Category.UTILITIES);
	}

	@Override
	public void onEnable() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.options == null) {
			return;
		}
		previousFov = client.options.getFov().getValue();
		currentFov = previousFov;
	}

	@Override
	public void onDisable() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.options == null) {
			return;
		}
		if (restore.get() && previousFov != null) {
			client.options.getFov().setValue(previousFov);
		}
		previousFov = null;
	}

	@Override
	public void onTick() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.options == null) {
			return;
		}

		double target = zoomFov.get();
		double step = Math.max(0.5D, speed.get() * 30.0D);
		if (currentFov < target) {
			currentFov = Math.min(target, currentFov + step);
		} else if (currentFov > target) {
			currentFov = Math.max(target, currentFov - step);
		}

		client.options.getFov().setValue((int) Math.round(currentFov));
	}
}
