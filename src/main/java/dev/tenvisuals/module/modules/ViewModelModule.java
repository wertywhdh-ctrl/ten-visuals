package dev.tenvisuals.module.modules;

import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Hand;
import org.joml.Quaternionf;

/**
 * View Model - custom first person item placement and swing animation.
 *
 * <p>The module itself only owns the settings; the actual transform is applied by
 * {@code HeldItemRendererMixin} at the head of {@code renderFirstPersonItem}, which
 * is the single place where both hands pass through with the equipped model matrix.
 *
 * <p>Offsets are expressed in percent of a block and mirrored for the off hand, so a
 * positive X moves the main hand right and the off hand left. The swing rotation is
 * driven by vanilla's own {@code swingProgress}, which keeps it in sync with the
 * attack animation instead of running a second timeline.
 */
public class ViewModelModule extends Module {

	/** Set on construction so the mixin can reach the settings without a cast chain. */
	private static ViewModelModule instance;

	private final NumberSetting offsetX =
			register(new NumberSetting("Offset X", "Sideways offset, percent of a block", 0.0D, -100.0D, 100.0D, 1.0D));
	private final NumberSetting offsetY =
			register(new NumberSetting("Offset Y", "Vertical offset, percent of a block", 0.0D, -100.0D, 100.0D, 1.0D));
	private final NumberSetting offsetZ =
			register(new NumberSetting("Offset Z", "Forward offset, percent of a block", 0.0D, -100.0D, 100.0D, 1.0D));
	private final NumberSetting swingAngle =
			register(new NumberSetting("Swing angle", "Tilt while swinging, in degrees", 18.0D, 0.0D, 45.0D, 1.0D));
	private final BooleanSetting animateSwing =
			register(new BooleanSetting("Swing anim", "Tilt the item while swinging", true));
	private final BooleanSetting bob =
			register(new BooleanSetting("Bob", "Slight bobbing while moving", false));

	public ViewModelModule() {
		super("View Model", "Custom first person item animations", Category.VISUALS);
		instance = this;
	}

	/** The live module, or {@code null} before the module manager registered it. */
	public static ViewModelModule instance() {
		return instance;
	}

	/**
	 * Applies the configured placement and animation to the first person matrix.
	 * Called from the mixin; safe to call every frame.
	 */
	public void applyFirstPersonTransforms(MatrixStack matrices, Hand hand, float swingProgress,
										   PlayerEntity player) {
		float side = hand == Hand.OFF_HAND ? -1.0F : 1.0F;

		float x = side * offsetX.getFloat() / 100.0F;
		float y = offsetY.getFloat() / 100.0F;
		float z = offsetZ.getFloat() / 100.0F;
		if (x != 0.0F || y != 0.0F || z != 0.0F) {
			matrices.translate(x, y, z);
		}

		if (animateSwing.get() && swingProgress > 0.0F) {
			float degrees = (float) Math.sin(swingProgress * Math.PI) * swingAngle.getFloat();
			matrices.multiply(new Quaternionf().rotateX((float) Math.toRadians(-degrees)));
			matrices.multiply(new Quaternionf().rotateY((float) Math.toRadians(degrees * 0.3F)));
		}

		if (bob.get() && player != null) {
			double horizontalSpeed = Math.hypot(player.getVelocity().x, player.getVelocity().z);
			float amplitude = (float) Math.min(0.02D, horizontalSpeed * 0.01D);
			if (amplitude > 0.0F) {
				double phase = System.currentTimeMillis() / 120.0D;
				matrices.translate(0.0F, amplitude * (float) Math.sin(phase), 0.0F);
			}
		}
	}
}