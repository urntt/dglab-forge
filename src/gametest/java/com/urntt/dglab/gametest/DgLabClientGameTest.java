package com.urntt.dglab.gametest;

import static com.urntt.dglab.gametest.GameTestSupport.LOGGER;
import static com.urntt.dglab.gametest.GameTestSupport.check;
import static com.urntt.dglab.gametest.GameTestSupport.checkEquals;
import static com.urntt.dglab.gametest.GameTestSupport.click;
import static com.urntt.dglab.gametest.GameTestSupport.configure;
import static com.urntt.dglab.gametest.GameTestSupport.findKey;
import static com.urntt.dglab.gametest.GameTestSupport.get;
import static com.urntt.dglab.gametest.GameTestSupport.loadSavedConfig;
import static com.urntt.dglab.gametest.GameTestSupport.resetConfig;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.urntt.dglab.DgLab;
import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.hud.PauseMenuStatus;
import com.urntt.dglab.hud.StrengthHud;
import com.urntt.dglab.protocol.AppCommands;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.screen.ConnectionScreen;
import com.urntt.dglab.screen.DgLabConfigScreen;
import com.urntt.dglab.screen.PairingScreen;
import com.urntt.dglab.screen.ScreenAccess;
import com.urntt.dglab.screen.StrengthScreen;
import com.urntt.dglab.screen.TwoPlayerScreen;
import com.urntt.dglab.screen.WaveformEditorScreen;
import com.urntt.dglab.screen.WaveformScreen;
import com.urntt.dglab.server.PairingServer;
import com.urntt.dglab.server.PairingUrl;
import com.urntt.dglab.testing.FakeDgLabApp;
import com.urntt.dglab.waveform.Waveform;
import com.urntt.dglab.waveform.WaveformPreset;
import com.urntt.dglab.waveform.WaveformSlot;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.client.gui.GuiGameOver;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.common.Loader;
import org.lwjgl.input.Keyboard;

/**
 * Plays in a singleplayer world with a fake DG-LAB app connected, and checks what the app receives when the player
 * is hurt, recovers, and dies, what every key binding and command does, the reset buttons, and how the screens look.
 * When OneConfig is installed, which Gradle arranges with {@code -PoneConfigRuntime=true}, it then checks the
 * OneConfig page. Multiplayer uses the same packets as singleplayer; its rules are covered by the unit tests.
 */
final class DgLabClientGameTest {
	/** The address of this computer the fake app connects to. */
	private static final String LOOPBACK = "127.0.0.1";
	/** The limits the fake app reports. */
	private static final int APP_LIMIT = 100;
	/** A key no vanilla key binding uses, for pressing the mod's own bindings. */
	private static final int TEST_KEY = Keyboard.KEY_J;
	/** Ticks to wait for something that must not happen. */
	private static final int QUIET_TICKS = 20;
	/** Ticks after which an expected command counts as missing. */
	private static final int COMMAND_TIMEOUT_TICKS = 100;
	/** Ticks without a new command after which a burst of commands counts as complete. */
	private static final int SETTLE_TICKS = 4;
	private static final int HOLD_TICKS = 10;
	private static final int DECAY_INTERVAL = 2;
	private static final int DECAY_STEP = 4;
	/** Ticks the measured start of the decay may be off, because commands travel through a socket. */
	private static final int TIMING_TOLERANCE = 3;
	/** At GUI scale 1 the test window, set in build.gradle.kts, shows every row of every screen, so all can be clicked. */
	private static final int FULL_GUI_SCALE = 1;
	private static final int COMPACT_GUI_SCALE = 2;
	private static final int AUTO_GUI_SCALE = 0;
	private static final List<String> LANGUAGES = Arrays.asList("en_US", "zh_CN");
	private static final List<String> SILENCE = AppCommands.silenceAll();
	private static final List<String> NOTHING = Collections.emptyList();

	private final ClientGameTestContext context;
	private final boolean oneConfigInstalled = Loader.isModLoaded(DgLab.ONECONFIG_MOD_ID);

	DgLabClientGameTest(final ClientGameTestContext context) {
		this.context = context;
	}

	void run() {
		// Xvfb windows may never get focus; keep the game from pausing itself.
		this.context.runOnClient(client -> client.gameSettings.pauseOnLostFocus = false);
		LOGGER.info("OneConfig installed: {}", this.oneConfigInstalled);
		this.checkDefaults();

		FakeDgLabApp app = null;
		try {
			this.context.createWorld();
			this.prepareWorld();
			this.checkPauseMenuStatus();

			app = this.connectApp();
			checkEquals(NOTHING, this.pauseMenuLines(), "pause menu with an app connected");
			this.checkDamageAndDecay(app);
			this.checkDeath(app);
			this.checkToggleKeys(app);
			app = this.checkServerToggle(app);
			this.checkCommands(app);
			this.checkOpenSettingsKey();
			this.checkResetButtons();
			this.checkScreens();

			// Leave the world with strength on both channels.
			resetConfig(this.context);
			int beforeDamage = app.commands().size();
			this.context.damage(2.0F);
			this.awaitCommands(app, beforeDamage, "after damage before leaving the world");
			int beforeLeaving = app.commands().size();
			this.context.leaveWorld();
			List<String> commands = this.awaitCommands(app, beforeLeaving, "after leaving the world");
			LOGGER.info("Commands after leaving the world: {}", commands);
			check(commands.containsAll(SILENCE), "expected both channels to be silenced after leaving the world, got " + commands);
			checkEquals(0, app.strength(Channel.A), "strength of channel A in the app after leaving the world");
			checkEquals(0, app.strength(Channel.B), "strength of channel B in the app after leaving the world");
		} finally {
			if (app != null) {
				app.close();
			}
		}

		if (this.oneConfigInstalled) {
			OneConfigChecks.run(this.context);
		}
	}

	/** A fresh installation: everything is at its default, in memory and in the saved file. */
	private void checkDefaults() {
		File file = DgLabConfig.pathIn(Loader.instance().getConfigDir()).toFile();
		check(file.isFile(), "the config file " + file + " should be created on startup");
		DgLabConfig saved = loadSavedConfig(this.context);
		for (ToggleSetting setting : ToggleSetting.values()) {
			checkEquals(setting.defaultValue(), get(this.context, setting), "default of " + setting.id());
			checkEquals(setting.defaultValue(), saved.get(setting), "saved default of " + setting.id());
			this.checkUnboundKey(setting.keyName());
		}
		this.checkUnboundKey(DgLab.OPEN_SETTINGS_KEY_NAME);

		// The connection server starts with the game.
		this.context.waitFor("the connection server to listen", client -> DgLab.controller().server().state() == PairingServer.State.LISTENING);
		checkEquals(DgLabConfig.DEFAULT_PORT, this.context.computeOnClient(client -> DgLab.controller().server().port()), "port of the connection server");
	}

	private void checkUnboundKey(final String name) {
		KeyBinding key = findKey(this.context, name);
		checkEquals(Keyboard.KEY_NONE, key.getKeyCode(), "key of " + name);
		checkEquals(DgLab.KEY_CATEGORY, key.getKeyCategory(), "category of " + name);
	}

	/**
	 * Makes the world predictable: no regeneration that would change the health under the test, and a player standing
	 * at full health.
	 */
	private void prepareWorld() {
		this.context.runServerCommand("gamerule naturalRegeneration false");
		this.context.waitFor("the player at full health on the ground",
				client -> client.thePlayer.getHealth() == client.thePlayer.getMaxHealth() && client.thePlayer.onGround);
	}

	/** Without an app, the HUD stays empty and the pause menu says why. */
	private void checkPauseMenuStatus() {
		checkEquals(NOTHING, this.hudLines(), "HUD before an app connected");
		checkEquals(Collections.singletonList("DG-LAB: not connected"), this.pauseMenuLines(), "pause menu before an app connected");
		this.context.takeScreenshot("hud-not-connected");

		this.context.setScreen(GuiIngameMenu::new);
		this.context.moveCursor(0, 0);
		this.context.takeScreenshot("pause-menu-not-connected");
		this.context.setScreen(() -> null);

		// The HUD's switch also hides the hint on the pause menu.
		configure(this.context, config -> config.set(ToggleSetting.HUD, false));
		checkEquals(NOTHING, this.pauseMenuLines(), "pause menu with the HUD off");
		configure(this.context, config -> config.set(ToggleSetting.HUD, true));
	}

	private void checkDamageAndDecay(final FakeDgLabApp app) {
		configure(this.context, config -> {
			for (Channel channel : Channel.values()) {
				config.setValue(channel, ChannelOption.HOLD_TICKS, HOLD_TICKS);
				config.setValue(channel, ChannelOption.DEATH_HOLD_TICKS, HOLD_TICKS);
				config.setValue(channel, ChannelOption.DECAY_INTERVAL, DECAY_INTERVAL);
				config.setValue(channel, ChannelOption.DECAY_STEP, DECAY_STEP);
			}
		});
		String damagePulseA = AppCommands.pulse(Channel.A, WaveformPreset.THUMP.waveform().frames());
		String damagePulseB = AppCommands.pulse(Channel.B, WaveformPreset.THUMP.waveform().frames());
		String recoveryPulseA = AppCommands.pulse(Channel.A, WaveformPreset.SWELL.waveform().frames());
		String recoveryPulseB = AppCommands.pulse(Channel.B, WaveformPreset.SWELL.waveform().frames());

		// 4 points of damage at the default 3 strength per point: 12 on both channels and the damage waveform. After
		// the hold period the recovery waveform starts and the strength decays to the floor: the player lost 4 of 20
		// health, so the floor is a fifth of the default 40.
		int beforeDamage = app.commands().size();
		this.context.damage(4.0F);
		long start = this.context.ticks();
		long damageTick = -1;
		long decayTick = -1;
		while (decayTick < 0) {
			check(this.context.ticks() - start < 10 * (HOLD_TICKS + DECAY_INTERVAL), damageTick < 0
					? "expected commands after 4 points of damage, but the app received none"
					: "the strength did not start to decay, the app received " + app.commandsAfter(beforeDamage));
			this.context.waitTick();
			long tick = this.context.ticks();
			List<String> received = app.commandsAfter(beforeDamage);
			if (damageTick < 0 && received.contains("strength-1+1+12")) {
				damageTick = tick;
			}
			if (received.contains("strength-1+0+" + DECAY_STEP)) {
				decayTick = tick;
			}
		}
		List<String> commands = this.awaitCommands(app, beforeDamage, "after 4 points of damage");
		LOGGER.info("Commands after 4 points of damage: {}", commands);
		LOGGER.info("Decay started {} ticks after the damage, expected {}", decayTick - damageTick, HOLD_TICKS + DECAY_INTERVAL);
		checkEquals(Arrays.asList(
				"strength-1+1+12", "strength-2+1+12", "clear-1", "clear-2", damagePulseA, damagePulseB,
				"clear-1", "clear-2", recoveryPulseA, recoveryPulseB, "strength-1+0+4", "strength-2+0+4"), commands.subList(0, 12),
				"commands after 4 points of damage");
		for (String command : commands.subList(12, commands.size())) {
			check(!command.startsWith("strength-"), "the strength must stop at the floor, got " + commands);
		}
		check(Math.abs(decayTick - damageTick - (HOLD_TICKS + DECAY_INTERVAL)) <= TIMING_TOLERANCE,
				"decay started " + (decayTick - damageTick) + " ticks after the damage, expected about " + (HOLD_TICKS + DECAY_INTERVAL));
		checkEquals(16.0F, this.context.computeOnClient(client -> client.thePlayer.getHealth()), "health after 4 points of damage");
		checkEquals(8, this.strength(Channel.A), "strength of channel A resting on the floor");
		checkEquals(8, app.strength(Channel.B), "strength of channel B in the app resting on the floor");
		checkEquals(Arrays.asList("Channel A: 8", "Channel B: 8"), this.hudLines(), "HUD after damage");
		this.context.takeScreenshot("hud-after-damage");

		// Without the floor it decays to zero, and the pulse queue is emptied.
		int beforeFloorOff = app.commands().size();
		configure(this.context, config -> config.set(ToggleSetting.HEALTH_FLOOR, false));
		this.context.waitFor("both channels to decay to zero",
				client -> DgLab.controller().strength().strength(Channel.A) == 0 && app.strength(Channel.B) == 0);
		List<String> afterFloorOff = withoutPulses(this.awaitCommands(app, beforeFloorOff, "after switching the floor off"));
		checkEquals(Arrays.asList("strength-1+0+4", "strength-2+0+4", "strength-1+0+4", "clear-1", "strength-2+0+4", "clear-2"), afterFloorOff,
				"commands after switching the floor off");
		this.checkNoCommands(app, "with both channels at zero");

		// A strength the user sets in the app is taken over and decays like any other.
		int beforeAppChange = app.commands().size();
		app.setStrength(Channel.A, 2 * DECAY_STEP);
		List<String> afterAppChange = withoutPulses(this.awaitCommands(app, beforeAppChange, "after raising the strength in the app"));
		checkEquals(Arrays.asList("clear-1", "strength-1+0+4", "strength-1+0+4", "clear-1"), afterAppChange,
				"commands after raising the strength in the app");
		checkEquals(0, this.strength(Channel.A), "strength of channel A after decaying again");
		configure(this.context, config -> config.set(ToggleSetting.HEALTH_FLOOR, true));
	}

	private void checkDeath(final FakeDgLabApp app) {
		// The player has 16 health left: the fatal damage adds 48, and death adds the default 50 on top. After the hold
		// period the strength decays to the floor, which is the whole default floor now that all health is lost.
		int floor = (int) ChannelOption.FLOOR_STRENGTH.defaultValue();
		int beforeDeath = app.commands().size();
		this.context.sendChat("/kill");
		this.context.waitFor("both channels to decay to the floor after death",
				client -> app.strength(Channel.A) == floor && app.strength(Channel.B) == floor);
		List<String> afterDeath = withoutPulses(this.awaitCommands(app, beforeDeath, "after the player died"));
		LOGGER.info("Commands after death: {}", afterDeath);
		checkEquals(Arrays.asList("strength-1+1+48", "strength-2+1+48", "strength-1+2+98", "strength-2+2+98"), afterDeath.subList(0, 4),
				"commands after death");
		for (String command : afterDeath.subList(4, afterDeath.size())) {
			check(!command.contains("+1+"), "the strength must only decay after death, got " + afterDeath);
		}
		checkEquals(floor, app.strength(Channel.A), "strength of channel A in the app resting on the floor after death");

		// Respawning, as the death screen's button does, sets the health without it counting as damage or healing.
		this.context.waitForScreen(GuiGameOver.class);
		this.context.takeScreenshot("death-screen");
		this.context.runOnClient(client -> {
			client.thePlayer.respawnPlayer();
			client.displayGuiScreen(null);
		});
		this.context.waitFor("the player to respawn", client -> client.thePlayer != null && !client.thePlayer.isDead
				&& client.thePlayer.getHealth() == client.thePlayer.getMaxHealth() && client.thePlayer.onGround);
		this.context.waitTicks(HOLD_TICKS);
		int increases = 0;
		for (String command : app.commandsAfter(beforeDeath)) {
			if (command.startsWith("strength-") && command.contains("+1+")) {
				increases++;
			}
		}
		checkEquals(2, increases, "strength increases after death and respawn, in " + app.commandsAfter(beforeDeath));

		// The strength command sets both channels directly.
		int beforeCommand = app.commands().size();
		this.context.runClientCommand("/dglab strength set 0 0");
		List<String> afterCommand = this.awaitCommands(app, beforeCommand, "after /dglab strength set");
		check(afterCommand.containsAll(Arrays.asList("strength-1+2+0", "strength-2+2+0")), "expected both channels to be set to zero, got " + afterCommand);
		this.context.waitFor("both channels at zero", client -> this.bothChannelsAtZero());
		this.context.waitTicks(2 * HOLD_TICKS);
	}

	private void checkToggleKeys(final FakeDgLabApp app) {
		// Every toggle key flips its setting and saves it. The connection server is checked separately.
		for (ToggleSetting setting : ToggleSetting.values()) {
			if (setting == ToggleSetting.SERVER_ENABLED) {
				continue;
			}
			KeyBinding key = this.context.bindKey(setting.keyName(), TEST_KEY);
			boolean before = get(this.context, setting);
			this.context.pressKey(key);
			this.context.waitTicks(2);
			checkEquals(!before, get(this.context, setting), setting.id() + " after pressing its key");
			checkEquals(!before, loadSavedConfig(this.context).get(setting), "saved " + setting.id() + " after pressing its key");
			if (setting == ToggleSetting.HUD_LIMIT) {
				checkEquals(Arrays.asList("Channel A: 0 / " + APP_LIMIT, "Channel B: 0 / " + APP_LIMIT), this.hudLines(), "HUD with limits");
				this.context.takeScreenshot("hud-limit-toggled");
			}
			this.context.pressKey(key);
			this.context.waitTicks(2);
			checkEquals(before, get(this.context, setting), setting.id() + " after pressing its key twice");
			this.context.unbindKey(key);
		}
		this.context.waitTicks(HOLD_TICKS);

		// The master switch silences both channels and makes the mod ignore damage.
		int beforeDamage = app.commands().size();
		this.context.damage(2.0F);
		checkEquals(Arrays.asList("strength-1+1+6", "strength-2+1+6"), this.awaitCommands(app, beforeDamage, "after 2 points of damage").subList(0, 2),
				"commands after 2 points of damage");
		KeyBinding masterKey = this.context.bindKey(ToggleSetting.ENABLED.keyName(), TEST_KEY);
		int beforeOff = app.commands().size();
		this.context.pressKey(masterKey);
		// Whatever the hold period was still sending, switching off ends with both channels at zero and emptied.
		List<String> afterOff = this.awaitCommands(app, beforeOff, "after switching the output off");
		checkEquals(SILENCE, afterOff.subList(Math.max(0, afterOff.size() - SILENCE.size()), afterOff.size()),
				"last commands after switching the output off");
		this.context.takeScreenshot("output-off");
		check(!get(this.context, ToggleSetting.ENABLED), "the output must be off");
		checkEquals(0, app.strength(Channel.A), "strength of channel A in the app with the output off");
		this.context.damage(2.0F);
		this.checkNoCommands(app, "after damage with the output off");
		this.context.pressKey(masterKey);
		this.context.waitTicks(2);
		this.context.unbindKey(masterKey);
		check(get(this.context, ToggleSetting.ENABLED), "the output must be on again");

		// With channel B off, only channel A reacts.
		KeyBinding channelKey = this.context.bindKey(ToggleSetting.CHANNEL_B.keyName(), TEST_KEY);
		this.context.pressKey(channelKey);
		this.context.waitTicks(2);
		int beforeOneChannel = app.commands().size();
		this.context.damage(2.0F);
		List<String> oneChannel = this.awaitCommands(app, beforeOneChannel, "after damage with channel B off");
		checkEquals("strength-1+1+6", oneChannel.get(0), "first command after damage with channel B off");
		for (String command : oneChannel) {
			check(!command.startsWith("strength-2") && !command.startsWith("pulse-B"), "channel B must not react while it is off, got " + oneChannel);
		}
		this.context.pressKey(channelKey);
		this.context.waitTicks(2);
		this.context.unbindKey(channelKey);
		this.context.runClientCommand("/dglab strength set 0 0");
		this.context.waitFor("both channels at zero", client -> this.bothChannelsAtZero());
		this.context.waitTicks(2 * HOLD_TICKS);
	}

	/** Stops and restarts the connection server with its toggle key, and returns a new app bound to it. */
	private FakeDgLabApp checkServerToggle(final FakeDgLabApp app) {
		KeyBinding key = this.context.bindKey(ToggleSetting.SERVER_ENABLED.keyName(), TEST_KEY);
		this.context.pressKey(key);
		app.awaitClosed();
		this.context.waitFor("the connection server to stop", client -> DgLab.controller().server().state() == PairingServer.State.STOPPED);
		this.context.waitFor("the app to be unbound", client -> !DgLab.controller().strength().isBound());
		check(!loadSavedConfig(this.context).get(ToggleSetting.SERVER_ENABLED), "the stopped server must be saved");
		checkEquals(NOTHING, this.hudLines(), "HUD with the connection server off");
		checkEquals(NOTHING, this.pauseMenuLines(), "pause menu with the connection server off");
		app.close();

		this.context.pressKey(key);
		this.context.waitTicks(2);
		this.context.unbindKey(key);
		return this.connectApp();
	}

	private void checkCommands(final FakeDgLabApp app) {
		int beforeSet = app.commands().size();
		this.context.runClientCommand("/dglab strength set 5 6");
		checkEquals(Arrays.asList("strength-1+2+5", "strength-2+2+6"), this.awaitCommands(app, beforeSet, "after /dglab strength set").subList(0, 2),
				"commands after /dglab strength set");
		this.context.runClientCommand("/dglab strength set 0 0");
		this.context.waitFor("both channels at zero", client -> this.bothChannelsAtZero());
		this.context.waitTicks(HOLD_TICKS);

		this.context.runClientCommand("/dglab toggle hud_limit");
		check(get(this.context, ToggleSetting.HUD_LIMIT), "/dglab toggle must switch the setting on");
		this.context.runClientCommand("/dglab toggle hud_limit");
		check(!get(this.context, ToggleSetting.HUD_LIMIT), "/dglab toggle must switch the setting off again");

		// The output multiplier halves what damage adds: 2 points at 3 per point give 3 instead of 6.
		this.context.runClientCommand("/dglab multiplier 50");
		checkEquals(50, this.context.computeOnClient(client -> DgLab.config().outputMultiplier()), "output multiplier after /dglab multiplier");
		checkEquals(50, loadSavedConfig(this.context).outputMultiplier(), "saved output multiplier");
		int beforeScaledDamage = app.commands().size();
		this.context.damage(2.0F);
		checkEquals(Arrays.asList("strength-1+1+3", "strength-2+1+3"),
				this.awaitCommands(app, beforeScaledDamage, "after damage at 50%").subList(0, 2), "commands after 2 points of damage at 50%");
		this.context.runClientCommand("/dglab multiplier 100");
		this.context.runClientCommand("/dglab multiplier");
		this.context.runClientCommand("/dglab strength set 0 0");
		this.context.waitFor("both channels at zero", client -> this.bothChannelsAtZero());
		this.context.waitTicks(2 * HOLD_TICKS);

		this.context.runClientCommand("/dglab config set decay_step 2 3");
		checkEquals(2.0, this.context.computeOnClient(client -> DgLab.config().value(Channel.A, ChannelOption.DECAY_STEP)), "decay step of channel A");
		checkEquals(3.0, loadSavedConfig(this.context).value(Channel.B, ChannelOption.DECAY_STEP), "saved decay step of channel B");

		int beforeTest = app.commands().size();
		this.context.runClientCommand("/dglab test b_recovery");
		checkEquals(Arrays.asList("clear-2", AppCommands.pulse(Channel.B, WaveformPreset.SWELL.waveform().frames())),
				this.awaitCommands(app, beforeTest, "after /dglab test"), "commands after /dglab test");

		this.context.runClientCommand("/dglab status");
		this.context.runClientCommand("/dglab config get");
		this.context.waitTicks(2);
		this.context.takeScreenshot("command-feedback");

		this.context.runClientCommand("/dglab settings");
		this.context.waitForScreen(DgLabConfigScreen.class);
		this.context.setScreen(() -> null);
		this.context.runClientCommand("/dglab pair");
		this.context.waitForScreen(PairingScreen.class);
		this.context.setScreen(() -> null);
	}

	private void checkOpenSettingsKey() {
		KeyBinding key = this.context.bindKey(DgLab.OPEN_SETTINGS_KEY_NAME, TEST_KEY);
		this.context.pressKey(key);
		this.context.waitForScreen(DgLabConfigScreen.class);
		this.context.setScreen(() -> null);
		this.context.unbindKey(key);
	}

	/** Uses the reset buttons the way a player does: the one next to a slider, and the one for a whole page. */
	private void checkResetButtons() {
		Supplier<GuiScreen> mainPage = () -> new DgLabConfigScreen(null);
		resetConfig(this.context);
		this.context.setGuiScale(FULL_GUI_SCALE);

		// Strength settings: a slider's own button resets that slider only, in place.
		configure(this.context, config -> {
			config.setValue(Channel.A, ChannelOption.HOLD_TICKS, 7);
			config.setValue(Channel.B, ChannelOption.DECAY_STEP, 3);
		});
		this.showScreen(() -> new StrengthScreen(mainPage.get()));
		GuiScreen strengthPage = this.context.computeOnClient(client -> client.currentScreen);
		String holdA = ScreenAccess.strengthSlider(ChannelOption.HOLD_TICKS, Channel.A);
		String decayStepB = ScreenAccess.strengthSlider(ChannelOption.DECAY_STEP, Channel.B);
		checkEquals(new HashSet<>(Arrays.asList(ScreenAccess.reset(holdA), ScreenAccess.reset(decayStepB))), new HashSet<>(this.activeResetButtons()),
				"active reset buttons with two changed strength settings");
		click(this.context, ScreenAccess.reset(holdA));
		checkEquals(ChannelOption.HOLD_TICKS.defaultValue(), this.value(Channel.A, ChannelOption.HOLD_TICKS), "hold time after its reset button");
		checkEquals(3.0, this.value(Channel.B, ChannelOption.DECAY_STEP), "decay step after another slider's reset button");
		checkEquals(Collections.singletonList(ScreenAccess.reset(decayStepB)), this.activeResetButtons(), "active reset buttons after resetting one slider");
		check(this.context.computeOnClient(client -> client.currentScreen == strengthPage), "resetting a slider must keep the page");
		checkEquals(ChannelOption.HOLD_TICKS.defaultValue(), loadSavedConfig(this.context).value(Channel.A, ChannelOption.HOLD_TICKS),
				"saved hold time after its reset button");

		// The page's button resets everything on it.
		configure(this.context, config -> config.setValue(Channel.A, ChannelOption.STRENGTH_PER_DAMAGE, 5.5));
		click(this.context, ScreenAccess.RESET_PAGE);
		this.context.waitTick();
		for (Channel channel : Channel.values()) {
			for (ChannelOption option : ChannelOption.values()) {
				checkEquals(option.defaultValue(), this.value(channel, option), option.id() + " of channel " + channel + " after resetting the page");
			}
		}
		checkEquals(NOTHING, this.activeResetButtons(), "active reset buttons after resetting the page");

		// Main page: the output multiplier's own button, then the page's button for switches and sliders alike.
		configure(this.context, config -> {
			config.setOutputMultiplier(300);
			config.setHudX(50);
			config.set(ToggleSetting.HUD_LIMIT, true);
			config.set(ToggleSetting.DEATH_RESPONSE, false);
		});
		this.showScreen(mainPage);
		checkEquals(new HashSet<>(Arrays.asList(ScreenAccess.reset(ScreenAccess.OUTPUT_MULTIPLIER), ScreenAccess.reset(ScreenAccess.HUD_X))),
				new HashSet<>(this.activeResetButtons()), "active reset buttons with two changed sliders on the main page");
		click(this.context, ScreenAccess.reset(ScreenAccess.OUTPUT_MULTIPLIER));
		checkEquals(DgLabConfig.DEFAULT_OUTPUT_MULTIPLIER, this.context.computeOnClient(client -> DgLab.config().outputMultiplier()),
				"output multiplier after its reset button");
		checkEquals(50, this.context.computeOnClient(client -> DgLab.config().hudX()), "HUD position after another slider's reset button");
		click(this.context, ScreenAccess.RESET_PAGE);
		checkEquals(DgLabConfig.DEFAULT_HUD_PERCENT, this.context.computeOnClient(client -> DgLab.config().hudX()), "HUD position after resetting the page");
		for (ToggleSetting setting : ToggleSetting.values()) {
			checkEquals(setting.defaultValue(), get(this.context, setting), setting.id() + " after resetting the page");
		}

		// Waveforms: the slots return to their presets, and their custom waveforms stay.
		Waveform custom = Waveform.ofIntensities(Waveform.MIN_FREQUENCY, 10, 20, 30, 40);
		configure(this.context, config -> {
			config.setCustomWaveform(WaveformSlot.B_DAMAGE, custom);
			config.useCustomWaveform(WaveformSlot.B_DAMAGE);
		});
		this.showScreen(() -> new WaveformScreen(mainPage.get()));
		click(this.context, ScreenAccess.RESET_PAGE);
		checkEquals(WaveformPreset.THUMP.waveform(), this.context.computeOnClient(client -> DgLab.config().waveform(WaveformSlot.B_DAMAGE)),
				"waveform of a slot after resetting the page");
		checkEquals(custom, this.context.computeOnClient(client -> DgLab.config().customWaveform(WaveformSlot.B_DAMAGE)),
				"custom waveform of a slot after resetting the page");

		// The editor: resetting loads the slot's default preset, and "Done" saves it as the custom waveform.
		this.context.waitTick();
		click(this.context, ScreenAccess.editWaveform(WaveformSlot.A_DAMAGE));
		this.context.waitForScreen(WaveformEditorScreen.class);
		this.context.waitTicks(2);
		click(this.context, ScreenAccess.EDITOR_ADD);
		click(this.context, ScreenAccess.RESET_PAGE);
		click(this.context, ScreenAccess.DONE);
		this.context.waitForScreen(WaveformScreen.class);
		checkEquals(WaveformPreset.THUMP.waveform(), this.context.computeOnClient(client -> DgLab.config().customWaveform(WaveformSlot.A_DAMAGE)),
				"custom waveform after resetting the editor");

		// Connection settings: the defaults are filled in and saved by "Done". The listen port stays as it is here,
		// because changing it would restart the server the fake app is connected to.
		configure(this.context, config -> config.setConnection(DgLabConfig.DEFAULT_PORT, "192.168.1.9", 23456));
		this.showScreen(() -> new ConnectionScreen(mainPage.get(), DgLab.config()));
		click(this.context, ScreenAccess.RESET_PAGE);
		checkEquals("192.168.1.9", this.context.computeOnClient(client -> DgLab.config().qrAddress()), "QR address before the reset is saved");
		click(this.context, ScreenAccess.DONE);
		this.context.waitForScreen(DgLabConfigScreen.class);
		checkEquals(DgLabConfig.QR_ADDRESS_AUTOMATIC, loadSavedConfig(this.context).qrAddress(), "saved QR address after resetting the page");
		checkEquals(DgLabConfig.QR_PORT_SAME_AS_LISTEN, loadSavedConfig(this.context).qrPort(), "saved QR port after resetting the page");

		// Two-player settings: the slider's own button leaves the name alone, the page's button clears both.
		configure(this.context, config -> config.setTwoPlayer("Alex", 30));
		this.showScreen(() -> new TwoPlayerScreen(mainPage.get(), DgLab.config()));
		click(this.context, ScreenAccess.reset(ScreenAccess.QUIT_STRENGTH));
		checkEquals(NOTHING, this.activeResetButtons(), "active reset buttons after resetting the only slider");
		click(this.context, ScreenAccess.DONE);
		checkEquals("Alex", loadSavedConfig(this.context).secondPlayer(), "second player after resetting the slider");
		checkEquals(0, loadSavedConfig(this.context).secondPlayerQuitStrength(), "strength added on leaving after resetting the slider");
		configure(this.context, config -> config.setTwoPlayer("Alex", 30));
		this.showScreen(() -> new TwoPlayerScreen(mainPage.get(), DgLab.config()));
		click(this.context, ScreenAccess.RESET_PAGE);
		click(this.context, ScreenAccess.DONE);
		checkEquals("", loadSavedConfig(this.context).secondPlayer(), "second player after resetting the page");
		checkEquals(0, loadSavedConfig(this.context).secondPlayerQuitStrength(), "strength added on leaving after resetting the page");

		this.context.setScreen(() -> null);
		this.context.setGuiScale(AUTO_GUI_SCALE);
		resetConfig(this.context);
	}

	/**
	 * Takes a screenshot of every screen in both languages at GUI scales 1 and 2, reads the pairing QR code back from
	 * its screenshots, and edits a waveform through the editor.
	 */
	private void checkScreens() {
		resetConfig(this.context);
		String english = this.context.computeOnClient(client -> I18n.format(DgLabConfigScreen.TITLE_KEY));
		for (String language : LANGUAGES) {
			this.context.switchLanguage(language);
			String title = this.context.computeOnClient(client -> I18n.format(DgLabConfigScreen.TITLE_KEY));
			check(!title.equals(DgLabConfigScreen.TITLE_KEY), "the title must be translated in " + language);
			check(language.equals("en_US") == title.equals(english), "the title in " + language + ": " + title);
			for (int scale : new int[] {FULL_GUI_SCALE, COMPACT_GUI_SCALE}) {
				this.context.setGuiScale(scale);
				String prefix = language.toLowerCase(Locale.ROOT) + "-gui" + scale + "-";
				this.context.setScreen(() -> null);
				this.context.runClientCommand("/dglab strength set 30 20");
				this.context.waitTicks(2);
				this.context.takeScreenshot(prefix + "hud");
				this.screenshot(prefix + "config", () -> new DgLabConfigScreen(null));
				this.screenshot(prefix + "strength", () -> new StrengthScreen(new DgLabConfigScreen(null)));
				this.screenshot(prefix + "connection", () -> new ConnectionScreen(new DgLabConfigScreen(null), DgLab.config()));
				this.screenshot(prefix + "two-player", () -> new TwoPlayerScreen(new DgLabConfigScreen(null), DgLab.config()));
				this.screenshot(prefix + "waveforms", () -> new WaveformScreen(new DgLabConfigScreen(null)));
				click(this.context, ScreenAccess.editWaveform(WaveformSlot.A_DAMAGE));
				this.context.waitForScreen(WaveformEditorScreen.class);
				this.context.moveCursor(0, 0);
				this.context.takeScreenshot(prefix + "waveform-editor");
				click(this.context, ScreenAccess.CANCEL);
				this.context.waitForScreen(WaveformScreen.class);

				File pairing = this.screenshot(prefix + "pairing", () -> new PairingScreen(null));
				String expected = this.context.computeOnClient(client -> DgLab.controller().pairingUrl());
				String decoded = decodeQrCode(pairing);
				LOGGER.info("QR code read from {}: {}", pairing.getName(), decoded);
				checkEquals(expected, decoded, "text of the QR code on the pairing screen");
				List<String> lines = this.context.computeOnClient(client -> ScreenAccess.pairingLines(client.currentScreen));
				check(String.join(" ", lines).contains(expected.substring(expected.lastIndexOf('#') + 1)),
						"the pairing screen must show the address, showed " + lines);
				click(this.context, ScreenAccess.DONE);
				this.context.waitFor("the pairing screen to close", client -> client.currentScreen == null);
			}
			this.context.setGuiScale(AUTO_GUI_SCALE);
		}
		this.context.switchLanguage("en_US");

		// The editor, used through its buttons: add 0.1 s to the first slot's custom waveform and save it.
		this.context.setGuiScale(FULL_GUI_SCALE);
		Waveform before = this.context.computeOnClient(client -> DgLab.config().customWaveform(WaveformSlot.A_DAMAGE));
		this.showScreen(() -> new WaveformScreen(new DgLabConfigScreen(null)));
		click(this.context, ScreenAccess.editWaveform(WaveformSlot.A_DAMAGE));
		this.context.waitForScreen(WaveformEditorScreen.class);
		this.context.waitTicks(2);
		click(this.context, ScreenAccess.EDITOR_ADD);
		Waveform edited = this.context.computeOnClient(client -> ScreenAccess.editedWaveform(client.currentScreen));
		click(this.context, ScreenAccess.DONE);
		this.context.waitForScreen(WaveformScreen.class);
		this.context.setScreen(() -> null);
		this.context.setGuiScale(AUTO_GUI_SCALE);
		Waveform after = this.context.computeOnClient(client -> DgLab.config().waveform(WaveformSlot.A_DAMAGE));
		check(!this.context.computeOnClient(client -> DgLab.config().waveformPreset(WaveformSlot.A_DAMAGE).isPresent()),
				"saving in the editor must make the slot use its custom waveform");
		checkEquals(edited, after, "the waveform saved by the editor");
		checkEquals(before.frameCount() + 1, after.frameCount(), "frames of the edited waveform");
		checkEquals(before.samples(), after.samples().subList(0, before.samples().size()), "the samples that were not edited");
		checkEquals(after, loadSavedConfig(this.context).waveform(WaveformSlot.A_DAMAGE), "the saved edited waveform");

		this.context.runClientCommand("/dglab strength set 0 0");
		this.context.waitFor("both channels at zero", client -> this.bothChannelsAtZero());
	}

	/** Shows a screen and lets it be drawn, so its buttons have their positions. */
	private void showScreen(final Supplier<GuiScreen> screen) {
		this.context.setScreen(screen);
		this.context.moveCursor(0, 0);
		this.context.waitTicks(2);
	}

	/** Shows a screen and takes a screenshot of it, with the cursor out of the way so that no tooltip covers it. */
	private File screenshot(final String name, final Supplier<GuiScreen> screen) {
		this.showScreen(screen);
		return this.context.takeScreenshot(name);
	}

	private static String decodeQrCode(final File screenshot) {
		try {
			BufferedImage image = ImageIO.read(screenshot);
			int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
			BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(image.getWidth(), image.getHeight(), pixels)));
			return new QRCodeReader().decode(bitmap, Collections.singletonMap(DecodeHintType.TRY_HARDER, Boolean.TRUE)).getText();
		} catch (IOException | ReaderException e) {
			throw new AssertionError("no QR code could be read from " + screenshot, e);
		}
	}

	/** Waits until the server listens, then connects and binds a fake app with the default limits. */
	private FakeDgLabApp connectApp() {
		this.context.waitFor("the connection server to listen", client -> DgLab.controller().server().state() == PairingServer.State.LISTENING);
		String url = this.context.computeOnClient(client -> PairingUrl.of(LOOPBACK, DgLab.controller().server().port(),
				DgLab.controller().server().terminalId()));
		FakeDgLabApp app = FakeDgLabApp.connect(url);
		app.bind(APP_LIMIT, APP_LIMIT);
		this.context.waitFor("the app to be bound", client -> DgLab.controller().strength().isBound()
				&& DgLab.controller().strength().limit(Channel.A) == APP_LIMIT);
		return app;
	}

	/**
	 * Waits until the fake app has received commands beyond the first {@code skip}, and returns them once no further
	 * command arrived for a few ticks.
	 *
	 * @param expectation what the commands are expected for, used if none arrives
	 */
	private List<String> awaitCommands(final FakeDgLabApp app, final int skip, final String expectation) {
		long start = this.context.ticks();
		while (app.commands().size() <= skip) {
			check(this.context.ticks() - start < COMMAND_TIMEOUT_TICKS, "expected commands " + expectation + ", but the app received none");
			this.context.waitTick();
		}
		int seen;
		do {
			seen = app.commands().size();
			this.context.waitTicks(SETTLE_TICKS);
		} while (app.commands().size() != seen);
		return app.commandsAfter(skip);
	}

	/** Checks that the fake app receives no command for a while. */
	private void checkNoCommands(final FakeDgLabApp app, final String situation) {
		int skip = app.commands().size();
		this.context.waitTicks(QUIET_TICKS);
		checkEquals(NOTHING, app.commandsAfter(skip), "commands " + situation);
	}

	private static List<String> withoutPulses(final List<String> commands) {
		List<String> filtered = new ArrayList<>();
		for (String command : commands) {
			if (!command.startsWith("pulse-")) {
				filtered.add(command);
			}
		}
		return filtered;
	}

	private boolean bothChannelsAtZero() {
		return DgLab.controller().strength().strength(Channel.A) == 0 && DgLab.controller().strength().strength(Channel.B) == 0;
	}

	private int strength(final Channel channel) {
		return this.context.computeOnClient(client -> DgLab.controller().strength().strength(channel));
	}

	private double value(final Channel channel, final ChannelOption option) {
		return this.context.computeOnClient(client -> DgLab.config().value(channel, option));
	}

	private List<String> activeResetButtons() {
		return this.context.computeOnClient(client -> ScreenAccess.activeResetButtons(client.currentScreen));
	}

	/** The pause menu's lines, translated, as {@code ClientEventHandler} draws them. */
	private List<String> pauseMenuLines() {
		return this.context.computeOnClient(client -> {
			List<String> lines = new ArrayList<>();
			for (String key : PauseMenuStatus.lines(DgLab.config(), DgLab.controller().strength().isBound(), DgLab.controller().server().state())) {
				lines.add(I18n.format(key));
			}
			return lines;
		});
	}

	private List<String> hudLines() {
		return this.context.computeOnClient(client -> StrengthHud.lines(DgLab.config(), DgLab.controller(), client.getSession().getUsername()));
	}
}
