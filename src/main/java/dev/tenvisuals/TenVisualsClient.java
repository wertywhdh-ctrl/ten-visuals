package dev.tenvisuals;

import dev.tenvisuals.config.ConfigManager;
import dev.tenvisuals.gui.ClickMenuScreen;
import dev.tenvisuals.hud.HudLayout;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.ModuleManager;
import dev.tenvisuals.theme.ThemeManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Client entrypoint for Ten Visuals.
 *
 * <p>Wires up the architecture:
 * <ul>
 *   <li>{@link ModuleManager} - module registry, ticked and rendered here</li>
 *   <li>{@link ClickMenuScreen} - opened with Right Shift</li>
 *   <li>{@link HudRenderCallback} - draws the floating HUD cards, including behind the
 *       ClickGUI so they can be dragged while the HUD editor is open</li>
 * </ul>
 */
public class TenVisualsClient implements ClientModInitializer {

	/** Namespace kept as {@code tenvisuals} so the bundled shader assets stay valid. */
	public static final String MOD_ID = "tenvisuals";

	/** Registered keybind; Right Shift in the vanilla controls screen. */
	private static KeyBinding openGuiKey;

	/** Previous attack-key state, used to detect the rising edge for HitMarker. */
	private boolean attackWasDown;

	@Override
	public void onInitializeClient() {
		ModuleManager.getInstance().registerDefaults();

		// Restore the saved module states, settings and HUD layout, then make sure every
		// floating card has a layout slot even on a fresh install.
		ConfigManager.load();
		for (Module module : ModuleManager.getInstance().getModules()) {
			HudLayout.get().register(module.hudId(), module.hudAnchor());
		}
		ConfigManager.save();

		registerKeybind();
		registerHudRenderer();
		registerWorldRenderer();
		registerTickHandler();
	}

	/**
	 * Hooks the world pass, which is where world-space visuals such as the Target
	 * ESP draw. The hook only runs while the player is in a world, so modules never
	 * need to null-check the camera themselves.
	 */
	private void registerWorldRenderer() {
		WorldRenderEvents.AFTER_ENTITIES.register(context ->
				ModuleManager.getInstance().onWorldRender(context));
	}

	/**
	 * Registers the Right Shift keybind.
	 *
	 * <p>The key is registered through the Fabric key binding API so it appears in the
	 * vanilla controls screen and respects user rebinds.
	 */
	private void registerKeybind() {
		openGuiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.tenvisuals.clickgui",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_RIGHT_SHIFT,
				"category.tenvisuals"
		));
	}

	/** Hooks the module render loop into the in-game HUD. */
	private void registerHudRenderer() {
		// 1.21.4 signature: onHudRender(DrawContext, RenderTickCounter).
		HudRenderCallback.EVENT.register((context, tickCounter) -> {
			MinecraftClient client = MinecraftClient.getInstance();
			if (client.player == null || client.options.hudHidden) {
				return;
			}

			float delta = tickCounter.getLastFrameDuration();
			ThemeManager.getInstance().update();
			HudLayout.get().beginFrame();

			boolean editorOpen = client.currentScreen instanceof ClickMenuScreen;

			// Draw the cards behind the ClickGUI as well, in preview mode, so the HUD
			// editor can be used to arrange a layout while looking at the real thing.
			if (editorOpen) {
				HudRenderer.beginPreview();
				try {
					ModuleManager.getInstance().onRender(context, delta);
				} finally {
					HudRenderer.endPreview();
				}
				return;
			}

			if (client.currentScreen != null) {
				return;
			}

			ModuleManager.getInstance().onRender(context, delta);
		});
	}

	/** Ticks modules, watches the ClickGUI keybind and feeds combat feedback. */
	private void registerTickHandler() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			ModuleManager.getInstance().onTick();

			// Rising edge of the attack key, so HitMarker does not poll input itself.
			boolean attackDown = client.options.attackKey.isPressed();
			if (attackDown && !attackWasDown) {
				ModuleManager.getInstance().onAttack();
			}
			attackWasDown = attackDown;

			while (openGuiKey.wasPressed()) {
				if (client.currentScreen instanceof ClickMenuScreen) {
					client.setScreen(null);
				} else {
					client.setScreen(new ClickMenuScreen());
				}
			}
		});
	}

	/** Convenience helper for building identifiers inside the client namespace. */
	public static Identifier id(String path) {
		return Identifier.of(MOD_ID, path);
	}
}
