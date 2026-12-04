package com.urntt.dglab.screen;

import com.urntt.dglab.DgLab;
import com.urntt.dglab.Texts;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.feedback.StrengthController;
import com.urntt.dglab.waveform.WaveformPreset;
import com.urntt.dglab.waveform.WaveformSlot;
import java.util.Optional;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;

/**
 * Chooses the waveform of each slot: a preset or the slot's custom waveform, which the editor changes.
 */
public final class WaveformScreen extends DgLabOptionsScreen {
	public static final String TITLE_KEY = "options.dglab.waveforms.title";
	static final String PRESET_KEY = "options.dglab.waveform.preset";
	static final String CUSTOM_KEY = "options.dglab.waveform.preset.custom";
	static final String TEST_KEY = "options.dglab.waveform.test";
	static final String EDIT_KEY = "options.dglab.waveform.edit";

	public WaveformScreen(final GuiScreen parent) {
		super(parent, TITLE_KEY);
	}

	/** ID of the control with caption {@code key} in the section of {@code slot}. */
	static String controlId(final String key, final WaveformSlot slot) {
		return key + "/" + slot.id();
	}

	/**
	 * Makes every slot play its default preset again. The slots' custom waveforms are kept; the editor resets those.
	 */
	@Override
	protected void resetPage() {
		DgLabConfig config = DgLab.config();
		for (WaveformSlot slot : WaveformSlot.values()) {
			config.setWaveformPreset(slot, slot.defaultPreset());
		}
	}

	@Override
	protected void addOptions() {
		DgLabConfig config = DgLab.config();
		StrengthController strength = DgLab.controller().strength();
		for (WaveformSlot slot : WaveformSlot.values()) {
			this.header(slot.labelKey());
			Control preset = Control.button(controlId(PRESET_KEY, slot))
					.label(() -> Texts.labelled(PRESET_KEY, choiceLabel(config.waveformPreset(slot))))
					.tooltip(() -> I18n.format(PRESET_KEY + TOOLTIP_SUFFIX))
					.action(() -> choose(config, slot, next(config.waveformPreset(slot))));
			Control test = Control.button(controlId(TEST_KEY, slot))
					.label(() -> I18n.format(TEST_KEY))
					.tooltip(() -> I18n.format(TEST_KEY + TOOLTIP_SUFFIX))
					.enabledWhen(strength::isBound)
					.action(() -> strength.preview(slot.channel(), config.waveform(slot)));
			this.row(preset, test);
			this.row(Control.button(controlId(EDIT_KEY, slot))
					.label(() -> I18n.format(EDIT_KEY))
					.tooltip(() -> I18n.format(EDIT_KEY + TOOLTIP_SUFFIX))
					.action(() -> this.mc.displayGuiScreen(new WaveformEditorScreen(this, slot))));
		}
	}

	/** The name of a choice; an empty one stands for the slot's custom waveform. */
	private static String choiceLabel(final Optional<WaveformPreset> choice) {
		return choice.isPresent() ? choice.get().label() : I18n.format(CUSTOM_KEY);
	}

	/** The choice after {@code choice}: the presets in order, then the custom waveform, then the first preset again. */
	static Optional<WaveformPreset> next(final Optional<WaveformPreset> choice) {
		if (!choice.isPresent()) {
			return Optional.of(WaveformPreset.values()[0]);
		}
		int index = choice.get().ordinal() + 1;
		return index < WaveformPreset.values().length ? Optional.of(WaveformPreset.values()[index]) : Optional.<WaveformPreset>empty();
	}

	private static void choose(final DgLabConfig config, final WaveformSlot slot, final Optional<WaveformPreset> choice) {
		if (choice.isPresent()) {
			config.setWaveformPreset(slot, choice.get());
		} else {
			config.useCustomWaveform(slot);
		}
	}
}
