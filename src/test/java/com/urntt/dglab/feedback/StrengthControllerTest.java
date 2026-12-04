package com.urntt.dglab.feedback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.feedback.StrengthController.Source;
import com.urntt.dglab.protocol.AppCommands;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.protocol.StrengthReport;
import com.urntt.dglab.waveform.WaveformPreset;
import com.urntt.dglab.waveform.WaveformSlot;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The strength rules, tick by tick: what the controller sends to the app for each game event. */
class StrengthControllerTest {
	private static final String DAMAGE_A = AppCommands.pulse(Channel.A, WaveformPreset.THUMP.waveform().frames());
	private static final String DAMAGE_B = AppCommands.pulse(Channel.B, WaveformPreset.THUMP.waveform().frames());
	private static final String RECOVERY_A = AppCommands.pulse(Channel.A, WaveformPreset.SWELL.waveform().frames());
	private static final String RECOVERY_B = AppCommands.pulse(Channel.B, WaveformPreset.SWELL.waveform().frames());
	private static final List<String> SILENCE = list("strength-1+2+0", "clear-1", "strength-2+2+0", "clear-2");
	private static final List<String> NOTHING = Collections.emptyList();

	@TempDir
	Path directory;

	/** Collects the commands a controller sends, tick by tick. */
	private final class Rules {
		private final DgLabConfig config;
		private final List<String> sent = new ArrayList<>();
		private final StrengthController controller;
		private boolean twoPlayer = false;
		private float localLostHealth = 0.0F;
		private float secondLostHealth = 0.0F;

		private Rules(final String name) {
			this.config = DgLabConfig.load(StrengthControllerTest.this.directory.resolve(name + ".json"));
			this.controller = new StrengthController(this.config, this.sent::add);
		}

		/**
		 * Binds an app with the given limit on both channels, then lets it report the given strength, as if the user
		 * had raised it in the app.
		 */
		private void bind(final int strength, final int limit) {
			this.controller.onBound();
			this.controller.onReport(new StrengthReport(0, 0, limit, limit));
			assertEquals(NOTHING, this.tick(), "a tick with nothing to do must send nothing");
			this.controller.onReport(new StrengthReport(strength, strength, limit, limit));
		}

		/** Runs one tick in a world and returns what it sent. */
		private List<String> tick() {
			return this.tick(true);
		}

		private List<String> tick(final boolean inWorld) {
			this.sent.clear();
			this.controller.tick(inWorld, this.twoPlayer, this.localLostHealth, this.secondLostHealth);
			return new ArrayList<>(this.sent);
		}

		/** Runs ticks and returns what each one sent. */
		private List<List<String>> ticks(final int count) {
			List<List<String>> timeline = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				timeline.add(this.tick());
			}
			return timeline;
		}

		/** Returns what an event sent. */
		private List<String> during(final Runnable event) {
			this.sent.clear();
			event.run();
			return new ArrayList<>(this.sent);
		}

		private List<String> damage(final Source source, final float amount) {
			return this.during(() -> this.controller.onDamage(source, amount));
		}

		private List<String> death(final Source source) {
			return this.during(() -> this.controller.onDeath(source));
		}

		private void set(final ChannelOption option, final double value) {
			for (Channel channel : Channel.values()) {
				this.config.setValue(channel, option, value);
			}
		}
	}

	@Test
	void withoutAnAppNothingIsSent() {
		Rules unbound = new Rules("unbound");
		assertEquals(NOTHING, unbound.tick(), "an unbound controller must send nothing");
		assertEquals(NOTHING, unbound.damage(Source.LOCAL, 4.0F), "damage without an app must send nothing");
		assertEquals(NOTHING, unbound.death(Source.LOCAL), "death without an app must send nothing");
	}

	/** Damage, hold, decay, and the two waveforms, with the default per-damage strength of 3. */
	@Test
	void damageHoldAndDecay() {
		Rules rules = new Rules("rules");
		rules.set(ChannelOption.HOLD_TICKS, 4);
		rules.set(ChannelOption.DECAY_INTERVAL, 2);
		rules.set(ChannelOption.DECAY_STEP, 5);
		rules.bind(0, 100);
		assertEquals(list("strength-1+1+12", "strength-2+1+12"), rules.damage(Source.LOCAL, 4.0F), "4 points of damage");
		assertEquals(12, rules.controller.strength(Channel.A), "strength after damage");
		assertEquals(Arrays.asList(
				list("clear-1", "clear-2"),
				list(DAMAGE_A, DAMAGE_B),
				NOTHING,
				// The hold period of 4 ticks is over: the recovery waveform replaces the damage waveform.
				list("clear-1", "clear-2"),
				list(RECOVERY_A, RECOVERY_B),
				// Decay starts one interval after the hold period and removes 5 every 2 ticks.
				list("strength-1+0+5", "strength-2+0+5"),
				NOTHING,
				list("strength-1+0+5", "strength-2+0+5"),
				NOTHING,
				// 2 is less than a step above zero, so the strength is set to zero and the queue emptied.
				list("strength-1+2+0", "clear-1", "strength-2+2+0", "clear-2"),
				NOTHING,
				NOTHING), rules.ticks(12), "timeline after damage");
		assertEquals(0, rules.controller.strength(Channel.A), "strength after the decay");

		// More damage during the hold period restarts it instead of extending it.
		rules.damage(Source.LOCAL, 1.0F);
		rules.ticks(3);
		rules.damage(Source.LOCAL, 1.0F);
		assertEquals(Arrays.asList(NOTHING, NOTHING, NOTHING, list("clear-1", "clear-2")), rules.ticks(4), "hold period restarted by more damage");
		rules.ticks(20);

		// A waveform shorter than the hold period is sent again when it ends: 1 frame lasts 2 ticks.
		rules.config.setWaveformPreset(WaveformSlot.A_DAMAGE, WaveformPreset.STEADY);
		rules.set(ChannelOption.HOLD_TICKS, 7);
		rules.damage(Source.LOCAL, 4.0F);
		String steadyA = AppCommands.pulse(Channel.A, WaveformPreset.STEADY.waveform().frames());
		List<String> sentToA = new ArrayList<>();
		for (List<String> tick : rules.ticks(7)) {
			for (String command : tick) {
				if (command.endsWith("-1") || command.contains("-A:")) {
					sentToA.add(command);
				}
			}
		}
		assertEquals(list("clear-1", steadyA, steadyA, steadyA, "clear-1"), sentToA, "a short waveform looping during the hold period");
		rules.config.setWaveformPreset(WaveformSlot.A_DAMAGE, WaveformPreset.THUMP);
		rules.ticks(40);
		assertEquals(0, rules.controller.strength(Channel.A), "strength after the decay");
	}

	/** Small damage adds at least 1, a factor of 0 ignores damage, and the result is rounded down. */
	@Test
	void strengthPerDamage() {
		Rules rules = new Rules("per-damage");
		rules.bind(0, 100);
		rules.set(ChannelOption.STRENGTH_PER_DAMAGE, 0.1);
		assertEquals(list("strength-1+1+1", "strength-2+1+1"), rules.damage(Source.LOCAL, 1.0F), "small damage");
		rules.set(ChannelOption.STRENGTH_PER_DAMAGE, 0.0);
		assertEquals(NOTHING, rules.damage(Source.LOCAL, 10.0F), "damage with a factor of 0");
		rules.set(ChannelOption.STRENGTH_PER_DAMAGE, 1.5);
		assertEquals(list("strength-1+1+4", "strength-2+1+4"), rules.damage(Source.LOCAL, 3.0F), "damage rounded down");
	}

	/** The mod's own view of the strength never exceeds the app's limit. */
	@Test
	void strengthStaysWithinTheLimit() {
		Rules limited = new Rules("limited");
		limited.bind(0, 30);
		assertEquals(list("strength-1+1+60", "strength-2+1+60"), limited.damage(Source.LOCAL, 20.0F), "damage beyond the limit");
		assertEquals(30, limited.controller.strength(Channel.A), "strength capped at the app's limit");
		assertEquals(30, limited.controller.limit(Channel.A), "limit taken from the report");
	}

	/** Death adds a fixed amount, up to the limit, and holds it. */
	@Test
	void death() {
		Rules death = new Rules("death");
		death.set(ChannelOption.DEATH_HOLD_TICKS, 3);
		death.set(ChannelOption.DECAY_INTERVAL, 1);
		death.bind(10, 100);
		assertEquals(list("strength-1+2+60", "strength-2+2+60"), death.death(Source.LOCAL), "death at strength 10");
		assertEquals(list("strength-1+2+100", "strength-2+2+100"), death.death(Source.LOCAL), "death near the limit");
		assertEquals(Arrays.asList(
				list("clear-1", "clear-2"),
				list(DAMAGE_A, DAMAGE_B),
				list("clear-1", "clear-2"),
				list("strength-1+0+1", RECOVERY_A, "strength-2+0+1", RECOVERY_B)), death.ticks(4), "timeline after death");
	}

	/** The floor scales with lost health: at half health it is half of 40. */
	@Test
	void healthFloor() {
		Rules floor = new Rules("floor");
		floor.set(ChannelOption.DECAY_INTERVAL, 1);
		floor.set(ChannelOption.DECAY_STEP, 5);
		floor.localLostHealth = 0.5F;
		floor.controller.onBound();
		floor.controller.onReport(new StrengthReport(32, 32, 100, 100));
		assertEquals(list("strength-1+0+5", "strength-1+0+5", "strength-1+2+20"), strengthCommands(floor.ticks(10), Channel.A),
				"decay to the floor at half health");
		assertEquals(20, floor.controller.strength(Channel.A), "strength resting on the floor");
		// A share that is not an exact fraction still gives the nearest whole number: a fifth of 40 is 8.
		floor.localLostHealth = 1.0F - 16.0F / 20.0F;
		assertEquals(list("strength-1+0+5", "strength-1+0+5", "strength-1+2+8"), strengthCommands(floor.ticks(10), Channel.A),
				"decay to an inexact floor");
		floor.controller.onReport(new StrengthReport(20, 20, 100, 100));
		floor.localLostHealth = 0.25F;
		assertEquals(list("strength-1+0+5", "strength-1+0+5"), strengthCommands(floor.ticks(10), Channel.A), "decay after regaining health");
		floor.config.set(ToggleSetting.HEALTH_FLOOR, false);
		assertEquals(list("strength-1+0+5", "strength-1+0+5"), strengthCommands(floor.ticks(10), Channel.A), "decay without a floor");
		assertEquals(0, floor.controller.strength(Channel.A), "strength without a floor");
	}

	@Test
	void switches() {
		// The master switch brings both channels to zero once and makes the mod ignore events.
		Rules master = new Rules("master");
		master.bind(40, 100);
		master.config.set(ToggleSetting.ENABLED, false);
		assertEquals(SILENCE, master.tick(), "switching the output off");
		assertEquals(NOTHING, master.tick(), "the tick after switching the output off");
		assertEquals(NOTHING, master.damage(Source.LOCAL, 4.0F), "damage while the output is off");
		assertEquals(NOTHING, master.death(Source.LOCAL), "death while the output is off");
		master.config.set(ToggleSetting.ENABLED, true);
		assertEquals(NOTHING, master.tick(), "switching the output on again");
		assertEquals(list("strength-1+1+12", "strength-2+1+12"), master.damage(Source.LOCAL, 4.0F), "damage after switching the output on");

		// Leaving the world does the same.
		assertEquals(SILENCE, master.tick(false), "leaving the world");
		assertEquals(NOTHING, master.damage(Source.LOCAL, 4.0F), "damage outside a world");
		master.tick();

		// A channel that is switched off is brought to zero and no longer reacts.
		master.config.set(ToggleSetting.CHANNEL_B, false);
		assertEquals(list("strength-2+2+0", "clear-2"), master.tick(), "switching channel B off");
		assertEquals(list("strength-1+1+12"), master.damage(Source.LOCAL, 4.0F), "damage with channel B off");
		assertEquals(list("strength-1+2+62"), master.death(Source.LOCAL), "death with channel B off");
		master.config.set(ToggleSetting.CHANNEL_B, true);

		master.config.set(ToggleSetting.DAMAGE_RESPONSE, false);
		assertEquals(NOTHING, master.damage(Source.LOCAL, 4.0F), "damage with the damage response off");
		master.config.set(ToggleSetting.DAMAGE_RESPONSE, true);
		master.config.set(ToggleSetting.DEATH_RESPONSE, false);
		assertEquals(NOTHING, master.death(Source.LOCAL), "death with the death response off");
		master.config.set(ToggleSetting.DEATH_RESPONSE, true);

		assertEquals(list("clear-1", DAMAGE_A), master.during(() -> master.controller.preview(Channel.A, WaveformPreset.THUMP.waveform())),
				"previewing a waveform");
		assertEquals(SILENCE, master.during(master.controller::silenceAll), "silencing both channels before the connection ends");

		master.controller.onUnbound();
		assertEquals(NOTHING, master.tick(), "a tick after the app disconnected");
		assertEquals(NOTHING, master.damage(Source.LOCAL, 4.0F), "damage after the app disconnected");
	}

	@Test
	void twoPlayerMode() {
		Rules rules = new Rules("two-player");
		rules.set(ChannelOption.DECAY_INTERVAL, 1);
		rules.set(ChannelOption.DECAY_STEP, 5);
		rules.set(ChannelOption.HOLD_TICKS, 0);
		rules.set(ChannelOption.DEATH_HOLD_TICKS, 0);
		rules.twoPlayer = true;
		rules.bind(0, 100);
		assertTrue(rules.controller.isTwoPlayerActive(), "two-player mode must be active");

		// Each player drives one channel.
		assertEquals(list("strength-1+1+6"), rules.damage(Source.LOCAL, 2.0F), "damage to the local player");
		assertEquals(list("strength-2+1+9"), rules.damage(Source.SECOND, 3.0F), "damage to the second player");
		assertEquals(list("strength-2+2+59"), rules.death(Source.SECOND), "death of the second player");
		assertEquals(list("strength-1+2+56"), rules.death(Source.LOCAL), "death of the local player");

		// Each channel's floor follows its own player's health.
		rules.localLostHealth = 0.5F;
		rules.secondLostHealth = 1.0F;
		rules.ticks(20);
		assertEquals(20, rules.controller.strength(Channel.A), "floor of channel A from the local player's health");
		assertEquals(40, rules.controller.strength(Channel.B), "floor of channel B from the second player's health");

		// The strength added when the second player leaves is off by default.
		assertEquals(NOTHING, rules.during(rules.controller::onSecondPlayerLeft), "the second player leaving, with nothing configured");
		rules.config.setTwoPlayer("Alex", 30);
		assertEquals(list("strength-2+2+70"), rules.during(rules.controller::onSecondPlayerLeft), "the second player leaving");

		// Without a second player, the local player drives both channels again.
		rules.twoPlayer = false;
		rules.tick();
		assertEquals(list("strength-1+1+6", "strength-2+1+6"), rules.damage(Source.LOCAL, 2.0F), "damage after two-player mode ended");
	}

	/** The output multiplier scales what damage, death, a leaving second player, and the floor produce. */
	@Test
	void outputMultiplier() {
		Rules half = new Rules("multiplier-half");
		half.set(ChannelOption.DECAY_INTERVAL, 1);
		half.set(ChannelOption.DECAY_STEP, 5);
		half.set(ChannelOption.HOLD_TICKS, 0);
		half.set(ChannelOption.DEATH_HOLD_TICKS, 0);
		half.config.setOutputMultiplier(50);
		half.bind(0, 100);
		assertEquals(list("strength-1+1+6", "strength-2+1+6"), half.damage(Source.LOCAL, 4.0F), "4 points of damage at 50%");
		assertEquals(list("strength-1+2+31", "strength-2+2+31"), half.death(Source.LOCAL), "death at 50%");
		// At half health the floor is half of 40, and half of that at 50%.
		half.localLostHealth = 0.5F;
		assertEquals(list("strength-1+0+5", "strength-1+0+5", "strength-1+0+5", "strength-1+0+5", "strength-1+2+10"),
				strengthCommands(half.ticks(10), Channel.A), "decay to the floor at 50%");
		half.config.setTwoPlayer("Alex", 30);
		assertEquals(list("strength-2+2+25"), half.during(half.controller::onSecondPlayerLeft), "the second player leaving at 50%");

		Rules more = new Rules("multiplier-more");
		more.config.setOutputMultiplier(250);
		more.bind(0, 100);
		assertEquals(list("strength-1+1+30", "strength-2+1+30"), more.damage(Source.LOCAL, 4.0F), "4 points of damage at 250%");

		// However large the multiplier, the mod's view of the strength stays within the app's limit.
		Rules most = new Rules("multiplier-most");
		most.config.setOutputMultiplier(DgLabConfig.MAX_OUTPUT_MULTIPLIER);
		most.bind(0, 100);
		assertEquals(list("strength-1+1+120", "strength-2+1+120"), most.damage(Source.LOCAL, 4.0F), "4 points of damage at 1000%");
		assertEquals(100, most.controller.strength(Channel.A), "strength capped at the app's limit at 1000%");

		// At 0%, game events produce nothing, and there is no floor.
		Rules none = new Rules("multiplier-none");
		none.set(ChannelOption.DECAY_INTERVAL, 1);
		none.set(ChannelOption.DECAY_STEP, 5);
		none.config.setOutputMultiplier(0);
		none.localLostHealth = 1.0F;
		none.bind(10, 100);
		assertEquals(NOTHING, none.damage(Source.LOCAL, 10.0F), "damage at 0%");
		assertEquals(NOTHING, none.death(Source.LOCAL), "death at 0%");
		assertEquals(list("strength-1+0+5", "strength-1+0+5"), strengthCommands(none.ticks(10), Channel.A), "decay without a floor at 0%");
	}

	/** The strength commands for one channel, in order. */
	private static List<String> strengthCommands(final List<List<String>> timeline, final Channel channel) {
		List<String> commands = new ArrayList<>();
		for (List<String> tick : timeline) {
			for (String command : tick) {
				if (command.startsWith("strength-" + channel.number() + "+")) {
					commands.add(command);
				}
			}
		}
		return commands;
	}

	private static List<String> list(final String... commands) {
		return Arrays.asList(commands);
	}
}
