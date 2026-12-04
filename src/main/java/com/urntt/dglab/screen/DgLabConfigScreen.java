package com.urntt.dglab.screen;

import com.urntt.dglab.DgLab;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;

/**
 * The mod's main configuration screen. Every change is saved immediately.
 */
public final class DgLabConfigScreen extends DgLabOptionsScreen {
	public static final String TITLE_KEY = "options.dglab.title";
	public static final String PAIR_KEY = "options.dglab.pair";
	static final String CONNECTION_KEY = "options.dglab.connection";
	public static final String OUTPUT_MULTIPLIER_KEY = "options.dglab.output_multiplier";
	static final String STRENGTH_KEY = "options.dglab.strength";
	public static final String WAVEFORMS_KEY = "options.dglab.waveforms";
	public static final String HUD_X_KEY = "options.dglab.hud_x";
	public static final String HUD_Y_KEY = "options.dglab.hud_y";
	static final String TWO_PLAYER_SETTINGS_KEY = "options.dglab.two_player_settings";
	public static final String CONNECTION_SECTION_KEY = "options.dglab.section.connection";
	public static final String OUTPUT_SECTION_KEY = "options.dglab.section.output";
	public static final String HUD_SECTION_KEY = "options.dglab.section.hud";
	public static final String TWO_PLAYER_SECTION_KEY = "options.dglab.section.two_player";

	/**
	 * Creates the screen. Forge's mod list calls this constructor reflectively.
	 *
	 * @param parent the screen to return to, or {@code null} to return to the game
	 */
	public DgLabConfigScreen(final GuiScreen parent) {
		super(parent, TITLE_KEY);
	}

	@Override
	protected void addOptions() {
		DgLabConfig config = DgLab.config();

		this.header(CONNECTION_SECTION_KEY);
		this.row(this.screenButton(PAIR_KEY, () -> new PairingScreen(this)));
		this.row(toggle(ToggleSetting.SERVER_ENABLED), this.screenButton(CONNECTION_KEY, () -> new ConnectionScreen(this, config)));

		this.header(OUTPUT_SECTION_KEY);
		this.row(toggle(ToggleSetting.ENABLED));
		this.percentSlider(OUTPUT_MULTIPLIER_KEY, DgLabConfig.MAX_OUTPUT_MULTIPLIER, config.outputMultiplier(),
				DgLabConfig.DEFAULT_OUTPUT_MULTIPLIER, config::setOutputMultiplier);
		this.row(toggle(ToggleSetting.CHANNEL_A), toggle(ToggleSetting.CHANNEL_B));
		this.row(toggle(ToggleSetting.DAMAGE_RESPONSE), toggle(ToggleSetting.DEATH_RESPONSE));
		this.row(toggle(ToggleSetting.HEALTH_FLOOR), this.screenButton(STRENGTH_KEY, () -> new StrengthScreen(this)));
		this.row(this.screenButton(WAVEFORMS_KEY, () -> new WaveformScreen(this)));

		this.header(HUD_SECTION_KEY);
		this.row(toggle(ToggleSetting.HUD), toggle(ToggleSetting.HUD_LIMIT));
		this.percentSlider(HUD_X_KEY, DgLabConfig.MAX_HUD_PERCENT, config.hudX(), DgLabConfig.DEFAULT_HUD_PERCENT, config::setHudX);
		this.percentSlider(HUD_Y_KEY, DgLabConfig.MAX_HUD_PERCENT, config.hudY(), DgLabConfig.DEFAULT_HUD_PERCENT, config::setHudY);

		this.header(TWO_PLAYER_SECTION_KEY);
		this.row(toggle(ToggleSetting.TWO_PLAYER),
				this.screenButton(TWO_PLAYER_SETTINGS_KEY, () -> new TwoPlayerScreen(this, config)));
	}

	/**
	 * Resets the settings this page shows: the switches, the output multiplier, and the HUD's position. The pages
	 * it leads to reset their own settings.
	 */
	@Override
	protected void resetPage() {
		DgLabConfig config = DgLab.config();
		for (ToggleSetting setting : ToggleSetting.values()) {
			config.set(setting, setting.defaultValue());
		}
		config.setOutputMultiplier(DgLabConfig.DEFAULT_OUTPUT_MULTIPLIER);
		config.setHudX(DgLabConfig.DEFAULT_HUD_PERCENT);
		config.setHudY(DgLabConfig.DEFAULT_HUD_PERCENT);
	}

	/**
	 * Adds a slider from 0% to {@code max}%. Its tooltip is the translation of {@code captionKey + ".tooltip"}.
	 */
	private void percentSlider(final String captionKey, final int max, final int value, final int defaultValue,
			final IntConsumer onChange) {
		this.slider(captionKey, captionKey, I18n.format(captionKey + TOOLTIP_SUFFIX), DgLabOptionsScreen::percent, 0, max, value,
				defaultValue, onChange);
	}
}
