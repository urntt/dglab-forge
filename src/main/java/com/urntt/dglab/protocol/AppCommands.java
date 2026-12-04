package com.urntt.dglab.protocol;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Builds the commands the DG-LAB app accepts in the {@code message} field of a {@link SocketMessage#TYPE_MSG} message.
 */
public final class AppCommands {
	/** The highest strength a channel can have. */
	public static final int MAX_STRENGTH = 200;
	/** The most pulse frames the app accepts in one command. */
	public static final int MAX_PULSE_FRAMES = 100;

	private static final int MODE_DECREASE = 0;
	private static final int MODE_INCREASE = 1;
	private static final int MODE_SET = 2;

	private AppCommands() {
	}

	public static String decreaseStrength(final Channel channel, final int amount) {
		return strength(channel, MODE_DECREASE, amount);
	}

	public static String increaseStrength(final Channel channel, final int amount) {
		return strength(channel, MODE_INCREASE, amount);
	}

	public static String setStrength(final Channel channel, final int value) {
		return strength(channel, MODE_SET, value);
	}

	/**
	 * Appends pulse frames to the channel's queue. Each frame is 8 bytes in hexadecimal and lasts 100 ms.
	 */
	public static String pulse(final Channel channel, final List<String> frames) {
		StringBuilder command = new StringBuilder("pulse-").append(channel.letter()).append(":[");
		for (int i = 0; i < frames.size(); i++) {
			if (i > 0) {
				command.append(',');
			}
			command.append('"').append(frames.get(i)).append('"');
		}
		return command.append(']').toString();
	}

	/**
	 * Empties the channel's pulse queue.
	 */
	public static String clear(final Channel channel) {
		return "clear-" + channel.number();
	}

	/**
	 * The commands that leave a channel without output: zero strength and an empty pulse queue.
	 */
	public static List<String> silence(final Channel channel) {
		return Collections.unmodifiableList(Arrays.asList(setStrength(channel, 0), clear(channel)));
	}

	/**
	 * The commands that leave both channels without output.
	 */
	public static List<String> silenceAll() {
		List<String> commands = new ArrayList<>();
		for (Channel channel : Channel.values()) {
			commands.addAll(silence(channel));
		}
		return Collections.unmodifiableList(commands);
	}

	private static String strength(final Channel channel, final int mode, final int value) {
		return "strength-" + channel.number() + "+" + mode + "+" + value;
	}
}
