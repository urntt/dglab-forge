package com.urntt.dglab;

import net.minecraft.client.resources.I18n;

/**
 * Builds option labels the way vanilla's options screens do, so they match the game's own buttons.
 */
public final class Texts {
	private Texts() {
	}

	/** Returns for example "DG-LAB Output: ON", using vanilla's translated ON and OFF. */
	public static String optionStatus(final String captionKey, final boolean value) {
		return labelled(captionKey, onOff(value));
	}

	/** Vanilla's translated ON or OFF. */
	public static String onOff(final boolean value) {
		return I18n.format(value ? "options.on" : "options.off");
	}

	/** Returns the translated caption followed by {@code value}, for example "Output Multiplier: 100%". */
	public static String labelled(final String captionKey, final String value) {
		return I18n.format(captionKey) + ": " + value;
	}
}
