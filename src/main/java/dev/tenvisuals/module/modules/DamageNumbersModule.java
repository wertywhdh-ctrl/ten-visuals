package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.TargetTracker;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Damage Numbers - floating damage readout over the entity you hit.
 *
 * <h2>How the damage is measured</h2>
 * The client is not told the damage of a hit directly, so the module watches the target
 * it hit: it records the health on attack, then compares the health on the following
 * ticks. The difference is the damage that landed, which includes crits and enchantments,
 * because it is the real health delta.
 *
 * <h2>How the numbers are drawn</h2>
 * The world position of every number is projected to screen space during the world pass
 * with {@code projection * position} and a perspective divide. The HUD pass then draws the
 * text through the normal 2D renderer, so the digits stay crisp instead of being stretched
 * by a world matrix.
 */
public class DamageNumbersModule extends Module {

	private static final Random RANDOM = new Random();

	/** Health difference below this is server jitter, not a hit. */
	private static final float MIN_DAMAGE = 0.05F;

	private final BooleanSetting showCrits =
			register(new BooleanSetting("Crits", "Highlight hits above 6 damage", true));
	private final BooleanSetting showHearts =
			register(new BooleanSetting("Hearts", "Show damage in hearts instead of HP", false));
	private final NumberSetting lifetime =
			register(new NumberSetting("Life time", "Lifetime in milliseconds", 900.0D, 300.0D, 2500.0D, 50.0D));
	private final NumberSetting rise =
			register(new NumberSetting("Rise", "Pixels the number floats up", 28.0D, 0.0D, 80.0D, 2.0D));
	private final NumberSetting scale =
			register(new NumberSetting("Scale", "Text scale", 1.1D, 0.6D, 2.0D, 0.05D));

	private final ColorSetting damageColor =
			register(new ColorSetting("Damage color", "Colour of normal hits", 0xFFFFFFFF));
	private final ColorSetting critColor =
			register(new ColorSetting("Crit color", "Colour of critical hits", 0xFFFFC24B));

	/** Numbers currently on screen. */
	private final List<Number> numbers = new ArrayList<>();

	/** Target being watched for a health drop. */
	private LivingEntity watched;
	private float watchedHealth;
	private int watchTicks;

	public DamageNumbersModule() {
		super("Damage Numbers", "Floating damage over the entity you hit", Category.VISUALS);
	}

	@Override
	public void onDisable() {
		numbers.clear();
		watched = null;
		watchTicks = 0;
	}

	// ------------------------------------------------------------------
	// Measuring the damage
	// ------------------------------------------------------------------

	@Override
	public void onAttack() {
		LivingEntity target = TargetTracker.current();
		if (target == null) {
			return;
		}
		watched = target;
		watchedHealth = target.getHealth();
		watchTicks = 15;
	}

	@Override
	public void onTick() {
		if (watched == null || watchTicks <= 0) {
			return;
		}

		watchTicks--;

		if (watched.isRemoved() || watched.getHealth() <= 0.0F) {
			watched = null;
			return;
		}

		float current = watched.getHealth();
		float damage = watchedHealth - current;

		if (damage > MIN_DAMAGE) {
			spawn(watched, damage);
			watchedHealth = current;
			watchTicks = 0;
		}
	}

	/** Creates one floating number above the entity. */
	private void spawn(LivingEntity target, float damage) {
		Number number = new Number();
		Vec3d pos = target.getPos();
		number.x = pos.x + (RANDOM.nextDouble() - 0.5D) * 0.5D;
		number.y = pos.y + target.getHeight() + 0.35D;
		number.z = pos.z + (RANDOM.nextDouble() - 0.5D) * 0.5D;
		number.damage = damage;
		number.crit = showCrits.get() && damage >= 6.0F;
		number.createdAt = System.currentTimeMillis();
		number.text = formatDamage(damage);

		numbers.add(number);
		while (numbers.size() > 64) {
			numbers.remove(0);
		}
	}

	private String formatDamage(float damage) {
		if (showHearts.get()) {
			float hearts = damage / 2.0F;
			return String.format(java.util.Locale.ROOT, "%.1f", hearts) + "в™Ґ";
		}
		return String.format(java.util.Locale.ROOT, "%.1f", damage);
	}

	// ------------------------------------------------------------------
	// Projecting to screen space
	// ------------------------------------------------------------------

	@Override
	public void onWorldRender(WorldRenderContext context) {
		if (numbers.isEmpty()) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null) {
			return;
		}

		Vec3d camera = context.camera().getPos();
		Matrix4f viewProjection = new Matrix4f(context.projectionMatrix())
				.mul(context.positionMatrix());

		float width = client.getWindow().getScaledWidth();
		float height = client.getWindow().getScaledHeight();

		for (Number number : numbers) {
			Vector4f point = new Vector4f(
					(float) (number.x - camera.x),
					(float) (number.y - camera.y),
					(float) (number.z - camera.z),
					1.0F);
			point.mul(viewProjection);

			if (point.w <= 0.0001F) {
				// Behind the camera: skip drawing instead of projecting to a mirror point.
				number.visible = false;
				continue;
			}

			float ndcX = point.x / point.w;
			float ndcY = point.y / point.w;

			number.screenX = (ndcX * 0.5F + 0.5F) * width;
			number.screenY = (0.5F - ndcY * 0.5F) * height;
			number.visible = ndcX > -1.2F && ndcX < 1.2F && ndcY > -1.2F && ndcY < 1.2F;
		}
	}

	// ------------------------------------------------------------------
	// Drawing on the HUD
	// ------------------------------------------------------------------

	@Override
	public void onRender(DrawContext context, float delta) {
		if (numbers.isEmpty()) {
			return;
		}

		long now = System.currentTimeMillis();
		long life = (long) lifetime.get();
		float textScale = (float) scale.get();
		float risePixels = (float) rise.get();

		Iterator<Number> iterator = numbers.iterator();
		while (iterator.hasNext()) {
			Number number = iterator.next();
			long age = now - number.createdAt;

			if (age >= life) {
				iterator.remove();
				continue;
			}
			if (!number.visible) {
				continue;
			}

			float progress = age / (float) life;
			float fade = 1.0F - progress;
			// Pop in: slightly larger at the start, settling to the base scale.
			float pop = 1.0F + 0.25F * (1.0F - Math.min(1.0F, progress * 4.0F));
			float y = number.screenY - risePixels * progress;

			int base = number.crit ? critColor.get() : damageColor.get();
			int color = Render2DUtil.setAlpha(base, (int) (((base >>> 24) & 0xFF) * fade));

			String text = number.crit ? number.text + "!" : number.text;
			float textWidth = Render2DUtil.textWidth(text) * textScale * pop;
			float drawX = number.screenX - textWidth / 2.0F;

			// A dark plate behind the digits keeps them readable over any background.
			Render2DUtil.roundedRect(context, drawX - 3.0F, y - 2.0F,
					textWidth + 6.0F, Render2DUtil.fontHeight() * textScale * pop + 4.0F,
					3.0F, Render2DUtil.setAlpha(0xFF000000, (int) (140 * fade)));

			Render2DUtil.drawText(context, text, drawX, y, textScale * pop, color);
		}
	}

	/** One damage number. */
	private static final class Number {
		double x;
		double y;
		double z;
		float damage;
		boolean crit;
		boolean visible;
		float screenX;
		float screenY;
		long createdAt;
		String text;
	}
}