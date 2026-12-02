package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.TargetTracker;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Target ESP - two switchable styles for the entity under the crosshair.
 *
 * <h2>Ghosts</h2>
 * Three to six glowing orbs orbit the target on a spiral that climbs from its feet to
 * its head, each one dragging a tail of shrinking, fading billboards. Every billboard is
 * built from the camera rotation, so the glow always faces the viewer.
 *
 * <h2>Amethyst</h2>
 * Two rings of elongated crystal shards spin in opposite directions, one at the waist
 * and one near the shoulders with an opposite tilt. Each shard is a translucent octahedron
 * with glowing edges. While the target is being hit ({@code hurtTime > 0}) the whole ring
 * expands and flashes.
 *
 * <p>Positions are interpolated with {@code getLerpedPos(delta)} and translated by the
 * camera position, so nothing jitters between ticks. Render state is restored in a
 * {@code finally} block, so the rest of the world and the HUD are unaffected.
 */
public class TargetEspModule extends Module {

	private final BooleanSetting ghosts =
			register(new BooleanSetting("Ghosts", "Orbiting souls with trails", true));
	private final BooleanSetting amethyst =
			register(new BooleanSetting("Amethyst", "Two spinning crystal rings", true));

	private final NumberSetting ghostCount =
			register(new NumberSetting("Ghosts count", "How many orbs orbit the target", 4.0D, 3.0D, 6.0D, 1.0D));
	private final NumberSetting trail =
			register(new NumberSetting("Trail", "Tail segments per orb", 6.0D, 0.0D, 10.0D, 1.0D));
	private final NumberSetting shards =
			register(new NumberSetting("Shards", "Crystals per ring", 6.0D, 3.0D, 10.0D, 1.0D));

	private final BooleanSetting rainbow =
			register(new BooleanSetting("Rainbow", "Cycle the colours over time", false));

	private final ColorSetting ghostColor =
			register(new ColorSetting("Ghost color", "Colour of the orbs", 0xFF9BE7FF));
	private final ColorSetting amethystColor =
			register(new ColorSetting("Amethyst color", "Colour of the crystals", 0xFFB388FF));

	private final NumberSetting intensity =
			register(new NumberSetting("Intensity", "Overall brightness", 1.0D, 0.3D, 2.0D, 0.1D));

	public TargetEspModule() {
		super("Target ESP", "Ghosts or amethyst rings around the target", Category.VISUALS);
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

		float delta = context.tickCounter().getTickDelta(false);
		Vec3d camera = context.camera().getPos();
		Vec3d center = target.getLerpedPos(delta);
		Box box = target.getBoundingBox();

		float time = (System.currentTimeMillis() % 1_000_000L) / 1000.0F;
		float power = (float) intensity.get();
		float flash = target.hurtTime > 0
				? Math.min(1.0F, target.hurtTime / 6.0F)
				: 0.0F;

		Quaternionf cameraRotation = new Quaternionf(context.camera().getRotation());
		Vector3f right = new Vector3f(1.0F, 0.0F, 0.0F).rotate(cameraRotation);
		Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F).rotate(cameraRotation);

		double height = Math.max(0.6, box.maxY - box.minY);
		double bottom = box.minY;
		double radius = Math.max(0.55, (box.maxX - box.minX) * 0.75);

		MatrixStack matrices = context.matrixStack();
		matrices.push();
		matrices.translate(-camera.x, -camera.y, -camera.z);
		Matrix4f matrix = matrices.peek().getPositionMatrix();

		Render3DUtil.setup();
		try {
			if (ghosts.get()) {
				drawGhosts(matrix, center, bottom, height, radius, time, delta,
						right, up, colour(ghostColor.get(), time), power);
			}
			if (amethyst.get()) {
				drawAmethyst(matrix, center, bottom, height, radius, time,
						shards.getInt(), colour(amethystColor.get(), time), power, flash);
			}
		} finally {
			Render3DUtil.restore();
		}

		matrices.pop();
	}

	// ------------------------------------------------------------------
	// Ghosts: orbs on a spiral with fading tails
	// ------------------------------------------------------------------

	private void drawGhosts(Matrix4f matrix, Vec3d center, double bottom, double height,
							double radius, float time, float delta, Vector3f right, Vector3f up,
							int baseColor, float power) {
		int count = ghostCount.getInt();
		int tail = trail.getInt();

		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.TRIANGLES);

		for (int i = 0; i < count; i++) {
			double phase = time * 1.15 + i * (Math.PI * 2.0 / count);

			// Tail first, so the bright head is drawn last.
			for (int t = tail; t >= 1; t--) {
				double behind = phase - t * 0.10;
				double x = center.x + Math.cos(behind) * radius;
				double z = center.z + Math.sin(behind) * radius;
				double y = bottom + 0.25 + (Math.sin(behind * 0.6 + i) * 0.5 + 0.5) * height;

				float shrink = 1.0F - (t / (float) (tail + 1));
				float size = 0.075F * shrink;
				int color = multiplyAlpha(baseColor, 0.5F * shrink * power);
				billboard(buffer, matrix, x, y, z, size, right, up, color, color);
			}

			// Head.
			double x = center.x + Math.cos(phase) * radius;
			double z = center.z + Math.sin(phase) * radius;
			double y = bottom + 0.25 + (Math.sin(phase * 0.6 + i) * 0.5 + 0.5) * height;
			float pulse = 0.85F + 0.15F * (float) Math.sin(time * 4.0F + i);

			int core = multiplyAlpha(baseColor, 1.0F * pulse * power);
			int halo = multiplyAlpha(baseColor, 0.35F * power);

			// Soft halo, then a bright core.
			billboard(buffer, matrix, x, y, z, 0.16F * pulse, right, up, halo, withAlpha(halo, 0.0F));
			billboard(buffer, matrix, x, y, z, 0.045F * pulse, right, up, core, withAlpha(core, 0.0F));
		}

		Render3DUtil.draw(buffer);
	}

	/** One camera-facing quad, bright in the middle and transparent at the rim. */
	private static void billboard(BufferBuilder buffer, Matrix4f matrix,
								  double x, double y, double z, float size,
								  Vector3f right, Vector3f up,
								  int centerColor, int edgeColor) {
		float rx = right.x * size;
		float ry = right.y * size;
		float rz = right.z * size;
		float ux = up.x * size;
		float uy = up.y * size;
		float uz = up.z * size;

		// Triangle fan: centre, then the four corners.
		Render3DUtil.vertex(buffer, matrix, x, y, z, centerColor);

		Render3DUtil.vertex(buffer, matrix, x - rx - ux, y - ry - uy, z - rz - uz, edgeColor);
		Render3DUtil.vertex(buffer, matrix, x + rx - ux, y + ry - uy, z + rz - uz, edgeColor);
		Render3DUtil.vertex(buffer, matrix, x, y, z, centerColor);

		Render3DUtil.vertex(buffer, matrix, x + rx - ux, y + ry - uy, z + rz - uz, edgeColor);
		Render3DUtil.vertex(buffer, matrix, x + rx + ux, y + ry + uy, z + rz + uz, edgeColor);
		Render3DUtil.vertex(buffer, matrix, x, y, z, centerColor);

		Render3DUtil.vertex(buffer, matrix, x + rx + ux, y + ry + uy, z + rz + uz, edgeColor);
		Render3DUtil.vertex(buffer, matrix, x - rx + ux, y - ry + uy, z - rz + uz, edgeColor);
		Render3DUtil.vertex(buffer, matrix, x, y, z, centerColor);

		Render3DUtil.vertex(buffer, matrix, x - rx + ux, y - ry + uy, z - rz + uz, edgeColor);
		Render3DUtil.vertex(buffer, matrix, x - rx - ux, y - ry - uy, z - rz - uz, edgeColor);
		Render3DUtil.vertex(buffer, matrix, x, y, z, centerColor);
	}

	// ------------------------------------------------------------------
	// Amethyst: two rings of octahedral shards
	// ------------------------------------------------------------------

	private static void drawAmethyst(Matrix4f matrix, Vec3d center, double bottom, double height,
									 double radius, float time, int count, int baseColor, float power,
									 float flash) {
		float scale = 1.0F + flash * 0.35F;
		float brightness = 1.0F + flash * 0.8F;

		BufferBuilder fill = Render3DUtil.begin(VertexFormat.DrawMode.TRIANGLES);
		BufferBuilder edges = Render3DUtil.begin(VertexFormat.DrawMode.LINES);

		// Lower ring: waist height, spinning one way.
		ring(fill, edges, matrix, center, bottom + height * 0.45, radius,
				count, time * 1.1F, 0.0F, scale, baseColor, power * brightness);

		// Upper ring: near the shoulders, spinning the other way, tilted.
		ring(fill, edges, matrix, center, bottom + height * 0.85, radius * 0.78,
				Math.max(3, count - 1), -time * 1.45F, 0.55F, scale * 0.85F,
				baseColor, power * brightness * 0.9F);

		Render3DUtil.draw(fill);
		Render3DUtil.draw(edges);
	}

	private static void ring(BufferBuilder fill, BufferBuilder edges, Matrix4f matrix,
							 Vec3d center, double y, double radius,
							 int count, float rotation, float tilt,
							 float scale, int baseColor, float power) {
		for (int i = 0; i < count; i++) {
			double angle = rotation + i * (Math.PI * 2.0 / count);
			double x = center.x + Math.cos(angle) * radius;
			double z = center.z + Math.sin(angle) * radius;
			double yy = y + Math.sin(angle * 2.0 + tilt) * radius * 0.18;

			crystal(fill, edges, matrix, x, yy, z, angle, scale, baseColor, power);
		}
	}

	/** One translucent octahedron with glowing edges. */
	private static void crystal(BufferBuilder fill, BufferBuilder edges, Matrix4f matrix,
								double x, double y, double z, double angle,
								float scale, int baseColor, float power) {
		float width = 0.10F * scale;
		float half = 0.20F * scale;
		float tip = 0.34F * scale;

		// Four equator vertices, rotated so the shard points along its radius.

		double[] eqX = new double[4];
		double[] eqZ = new double[4];
		for (int i = 0; i < 4; i++) {
			double a = angle + i * (Math.PI / 2.0);
			eqX[i] = x + Math.cos(a) * width;
			eqZ[i] = z + Math.sin(a) * width;
		}

		double topY = y + tip;
		double bottomY = y - half;

		int topColor = multiplyAlpha(baseColor, 0.55F * power);
		int bottomColor = multiplyAlpha(baseColor, 0.25F * power);
		int glowEdge = multiplyAlpha(baseColor, 1.0F * power);

		// Eight faces: two fans, one to the top apex and one to the bottom apex.
		for (int i = 0; i < 4; i++) {
			int next = (i + 1) % 4;

			Render3DUtil.vertex(fill, matrix, x, topY, z, topColor);
			Render3DUtil.vertex(fill, matrix, eqX[i], y, eqZ[i], topColor);
			Render3DUtil.vertex(fill, matrix, eqX[next], y, eqZ[next], topColor);

			Render3DUtil.vertex(fill, matrix, x, bottomY, z, bottomColor);
			Render3DUtil.vertex(fill, matrix, eqX[next], y, eqZ[next], bottomColor);
			Render3DUtil.vertex(fill, matrix, eqX[i], y, eqZ[i], bottomColor);

			// Glowing edges: apex to equator on both cones.
			Render3DUtil.vertex(edges, matrix, x, topY, z, glowEdge);
			Render3DUtil.vertex(edges, matrix, eqX[i], y, eqZ[i], glowEdge);

			Render3DUtil.vertex(edges, matrix, x, bottomY, z, glowEdge);
			Render3DUtil.vertex(edges, matrix, eqX[i], y, eqZ[i], glowEdge);

			// Equator ring.
			Render3DUtil.vertex(edges, matrix, eqX[i], y, eqZ[i], glowEdge);
			Render3DUtil.vertex(edges, matrix, eqX[next], y, eqZ[next], glowEdge);
		}
	}

	// ------------------------------------------------------------------
	// Helpers
	// ------------------------------------------------------------------

	private static int multiplyAlpha(int color, float factor) {
		int alpha = (int) (((color >>> 24) & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
		return (alpha << 24) | (color & 0x00FFFFFF);
	}

	private static int withAlpha(int color, float factor) {
		return multiplyAlpha(color, factor);
	}

	private int colour(int base, float time) {
		if (!rainbow.get()) {
			return base;
		}
		int hue = (int) ((time * 90.0F) % 360.0F);
		int rgb = java.awt.Color.HSBtoRGB(hue / 360.0F, 0.72F, 1.0F);
		return (base & 0xFF000000) | (rgb & 0x00FFFFFF);
	}
}