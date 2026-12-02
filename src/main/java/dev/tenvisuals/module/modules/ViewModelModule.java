package dev.tenvisuals.module.modules;

import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Hand;
import org.joml.Quaternionf;

/**
 * View Model - per-hand placement, rotation and scale of the first person item.
 *
 * <p>The transform is applied in a fixed order that keeps the item on screen no matter
 * how the sliders are set:
 * <ol>
 *   <li>translate - moves the hand in view space</li>
 *   <li>rotate X, Y, Z - orients it</li>
 *   <li>swing tilt - animated by vanilla's own {@code swingProgress}</li>
 *   <li>scale - applied last, so scaling never amplifies the translation</li>
 * </ol>
 *
 * <p>Right and left hands are configured independently, which is what the main hand and
 * the off hand map onto. Values are conservative by default, so enabling the module
 * without touching the sliders leaves the vanilla view model untouched.
 */
public class ViewModelModule extends Module {

	/** Set on construction so the mixin can reach the settings without a cast chain. */
	private static ViewModelModule instance;

	// Right hand (main hand).
	private final NumberSetting rightX =
			register(new NumberSetting("Right X", "Right hand sideways offset", 0.0D, -2.0D, 2.0D, 0.05D));
	private final NumberSetting rightY =
			register(new NumberSetting("Right Y", "Right hand vertical offset", 0.0D, -2.0D, 2.0D, 0.05D));
	private final NumberSetting rightZ =
			register(new NumberSetting("Right Z", "Right hand forward offset", 0.0D, -2.0D, 2.0D, 0.05D));
	private final NumberSetting rightRotX =
			register(new NumberSetting("Right rot X", "Right hand pitch", 0.0D, -180.0D, 180.0D, 5.0D));
	private final NumberSetting rightRotY =
			register(new NumberSetting("Right rot Y", "Right hand yaw", 0.0D, -180.0D, 180.0D, 5.0D));
	private final NumberSetting rightRotZ =
			register(new NumberSetting("Right rot Z", "Right hand roll", 0.0D, -180.0D, 180.0D, 5.0D));
	private final NumberSetting rightScale =
			register(new NumberSetting("Right scale", "Right hand size", 1.0D, 0.1D, 2.0D, 0.05D));

	// Left hand (off hand).
	private final NumberSetting leftX =
			register(new NumberSetting("Left X", "Left hand sideways offset", 0.0D, -2.0D, 2.0D, 0.05D));
	private final NumberSetting leftY =
			register(new NumberSetting("Left Y", "Left hand vertical offset", 0.0D, -2.0D, 2.0D, 0.05D));
	private final NumberSetting leftZ =
			register(new NumberSetting("Left Z", "Left hand forward offset", 0.0D, -2.0D, 2.0D, 0.05D));
	private final NumberSetting leftRotX =
			register(new NumberSetting("Left rot X", "Left hand pitch", 0.0D, -180.0D, 180.0D, 5.0D));
	private final NumberSetting leftRotY =
			register(new NumberSetting("Left rot Y", "Left hand yaw", 0.0D, -180.0D, 180.0D, 5.0D));
	private final NumberSetting leftRotZ =
			register(new NumberSetting("Left rot Z", "Left hand roll", 0.0D, -180.0D, 180.0D, 5.0D));
	private final NumberSetting leftScale =
			register(new NumberSetting("Left scale", "Left hand size", 1.0D, 0.1D, 2.0D, 0.05D));

	private final BooleanSetting animateSwing =
			register(new BooleanSetting("Swing anim", "Tilt the item while swinging", true));
	private final NumberSetting swingAngle =
			register(new NumberSetting("Swing angle", "Tilt while swinging, in degrees", 16.0D, 0.0D, 45.0D, 1.0D));

	public ViewModelModule() {
		super("View Model", "Per-hand first person placement and rotation", Category.VISUALS);
		instance = this;
	}

	/** The live module, or {@code null} before the module manager registered it. */
	public static ViewModelModule instance() {
		return instance;
	}

	/**
	 * Applies the configured transform to the first person matrix. Called from the mixin
	 * at the head of {@code HeldItemRenderer.renderFirstPersonItem}, so it runs before the
	 * item model is rendered.
	 */
	public void applyFirstPersonTransforms(MatrixStack matrices, Hand hand, float swingProgress,
										   PlayerEntity player) {
		boolean mainHand = hand == Hand.MAIN_HAND;

		float x = (float) (mainHand ? rightX.get() : leftX.get());
		float y = (float) (mainHand ? rightY.get() : leftY.get());
		float z = (float) (mainHand ? rightZ.get() : leftZ.get());
		float rotX = (float) (mainHand ? rightRotX.get() : leftRotX.get());
		float rotY = (float) (mainHand ? rightRotY.get() : leftRotY.get());
		float rotZ = (float) (mainHand ? rightRotZ.get() : leftRotZ.get());
		float scale = (float) (mainHand ? rightScale.get() : leftScale.get());

		// 1. Translation.
		if (x != 0.0F || y != 0.0F || z != 0.0F) {
			matrices.translate(x, y, z);
		}

		// 2. Orientation, applied one axis at a time so each slider is predictable.
		if (rotX != 0.0F) {
			matrices.multiply(new Quaternionf().rotateX((float) Math.toRadians(rotX)));
		}
		if (rotY != 0.0F) {
			matrices.multiply(new Quaternionf().rotateY((float) Math.toRadians(rotY)));
		}
		if (rotZ != 0.0F) {
			matrices.multiply(new Quaternionf().rotateZ((float) Math.toRadians(rotZ)));
		}

		// 3. Swing tilt, driven by vanilla's progress so it stays in sync.
		if (animateSwing.get() && swingProgress > 0.0F) {
			float degrees = (float) Math.sin(swingProgress * Math.PI) * swingAngle.getFloat();
			if (degrees != 0.0F) {
				matrices.multiply(new Quaternionf().rotateX((float) Math.toRadians(-degrees)));
				matrices.multiply(new Quaternionf().rotateY((float) Math.toRadians(degrees * 0.25F)));
			}
		}

		// 4. Scale last: scaling first would multiply the translation as well.
		if (scale != 1.0F && scale > 0.0F) {
			matrices.scale(scale, scale, scale);
		}
	}
}