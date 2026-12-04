package com.urntt.dglab.gametest;

import static com.urntt.dglab.gametest.GameTestSupport.LOGGER;
import static com.urntt.dglab.gametest.GameTestSupport.check;
import static com.urntt.dglab.gametest.GameTestSupport.checkEquals;
import static com.urntt.dglab.gametest.GameTestSupport.click;
import static com.urntt.dglab.gametest.GameTestSupport.configure;
import static com.urntt.dglab.gametest.GameTestSupport.get;
import static com.urntt.dglab.gametest.GameTestSupport.loadSavedConfig;
import static com.urntt.dglab.gametest.GameTestSupport.resetConfig;

import cc.polyfrost.oneconfig.config.elements.BasicOption;
import cc.polyfrost.oneconfig.config.elements.OptionSubcategory;
import cc.polyfrost.oneconfig.gui.elements.config.ConfigButton;
import cc.polyfrost.oneconfig.gui.elements.config.ConfigDropdown;
import cc.polyfrost.oneconfig.gui.elements.config.ConfigNumber;
import cc.polyfrost.oneconfig.gui.elements.config.ConfigSlider;
import cc.polyfrost.oneconfig.gui.elements.config.ConfigSwitch;
import cc.polyfrost.oneconfig.gui.elements.config.ConfigTextBox;
import com.urntt.dglab.DgLab;
import com.urntt.dglab.compat.OneConfigView;
import com.urntt.dglab.compat.oneconfig.OneConfigAccess;
import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.screen.ConnectionScreen;
import com.urntt.dglab.screen.DgLabConfigScreen;
import com.urntt.dglab.screen.PairingScreen;
import com.urntt.dglab.screen.ScreenAccess;
import com.urntt.dglab.screen.TwoPlayerScreen;
import com.urntt.dglab.screen.WaveformScreen;
import com.urntt.dglab.server.PairingServer;
import com.urntt.dglab.waveform.WaveformPreset;
import com.urntt.dglab.waveform.WaveformSlot;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;

/**
 * Checks the mod's OneConfig page on the title screen: that it shows {@code dglab.json} live in both directions, that
 * OneConfig stores nothing of its own, and that its buttons open the mod's screens, which return to it.
 */
final class OneConfigChecks {
	/** Ticks OneConfig's screen needs to open, which it does 2 ticks after it is asked to, and to finish animating. */
	private static final int OPEN_TICKS = 40;
	private static final int TEST_KEY = Keyboard.KEY_K;
	private static final int TICKS_PER_SECOND = 20;
	private static final List<String> LANGUAGES = Arrays.asList("en_US", "zh_CN");
	/** The buttons on the page: the mod's settings, pairing and waveform screens. */
	private static final int BUTTONS = 3;
	/** Sliders besides the channel values: output multiplier, HUD position and the second player's quit strength. */
	private static final int OTHER_SLIDERS = 4;
	/** Number fields: the listen port and the port in the QR code. */
	private static final int NUMBER_FIELDS = 2;
	/** Text boxes: the address in the QR code and the second player's name. */
	private static final int TEXT_BOXES = 2;

	private final ClientGameTestContext context;

	private OneConfigChecks(final ClientGameTestContext context) {
		this.context = context;
	}

	static void run(final ClientGameTestContext context) {
		new OneConfigChecks(context).run();
	}

	private void run() {
		int openingBehavior = this.context.computeOnClient(client -> OneConfigAccess.openingBehavior());
		int timeUntilReset = this.context.computeOnClient(client -> OneConfigAccess.timeUntilReset());
		LOGGER.info("OneConfig opening behavior {}, time until reset {} s", openingBehavior, timeUntilReset);
		resetConfig(this.context);
		this.checkPage();
		this.checkWritesFromOneConfig();
		this.checkWritesFromMod();
		this.checkListenPort();
		this.checkCardSwitch();
		this.checkScreens();
		resetConfig(this.context);
		this.checkNothingStored();
	}

	/** OneConfig lists the mod, and the page has every setting, named in the current language. */
	private void checkPage() {
		this.context.runOnClient(client -> {
			check(OneConfigAccess.isListed(), "OneConfig must list the mod");
			Map<Class<?>, Integer> counts = new LinkedHashMap<>();
			for (Class<?> type : Arrays.asList(ConfigSwitch.class, ConfigSlider.class, ConfigNumber.class, ConfigTextBox.class,
					ConfigDropdown.class, ConfigButton.class)) {
				counts.put(type, 0);
			}
			List<BasicOption> options = OneConfigAccess.options();
			for (BasicOption option : options) {
				Class<?> type = null;
				for (Class<?> candidate : counts.keySet()) {
					if (candidate.isInstance(option)) {
						check(type == null, option.name + " is of two kinds");
						type = candidate;
					}
				}
				check(type != null, "unexpected kind of option " + option.getClass());
				counts.merge(type, 1, Integer::sum);
				checkTranslated(option.name, "name of an option");
				checkTranslated(option.description, "description of " + option.name);
			}
			LOGGER.info("OneConfig page: {} options: {}", options.size(), counts);
			checkEquals(ToggleSetting.values().length, counts.get(ConfigSwitch.class), "switches on the page");
			checkEquals(ChannelOption.values().length * Channel.values().length + OTHER_SLIDERS, counts.get(ConfigSlider.class),
					"sliders on the page");
			checkEquals(NUMBER_FIELDS, counts.get(ConfigNumber.class), "number fields on the page");
			checkEquals(TEXT_BOXES, counts.get(ConfigTextBox.class), "text boxes on the page");
			checkEquals(WaveformSlot.values().length, counts.get(ConfigDropdown.class), "drop-downs on the page");
			checkEquals(BUTTONS, counts.get(ConfigButton.class), "buttons on the page");
			List<OptionSubcategory> sections = OneConfigAccess.sections();
			// The first section, with the button to the mod's own settings, has no name, so OneConfig draws no header.
			checkEquals("", sections.get(0).getName(), "name of the first section");
			for (OptionSubcategory section : sections.subList(1, sections.size())) {
				checkTranslated(section.getName(), "name of a section");
			}
		});
		this.checkNothingStored();
	}

	/** What OneConfig's widgets write ends up in {@code dglab.json}, converted where the page shows another unit. */
	private void checkWritesFromOneConfig() {
		this.set(this.caption(ToggleSetting.HUD_LIMIT), true);
		check(get(this.context, ToggleSetting.HUD_LIMIT), "the HUD limit switch must turn the setting on");

		// Sliders write floats; whole-number settings round them.
		this.set(this.text(DgLabConfigScreen.OUTPUT_MULTIPLIER_KEY), 250.4F);
		checkEquals(250, this.compute(DgLabConfig::outputMultiplier), "output multiplier written by OneConfig");

		// Durations are shown in seconds: 1.5 s is 30 ticks.
		this.set(this.channelValueName(ChannelOption.HOLD_TICKS, Channel.A), 1.5F);
		checkEquals(30.0, this.compute(config -> config.value(Channel.A, ChannelOption.HOLD_TICKS)), "hold of channel A in ticks");
		this.set(this.channelValueName(ChannelOption.STRENGTH_PER_DAMAGE, Channel.B), 4.23F);
		checkEquals(4.2, this.compute(config -> config.value(Channel.B, ChannelOption.STRENGTH_PER_DAMAGE)),
				"strength per damage of channel B, rounded to a tenth");

		String slot = this.text(WaveformSlot.B_RECOVERY.labelKey());
		this.set(slot, WaveformPreset.STAIRS.ordinal());
		checkEquals(WaveformPreset.STAIRS, this.compute(config -> config.waveformPreset(WaveformSlot.B_RECOVERY).orElse(null)),
				"waveform chosen in OneConfig");
		this.set(slot, WaveformPreset.values().length);
		check(!this.compute(config -> config.waveformPreset(WaveformSlot.B_RECOVERY).isPresent()),
				"choosing the last entry must use the slot's custom waveform");

		this.set(this.text(TwoPlayerScreen.PLAYER_KEY), "Alex");
		checkEquals("Alex", this.compute(DgLabConfig::secondPlayer), "second player written by OneConfig");
		this.set(this.text(TwoPlayerScreen.PLAYER_KEY), "not a name");
		checkEquals("Alex", this.compute(DgLabConfig::secondPlayer), "second player after an invalid name");

		String address = this.text(ConnectionScreen.QR_ADDRESS_KEY);
		this.set(address, "192.168.1.20");
		checkEquals("192.168.1.20", this.compute(DgLabConfig::qrAddress), "QR address written by OneConfig");
		this.set(address, "not a host!");
		checkEquals("192.168.1.20", this.compute(DgLabConfig::qrAddress), "QR address after an invalid address");
		this.set(this.text(ConnectionScreen.QR_PORT_KEY), 23456);
		checkEquals(23456, this.compute(DgLabConfig::qrPort), "QR port written by OneConfig");
		this.set(address, DgLabConfig.QR_ADDRESS_AUTOMATIC);
		checkEquals(DgLabConfig.QR_ADDRESS_AUTOMATIC, this.compute(DgLabConfig::qrAddress), "QR address cleared in OneConfig");
		this.set(this.text(ConnectionScreen.QR_PORT_KEY), DgLabConfig.QR_PORT_SAME_AS_LISTEN);

		DgLabConfig saved = loadSavedConfig(this.context);
		check(saved.get(ToggleSetting.HUD_LIMIT), "the HUD limit must be saved");
		checkEquals(250, saved.outputMultiplier(), "saved output multiplier");
		checkEquals(30.0, saved.value(Channel.A, ChannelOption.HOLD_TICKS), "saved hold of channel A");
		checkEquals("Alex", saved.secondPlayer(), "saved second player");
		this.checkNothingStored();
		resetConfig(this.context);
	}

	/** What the mod changes, by key, command or its own screens, shows on the page at once. */
	private void checkWritesFromMod() {
		KeyBinding key = this.context.bindKey(ToggleSetting.HUD.keyName(), TEST_KEY);
		this.context.pressKey(key);
		checkEquals(false, this.value(this.caption(ToggleSetting.HUD)), "the HUD switch after the HUD key");
		this.context.pressKey(key);
		checkEquals(true, this.value(this.caption(ToggleSetting.HUD)), "the HUD switch after the HUD key twice");
		this.context.unbindKey(key);

		configure(this.context, config -> {
			config.setHudX(40);
			config.setValue(Channel.B, ChannelOption.HOLD_TICKS, 50);
			config.setWaveformPreset(WaveformSlot.A_DAMAGE, WaveformPreset.HEARTBEAT);
		});
		checkEquals(40, this.value(this.text(DgLabConfigScreen.HUD_X_KEY)), "the HUD position on the page");
		checkEquals(2.5F, this.value(this.channelValueName(ChannelOption.HOLD_TICKS, Channel.B)), "the hold of channel B on the page in seconds");
		checkEquals(WaveformPreset.HEARTBEAT.ordinal(), this.value(this.text(WaveformSlot.A_DAMAGE.labelKey())),
				"the waveform on the page");
		resetConfig(this.context);
	}

	/**
	 * A listen port typed into OneConfig, which writes the field on every keystroke, moves the server only once it has
	 * not changed for a while.
	 */
	private void checkListenPort() {
		String name = this.text(ConnectionScreen.LISTEN_PORT_KEY);
		int original = this.compute(DgLabConfig::listenPort);
		int typed = original == 12345 ? 12346 : 12345;
		String digits = Integer.toString(typed);
		for (int length = 1; length <= digits.length(); length++) {
			int value = Integer.parseInt(digits.substring(0, length));
			if (value >= DgLabConfig.MIN_PORT) {
				this.set(name, value);
			}
			checkEquals(original, this.compute(DgLabConfig::listenPort), "listen port while typing");
			this.context.waitTick();
		}
		checkEquals(typed, this.value(name), "the typed listen port on the page");
		this.context.waitTicks(OneConfigView.LISTEN_PORT_SETTLE_TICKS / 2);
		checkEquals(original, this.compute(DgLabConfig::listenPort), "listen port before it has settled");
		this.context.waitFor("the typed listen port to be applied", client -> DgLab.config().listenPort() == typed);
		this.context.waitFor("the server to listen on the typed port", client -> DgLab.controller().server().port() == typed
				&& DgLab.controller().server().state() == PairingServer.State.LISTENING);
		checkEquals(typed, loadSavedConfig(this.context).listenPort(), "saved listen port");

		configure(this.context, config -> config.setConnection(original, config.qrAddress(), config.qrPort()));
		this.context.waitFor("the server to listen on the original port", client -> DgLab.controller().server().port() == original
				&& DgLab.controller().server().state() == PairingServer.State.LISTENING);
	}

	/** The switch on the mod's card in OneConfig is the master switch. */
	private void checkCardSwitch() {
		this.context.runOnClient(client -> {
			OneConfigAccess.page().enabled = false;
			// What OneConfig does when the card's switch is clicked.
			OneConfigAccess.page().save();
		});
		check(!get(this.context, ToggleSetting.ENABLED), "turning the card off must turn the output off");
		check(!loadSavedConfig(this.context).get(ToggleSetting.ENABLED), "the output must be saved as off");
		configure(this.context, config -> config.set(ToggleSetting.ENABLED, true));
		check(this.context.computeOnClient(client -> OneConfigAccess.page().enabled), "turning the output on must turn the card on");
		this.checkNothingStored();
	}

	/**
	 * Takes screenshots of OneConfig's list of mods and of the page in both languages, then uses the page's buttons:
	 * each opens one of the mod's screens, and leaving that screen returns to OneConfig. OneConfig cannot draw Chinese,
	 * so in Chinese the page must be in English.
	 */
	private void checkScreens() {
		String english = null;
		for (String language : LANGUAGES) {
			this.context.switchLanguage(language);
			String prefix = "oneconfig-" + language.toLowerCase(Locale.ROOT) + "-";
			String section = this.context.computeOnClient(client -> {
				String name = OneConfigAccess.sections().get(1).getName();
				checkEquals(OneConfigAccess.text(DgLabConfigScreen.CONNECTION_SECTION_KEY), name,
						"the connection section's name after switching to " + language);
				for (BasicOption option : OneConfigAccess.options()) {
					check(OneConfigView.isDrawable(option.name) && OneConfigView.isDrawable(option.description),
							"OneConfig cannot draw the texts of " + option.name + " in " + language);
				}
				OneConfigAccess.option(OneConfigAccess.text(ToggleSetting.ENABLED.captionKey()));
				return name;
			});
			if (english == null) {
				english = section;
			} else {
				check(!this.context.computeOnClient(client -> OneConfigView.isDrawable(I18n.format(DgLabConfigScreen.CONNECTION_SECTION_KEY))),
						"OneConfig is expected to be unable to draw " + language);
				checkEquals(english, section, "the connection section's name in " + language);
			}
			this.context.runOnClient(client -> OneConfigAccess.openModList());
			this.context.waitFor("OneConfig's list of mods", client -> OneConfigAccess.showsModList(client.currentScreen));
			this.context.waitTicks(OPEN_TICKS);
			this.context.takeScreenshot(prefix + "mods");
			this.openPage();
			this.context.takeScreenshot(prefix + "page");
		}
		this.context.switchLanguage("en_US");

		// Change a setting on the page, then put it back with the reset button on the mod's own screen.
		this.set(this.text(DgLabConfigScreen.OUTPUT_MULTIPLIER_KEY), 300);
		this.openPage();
		this.clickButton(this.text(DgLabConfigScreen.TITLE_KEY), DgLabConfigScreen.class);
		click(this.context, ScreenAccess.reset(ScreenAccess.OUTPUT_MULTIPLIER));
		this.leaveScreen("settings");
		checkEquals(DgLabConfig.DEFAULT_OUTPUT_MULTIPLIER, this.value(this.text(DgLabConfigScreen.OUTPUT_MULTIPLIER_KEY)),
				"the output multiplier on the page after resetting it on the mod's screen");

		// Pairing can take longer than OneConfig waits before it shows the list of mods again.
		this.clickButton(this.text(DgLabConfigScreen.PAIR_KEY), PairingScreen.class);
		int resetTicks = this.context.computeOnClient(client -> OneConfigAccess.timeUntilReset()) * TICKS_PER_SECOND;
		this.context.waitTicks(resetTicks + TICKS_PER_SECOND);
		this.leaveScreen("pairing");
		this.clickButton(this.text(DgLabConfigScreen.WAVEFORMS_KEY), WaveformScreen.class);
		this.leaveScreen("waveforms");
		this.context.setScreen(() -> null);
	}

	/** Opens the mod's page the way OneConfig's mod card does. */
	private void openPage() {
		this.context.runOnClient(client -> OneConfigAccess.page().openGui());
		this.context.waitFor("the mod's page in OneConfig", client -> OneConfigAccess.showsModPage(client.currentScreen));
		this.context.waitTicks(OPEN_TICKS);
	}

	/** Clicks a button on the mod's page in OneConfig and waits for the screen it opens. */
	private void clickButton(final String name, final Class<? extends GuiScreen> screen) {
		this.context.runOnClient(client -> {
			check(OneConfigAccess.showsModPage(client.currentScreen), "expected the mod's page, got " + OneConfigAccess.describe(client.currentScreen));
			OneConfigAccess.click((ConfigButton) OneConfigAccess.option(name));
		});
		this.context.waitForScreen(screen);
		this.context.moveCursor(0, 0);
		this.context.waitTicks(2);
	}

	/** Leaves one of the mod's screens with Done, which must return to OneConfig, and takes a screenshot there. */
	private void leaveScreen(final String name) {
		click(this.context, ScreenAccess.DONE);
		this.context.waitFor("OneConfig after leaving the " + name + " screen",
				client -> client.currentScreen != null && OneConfigAccess.showsModPage(client.currentScreen)
						|| OneConfigAccess.showsModList(client.currentScreen));
		this.context.waitTicks(OPEN_TICKS);
		String shown = this.context.computeOnClient(client -> OneConfigAccess.describe(client.currentScreen));
		LOGGER.info("After leaving the {} screen: {}", name, shown);
		this.context.takeScreenshot("oneconfig-after-" + name);
		check(this.context.computeOnClient(client -> OneConfigAccess.showsModPage(client.currentScreen)),
				"leaving the " + name + " screen must return to the mod's page, got " + shown);
	}

	/** OneConfig never writes a file of its own for the mod. */
	private void checkNothingStored() {
		List<File> files = this.context.computeOnClient(client -> {
			List<File> found = new ArrayList<>();
			for (File file : OneConfigAccess.storageFiles()) {
				if (file.exists()) {
					found.add(file);
				}
			}
			try (Stream<Path> paths = Files.walk(client.mcDataDir.toPath())) {
				found.addAll(paths.filter(path -> path.getFileName().toString().equals(OneConfigAccess.fileName()))
						.map(Path::toFile).collect(Collectors.toList()));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			return found;
		});
		checkEquals(new ArrayList<File>(), files, "files OneConfig wrote for the mod");
	}

	private void set(final String name, final Object value) {
		this.context.runOnClient(client -> OneConfigAccess.set(OneConfigAccess.option(name), value));
	}

	private Object value(final String name) {
		return this.context.computeOnClient(client -> OneConfigAccess.get(OneConfigAccess.option(name)));
	}

	private <T> T compute(final java.util.function.Function<DgLabConfig, T> function) {
		return this.context.computeOnClient(client -> function.apply(DgLab.config()));
	}

	private String channelValueName(final ChannelOption option, final Channel channel) {
		return this.context.computeOnClient(client -> OneConfigAccess.channelValueName(option, channel));
	}

	private String caption(final ToggleSetting setting) {
		return this.text(setting.captionKey());
	}

	/** The text of a translation key in the page's language. */
	private String text(final String key) {
		return this.context.computeOnClient(client -> OneConfigAccess.text(key));
	}

	/** Fails if {@code text} is empty, an untranslated key, or has characters OneConfig cannot draw. */
	private static void checkTranslated(final String text, final String what) {
		check(text != null && !text.isEmpty() && !text.startsWith("options.") && !text.startsWith("key."), what + " is not translated: " + text);
		check(OneConfigView.isDrawable(text), "OneConfig cannot draw the " + what + ": " + text);
	}
}
