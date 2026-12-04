package com.urntt.dglab.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.urntt.dglab.protocol.AppCommands;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.server.PairingUrl;
import com.urntt.dglab.waveform.Waveform;
import com.urntt.dglab.waveform.WaveformPreset;
import com.urntt.dglab.waveform.WaveformSlot;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DgLabConfigTest {
	@TempDir
	Path directory;

	@Test
	void missingFileIsCreatedWithTheDefaults() {
		Path path = this.directory.resolve("config.json");
		DgLabConfig defaults = DgLabConfig.load(path);
		assertTrue(Files.exists(path), "a missing config file must be created");
		for (ToggleSetting setting : ToggleSetting.values()) {
			assertEquals(setting.defaultValue(), defaults.get(setting), "default of " + setting.id());
		}
		for (Channel channel : Channel.values()) {
			for (ChannelOption option : ChannelOption.values()) {
				assertEquals(option.defaultValue(), defaults.value(channel, option), "default of " + option.id());
			}
		}
		assertEquals(DgLabConfig.DEFAULT_PORT, defaults.listenPort());
		assertEquals(DgLabConfig.QR_ADDRESS_AUTOMATIC, defaults.qrAddress());
		assertEquals(DgLabConfig.QR_PORT_SAME_AS_LISTEN, defaults.qrPort());
		assertEquals(DgLabConfig.DEFAULT_HUD_PERCENT, defaults.hudX());
		assertEquals(DgLabConfig.DEFAULT_HUD_PERCENT, defaults.hudY());
		assertEquals("", defaults.secondPlayer());
		assertEquals(0, defaults.secondPlayerQuitStrength(), "strength added when the second player leaves");
		assertEquals(100, defaults.outputMultiplier());
		for (WaveformSlot slot : WaveformSlot.values()) {
			assertEquals(slot.defaultPreset(), defaults.waveformPreset(slot).orElse(null), "default preset of " + slot.id());
		}
	}

	@Test
	void changesAreSaved() {
		Path path = this.directory.resolve("config.json");
		DgLabConfig config = DgLabConfig.load(path);
		config.set(ToggleSetting.HUD_LIMIT, true);
		config.setValue(Channel.B, ChannelOption.STRENGTH_PER_DAMAGE, 1.26);
		config.setConnection(12345, "192.168.1.20", 23456);
		config.setHudX(40);
		config.setOutputMultiplier(1001);
		assertEquals(DgLabConfig.MAX_OUTPUT_MULTIPLIER, config.outputMultiplier(), "an output multiplier above the maximum");
		config.setOutputMultiplier(-5);
		assertEquals(0, config.outputMultiplier(), "a negative output multiplier");
		config.setOutputMultiplier(250);
		config.setTwoPlayer("  Alex  ", 30);
		Waveform custom = Waveform.ofIntensities(100, 10, 20, 30, 40);
		config.setCustomWaveform(WaveformSlot.B_RECOVERY, custom);
		config.useCustomWaveform(WaveformSlot.B_RECOVERY);
		config.setWaveformPreset(WaveformSlot.A_DAMAGE, WaveformPreset.STAIRS);

		DgLabConfig saved = DgLabConfig.load(path);
		assertTrue(saved.get(ToggleSetting.HUD_LIMIT), "a toggle must be saved");
		assertEquals(1.3, saved.value(Channel.B, ChannelOption.STRENGTH_PER_DAMAGE), "a value is saved rounded to its step");
		assertEquals(3.0, saved.value(Channel.A, ChannelOption.STRENGTH_PER_DAMAGE), "the other channel's value");
		assertEquals(12345, saved.listenPort());
		assertEquals("192.168.1.20", saved.qrAddress());
		assertEquals(23456, saved.qrPort());
		assertEquals(40, saved.hudX());
		assertEquals(250, saved.outputMultiplier());
		assertEquals("Alex", saved.secondPlayer());
		assertEquals(30, saved.secondPlayerQuitStrength());
		assertFalse(saved.waveformPreset(WaveformSlot.B_RECOVERY).isPresent(), "the slot must use its custom waveform");
		assertEquals(custom, saved.waveform(WaveformSlot.B_RECOVERY), "saved custom waveform");
		assertEquals(WaveformPreset.STAIRS.waveform(), saved.waveform(WaveformSlot.A_DAMAGE), "saved preset");
		String pairingUrl = PairingUrl.of(saved, "terminal");
		assertEquals("ws://192.168.1.20:23456/terminal", pairingUrl.substring(pairingUrl.lastIndexOf('#') + 1),
				"pairing address from the settings");
	}

	@Test
	void listenersHearEveryChange() {
		DgLabConfig config = DgLabConfig.load(this.directory.resolve("config.json"));
		AtomicInteger changes = new AtomicInteger();
		config.addListener(changes::incrementAndGet);
		config.set(ToggleSetting.HUD, false);
		config.setHudY(50);
		config.setTwoPlayer("Alex", 0);
		assertEquals(3, changes.get());
	}

	/** A file from an older version, or edited by hand, keeps what it has and gains everything else. */
	@Test
	void partialFileIsCompleted() throws IOException {
		Path partial = this.write("partial.json", "{\"toggles\":{\"enabled\":false},\"channels\":{\"a\":{\"hold_ticks\":7}}}");
		DgLabConfig completed = DgLabConfig.load(partial);
		assertFalse(completed.get(ToggleSetting.ENABLED), "a stored toggle must be kept");
		assertTrue(completed.get(ToggleSetting.CHANNEL_A), "a missing toggle must get its default");
		assertEquals(7.0, completed.value(Channel.A, ChannelOption.HOLD_TICKS), "a stored value must be kept");
		assertEquals(ChannelOption.HOLD_TICKS.defaultValue(), completed.value(Channel.B, ChannelOption.HOLD_TICKS),
				"a missing value must get its default");
		assertTrue(read(partial).contains("\"two_player\""), "a completed file must be written back");
	}

	@Test
	void invalidValuesAreRepaired() throws IOException {
		Path invalid = this.write("invalid.json", "{\"output_multiplier\":5000,\"connection\":{\"listen_port\":70000,\"qr_port\":-1},"
				+ "\"hud\":{\"x\":500},\"channels\":{\"a\":{\"decay_interval\":0,\"strength_per_damage\":99}},"
				+ "\"two_player\":{\"player\":\"a name that is far too long\",\"quit_strength\":999},"
				+ "\"waveforms\":{\"a_damage\":{\"preset\":\"nope\",\"custom\":[\"zz\"]}}}");
		DgLabConfig repaired = DgLabConfig.load(invalid);
		assertEquals(DgLabConfig.DEFAULT_PORT, repaired.listenPort(), "an invalid listen port");
		assertEquals(DgLabConfig.MAX_OUTPUT_MULTIPLIER, repaired.outputMultiplier(), "an out-of-range output multiplier");
		assertEquals(DgLabConfig.QR_PORT_SAME_AS_LISTEN, repaired.qrPort(), "an invalid QR port");
		assertEquals(DgLabConfig.MAX_HUD_PERCENT, repaired.hudX(), "an out-of-range HUD position");
		assertEquals(1.0, repaired.value(Channel.A, ChannelOption.DECAY_INTERVAL), "a decay interval below the minimum");
		assertEquals(20.0, repaired.value(Channel.A, ChannelOption.STRENGTH_PER_DAMAGE), "a strength per damage above the maximum");
		assertEquals(DgLabConfig.MAX_PLAYER_NAME_LENGTH, repaired.secondPlayer().length(), "length of a player name that is too long");
		assertEquals(AppCommands.MAX_STRENGTH, repaired.secondPlayerQuitStrength(), "a strength above the maximum");
		assertEquals(WaveformPreset.THUMP, repaired.waveformPreset(WaveformSlot.A_DAMAGE).orElse(null), "an unknown preset");
		assertEquals(WaveformPreset.THUMP.waveform(), repaired.customWaveform(WaveformSlot.A_DAMAGE), "an invalid custom waveform");
	}

	@Test
	void unreadableFileFallsBackToTheDefaultsAndIsKept() throws IOException {
		Path unreadable = this.write("unreadable.json", "{ not json");
		DgLabConfig fallback = DgLabConfig.load(unreadable);
		assertTrue(fallback.get(ToggleSetting.ENABLED), "an unreadable file must fall back to the defaults");
		assertEquals("{ not json", read(unreadable), "an unreadable file must be left untouched");

		Path wrongShape = this.write("wrong-shape.json", "[1, 2]");
		DgLabConfig wrongShapeFallback = DgLabConfig.load(wrongShape);
		assertEquals(DgLabConfig.DEFAULT_PORT, wrongShapeFallback.listenPort(), "a file that is not a JSON object must fall back to the defaults");
		assertEquals("[1, 2]", read(wrongShape), "a file that is not a JSON object must be left untouched");
	}

	private Path write(final String name, final String text) throws IOException {
		Path path = this.directory.resolve(name);
		Files.write(path, text.getBytes(StandardCharsets.UTF_8));
		return path;
	}

	private static String read(final Path path) throws IOException {
		return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
	}
}
