package com.urntt.dglab.gametest;

import com.urntt.dglab.DgLab;
import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.screen.ScreenAccess;
import com.urntt.dglab.waveform.WaveformSlot;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.common.Loader;
import org.apache.logging.log4j.Logger;

/** Helpers shared by the client game test's checks. */
final class GameTestSupport {
	static final Logger LOGGER = ClientGameTestContext.LOGGER;

	private GameTestSupport() {
	}

	/** Changes the mod's configuration on the client thread. */
	static void configure(final ClientGameTestContext context, final Consumer<DgLabConfig> change) {
		context.runOnClient(client -> change.accept(DgLab.config()));
	}

	static boolean get(final ClientGameTestContext context, final ToggleSetting setting) {
		return context.computeOnClient(client -> DgLab.config().get(setting));
	}

	/** Restores every setting a check may have changed, except the connection, so each check starts from the defaults. */
	static void resetConfig(final ClientGameTestContext context) {
		configure(context, config -> {
			for (ToggleSetting setting : ToggleSetting.values()) {
				config.set(setting, setting.defaultValue());
			}
			for (Channel channel : Channel.values()) {
				for (ChannelOption option : ChannelOption.values()) {
					config.setValue(channel, option, option.defaultValue());
				}
			}
			for (WaveformSlot slot : WaveformSlot.values()) {
				config.setWaveformPreset(slot, slot.defaultPreset());
			}
			config.setTwoPlayer("", DgLabConfig.DEFAULT_QUIT_STRENGTH);
			config.setOutputMultiplier(DgLabConfig.DEFAULT_OUTPUT_MULTIPLIER);
			config.setHudX(DgLabConfig.DEFAULT_HUD_PERCENT);
			config.setHudY(DgLabConfig.DEFAULT_HUD_PERCENT);
		});
	}

	/** Reads the configuration file as the next game start would, on the client thread, which also writes it. */
	static DgLabConfig loadSavedConfig(final ClientGameTestContext context) {
		return context.computeOnClient(client -> DgLabConfig.load(DgLabConfig.pathIn(Loader.instance().getConfigDir())));
	}

	/** The key binding the game has registered under {@code name}. */
	static KeyBinding findKey(final ClientGameTestContext context, final String name) {
		return context.computeOnClient(client -> {
			for (KeyBinding key : client.gameSettings.keyBindings) {
				if (key.getKeyDescription().equals(name)) {
					return key;
				}
			}
			throw new AssertionError("no key binding named " + name);
		});
	}

	/** Clicks a button of the open screen, which must be one of the mod's, and waits a tick. */
	static void click(final ClientGameTestContext context, final String id) {
		context.runOnClient(client -> ScreenAccess.click(client.currentScreen, id));
		context.waitTick();
	}

	static void check(final boolean condition, final String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}

	static void checkEquals(final Object expected, final Object actual, final String what) {
		if (!Objects.equals(expected, actual)) {
			throw new AssertionError(what + ": expected " + expected + ", got " + actual);
		}
	}
}
