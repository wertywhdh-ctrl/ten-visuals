package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.TargetTracker;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Render2DUtil;
import dev.tenvisuals.render.Render3DUtil;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/**
 * Target ESP - heavy, layered highlight of the entity under the crosshair.
 *
 * <p>Three independent styles can run together, each with its own colour:
 * <ul>
 *   <li><b>Box</b> - a double shell plus corner brackets, so the outline reads as a
 *       solid bracket frame instead of thin hairlines</li>
 *   <li><b>Ghost</b> - three stacked translucent shells, a bright top gradient,
 *       wireframe edges and drifting ectoplasm sheets</li>
 *   <li><b>Amethyst</b> - twelve crystal shards orbiting the target at different
 *       heights plus a spinning ring of small crystals at the base</li>
 * </ul>
 *
 * <p>Rainbow mode sweeps the hue of everything at once. All geometry is emitted in
 * one pass per style after translating the matrix stack by {@code -camera.getPos()}.
 */
public class TargetEspModule extends Module {

	/** Corner bracket arm length, in blocks. */
	private static final double BRACKET = 0.22D;

	private final BooleanSetting boxStyle =
			register(new BooleanSetting("Box", "Double shell with corner brackets", true));
	private final BooleanSetting ghostStyle =
			register(new BooleanSetting("Ghost", "Layered translucent shells", true));
	private final BooleanSetting amethystStyle =
			register(new BooleanSetting("Amethyst", "Orbiting crystal shards", true));
	private final BooleanSetting brackets =
			register(new BooleanSetting("Brackets", "Corner brackets on the box", true));
	private final BooleanSetting rainbow =
			register(new BooleanSetting("Rainbow", "Cycle the colours over time", false));

	private final ColorSetting boxColor =
			register(new ColorSetting("Box color", "Colour of the box shell", 0xFF6C5CE7));
	private final ColorSetting ghostColor =
			register(new ColorSetting("Ghost color", "Colour of the shells", 0xCC4D8DFF));
	private final ColorSetting amethystColor =
			register(new ColorSetting("Amethyst color", "Colour of the shards", 0xFFB388FF));

	private final NumberSetting intensity =
			register(new NumberSetting("Intensity", "Overall brightness", 1.0D, 0.3D, 2.0D, 0.1D));

	public TargetEspModule() {
		super("Target ESP", "Heavy layered highlight of the crosshair target", Category.VISUALS);
	}

	@Override
	public void onWorldRender(WorldRenderContext context) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.world == null || client.player == null) {
			return;
		}

		LivingEntity target = TargetTracker.current();
		if (target == null) {
			return;
		}

		MatrixStack matrices = context.matrixStack();
		Vec3d camera = context.camera().getPos();
		Box box = target.getBoundingBox();

		matrices.push();
		matrices.translate(-camera.x, -camera.y, -camera.z);
		Matrix4f matrix = matrices.peek().getPositionMatrix();

		float time = (System.currentTimeMillis() % 1_000_000L) / 1000.0F;
		float power = (float) intensity.get();

		Render3DUtil.setup();
		try {
			if (boxStyle.get()) {
				drawBox(matrix, box, time, colour(boxColor.get(), time), power);
			}
			if (ghostStyle.get()) {
				drawGhost(matrix, box, time, colour(ghostColor.get(), time), power);
			}
			if (amethystStyle.get()) {
				drawAmethyst(matrix, box, time, colour(amethystColor.get(), time), power);
			}
		} finally {
			Render3DUtil.restore();
		}

		matrices.pop();
	}

	// ------------------------------------------------------------------
	// Box: double shell + corner brackets
	// ------------------------------------------------------------------

	private void drawBox(Matrix4f matrix, Box box, float time, int baseColor, float power) {
		float pulse = 0.75F + 0.25F * (float) Math.sin(time * 3.0F);

		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.LINES);

		// Outer shell, slightly expanded, dimmer.
		int outer = multiplyAlpha(baseColor, 0.45F * pulse * power);
		edges(buffer, matrix, expand(box, 0.03D), outer);

		// Inner shell, on the hitbox itself, brighter.
		int inner = multiplyAlpha(baseColor, 0.95F * power);
		edges(buffer, matrix, box, inner);

		if (brackets.get()) {
			// Corner brackets on the expanded shell: three arms per corner.
			int arm = multiplyAlpha(baseColor, pulse * power);
			bracketArms(buffer, matrix, expand(box, 0.03D), arm);
		}

		Render3DUtil.draw(buffer);
	}

	/** All twelve edges of a box. */
	private static void edges(BufferBuilder buffer, Matrix4f matrix, Box b, int color) {
		edge(buffer, matrix, b.minX, b.minY, b.minZ, b.maxX, b.minY, b.minZ, color);
		edge(buffer, matrix, b.maxX, b.minY, b.minZ, b.maxX, b.minY, b.maxZ, color);
		edge(buffer, matrix, b.maxX, b.minY, b.maxZ, b.minX, b.minY, b.maxZ, color);
		edge(buffer, matrix, b.minX, b.minY, b.maxZ, b.minX, b.minY, b.minZ, color);

		edge(buffer, matrix, b.minX, b.maxY, b.minZ, b.maxX, b.maxY, b.minZ, color);
		edge(buffer, matrix, b.maxX, b.maxY, b.minZ, b.maxX, b.maxY, b.maxZ, color);
		edge(buffer, matrix, b.maxX, b.maxY, b.maxZ, b.minX, b.maxY, b.maxZ, color);
		edge(buffer, matrix, b.minX, b.maxY, b.maxZ, b.minX, b.maxY, b.minZ, color);

		edge(buffer, matrix, b.minX, b.minY, b.minZ, b.minX, b.maxY, b.minZ, color);
		edge(buffer, matrix, b.maxX, b.minY, b.minZ, b.maxX, b.maxY, b.minZ, color);
		edge(buffer, matrix, b.maxX, b.minY, b.maxZ, b.maxX, b.maxY, b.maxZ, color);
		edge(buffer, matrix, b.minX, b.minY, b.maxZ, b.minX, b.maxY, b.maxZ, color);
	}

	/** Three short arms at every corner, which makes the frame read as brackets. */
	private static void bracketArms(BufferBuilder buffer, Matrix4f matrix, Box b, int color) {
		double[] xs = {b.minX, b.maxX};
		double[] ys = {b.minY, b.maxY};
		double[] zs = {b.minZ, b.maxZ};

		for (double x : xs) {
			for (double y : ys) {
				for (double z : zs) {
					double dx = x == b.minX ? BRACKET : -BRACKET;
					double dy = y == b.minY ? BRACKET : -BRACKET;
					double dz = z == b.minZ ? BRACKET : -BRACKET;

					edge(buffer, matrix, x, y, z, x + dx, y, z, color);
					edge(buffer, matrix, x, y, z, x, y + dy, z, color);
					edge(buffer, matrix, x, y, z, x, y, z + dz, color);
				}
			}
		}
	}

	// ------------------------------------------------------------------
	// Ghost: three shells + gradient + wireframe + ectoplasm
	// ------------------------------------------------------------------

	private static void drawGhost(Matrix4f matrix, Box box, float time, int baseColor, float power) {
		float pulse = 0.7F + 0.3F * (float) Math.sin(time * 2.2F + 1.1F);

		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.QUADS);

		// Three nested shells: the further out, the fainter.
		shell(buffer, matrix, expand(box, 0.02D), multiplyAlpha(baseColor, 0.62F * pulse * power));
		shell(buffer, matrix, expand(box, 0.10D), multiplyAlpha(baseColor, 0.30F * pulse * power));
		shell(buffer, matrix, expand(box, 0.20D), multiplyAlpha(baseColor, 0.13F * pulse * power));

		// Ectoplasm: thin sheets drifting upwards around the target.
		for (int i = 0; i < 6; i++) {
			double angle = time * 0.8 + i * (Math.PI / 3.0);
			double radius = 0.35 + 0.12 * Math.sin(time * 1.3 + i);
			double cx = (box.minX + box.maxX) / 2.0 + Math.cos(angle) * radius;
			double cz = (box.minZ + box.maxZ) / 2.0 + Math.sin(angle) * radius;
			double base = box.minY + ((time * 0.35 + i * 0.17) % 1.0) * (box.maxY - box.minY);
			double w = 0.09;
			double h = 0.16;
			int sheet = multiplyAlpha(baseColor, 0.35F * power);

			quad(buffer, matrix, cx - w, base, cz, cx + w, base, cz,
					cx + w, base + h, cz, cx - w, base + h, cz, sheet);
			quad(buffer, matrix, cx, base, cz - w, cx, base, cz + w,
					cx, base + h, cz + w, cx, base + h, cz - w, sheet);
		}

		Render3DUtil.draw(buffer);

		// Wireframe on the middle shell keeps the silhouette readable.
		BufferBuilder wire = Render3DUtil.begin(VertexFormat.DrawMode.LINES);
		edges(wire, matrix, expand(box, 0.10D), multiplyAlpha(baseColor, 0.55F * power));
		Render3DUtil.draw(wire);
	}

	/** Six faces of a box with a brighter top, so the shell has a gradient. */
	private static void shell(BufferBuilder buffer, Matrix4f matrix, Box b, int color) {
		int top = multiplyAlpha(color, 1.35F);
		int side = color;
		int bottom = multiplyAlpha(color, 0.6F);

		quad(buffer, matrix, b.minX, b.minY, b.minZ, b.maxX, b.minY, b.minZ,
				b.maxX, b.maxY, b.minZ, b.minX, b.maxY, b.minZ, side);
		quad(buffer, matrix, b.maxX, b.minY, b.maxZ, b.minX, b.minY, b.maxZ,
				b.minX, b.maxY, b.maxZ, b.maxX, b.maxY, b.maxZ, side);
		quad(buffer, matrix, b.minX, b.minY, b.maxZ, b.minX, b.minY, b.minZ,
				b.minX, b.maxY, b.minZ, b.minX, b.maxY, b.maxZ, side);
		quad(buffer, matrix, b.maxX, b.minY, b.minZ, b.maxX, b.minY, b.maxZ,
				b.maxX, b.maxY, b.maxZ, b.maxX, b.maxY, b.minZ, side);
		quad(buffer, matrix, b.minX, b.maxY, b.minZ, b.maxX, b.maxY, b.minZ,
				b.maxX, b.maxY, b.maxZ, b.minX, b.maxY, b.maxZ, top);
		quad(buffer, matrix, b.minX, b.minY, b.maxZ, b.maxX, b.minY, b.maxZ,
				b.maxX, b.minY, b.minZ, b.minX, b.minY, b.minZ, bottom);
	}

	// ------------------------------------------------------------------
	// Amethyst: twelve shards + spinning base ring
	// ------------------------------------------------------------------

	private static void drawAmethyst(Matrix4f matrix, Box box, float time, int baseColor, float power) {
		double centerX = (box.minX + box.maxX) / 2.0;
		double centerZ = (box.minZ + box.maxZ) / 2.0;
		double radius = Math.max(0.5, (box.maxX - box.minX) * 0.85);
		double bottom = box.minY;
		double height = box.maxY - box.minY;

		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.TRIANGLES);

		// Twelve shards orbiting at different heights and sizes.
		for (int i = 0; i < 12; i++) {
			double angle = time * 0.85 + i * (Math.PI / 6.0);
			double orbit = radius * (0.85 + 0.15 * Math.sin(time * 0.9 + i));
			double x = centerX + Math.cos(angle) * orbit;
			double z = centerZ + Math.sin(angle) * orbit;
			double y = bottom + 0.08 + Math.abs(Math.sin(time * 1.4 + i * 0.7)) * (height * 0.75);
			double shardHeight = 0.22 + 0.16 * Math.abs(Math.sin(time * 1.1 + i));
			float half = (float) (0.045 + 0.02 * Math.sin(i * 1.7));

			int bright = multiplyAlpha(baseColor, (0.75F + 0.25F * (float) Math.sin(time * 2.0F + i)) * power);

			triangle(buffer, matrix, x - half, y, z, x + half, y, z, x, y + shardHeight, z, bright);
			// A second, rotated blade gives each shard volume.
			triangle(buffer, matrix, x, y, z - half, x, y, z + half,
					x, y + shardHeight, z, multiplyAlpha(bright, 0.7F));
		}

		// Base ring of small crystals, spinning the other way.
		for (int i = 0; i < 12; i++) {
			double angle = -time * 1.35 + i * (Math.PI / 6.0);
			double x = centerX + Math.cos(angle) * (radius * 0.55);
			double z = centerZ + Math.sin(angle) * (radius * 0.55);
			double y = bottom + 0.03;
			float half = 0.03F;
			int dim = multiplyAlpha(baseColor, 0.5F * power);

			triangle(buffer, matrix, x - half, y, z, x + half, y, z, x, y + 0.14, z, dim);
		}

		Render3DUtil.draw(buffer);
	}

	// ------------------------------------------------------------------
	// Primitives and helpers
	// ------------------------------------------------------------------

	private static void edge(BufferBuilder buffer, Matrix4f matrix,
							 double x0, double y0, double z0,
							 double x1, double y1, double z1, int color) {
		Render3DUtil.vertex(buffer, matrix, x0, y0, z0, color);
		Render3DUtil.vertex(buffer, matrix, x1, y1, z1, color);
	}

	private static void quad(BufferBuilder buffer, Matrix4f matrix,
							 double ax, double ay, double az,
							 double bx, double by, double bz,
							 double cx, double cy, double cz,
							 double dx, double dy, double dz, int color) {
		Render3DUtil.vertex(buffer, matrix, ax, ay, az, color);
		Render3DUtil.vertex(buffer, matrix, bx, by, bz, color);
		Render3DUtil.vertex(buffer, matrix, cx, cy, cz, color);
		Render3DUtil.vertex(buffer, matrix, dx, dy, dz, color);
	}

	private static void triangle(BufferBuilder buffer, Matrix4f matrix,
								 double ax, double ay, double az,
								 double bx, double by, double bz,
								 double cx, double cy, double cz, int color) {
		Render3DUtil.vertex(buffer, matrix, ax, ay, az, color);
		Render3DUtil.vertex(buffer, matrix, bx, by, bz, color);
		Render3DUtil.vertex(buffer, matrix, cx, cy, cz, color);
	}

	/** Builds a box grown by {@code amount} on every axis. */
	private static Box expand(Box box, double amount) {
		return new Box(
				box.minX - amount, box.minY - amount, box.minZ - amount,
				box.maxX + amount, box.maxY + amount, box.maxZ + amount);
	}

	/** Scales the alpha channel of a packed ARGB colour. */
	private static int multiplyAlpha(int color, float factor) {
		int alpha = (int) (((color >>> 24) & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
		return (alpha << 24) | (color & 0x00FFFFFF);
	}

	/** Applies the rainbow sweep when it is enabled. */
	private int colour(int base, float time) {
		if (!rainbow.get()) {
			return base;
		}
		int hue = (int) ((time * 90.0F) % 360.0F);
		int rgb = java.awt.Color.HSBtoRGB(hue / 360.0F, 0.75F, 1.0F);
		return (base & 0xFF000000) | (rgb & 0x00FFFFFF);
	}
}