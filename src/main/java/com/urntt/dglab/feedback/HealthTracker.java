package com.urntt.dglab.feedback;

import static com.urntt.dglab.util.Clamp.clamp;

/**
 * Derives damage and death from a sequence of health values: every value the server sends for the local player, or
 * the second player's health sampled once per tick.
 */
public final class HealthTracker {
	/**
	 * What changed since the previous sample: the health lost, or 0, and whether the player went from alive to dead.
	 */
	public static final class Change {
		public static final Change NONE = new Change(0.0F, false);

		private final float damage;
		private final boolean died;

		public Change(final float damage, final boolean died) {
			this.damage = damage;
			this.died = died;
		}

		public float damage() {
			return this.damage;
		}

		public boolean died() {
			return this.died;
		}

		@Override
		public boolean equals(final Object other) {
			if (this == other) {
				return true;
			}
			if (!(other instanceof Change)) {
				return false;
			}
			Change that = (Change) other;
			return Float.compare(this.damage, that.damage) == 0 && this.died == that.died;
		}

		@Override
		public int hashCode() {
			return Float.floatToIntBits(this.damage) * 31 + (this.died ? 1 : 0);
		}

		@Override
		public String toString() {
			return "Change[damage=" + this.damage + ", died=" + this.died + "]";
		}
	}

	private static final float UNKNOWN = Float.NaN;

	private float lastHealth = UNKNOWN;

	/**
	 * Records a sample and returns the change since the previous one. The first sample after {@link #reset()} only
	 * sets the baseline.
	 */
	public Change sample(final float health) {
		float previous = this.lastHealth;
		this.lastHealth = health;
		if (Float.isNaN(previous) || health >= previous) {
			return Change.NONE;
		}
		return new Change(previous - health, previous > 0.0F && health <= 0.0F);
	}

	/** Whether the last sample showed the player alive. */
	public boolean isAlive() {
		return !Float.isNaN(this.lastHealth) && this.lastHealth > 0.0F;
	}

	public void reset() {
		this.lastHealth = UNKNOWN;
	}

	/**
	 * Returns the share of its health a player has lost, from 0 to 1.
	 */
	public static float lostShare(final float health, final float maxHealth) {
		return maxHealth > 0.0F ? clamp((maxHealth - health) / maxHealth, 0.0F, 1.0F) : 0.0F;
	}
}
