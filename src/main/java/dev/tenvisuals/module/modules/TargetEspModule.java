package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.TargetTracker;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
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
 * Target ESP - marks the entity under the crosshair with a world-space effect.
 *
 * <p>Three styles can be combined, each with its own colour:
 * <ul>
 *   <li><b>Box</b> - the twelve edges of the entity's bounding box</li>
 *   <li><b>Ghost</b> - six translucent faces, a soft shimmering silhouette</li>
 *   <li><b>Amethyst</b> - crystal shards orbiting the target, animated over time</li>
 * </ul>
 *
 * <p>Rainbow mode sweeps the hue of all three at once. Everything is drawn in the
 * {@code AFTER_ENTITIES} pass with the camera translation applied, so the effect
 * sits exactly over the target and follows it without any per-frame bookkeeping.
 */
public class TargetEspModule extends Module {

	private final BooleanSetting boxStyle =
			register(new BooleanSetting("Box", "Edges of the bounding box", true));
	private final BooleanSetting ghostStyle =
			register(new BooleanSetting("Ghost", "Translucent silhouette faces", true));
	private final BooleanSetting amethystStyle =
			register(new BooleanSetting("Amethyst", "Orbiting crystal shards", true));
	private final BooleanSetting rainbow =
			register(new BooleanSetting("Rainbow", "Cycle the colours over time", false));

	private final ColorSetting boxColor =
			register(new ColorSetting("Box color", "Colour of the box edges", 0xFF6C5CE7));
	private final ColorSetting ghostColor =
			register(new ColorSetting("Ghost color", "Colour of the silhouette", 0x884D8DFF));
	private final ColorSetting amethystColor =
			register(new ColorSetting("Amethyst color", "Colour of the shards", 0xFFB388FF));

	public TargetEspModule() {
		super("Target ESP", "Highlights the entity under the crosshair", Category.VISUALS);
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

		Render3DUtil.setup();
		try {
			if (boxStyle.get()) {
				drawBox(matrix, box, colour(boxColor.get(), time));
			}
			if (ghostStyle.get()) {
				drawGhost(matrix, box, time, colour(ghostColor.get(), time));
			}
			if (amethystStyle.get()) {
				drawAmethyst(matrix, box, time, colour(amethystColor.get(), time));
			}
		} finally {
			Render3DUtil.restore();
		}

		matrices.pop();
	}

	// ------------------------------------------------------------------
	// Styles
	// ------------------------------------------------------------------

	/** The twelve edges of the bounding box. */
	private static void drawBox(Matrix4f matrix, Box box, int color) {
		double x0 = box.minX;
		double y0 = box.minY;
		double z0 = box.minZ;
		double x1 = box.maxX;
		double y1 = box.maxY;
		double z1 = box.maxZ;

		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.LINES);
		// Bottom rectangle.
		edge(buffer, matrix, x0, y0, z0, x1, y0, z0, color);
		edge(buffer, matrix, x1, y0, z0, x1, y0, z1, color);
		edge(buffer, matrix, x1, y0, z1, x0, y0, z1, color);
		edge(buffer, matrix, x0, y0, z1, x0, y0, z0, color);
		// Top rectangle.
		edge(buffer, matrix, x0, y1, z0, x1, y1, z0, color);
		edge(buffer, matrix, x1, y1, z0, x1, y1, z1, color);
		edge(buffer, matrix, x1, y1, z1, x0, y1, z1, color);
		edge(buffer, matrix, x0, y1, z1, x0, y1, z0, color);
		// Verticals.
		edge(buffer, matrix, x0, y0, z0, x0, y1, z0, color);
		edge(buffer, matrix, x1, y0, z0, x1, y1, z0, color);
		edge(buffer, matrix, x1, y0, z1, x1, y1, z1, color);
		edge(buffer, matrix, x0, y0, z1, x0, y1, z1, color);
		Render3DUtil.draw(buffer);
	}

	/** Six translucent faces, pulsing gently so the silhouette shimmers. */
	private static void drawGhost(Matrix4f matrix, Box box, float time, int color) {
		float pulse = 0.65F + 0.35F * (float) Math.sin(time * 2.4F);
		int tinted = multiplyAlpha(color, pulse);

		double x0 = box.minX;
		double y0 = box.minY;
		double z0 = box.minZ;
		double x1 = box.maxX;
		double y1 = box.maxY;
		double z1 = box.maxZ;

		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.QUADS);
		quad(buffer, matrix, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, tinted);
		quad(buffer, matrix, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, tinted);
		quad(buffer, matrix, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, tinted);
		quad(buffer, matrix, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, tinted);
		quad(buffer, matrix, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, tinted);
		quad(buffer, matrix, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, tinted);
		Render3DUtil.draw(buffer);
	}

	/** Crystal shards orbiting the target, bobbing up and down. */
	private static void drawAmethyst(Matrix4f matrix, Box box, float time, int color) {
		double centerX = (box.minX + box.maxX) / 2.0;
		double centerZ = (box.minZ + box.maxZ) / 2.0;
		double radius = Math.max(0.45, (box.maxX - box.minX) * 0.8);
		double baseY = box.minY + 0.15;

		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.TRIANGLES);
		for (int i = 0; i < 8; i++) {
			double angle = time * 0.9 + i * (Math.PI / 4.0);
			double x = centerX + Math.cos(angle) * radius;
			double z = centerZ + Math.sin(angle) * radius;
			double y = baseY + Math.abs(Math.sin(time * 1.6 + i)) * 0.5;
			double height = 0.3 + Math.abs(Math.sin(time + i)) * 0.15;
			float half = 0.055F;

			Render3DUtil.vertex(buffer, matrix, x - half, y, z, color);
			Render3DUtil.vertex(buffer, matrix, x + half, y, z, color);
			Render3DUtil.vertex(buffer, matrix, x, y + height, z, color);
		}
		Render3DUtil.draw(buffer);
	}

	// ------------------------------------------------------------------
	// Helpers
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