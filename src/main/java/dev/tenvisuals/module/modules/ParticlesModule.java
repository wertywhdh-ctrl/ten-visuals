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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Particles - a small self contained particle system for combat and idle effects.
 *
 * <p>Everything is procedural: no PNG textures, so nothing can crash with a missing
 * file. Each particle is a camera facing billboard built from the camera rotation, and
 * the shape is chosen from the enabled templates.
 *
 * <p>Physics runs once per client tick: gravity pulls the particle down, a non air block
 * at its position bounces it and damps the velocity, and the alpha and size decay with
 * the remaining lifetime.
 *
 * <p>Triggers: {@code On hit} bursts at the crosshair target, {@code On move} leaves a
 * trail while the player is moving, {@code Ambient} spawns slow drifting motes around the
 * player.
 */
public class ParticlesModule extends Module {

	/** Particle shapes. */
	private static final int ORB = 0;
	private static final int STAR = 1;
	private static final int HEART = 2;
	private static final int SPARK = 3;
	private static final int SNOWFLAKE = 4;

	private static final Random RANDOM = new Random();

	/** Live particles, in world coordinates. */
	private final List<Particle> particles = new ArrayList<>();

	// Triggers.
	private final BooleanSetting onHit =
			register(new BooleanSetting("On hit", "Burst at the entity you hit", true));
	private final BooleanSetting onMove =
			register(new BooleanSetting("On move", "Trail while you run or jump", true));
	private final BooleanSetting ambient =
			register(new BooleanSetting("Ambient", "Slow motes floating around you", false));

	// Shapes.
	private final BooleanSetting orbs =
			register(new BooleanSetting("Orbs", "Glowing soft dots", true));
	private final BooleanSetting stars =
			register(new BooleanSetting("Stars", "Four pointed stars", true));
	private final BooleanSetting hearts =
			register(new BooleanSetting("Hearts", "Little hearts", false));
	private final BooleanSetting sparks =
			register(new BooleanSetting("Sparks", "Streaks along the velocity", true));
	private final BooleanSetting snowflakes =
			register(new BooleanSetting("Snowflakes", "Six armed crosses", false));

	// Tuning.
	private final NumberSetting amount =
			register(new NumberSetting("Amount", "Particles per burst", 12.0D, 2.0D, 40.0D, 1.0D));
	private final NumberSetting lifeTime =
			register(new NumberSetting("Life time", "Lifetime in ticks", 26.0D, 8.0D, 90.0D, 1.0D));
	private final NumberSetting speed =
			register(new NumberSetting("Speed", "Initial spread speed", 0.18D, 0.02D, 0.6D, 0.01D));
	private final NumberSetting gravity =
			register(new NumberSetting("Gravity", "Downward pull per tick", 0.045D, 0.0D, 0.2D, 0.005D));
	private final ColorSetting color =
			register(new ColorSetting("Color", "Particle colour", 0xFFB388FF));

	/** Ticks since the last ambient spawn attempt. */
	private int ambientCooldown;

	public ParticlesModule() {
		super("Particles", "Custom billboard particles with physics", Category.VISUALS);
	}

	@Override
	public void onDisable() {
		particles.clear();
	}

	// ------------------------------------------------------------------
	// Spawning
	// ------------------------------------------------------------------

	@Override
	public void onAttack() {
		if (!onHit.get()) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.player == null) {
			return;
		}

		LivingEntity target = TargetTracker.current();
		Vec3d origin = target != null
				? target.getPos().add(0.0D, target.getHeight() * 0.5D, 0.0D)
				: client.player.getPos().add(0.0D, 1.0D, 0.0D);

		spawnBurst(origin, amount.getInt(), 1.0D);
	}

	@Override
	public void onTick() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.player == null || client.world == null) {
			return;
		}

		updateParticles(client.world);

		Vec3d velocity = client.player.getVelocity();
		double horizontal = Math.hypot(velocity.x, velocity.z);

		if (onMove.get() && horizontal > 0.06D) {
			Vec3d feet = client.player.getPos();
			spawnBurst(feet.add(0.0D, 0.15D, 0.0D), 2, 0.35D);
		}

		if (ambient.get()) {
			ambientCooldown--;
			if (ambientCooldown <= 0) {
				ambientCooldown = 4;
				Vec3d around = client.player.getPos().add(
						(RANDOM.nextDouble() - 0.5D) * 2.4D,
						0.4D + RANDOM.nextDouble() * 1.6D,
						(RANDOM.nextDouble() - 0.5D) * 2.4D);
				spawnBurst(around, 1, 0.12D);
			}
		}
	}

	/** Emits {@code count} particles at {@code origin}. */
	private void spawnBurst(Vec3d origin, int count, double speedScale) {
		int shape = pickShape();
		if (shape < 0) {
			return;
		}

		double spread = speed.get() * speedScale;
		int lifetime = Math.max(4, lifeTime.getInt());

		for (int i = 0; i < count; i++) {
			double vx = (RANDOM.nextDouble() - 0.5D) * 2.0D * spread;
			double vy = RANDOM.nextDouble() * spread * 1.4D;
			double vz = (RANDOM.nextDouble() - 0.5D) * 2.0D * spread;

			Particle particle = new Particle();
			particle.x = origin.x + (RANDOM.nextDouble() - 0.5D) * 0.35D;
			particle.y = origin.y + (RANDOM.nextDouble() - 0.5D) * 0.35D;
			particle.z = origin.z + (RANDOM.nextDouble() - 0.5D) * 0.35D;
			particle.vx = vx;
			particle.vy = vy;
			particle.vz = vz;
			particle.life = lifetime;
			particle.lifeMax = lifetime;
			particle.size = 0.045D + RANDOM.nextDouble() * 0.05D;
			particle.shape = shape;
			particle.color = color.get();

			particles.add(particle);
		}

		// Hard cap so a long session cannot grow without bound.
		while (particles.size() > 512) {
			particles.remove(0);
		}
	}

	/** Picks a shape from the enabled templates, or -1 when all are off. */
	private int pickShape() {
		List<Integer> enabled = new ArrayList<>(5);
		if (orbs.get()) {
			enabled.add(ORB);
		}
		if (stars.get()) {
			enabled.add(STAR);
		}
		if (hearts.get()) {
			enabled.add(HEART);
		}
		if (sparks.get()) {
			enabled.add(SPARK);
		}
		if (snowflakes.get()) {
			enabled.add(SNOWFLAKE);
		}
		if (enabled.isEmpty()) {
			return -1;
		}
		return enabled.get(RANDOM.nextInt(enabled.size()));
	}

	// ------------------------------------------------------------------
	// Physics
	// ------------------------------------------------------------------

	private void updateParticles(World world) {
		double pull = gravity.get();

		Iterator<Particle> iterator = particles.iterator();
		while (iterator.hasNext()) {
			Particle particle = iterator.next();
			particle.life--;
			if (particle.life <= 0) {
				iterator.remove();
				continue;
			}

			particle.vy -= pull;

			double nextX = particle.x + particle.vx;
			double nextY = particle.y + particle.vy;
			double nextZ = particle.z + particle.vz;

			// Bounce off a solid block, so particles do not sink into the floor.
			if (!isAir(world, nextX, nextY, nextZ)) {
				particle.vy = -particle.vy * 0.35D;
				particle.vx *= 0.55D;
				particle.vz *= 0.55D;
				nextY = particle.y + particle.vy;
				if (!isAir(world, nextX, nextY, nextZ)) {
					iterator.remove();
					continue;
				}
			}

			particle.x = nextX;
			particle.y = nextY;
			particle.z = nextZ;
		}
	}

	private static boolean isAir(World world, double x, double y, double z) {
		try {
			BlockPos pos = new BlockPos(
					(int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
			return world.getBlockState(pos).isAir();
		} catch (Throwable throwable) {
			return true;
		}
	}

	// ------------------------------------------------------------------
	// Rendering
	// ------------------------------------------------------------------

	@Override
	public void onWorldRender(WorldRenderContext context) {
		if (particles.isEmpty()) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.world == null) {
			return;
		}

		Vec3d camera = context.camera().getPos();
		Quaternionf rotation = new Quaternionf(context.camera().getRotation());
		Vector3f right = new Vector3f(1.0F, 0.0F, 0.0F).rotate(rotation);
		Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F).rotate(rotation);

		MatrixStack matrices = context.matrixStack();
		matrices.push();
		matrices.translate(-camera.x, -camera.y, -camera.z);
		Matrix4f matrix = matrices.peek().getPositionMatrix();

		Render3DUtil.setup();
		try {
			for (Particle particle : particles) {
				float fade = particle.life / (float) particle.lifeMax;
				float size = (float) (particle.size * (0.4F + 0.6F * fade));
				int tint = multiplyAlpha(particle.color, fade);

				switch (particle.shape) {
					case STAR -> drawStar(matrix, particle, size, right, up, tint);
					case HEART -> drawHeart(matrix, particle, size, right, up, tint);
					case SPARK -> drawSpark(matrix, particle, size, right, up, tint);
					case SNOWFLAKE -> drawSnowflake(matrix, particle, size, right, up, tint);
					default -> drawOrb(matrix, particle, size, right, up, tint);
				}
			}
		} finally {
			Render3DUtil.restore();
		}

		matrices.pop();
	}

	/** Soft glowing dot: bright centre, transparent rim. */
	private static void drawOrb(Matrix4f matrix, Particle p, float size,
								Vector3f right, Vector3f up, int color) {
		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.TRIANGLES);
		billboardFan(buffer, matrix, p, size, right, up, color);
		Render3DUtil.draw(buffer);
	}

	/** Four pointed star: two thin crossed blades. */
	private static void drawStar(Matrix4f matrix, Particle p, float size,
								 Vector3f right, Vector3f up, int color) {
		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.TRIANGLES);
		blade(buffer, matrix, p, size * 1.6F, size * 0.22F, 0.0F, right, up, color);
		blade(buffer, matrix, p, size * 1.6F, size * 0.22F, 90.0F, right, up, color);
		Render3DUtil.draw(buffer);
	}

	/** Heart: two lobes plus a point below. */
	private static void drawHeart(Matrix4f matrix, Particle p, float size,
								  Vector3f right, Vector3f up, int color) {
		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.TRIANGLES);
		blade(buffer, matrix, p, size * 1.2F, size * 0.9F, 45.0F, right, up, color);
		blade(buffer, matrix, p, size * 1.2F, size * 0.9F, -45.0F, right, up, color);
		triangle(buffer, matrix, p, right, up,
				-size * 1.1F, size * 0.7F,
				size * 1.1F, size * 0.7F,
				0.0F, -size * 1.5F, color);
		Render3DUtil.draw(buffer);
	}

	/** Spark: a streak stretched along the particle's own velocity. */
	private static void drawSpark(Matrix4f matrix, Particle p, float size,
								  Vector3f right, Vector3f up, int color) {
		float length = (float) Math.min(0.35D, Math.hypot(p.vx, Math.hypot(p.vy, p.vz)) * 6.0D);
		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.TRIANGLES);
		blade(buffer, matrix, p, size * 0.5F + length, size * 0.18F, 90.0F, right, up, color);
		Render3DUtil.draw(buffer);
	}

	/** Snowflake: three crossed blades. */
	private static void drawSnowflake(Matrix4f matrix, Particle p, float size,
									  Vector3f right, Vector3f up, int color) {
		BufferBuilder buffer = Render3DUtil.begin(VertexFormat.DrawMode.TRIANGLES);
		for (int i = 0; i < 3; i++) {
			blade(buffer, matrix, p, size * 1.6F, size * 0.16F, i * 60.0F, right, up, color);
		}
		Render3DUtil.draw(buffer);
	}

	// ------------------------------------------------------------------
	// Billboards
	// ------------------------------------------------------------------

	/** Quad made of four triangles, bright in the middle and transparent at the rim. */
	private static void billboardFan(BufferBuilder buffer, Matrix4f matrix, Particle p,
									 float size, Vector3f right, Vector3f up, int color) {
		int edge = multiplyAlpha(color, 0.0F);
		float rx = right.x * size;
		float ry = right.y * size;
		float rz = right.z * size;
		float ux = up.x * size;
		float uy = up.y * size;
		float uz = up.z * size;

		float[][] corners = {
				{-rx - ux, -ry - uy, -rz - uz},
				{rx - ux, ry - uy, rz - uz},
				{rx + ux, ry + uy, rz + uz},
				{-rx + ux, -ry + uy, -rz + uz}
		};

		for (int i = 0; i < 4; i++) {
			float[] a = corners[i];
			float[] b = corners[(i + 1) % 4];
			Render3DUtil.vertex(buffer, matrix, p.x, p.y, p.z, color);
			Render3DUtil.vertex(buffer, matrix, p.x + a[0], p.y + a[1], p.z + a[2], edge);
			Render3DUtil.vertex(buffer, matrix, p.x + b[0], p.y + b[1], p.z + b[2], edge);
		}
	}

	/** One thin rectangle rotated inside the billboard plane. */
	private static void blade(BufferBuilder buffer, Matrix4f matrix, Particle p,
							  float halfLength, float halfWidth, float angleDegrees,
							  Vector3f right, Vector3f up, int color) {
		double radians = Math.toRadians(angleDegrees);
		float cs = (float) Math.cos(radians);
		float sn = (float) Math.sin(radians);

		// Rotated basis inside the camera plane.
		float lx = right.x * cs + up.x * sn;
		float ly = right.y * cs + up.y * sn;
		float lz = right.z * cs + up.z * sn;

		float wx = up.x * cs - right.x * sn;
		float wy = up.y * cs - right.y * sn;
		float wz = up.z * cs - right.z * sn;

		float[] l = {lx * halfLength, ly * halfLength, lz * halfLength};
		float[] w = {wx * halfWidth, wy * halfWidth, wz * halfWidth};

		int edge = multiplyAlpha(color, 0.15F);
		int core = color;

		Render3DUtil.vertex(buffer, matrix, p.x - l[0] - w[0], p.y - l[1] - w[1], p.z - l[2] - w[2], edge);
		Render3DUtil.vertex(buffer, matrix, p.x - l[0] + w[0], p.y - l[1] + w[1], p.z - l[2] + w[2], edge);
		Render3DUtil.vertex(buffer, matrix, p.x + l[0] + w[0], p.y + l[1] + w[1], p.z + l[2] + w[2], edge);

		Render3DUtil.vertex(buffer, matrix, p.x - l[0] - w[0], p.y - l[1] - w[1], p.z - l[2] - w[2], edge);
		Render3DUtil.vertex(buffer, matrix, p.x + l[0] + w[0], p.y + l[1] + w[1], p.z + l[2] + w[2], edge);
		Render3DUtil.vertex(buffer, matrix, p.x + l[0] - w[0], p.y + l[1] - w[1], p.z + l[2] - w[2], edge);

		// A slightly smaller, brighter inner quad gives the shape a core.
		float coreScale = 0.45F;
		Render3DUtil.vertex(buffer, matrix,
				p.x - l[0] * coreScale + w[0] * coreScale,
				p.y - l[1] * coreScale + w[1] * coreScale,
				p.z - l[2] * coreScale + w[2] * coreScale, core);
		Render3DUtil.vertex(buffer, matrix,
				p.x + l[0] * coreScale + w[0] * coreScale,
				p.y + l[1] * coreScale + w[1] * coreScale,
				p.z + l[2] * coreScale + w[2] * coreScale, core);
		Render3DUtil.vertex(buffer, matrix,
				p.x + l[0] * coreScale - w[0] * coreScale,
				p.y + l[1] * coreScale - w[1] * coreScale,
				p.z + l[2] * coreScale - w[2] * coreScale, core);
	}

	/** Triangle in the billboard plane from three 2D offsets. */
	private static void triangle(BufferBuilder buffer, Matrix4f matrix, Particle p,
								 Vector3f right, Vector3f up,
								 float ax, float ay, float bx, float by,
								 float cx, float cy, int color) {
		Render3DUtil.vertex(buffer, matrix,
				p.x + right.x * ax + up.x * ay,
				p.y + right.y * ax + up.y * ay,
				p.z + right.z * ax + up.z * ay, color);
		Render3DUtil.vertex(buffer, matrix,
				p.x + right.x * bx + up.x * by,
				p.y + right.y * bx + up.y * by,
				p.z + right.z * bx + up.z * by, color);
		Render3DUtil.vertex(buffer, matrix,
				p.x + right.x * cx + up.x * cy,
				p.y + right.y * cx + up.y * cy,
				p.z + right.z * cx + up.z * cy, color);
	}

	private static int multiplyAlpha(int color, float factor) {
		int alpha = (int) (((color >>> 24) & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
		return (alpha << 24) | (color & 0x00FFFFFF);
	}

	/** One particle. Mutable and pooled only by the enclosing list. */
	private static final class Particle {
		double x;
		double y;
		double z;
		double vx;
		double vy;
		double vz;
		double size;
		int life;
		int lifeMax;
		int shape;
		int color;
	}
}