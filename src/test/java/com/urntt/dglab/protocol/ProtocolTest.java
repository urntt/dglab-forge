package com.urntt.dglab.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;

class ProtocolTest {
	@Test
	void commands() {
		assertEquals("strength-1+1+12", AppCommands.increaseStrength(Channel.A, 12));
		assertEquals("strength-2+0+3", AppCommands.decreaseStrength(Channel.B, 3));
		assertEquals("strength-2+2+0", AppCommands.setStrength(Channel.B, 0));
		assertEquals("clear-1", AppCommands.clear(Channel.A));
		assertEquals("pulse-B:[\"0A0A0A0A64646464\",\"0A0A0A0A00000000\"]",
				AppCommands.pulse(Channel.B, Arrays.asList("0A0A0A0A64646464", "0A0A0A0A00000000")));
		assertEquals(Arrays.asList("strength-1+2+0", "clear-1", "strength-2+2+0", "clear-2"), AppCommands.silenceAll());
	}

	@Test
	void messages() {
		SocketMessage message = new SocketMessage(SocketMessage.TYPE_MSG, "terminal", "app",
				AppCommands.pulse(Channel.A, Collections.singletonList("0A0A0A0A64646464")));
		assertEquals("{\"type\":\"msg\",\"clientId\":\"terminal\",\"targetId\":\"app\",\"message\":\"pulse-A:[\\\"0A0A0A0A64646464\\\"]\"}",
				message.toJson());
		assertEquals(message, SocketMessage.parse(message.toJson()).orElse(null), "round trip");
		assertFalse(SocketMessage.parse("not json").isPresent(), "text that is not JSON");
		assertFalse(SocketMessage.parse("[1]").isPresent(), "a JSON array");
		assertFalse(SocketMessage.parse("\"text\"").isPresent(), "a JSON string");
		assertFalse(SocketMessage.parse("{\"type\":\"msg\",\"clientId\":\"a\"}").isPresent(), "a message without all four fields");
		assertFalse(SocketMessage.parse("{\"type\":\"msg\",\"clientId\":\"a\",\"targetId\":\"b\",\"message\":{}}").isPresent(),
				"a message whose field is not text");
	}

	@Test
	void strengthReports() {
		assertEquals(new StrengthReport(11, 7, 100, 35), StrengthReport.parse("strength-11+7+100+35").orElse(null));
		assertEquals("strength-11+7+100+35", new StrengthReport(11, 7, 100, 35).toMessage());
		assertFalse(StrengthReport.parse("strength-1+1+12").isPresent(), "a strength command is not a strength report");
		assertFalse(StrengthReport.parse("feedback-3").isPresent(), "a feedback message is not a strength report");
	}
}
