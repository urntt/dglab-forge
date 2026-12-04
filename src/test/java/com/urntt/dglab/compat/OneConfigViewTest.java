package com.urntt.dglab.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.protocol.AppCommands;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.waveform.WaveformPreset;
import com.urntt.dglab.waveform.WaveformSlot;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** How the OneConfig page reads and writes the settings. */
class OneConfigViewTest {
	@TempDir
	Path directory;

	private DgLabConfig config;
	private OneConfigView view;
	private final AtomicInteger saves = new AtomicInteger();

	@BeforeEach
	void load() {
		this.config = DgLabConfig.load(this.directory.resolve("dglab.json"));
		this.config.addListener(this.saves::incrementAndGet);
		this.view = new OneConfigView(this.config);
	}

	@Test
	void togglesAreTheStoredSettings() {
		OneConfigView.Binding<Boolean> hudLimit = this.view.toggle(ToggleSetting.HUD_LIMIT);
		assertFalse(hudLimit.get());
		hudLimit.set(true);
		assertTrue(this.config.get(ToggleSetting.HUD_LIMIT), "a switch on the page changes the setting");
		this.config.set(ToggleSetting.HUD_LIMIT, false);
		assertFalse(hudLimit.get(), "a change elsewhere shows on the page");
	}

	/** OneConfig's number fields write their value on every frame; an unchanged value must not save the file again. */
	@Test
	void unchangedValuesAreNotWritten() {
		OneConfigView.Binding<Integer> multiplier = this.view.outputMultiplier();
		for (int frame = 0; frame < 10; frame++) {
			multiplier.set(this.config.outputMultiplier());
			this.view.qrPort().set(this.config.qrPort());
			this.view.listenPort().set(this.config.listenPort());
		}
		assertEquals(0, this.saves.get(), "saves for values that did not change");
		multiplier.set(150);
		assertEquals(150, this.config.outputMultiplier());
		assertEquals(1, this.saves.get());
	}

	/** A typed listen port only takes effect once it stopped changing, so typing does not move the server each time. */
	@Test
	void listenPortSettlesBeforeItIsApplied() {
		OneConfigView.Binding<Integer> listenPort = this.view.listenPort();
		listenPort.set(1);
		listenPort.set(12);
		listenPort.set(123);
		assertEquals(123, listenPort.get(), "the page shows the port as typed");
		assertEquals(Optional.of(123), this.view.pendingListenPort());
		assertEquals(DgLabConfig.DEFAULT_PORT, this.config.listenPort(), "the setting must not change while typing");
		for (int tick = 1; tick < OneConfigView.LISTEN_PORT_SETTLE_TICKS; tick++) {
			// The field writes the same value again on every frame; that must not restart the wait.
			listenPort.set(123);
			this.view.tick();
		}
		assertEquals(DgLabConfig.DEFAULT_PORT, this.config.listenPort(), "the setting one tick before the port settled");
		this.view.tick();
		assertEquals(123, this.config.listenPort(), "the setting once the port settled");
		assertFalse(this.view.pendingListenPort().isPresent());

		// Typing the current port again cancels a pending change.
		listenPort.set(4567);
		listenPort.set(123);
		assertFalse(this.view.pendingListenPort().isPresent(), "a pending port equal to the current one");
		for (int tick = 0; tick < OneConfigView.LISTEN_PORT_SETTLE_TICKS * 2; tick++) {
			this.view.tick();
		}
		assertEquals(123, this.config.listenPort());

		listenPort.set(0);
		listenPort.set(DgLabConfig.MAX_PORT + 1);
		assertFalse(this.view.pendingListenPort().isPresent(), "an invalid port must be ignored");
	}

	@Test
	void qrAddressAndPort() {
		OneConfigView.Binding<String> address = this.view.qrAddress();
		address.set("192.168.1.20");
		assertEquals("192.168.1.20", this.config.qrAddress());
		address.set("my-pc.example.com");
		assertEquals("my-pc.example.com", this.config.qrAddress());
		address.set("not a host");
		address.set(" 10.0.0.1");
		assertEquals("my-pc.example.com", this.config.qrAddress(), "invalid addresses must be ignored");
		address.set(DgLabConfig.QR_ADDRESS_AUTOMATIC);
		assertEquals(DgLabConfig.QR_ADDRESS_AUTOMATIC, this.config.qrAddress(), "an empty address picks one automatically");

		OneConfigView.Binding<Integer> qrPort = this.view.qrPort();
		qrPort.set(DgLabConfig.MAX_PORT);
		assertEquals(DgLabConfig.MAX_PORT, this.config.qrPort());
		qrPort.set(-1);
		qrPort.set(DgLabConfig.MAX_PORT + 1);
		assertEquals(DgLabConfig.MAX_PORT, this.config.qrPort(), "invalid ports must be ignored");
		qrPort.set(DgLabConfig.QR_PORT_SAME_AS_LISTEN);
		assertEquals(DgLabConfig.QR_PORT_SAME_AS_LISTEN, this.config.qrPort());
	}

	@Test
	void ranges() {
		assertFalse(this.view.outputMultiplier().isValid(-1));
		assertTrue(this.view.outputMultiplier().isValid(DgLabConfig.MAX_OUTPUT_MULTIPLIER));
		assertFalse(this.view.outputMultiplier().isValid(DgLabConfig.MAX_OUTPUT_MULTIPLIER + 1));
		assertFalse(this.view.outputMultiplier().isValid(null));

		this.view.hudX().set(30);
		this.view.hudY().set(70);
		this.view.hudY().set(DgLabConfig.MAX_HUD_PERCENT + 1);
		assertEquals(30, this.config.hudX());
		assertEquals(70, this.config.hudY());

		this.view.quitStrength().set(AppCommands.MAX_STRENGTH);
		this.view.quitStrength().set(AppCommands.MAX_STRENGTH + 1);
		assertEquals(AppCommands.MAX_STRENGTH, this.config.secondPlayerQuitStrength());
	}

	@Test
	void secondPlayer() {
		OneConfigView.Binding<String> player = this.view.secondPlayer();
		player.set("Alex_2");
		assertEquals("Alex_2", this.config.secondPlayer());
		player.set("two words");
		player.set("abcdefghijklmnopq");
		assertEquals("Alex_2", this.config.secondPlayer(), "invalid names must be ignored");
		this.view.quitStrength().set(30);
		assertEquals("Alex_2", this.config.secondPlayer(), "changing the strength keeps the player");
		player.set("");
		assertEquals("", this.config.secondPlayer(), "an empty name means nobody");
		assertEquals(30, this.config.secondPlayerQuitStrength(), "changing the player keeps the strength");
	}

	/** Strengths are whole numbers, factors are decimals, and durations are shown in seconds. */
	@Test
	void channelValuesUseTheUnitsThePlayerSees() {
		OneConfigView.Binding<Number> floor = this.view.channelValue(Channel.A, ChannelOption.FLOOR_STRENGTH);
		assertEquals(Integer.valueOf(40), floor.get());
		floor.set(25.4F);
		assertEquals(25.0, this.config.value(Channel.A, ChannelOption.FLOOR_STRENGTH), "a strength is rounded to a whole number");
		assertEquals(ChannelOption.FLOOR_STRENGTH.defaultValue(), this.config.value(Channel.B, ChannelOption.FLOOR_STRENGTH),
				"the other channel's value");

		OneConfigView.Binding<Number> hold = this.view.channelValue(Channel.B, ChannelOption.HOLD_TICKS);
		assertEquals(Float.valueOf(2.5F), hold.get(), "50 ticks are 2.5 seconds");
		hold.set(1.25F);
		assertEquals(25.0, this.config.value(Channel.B, ChannelOption.HOLD_TICKS), "1.25 seconds are 25 ticks");
		hold.set(100.0F);
		assertEquals(ChannelOption.HOLD_TICKS.max(), this.config.value(Channel.B, ChannelOption.HOLD_TICKS), "a duration above the maximum");

		OneConfigView.Binding<Number> perDamage = this.view.channelValue(Channel.A, ChannelOption.STRENGTH_PER_DAMAGE);
		assertEquals(Float.valueOf(3.0F), perDamage.get());
		int savesBefore = this.saves.get();
		for (int frame = 0; frame < 10; frame++) {
			perDamage.set(1.26F);
		}
		assertEquals(1.3, this.config.value(Channel.A, ChannelOption.STRENGTH_PER_DAMAGE), 1.0E-9, "a factor is rounded to its step");
		assertEquals(savesBefore + 1, this.saves.get(), "a value finer than the step, written on every frame, is saved once");
		perDamage.set(Float.NaN);
		assertEquals(1.3, this.config.value(Channel.A, ChannelOption.STRENGTH_PER_DAMAGE), 1.0E-9, "NaN must be ignored");
	}

	@Test
	void waveformChoices() {
		List<String> keys = OneConfigView.waveformChoiceKeys();
		WaveformPreset[] presets = WaveformPreset.values();
		assertEquals(presets.length + 1, keys.size(), "every preset and the custom waveform");
		for (WaveformPreset preset : presets) {
			assertEquals(preset.labelKey(), keys.get(preset.ordinal()));
		}

		OneConfigView.Binding<Integer> choice = this.view.waveformChoice(WaveformSlot.A_DAMAGE);
		assertEquals(Integer.valueOf(WaveformSlot.A_DAMAGE.defaultPreset().ordinal()), choice.get());
		choice.set(presets.length);
		assertFalse(this.config.waveformPreset(WaveformSlot.A_DAMAGE).isPresent(), "the last choice is the custom waveform");
		assertEquals(Integer.valueOf(presets.length), choice.get());
		choice.set(WaveformPreset.STAIRS.ordinal());
		assertEquals(Optional.of(WaveformPreset.STAIRS), this.config.waveformPreset(WaveformSlot.A_DAMAGE));
		choice.set(-1);
		choice.set(presets.length + 1);
		assertEquals(Optional.of(WaveformPreset.STAIRS), this.config.waveformPreset(WaveformSlot.A_DAMAGE), "invalid choices must be ignored");
	}

	@Test
	void drawableTextIsLatinGreekCyrillicOrPunctuation() {
		assertTrue(OneConfigView.isDrawable("Hold After Damage - Channel A (s)"));
		assertTrue(OneConfigView.isDrawable("Ελληνικά, Русский, Español\u2026"));
		assertFalse(OneConfigView.isDrawable("\u53D7\u4F24\u540E\u4FDD\u6301\u65F6\u95F4"));
		assertFalse(OneConfigView.isDrawable("A \u901A\u9053"));
	}
}
