package com.urntt.dglab.waveform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.urntt.dglab.protocol.AppCommands;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.protocol.SocketMessage;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WaveformTest {
	private static final Waveform THUMP = WaveformPreset.THUMP.waveform();

	@Test
	void frames() {
		assertEquals(Arrays.asList("0A0A0A0A64646464", "0A0A0A0A64646464", "0A0A0A0A64503C28", "0A0A0A0A14000000"), THUMP.frames());
		assertEquals(8, THUMP.durationTicks());
		assertEquals(THUMP, Waveform.parseFrames(THUMP.frames()).orElse(null), "frames round trip");
	}

	@Test
	void codes() {
		assertEquals(THUMP, Waveform.parseCode(THUMP.code()).orElse(null), "code round trip");
		assertEquals(THUMP, Waveform.parseCode("[" + THUMP.code().toLowerCase(Locale.ROOT) + "]\n").orElse(null), "code in brackets and lower case");
		assertEquals(THUMP, Waveform.parseCode(String.join(" ", THUMP.frames())).orElse(null), "code without quotes");
		assertFalse(Waveform.parseCode("").isPresent(), "empty code");
	}

	@Test
	void invalidFrames() {
		assertFalse(Waveform.parseFrames(Collections.singletonList("0A0A0A0A646464")).isPresent(), "a short frame");
		assertFalse(Waveform.parseFrames(Collections.singletonList("0A0A0A0A6464646G")).isPresent(), "a frame that is not hexadecimal");
		assertFalse(Waveform.parseFrames(Collections.singletonList("090A0A0A64646464")).isPresent(), "a frequency below the minimum");
		assertFalse(Waveform.parseFrames(Collections.singletonList("F10A0A0A64646464")).isPresent(), "a frequency above the maximum");
		assertFalse(Waveform.parseFrames(Collections.singletonList("0A0A0A0A64646465")).isPresent(), "an intensity above 100");
		assertFalse(Waveform.parseFrames(Collections.nCopies(Waveform.MAX_FRAMES + 1, "0A0A0A0A64646464")).isPresent(), "too many frames");
	}

	/** The longest waveform must fit into one protocol message, with IDs as long as the server's. */
	@Test
	void longestWaveformFitsIntoOneMessage() {
		Waveform longest = Waveform.parseFrames(Collections.nCopies(Waveform.MAX_FRAMES, "F0F0F0F064646464")).get();
		String id = UUID.randomUUID().toString();
		int length = new SocketMessage(SocketMessage.TYPE_MSG, id, id, AppCommands.pulse(Channel.A, longest.frames())).toJson().length();
		assertTrue(length <= SocketMessage.MAX_LENGTH, "the longest pulse message has " + length + " characters");
		assertTrue(Waveform.MAX_FRAMES <= AppCommands.MAX_PULSE_FRAMES, "the longest waveform has more frames than one command may carry");
	}

	@Test
	void slots() {
		for (WaveformSlot slot : WaveformSlot.values()) {
			assertEquals(slot, WaveformSlot.byId(slot.id()).orElse(null), "slot looked up by its ID");
			assertEquals(slot, WaveformSlot.of(slot.channel(), slot.kind()), "slot looked up by channel and kind");
		}
		for (WaveformPreset preset : WaveformPreset.values()) {
			assertEquals(preset, WaveformPreset.byId(preset.id()).orElse(null), "preset looked up by its ID");
		}
	}
}
