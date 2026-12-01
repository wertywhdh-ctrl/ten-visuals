package dev.tenvisuals.module.modules;

import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Quaternionf;

/**
 * Item Physics - lays dropped items flat and lets them spin.
 *
 * <p>The module owns the settings only; the transform is applied by
 * {@code ItemEntityRendererMixin} at the head of {@code render}, which is the single
 * method every dropped stack passes through.
 *
 * <p>Values are deliberately conservative: the vanilla renderer still applies its own
 * rotation and bobbing inside that method, so this is an extra transform layered on
 * top rather than a replacement of the vanilla animation.
 */
public class ItemPhysicsModule extends Module {

	private static ItemPhysicsModule instance;

	private final BooleanSetting layFlat =
			register(new BooleanSetting("Lay flat", "Tilt items onto the ground", true));
	private final NumberSetting tilt =
			register(new NumberSetting("Tilt", "How far to tilt, in degrees", 90.0D, 0.0D, 90.0D, 5.0D));
	private final NumberSetting spin =
			register(new NumberSetting("Spin", "Rotation speed, degrees per second", 45.0D, 0.0D, 360.0D, 5.0D));
	private final NumberSetting lift =
			register(new NumberSetting("Lift", "Raise items off the floor, in percent of a block", 8.0D, 0.0D, 30.0D, 1.0D));

	public ItemPhysicsModule() {
		super("Item Physics", "Dropped items lie flat and spin", Category.VISUALS);
		instance = this;
	}

	/** The live module, or {@code null} before the module manager registered it. */
	public static ItemPhysicsModule instance() {
		return instance;
	}

	/** Applies the configured transform to one dropped item. */
	public void applyTransforms(MatrixStack matrices) {
		if (matrices == null) {
			return;
		}

		float liftAmount = lift.getFloat() / 100.0F;
		if (liftAmount > 0.0F) {
			matrices.translate(0.0F, liftAmount, 0.0F);
		}

		if (layFlat.get()) {
			float degrees = tilt.getFloat();
			if (degrees > 0.0F) {
				matrices.multiply(new Quaternionf().rotateX((float) Math.toRadians(-degrees)));
			}
		}

		float speed = spin.getFloat();
		if (speed > 0.0F) {
			double seconds = (System.currentTimeMillis() % 1_000_000L) / 1000.0D;
			float angle = (float) ((seconds * speed) % 360.0D);
			matrices.multiply(new Quaternionf().rotateY((float) Math.toRadians(angle)));
		}
	}
}