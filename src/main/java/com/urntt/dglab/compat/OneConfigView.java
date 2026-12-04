package com.urntt.dglab.compat;

import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.protocol.AppCommands;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.server.PairingUrl;
import com.urntt.dglab.waveform.WaveformPreset;
import com.urntt.dglab.waveform.WaveformSlot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * The values the OneConfig page shows, read from and written to {@link DgLabConfig}, which stays the single source of
 * truth: the page holds no copy, so it always shows the current settings. This class does not reference OneConfig,
 * so it can be tested without it. Values are converted to what the page's widgets work with: durations in seconds
 * instead of ticks, and a slot's waveform as an index into {@link #waveformChoiceKeys()}.
 */
public final class OneConfigView {
	/** Client ticks the listen port has to stay unchanged on the page before the connection server moves to it. */
	public static final int LISTEN_PORT_SETTLE_TICKS = 20;
	/** What the second player's name may be: up to 16 letters, digits, and underscores, or nothing for nobody. */
	public static final Pattern PLAYER_NAME_PATTERN = Pattern.compile("[A-Za-z0-9_]{0,16}");
	private static final String CUSTOM_WAVEFORM_KEY = "options.dglab.waveform.preset.custom";
	/** The last character of the Cyrillic Supplement block, after Latin, Greek, and Cyrillic. */
	private static final char LAST_EUROPEAN_CHARACTER = '\u052F';
	private static final char GENERAL_PUNCTUATION_START = '\u2000';
	private static final char GENERAL_PUNCTUATION_END = '\u206F';

	/**
	 * A value on the page. Writing a value that is invalid or already stored does nothing, because OneConfig's
	 * number fields write their value on every frame while they have the focus.
	 */
	public static final class Binding<T> {
		private final Supplier<T> getter;
		private final Predicate<T> validator;
		private final Consumer<T> setter;

		private Binding(final Supplier<T> getter, final Predicate<T> validator, final Consumer<T> setter) {
			this.getter = getter;
			this.validator = validator;
			this.setter = setter;
		}

		public T get() {
			return this.getter.get();
		}

		/** Whether {@link #set(Object)} would accept {@code value}. */
		public boolean isValid(final T value) {
			return value != null && this.validator.test(value);
		}

		public void set(final T value) {
			if (this.isValid(value) && !Objects.equals(value, this.get())) {
				this.setter.accept(value);
			}
		}
	}

	private final DgLabConfig config;
	private Integer pendingListenPort;
	private int listenPortSettleTicks;

	public OneConfigView(final DgLabConfig config) {
		this.config = config;
	}

	public Binding<Boolean> toggle(final ToggleSetting setting) {
		return new Binding<>(() -> this.config.get(setting), value -> true, value -> this.config.set(setting, value));
	}

	/**
	 * The port the connection server listens on. OneConfig writes a number field on every keystroke, so a new port
	 * only takes effect once it has not changed for {@link #LISTEN_PORT_SETTLE_TICKS}; until then the page shows it
	 * as typed. Otherwise typing 9999 would move the server, and drop the app, three times on the way.
	 */
	public Binding<Integer> listenPort() {
		return new Binding<>(
				() -> this.pendingListenPort != null ? this.pendingListenPort : this.config.listenPort(),
				OneConfigView::isPort,
				port -> {
					this.pendingListenPort = port == this.config.listenPort() ? null : port;
					this.listenPortSettleTicks = LISTEN_PORT_SETTLE_TICKS;
				});
	}

	/** The listen port typed on the page that is not applied yet, if any. */
	public Optional<Integer> pendingListenPort() {
		return Optional.ofNullable(this.pendingListenPort);
	}

	/** Applies a typed listen port once it has settled. Call it once per client tick. */
	public void tick() {
		if (this.pendingListenPort == null || --this.listenPortSettleTicks > 0) {
			return;
		}
		int port = this.pendingListenPort;
		this.pendingListenPort = null;
		this.config.setConnection(port, this.config.qrAddress(), this.config.qrPort());
	}

	/** The address in the QR code: a host name or an IP address, or nothing to pick one automatically. */
	public Binding<String> qrAddress() {
		return new Binding<>(this.config::qrAddress,
				address -> address.equals(address.trim())
						&& (address.equals(DgLabConfig.QR_ADDRESS_AUTOMATIC) || PairingUrl.isValidHost(address)),
				address -> this.config.setConnection(this.config.listenPort(), address, this.config.qrPort()));
	}

	/** The port in the QR code, or {@link DgLabConfig#QR_PORT_SAME_AS_LISTEN} for the listen port. */
	public Binding<Integer> qrPort() {
		return new Binding<>(this.config::qrPort,
				port -> port == DgLabConfig.QR_PORT_SAME_AS_LISTEN || isPort(port),
				port -> this.config.setConnection(this.config.listenPort(), this.config.qrAddress(), port));
	}

	public Binding<Integer> outputMultiplier() {
		return new Binding<>(this.config::outputMultiplier, value -> value >= 0 && value <= DgLabConfig.MAX_OUTPUT_MULTIPLIER,
				this.config::setOutputMultiplier);
	}

	public Binding<Integer> hudX() {
		return new Binding<>(this.config::hudX, OneConfigView::isHudPercent, this.config::setHudX);
	}

	public Binding<Integer> hudY() {
		return new Binding<>(this.config::hudY, OneConfigView::isHudPercent, this.config::setHudY);
	}

	public Binding<String> secondPlayer() {
		return new Binding<>(this.config::secondPlayer, name -> PLAYER_NAME_PATTERN.matcher(name).matches(),
				name -> this.config.setTwoPlayer(name, this.config.secondPlayerQuitStrength()));
	}

	public Binding<Integer> quitStrength() {
		return new Binding<>(this.config::secondPlayerQuitStrength, value -> value >= 0 && value <= AppCommands.MAX_STRENGTH,
				value -> this.config.setTwoPlayer(this.config.secondPlayer(), value));
	}

	/**
	 * A channel's value of an option, in the unit the player sees: seconds for durations. Strengths are whole
	 * numbers, so they are {@link Integer}s; everything else is a {@link Float}. Written values are rounded to what
	 * the option can store. A slider writes the number typed into its field on every frame, and that number can be
	 * finer than the option's step, so a value that rounds to the stored one is not written again.
	 */
	public Binding<Number> channelValue(final Channel channel, final ChannelOption option) {
		return new Binding<>(
				() -> toDisplay(option, this.config.value(channel, option)),
				value -> !Double.isNaN(value.doubleValue()),
				value -> {
					double normalized = option.normalize(option.fromDisplayUnit(value.doubleValue()));
					if (normalized != this.config.value(channel, option)) {
						this.config.setValue(channel, option, normalized);
					}
				});
	}

	/** Converts a stored value to the number the page shows for it. */
	static Number toDisplay(final ChannelOption option, final double value) {
		double shown = option.toDisplayUnit(value);
		return option.unit() == ChannelOption.Unit.STRENGTH ? (Number) (int) Math.round(shown) : (Number) (float) shown;
	}

	/**
	 * A slot's waveform as an index into {@link #waveformChoiceKeys()}: one of the presets, or the slot's custom
	 * waveform, which comes last.
	 */
	public Binding<Integer> waveformChoice(final WaveformSlot slot) {
		WaveformPreset[] presets = WaveformPreset.values();
		return new Binding<>(
				() -> {
					Optional<WaveformPreset> preset = this.config.waveformPreset(slot);
					return preset.isPresent() ? preset.get().ordinal() : presets.length;
				},
				index -> index >= 0 && index <= presets.length,
				index -> {
					if (index < presets.length) {
						this.config.setWaveformPreset(slot, presets[index]);
					} else {
						this.config.useCustomWaveform(slot);
					}
				});
	}

	/** Translation keys of the choices of {@link #waveformChoice(WaveformSlot)}, in order. */
	public static List<String> waveformChoiceKeys() {
		List<String> keys = new ArrayList<>();
		for (WaveformPreset preset : WaveformPreset.values()) {
			keys.add(preset.labelKey());
		}
		keys.add(CUSTOM_WAVEFORM_KEY);
		return Collections.unmodifiableList(keys);
	}

	/**
	 * Whether OneConfig 0.2.2 can draw {@code text}. It draws text with its own fonts, which only have the characters
	 * of European scripts (Latin, Greek, and Cyrillic) and general punctuation, not those of Chinese, for example.
	 */
	public static boolean isDrawable(final String text) {
		for (int index = 0; index < text.length(); index++) {
			char character = text.charAt(index);
			if (character > LAST_EUROPEAN_CHARACTER
					&& (character < GENERAL_PUNCTUATION_START || character > GENERAL_PUNCTUATION_END)) {
				return false;
			}
		}
		return true;
	}

	private static boolean isPort(final int port) {
		return port >= DgLabConfig.MIN_PORT && port <= DgLabConfig.MAX_PORT;
	}

	private static boolean isHudPercent(final int percent) {
		return percent >= 0 && percent <= DgLabConfig.MAX_HUD_PERCENT;
	}
}
