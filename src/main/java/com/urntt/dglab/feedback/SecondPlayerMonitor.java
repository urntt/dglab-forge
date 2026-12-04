package com.urntt.dglab.feedback;

import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.integrated.IntegratedServer;

/**
 * Watches the health of the second player of two-player mode. That only works while this client hosts a world
 * opened to LAN, because only then the other player's health is known here, on the integrated server.
 */
public final class SecondPlayerMonitor {
	/**
	 * The state of two-player mode for one client tick: whether the second player is in the world, their name (an
	 * empty string while inactive), the share of health they have lost (from 0 to 1), their damage and death since
	 * the previous tick, and whether they left the world alive since the previous tick.
	 */
	public static final class Reading {
		public static final Reading INACTIVE = new Reading(false, "", 0.0F, HealthTracker.Change.NONE, false);

		private final boolean active;
		private final String name;
		private final float lostHealth;
		private final HealthTracker.Change change;
		private final boolean left;

		Reading(final boolean active, final String name, final float lostHealth, final HealthTracker.Change change,
				final boolean left) {
			this.active = active;
			this.name = name;
			this.lostHealth = lostHealth;
			this.change = change;
			this.left = left;
		}

		public boolean active() {
			return this.active;
		}

		public String name() {
			return this.name;
		}

		public float lostHealth() {
			return this.lostHealth;
		}

		public HealthTracker.Change change() {
			return this.change;
		}

		public boolean left() {
			return this.left;
		}
	}

	/** A player's health as read on the server thread. */
	private static final class Sample {
		private final String name;
		private final boolean present;
		private final float health;
		private final float maxHealth;

		private Sample(final String name, final boolean present, final float health, final float maxHealth) {
			this.name = name;
			this.present = present;
			this.health = health;
			this.maxHealth = maxHealth;
		}
	}

	private final DgLabConfig config;
	private final HealthTracker tracker = new HealthTracker();
	private String trackedName = "";
	/** Written by the server thread, read by the client thread. */
	private volatile Sample latest;

	public SecondPlayerMonitor(final DgLabConfig config) {
		this.config = config;
	}

	/**
	 * Called once per client tick.
	 */
	public Reading tick(final Minecraft client) {
		final IntegratedServer server = client.getIntegratedServer();
		final String name = this.config.secondPlayer();
		if (!this.config.get(ToggleSetting.TWO_PLAYER) || client.thePlayer == null || server == null || !server.getPublic()
				|| name.isEmpty()) {
			this.stopTracking();
			return Reading.INACTIVE;
		}

		// The player list belongs to the server thread, so the health is read there and picked up a tick later.
		final UUID localId = client.thePlayer.getUniqueID();
		server.addScheduledTask(() -> {
			EntityPlayerMP player = server.getConfigurationManager().getPlayerByUsername(name);
			boolean present = player != null && !player.getUniqueID().equals(localId);
			this.latest = new Sample(name, present, present ? player.getHealth() : 0.0F, present ? player.getMaxHealth() : 1.0F);
		});

		Sample sample = this.latest;
		if (sample == null || !sample.name.equals(name)) {
			this.tracker.reset();
			return Reading.INACTIVE;
		}
		if (!sample.present) {
			boolean left = this.trackedName.equals(name) && this.tracker.isAlive();
			this.tracker.reset();
			return left ? new Reading(false, "", 0.0F, HealthTracker.Change.NONE, true) : Reading.INACTIVE;
		}

		if (!this.trackedName.equals(name)) {
			this.tracker.reset();
			this.trackedName = name;
		}
		HealthTracker.Change change = this.tracker.sample(sample.health);
		return new Reading(true, name, HealthTracker.lostShare(sample.health, sample.maxHealth), change, false);
	}

	private void stopTracking() {
		this.tracker.reset();
		this.trackedName = "";
		this.latest = null;
	}
}
