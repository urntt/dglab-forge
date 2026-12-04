package com.urntt.dglab.feedback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class HealthTrackerTest {
	@Test
	void damageAndDeath() {
		HealthTracker tracker = new HealthTracker();
		assertEquals(HealthTracker.Change.NONE, tracker.sample(12.0F), "the first sample only sets the baseline");
		assertEquals(new HealthTracker.Change(4.5F, false), tracker.sample(7.5F), "lost health is damage");
		assertEquals(HealthTracker.Change.NONE, tracker.sample(9.0F), "healing is no damage");
		assertEquals(new HealthTracker.Change(9.0F, true), tracker.sample(0.0F), "losing all health is a death");
		assertFalse(tracker.isAlive(), "the tracker must know the player is dead");
		assertEquals(HealthTracker.Change.NONE, tracker.sample(0.0F), "staying dead is no second death");
		assertEquals(HealthTracker.Change.NONE, tracker.sample(20.0F), "respawning is no damage");
		tracker.reset();
		assertEquals(HealthTracker.Change.NONE, tracker.sample(3.0F), "after a reset the first sample sets the baseline again");
	}

	@Test
	void lostShare() {
		assertEquals(0.0F, HealthTracker.lostShare(20.0F, 20.0F), "at full health");
		assertEquals(0.2F, HealthTracker.lostShare(16.0F, 20.0F), "after losing a fifth");
		assertEquals(1.0F, HealthTracker.lostShare(-3.0F, 20.0F), "when dead");
	}
}
