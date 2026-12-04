package com.urntt.dglab;

import com.urntt.dglab.command.DgLabCommand;
import com.urntt.dglab.compat.oneconfig.OneConfigIntegration;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.protocol.Channel;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.lwjgl.input.Keyboard;

/**
 * The mod's entry point. Name and description come from {@code mcmod.info} and the version from
 * {@code version.properties}, both filled in by the build.
 */
@Mod(
		modid = DgLab.MOD_ID,
		useMetadata = true,
		clientSideOnly = true,
		acceptedMinecraftVersions = "[1.8.9]",
		// Client-only: joining servers must not depend on whether they have this mod.
		acceptableRemoteVersions = "*",
		guiFactory = "com.urntt.dglab.config.DgLabGuiFactory")
public final class DgLab {
	public static final String MOD_ID = "dglab";
	/** OneConfig's mod ID. */
	public static final String ONECONFIG_MOD_ID = "oneconfig";
	public static final String KEY_CATEGORY = "key.category.dglab.general";
	public static final String OPEN_SETTINGS_KEY_NAME = "key.dglab.open_settings";

	private static DgLabConfig config;
	private static ClientThreadQueue clientThread;
	private static DgLabController controller;
	private static KeyBinding openSettingsKey;
	private static Map<ToggleSetting, KeyBinding> toggleKeys;

	@Mod.EventHandler
	public void preInit(final FMLPreInitializationEvent event) {
		config = DgLabConfig.load(DgLabConfig.pathIn(event.getModConfigurationDirectory()));
		clientThread = new ClientThreadQueue();
		controller = new DgLabController(config, clientThread);
	}

	@Mod.EventHandler
	public void init(final FMLInitializationEvent event) {
		openSettingsKey = new KeyBinding(OPEN_SETTINGS_KEY_NAME, Keyboard.KEY_NONE, KEY_CATEGORY);
		ClientRegistry.registerKeyBinding(openSettingsKey);
		Map<ToggleSetting, KeyBinding> keys = new EnumMap<>(ToggleSetting.class);
		for (ToggleSetting setting : ToggleSetting.values()) {
			KeyBinding key = new KeyBinding(setting.keyName(), Keyboard.KEY_NONE, KEY_CATEGORY);
			ClientRegistry.registerKeyBinding(key);
			keys.put(setting, key);
		}
		toggleKeys = Collections.unmodifiableMap(keys);

		MinecraftForge.EVENT_BUS.register(new ClientEventHandler(config, controller, clientThread, openSettingsKey, toggleKeys));
		ClientCommandHandler.instance.registerCommand(new DgLabCommand());
		if (Loader.isModLoaded(ONECONFIG_MOD_ID)) {
			OneConfigIntegration.register(config);
		}

		// Forge 1.8.9 has no event for the game shutting down; the game ends with System.exit, which runs this hook.
		Runtime.getRuntime().addShutdownHook(new Thread(controller::close, "dglab shutdown"));
	}

	/** Translation key of a channel's name. */
	public static String channelNameKey(final Channel channel) {
		return "options.dglab.channel." + channel.id();
	}

	public static DgLabConfig config() {
		return config;
	}

	public static DgLabController controller() {
		return controller;
	}

	/** Runs tasks on the client thread at the start of the next client tick. */
	public static ClientThreadQueue clientThread() {
		return clientThread;
	}

	public static KeyBinding openSettingsKey() {
		return openSettingsKey;
	}

	/** The key binding that toggles each on/off setting. */
	public static Map<ToggleSetting, KeyBinding> toggleKeys() {
		return toggleKeys;
	}
}
