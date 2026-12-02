package dev.tenvisuals.module.modules;

import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Render2DUtil;
import dev.tenvisuals.render.Render3DUtil;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.EggItem;
import net.minecraft.item.EnderPearlItem;
import net.minecraft.item.ExperienceBottleItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SnowballItem;
import net.minecraft.item.TridentItem;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Matrix4f;

/**
 * Trajectory - predicted flight path of the projectile in your hand.
 *
 * <p>The simulation is the vanilla one: each step applies drag (0.99), gravity (0.05) and
 * moves the point by the velocity. The launch speed depends on the item and, for a bow, on
 * how far it is drawn. The path is drawn as a fading line strip in world space, and the
 * point where it hits a block gets a small cross.
 *
 * <p>Working entirely client side, it cannot know about wind charges or elytra boosts, so
 * those are not predicted.
 */
public class TrajectoryModule extends Module {

	/** Number of simulation steps; roughly three seconds of flight. */
	private static final int STEPS = 110;

	private final BooleanSetting showImpact =
			register(new BooleanSetting("Impact", "Mark where the path hits a block", true));
	private final NumberSetting lifetime =
			register(new NumberSetting("Length", "Portion of the path to draw", 1.0D, 0.2D, 1.0D, 0.05D));

	private final ColorSetting color =
			register(new ColorSetting("Color", "Colour of the path", 0xFF8AB4FF));

	public TrajectoryModule() {
		super("Trajectory", "Predicted flight path of the held projectile", Category.VISUALS);
	}

	@Override
	public void onWorldRender(WorldRenderContext context) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.player == null || client.world == null) {
			return;
		}

		ClientPlayerEntity player = client.player;
		World world = client.world;

		ItemStack stack = player.getMainHandStack();
		double speed = launchSpeed(player, stack);
		if (speed <= 0.0D) {
			return;
		}

		Vec3d direction = player.getRotationVector();
		Vec3d position = player.getEyePos().add(direction.multiply(0.35D));
		Vec3d velocity = direction.multiply(speed);

		int steps = (int) Math.max(10, STEPS * lifetime.get());

		Matrix4f matrix;
		MatrixStack matrices = context.matrixStack();
		Vec3d camera = context.camera().getPos();
		matrices.push();
		matrices.translate(-camera.x, -camera.y, -camera.z);
		matrix = matrices.peek().getPositionMatrix();

		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.LINES);

		Vec3d impact = null;
		Vec3d previous = position;

		for (int i = 0; i < steps; i++) {
			velocity = velocity.multiply(0.99D);
			velocity = velocity.add(0.0D, -0.05D, 0.0D);

			Vec3d next = position.add(velocity);

			if (!isAir(world, next)) {
				impact = position;
				break;
			}

			// Fade the line out along its length.
			float progress = i / (float) steps;
			int segment = multiplyAlpha(color.get(), 0.9F * (1.0F - progress * 0.85F));

			Render3DUtil.vertex(buffer, matrix, previous.x, previous.y, previous.z, segment);
			Render3DUtil.vertex(buffer, matrix, next.x, next.y, next.z, segment);

			previous = next;
			position = next;
		}

		Render3DUtil.draw(buffer);

		if (impact != null && showImpact.get()) {
			drawImpact(matrix, impact, color.get());
		}

		matrices.pop();
	}

	/** Small cross at the impact point, drawn on all three planes. */
	private void drawImpact(Matrix4f matrix, Vec3d at, int color) {
		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.LINES);
		int tint = multiplyAlpha(color, 0.9F);
		double size = 0.12D;

		Render3DUtil.vertex(buffer, matrix, at.x - size, at.y, at.z, tint);
		Render3DUtil.vertex(buffer, matrix, at.x + size, at.y, at.z, tint);
		Render3DUtil.vertex(buffer, matrix, at.x, at.y - size, at.z, tint);
		Render3DUtil.vertex(buffer, matrix, at.x, at.y + size, at.z, tint);
		Render3DUtil.vertex(buffer, matrix, at.x, at.y, at.z - size, tint);
		Render3DUtil.vertex(buffer, matrix, at.x, at.y, at.z + size, tint);

		Render3DUtil.draw(buffer);
	}

	/**
	 * Launch speed for the held item, or 0 when nothing in hand can be predicted.
	 * The bow value mirrors vanilla: a fully drawn bow reaches 3.0 blocks per tick.
	 */
	private static double launchSpeed(ClientPlayerEntity player, ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return 0.0D;
		}

		Item item = stack.getItem();

		if (item instanceof BowItem) {
			if (!player.isUsingItem()) {
				return 0.0D;
			}
			float charge = Math.min(1.0F, player.getItemUseTime() / 20.0F);
			return 3.0D * charge * charge;
		}

		if (item instanceof CrossbowItem) {
			return 3.15D;
		}

		if (item instanceof TridentItem) {
			return 2.5D;
		}

		if (item instanceof SnowballItem || item instanceof EggItem
				|| item instanceof EnderPearlItem || item instanceof ExperienceBottleItem) {
			return 1.5D;
		}

		return 0.0D;
	}

	private static boolean isAir(World world, Vec3d point) {
		try {
			BlockPos pos = new BlockPos(
					(int) Math.floor(point.x), (int) Math.floor(point.y), (int) Math.floor(point.z));
			return world.getBlockState(pos).isAir();
		} catch (Throwable throwable) {
			return true;
		}
	}

	private static int multiplyAlpha(int color, float factor) {
		int alpha = (int) (((color >>> 24) & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
		return (alpha << 24) | (color & 0x00FFFFFF);
	}
}