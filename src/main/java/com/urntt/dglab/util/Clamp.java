package com.urntt.dglab.util;

/**
 * Limits a value to a range, like {@code Math.clamp} in newer Java versions.
 */
public final class Clamp {
	private Clamp() {
	}

	public static int clamp(final long value, final int min, final int max) {
		return (int) Math.min(max, Math.max(min, value));
	}

	public static double clamp(final double value, final double min, final double max) {
		return Math.min(max, Math.max(min, value));
	}

	public static float clamp(final float value, final float min, final float max) {
		return Math.min(max, Math.max(min, value));
	}
}
