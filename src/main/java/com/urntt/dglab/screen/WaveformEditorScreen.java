package com.urntt.dglab.screen;

import com.urntt.dglab.DgLab;
import com.urntt.dglab.Texts;
import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.waveform.Waveform;
import com.urntt.dglab.waveform.WaveformSlot;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.EnumChatFormatting;
import org.lwjgl.input.Keyboard;

/**
 * Edits a slot's custom waveform sample by sample. A sample is either set by hand or interpolated between the
 * nearest hand-set samples before and after it; the first and the last sample are always set by hand. "Done" saves
 * the waveform and makes the slot use it, "Cancel" or Escape discards the changes, and "Reset Page" loads the slot's
 * default preset.
 */
public final class WaveformEditorScreen extends GuiScreen {
	static final String TITLE_KEY = "options.dglab.waveform.editor.title";
	static final String ADD_KEY = "options.dglab.waveform.editor.add";
	static final String REMOVE_KEY = "options.dglab.waveform.editor.remove";
	static final String COPY_KEY = "options.dglab.waveform.editor.copy";
	static final String PASTE_KEY = "options.dglab.waveform.editor.paste";
	static final String COPIED_KEY = "options.dglab.waveform.editor.copied";
	static final String PASTE_FAILED_KEY = "options.dglab.waveform.editor.paste_failed";
	private static final String DURATION_KEY = "options.dglab.waveform.editor.duration";
	private static final String INTENSITY_KEY = "options.dglab.waveform.editor.intensity";
	private static final String FREQUENCY_KEY = "options.dglab.waveform.editor.frequency";
	private static final String MODE_KEY = "options.dglab.waveform.editor.mode";
	private static final String MANUAL_KEY = "options.dglab.waveform.editor.manual";
	private static final String AUTOMATIC_KEY = "options.dglab.waveform.editor.automatic";
	private static final int ROW_WIDTH = DgLabOptionsScreen.ROW_WIDTH;
	private static final int ROW_HEIGHT = 24;
	private static final int BUTTON_HEIGHT = DgLabOptionsScreen.BUTTON_HEIGHT;
	private static final int SPACING = 4;
	private static final int TIME_WIDTH = 44;
	private static final int MODE_WIDTH = 50;
	private static final int SLIDER_WIDTH = (ROW_WIDTH - TIME_WIDTH - MODE_WIDTH - 3 * SPACING) / 2;
	/** Four buttons and three gaps fill a row. */
	private static final int EDIT_BUTTON_WIDTH = (ROW_WIDTH - 3 * SPACING) / 4;
	/** Three buttons and two gaps fill a row. */
	private static final int CLOSE_BUTTON_WIDTH = (ROW_WIDTH - 2 * SPACING) / 3;
	private static final int TITLE_Y = 12;
	private static final int PREVIEW_HEIGHT = 24;
	private static final int FOOTER_HEIGHT = 2 * BUTTON_HEIGHT + 3 * SPACING + 4;
	private static final int TEXT_COLOR = 0xFFFFFF;
	private static final int PREVIEW_BACKGROUND = 0x80000000;
	private static final int PREVIEW_BAR = 0xFFFFDD33;
	private static final double MILLIS_PER_SECOND = 1000.0;
	private static final int ADD_BUTTON_ID = 0;
	private static final int REMOVE_BUTTON_ID = 1;
	private static final int COPY_BUTTON_ID = 2;
	private static final int PASTE_BUTTON_ID = 3;
	private static final int RESET_PAGE_BUTTON_ID = 4;
	private static final int DONE_BUTTON_ID = 5;
	private static final int CANCEL_BUTTON_ID = 6;

	/** A sample being edited. */
	private static final class EditableSample {
		private int frequency;
		private int intensity;
		/** Whether the values are set by hand instead of interpolated. */
		private boolean manual;

		private EditableSample(final int frequency, final int intensity, final boolean manual) {
			this.frequency = frequency;
			this.intensity = intensity;
			this.manual = manual;
		}
	}

	private final GuiScreen parent;
	private final WaveformSlot slot;
	private final DgLabConfig config = DgLab.config();
	private final List<EditableSample> samples = new ArrayList<>();
	private final List<SampleEntry> entries = new ArrayList<>();
	/** The footer's buttons by the translation key of their caption, so the game test can press them. */
	private final Map<String, GuiButton> buttons = new LinkedHashMap<>();
	private SampleList sampleList;
	private GuiButton addButton;
	private GuiButton removeButton;
	private String status = "";
	private int lastMouseX;
	private int lastMouseY;

	WaveformEditorScreen(final GuiScreen parent, final WaveformSlot slot) {
		this.parent = parent;
		this.slot = slot;
		this.load(this.config.customWaveform(slot));
	}

	@Override
	public void initGui() {
		this.buttonList.clear();
		this.buttons.clear();
		int left = this.width / 2 - ROW_WIDTH / 2;
		int closeY = this.height - BUTTON_HEIGHT - 2 * SPACING;
		int editY = closeY - BUTTON_HEIGHT - SPACING;
		this.addButton = this.addFooterButton(ADD_BUTTON_ID, ADD_KEY, left, editY, EDIT_BUTTON_WIDTH, 0);
		this.removeButton = this.addFooterButton(REMOVE_BUTTON_ID, REMOVE_KEY, left, editY, EDIT_BUTTON_WIDTH, 1);
		this.addFooterButton(COPY_BUTTON_ID, COPY_KEY, left, editY, EDIT_BUTTON_WIDTH, 2);
		this.addFooterButton(PASTE_BUTTON_ID, PASTE_KEY, left, editY, EDIT_BUTTON_WIDTH, 3);
		this.addFooterButton(RESET_PAGE_BUTTON_ID, DgLabOptionsScreen.RESET_PAGE_KEY, left, closeY, CLOSE_BUTTON_WIDTH, 0);
		this.addFooterButton(DONE_BUTTON_ID, DgLabOptionsScreen.DONE_KEY, left, closeY, CLOSE_BUTTON_WIDTH, 1);
		this.addFooterButton(CANCEL_BUTTON_ID, DgLabOptionsScreen.CANCEL_KEY, left, closeY, CLOSE_BUTTON_WIDTH, 2);

		this.sampleList = new SampleList();
		this.rebuildList();
	}

	private GuiButton addFooterButton(final int id, final String key, final int left, final int y, final int width,
			final int column) {
		GuiButton button = new GuiButton(id, left + column * (width + SPACING), y, width, BUTTON_HEIGHT, I18n.format(key));
		this.buttonList.add(button);
		this.buttons.put(key, button);
		return button;
	}

	/** The footer's buttons by the translation key of their caption. */
	Map<String, GuiButton> buttons() {
		return Collections.unmodifiableMap(this.buttons);
	}

	/** The waveform as currently edited. */
	Waveform waveform() {
		List<Waveform.Sample> result = new ArrayList<>(this.samples.size());
		for (EditableSample sample : this.samples) {
			result.add(new Waveform.Sample(sample.frequency, sample.intensity));
		}
		return Waveform.ofSamples(result);
	}

	/** The status line under the title: the waveform's length, or the result of copying or pasting. */
	String status() {
		return this.status;
	}

	@Override
	protected void actionPerformed(final GuiButton button) {
		if (!button.enabled) {
			return;
		}
		switch (button.id) {
			case ADD_BUTTON_ID:
				this.addFrame();
				break;
			case REMOVE_BUTTON_ID:
				this.removeFrame();
				break;
			case COPY_BUTTON_ID:
				setClipboardString(this.waveform().code());
				this.status = I18n.format(COPIED_KEY);
				break;
			case PASTE_BUTTON_ID:
				this.paste();
				break;
			case RESET_PAGE_BUTTON_ID:
				// Like every other change here, the default is saved by "Done".
				this.load(this.slot.defaultPreset().waveform());
				this.rebuildList();
				break;
			case DONE_BUTTON_ID:
				this.config.setCustomWaveform(this.slot, this.waveform());
				this.config.useCustomWaveform(this.slot);
				this.close();
				break;
			case CANCEL_BUTTON_ID:
				this.close();
				break;
			default:
				break;
		}
	}

	@Override
	protected void keyTyped(final char typedChar, final int keyCode) {
		if (keyCode == Keyboard.KEY_ESCAPE) {
			this.close();
			return;
		}
		SampleEntry entry = this.hoveredEntry(this.lastMouseX, this.lastMouseY);
		if (entry != null && !entry.intensitySlider.keyTyped(keyCode)) {
			entry.frequencySlider.keyTyped(keyCode);
		}
	}

	@Override
	public void handleMouseInput() throws IOException {
		super.handleMouseInput();
		this.sampleList.handleMouseInput();
	}

	@Override
	protected void mouseClicked(final int mouseX, final int mouseY, final int mouseButton) throws IOException {
		super.mouseClicked(mouseX, mouseY, mouseButton);
		this.sampleList.mouseClicked(mouseX, mouseY, mouseButton);
	}

	@Override
	protected void mouseReleased(final int mouseX, final int mouseY, final int state) {
		super.mouseReleased(mouseX, mouseY, state);
		this.sampleList.mouseReleased(mouseX, mouseY, state);
	}

	@Override
	public void drawScreen(final int mouseX, final int mouseY, final float partialTicks) {
		this.lastMouseX = mouseX;
		this.lastMouseY = mouseY;
		this.drawDefaultBackground();
		this.sampleList.drawScreen(mouseX, mouseY, partialTicks);

		// The header is drawn after the list, which covers everything above its top edge.
		int y = TITLE_Y;
		this.drawCenteredString(this.fontRendererObj, I18n.format(TITLE_KEY, this.slot.label()), this.width / 2, y, TEXT_COLOR);
		y += this.fontRendererObj.FONT_HEIGHT + SPACING;
		this.drawCenteredString(this.fontRendererObj, this.status, this.width / 2, y, TEXT_COLOR);
		y += this.fontRendererObj.FONT_HEIGHT + SPACING;
		this.drawPreview(this.width / 2 - ROW_WIDTH / 2, y);
		super.drawScreen(mouseX, mouseY, partialTicks);

		String tooltip = this.tooltip(mouseX, mouseY);
		if (!tooltip.isEmpty()) {
			this.drawHoveringText(Tooltips.wrap(this.fontRendererObj, tooltip), mouseX, mouseY);
		}
	}

	private String tooltip(final int mouseX, final int mouseY) {
		for (GuiButton button : this.buttonList) {
			if (button.isMouseOver()) {
				switch (button.id) {
					case COPY_BUTTON_ID:
						return I18n.format(COPY_KEY + DgLabOptionsScreen.TOOLTIP_SUFFIX);
					case PASTE_BUTTON_ID:
						return I18n.format(PASTE_KEY + DgLabOptionsScreen.TOOLTIP_SUFFIX);
					case RESET_PAGE_BUTTON_ID:
						return I18n.format(DgLabOptionsScreen.RESET_PAGE_UNSAVED_TOOLTIP_KEY);
					default:
						return "";
				}
			}
		}
		SampleEntry entry = this.hoveredEntry(mouseX, mouseY);
		if (entry != null && entry.frequencySlider.isMouseOver()) {
			return I18n.format(FREQUENCY_KEY + DgLabOptionsScreen.TOOLTIP_SUFFIX);
		}
		if (entry != null && entry.modeButton.isMouseOver()) {
			return I18n.format(MODE_KEY + DgLabOptionsScreen.TOOLTIP_SUFFIX);
		}
		return "";
	}

	/** Draws the waveform's intensity over time as one bar per sample. */
	private void drawPreview(final int left, final int top) {
		drawRect(left, top, left + ROW_WIDTH, top + PREVIEW_HEIGHT, PREVIEW_BACKGROUND);
		int count = this.samples.size();
		for (int index = 0; index < count; index++) {
			int barLeft = left + ROW_WIDTH * index / count;
			int barRight = left + ROW_WIDTH * (index + 1) / count;
			int barHeight = PREVIEW_HEIGHT * this.samples.get(index).intensity / Waveform.MAX_INTENSITY;
			if (barHeight > 0) {
				drawRect(barLeft, top + PREVIEW_HEIGHT - barHeight, barRight, top + PREVIEW_HEIGHT, PREVIEW_BAR);
			}
		}
	}

	private void close() {
		// The parent builds its widgets again when it is shown, so it shows the slot's new choice and waveform.
		this.mc.displayGuiScreen(this.parent);
	}

	private void load(final Waveform waveform) {
		this.samples.clear();
		for (Waveform.Sample sample : waveform.samples()) {
			this.samples.add(new EditableSample(sample.frequency(), sample.intensity(), true));
		}
	}

	/** Appends one frame of interpolated samples that ends in a hand-set copy of the previous last sample. */
	private void addFrame() {
		if (this.samples.size() >= Waveform.MAX_FRAMES * Waveform.SAMPLES_PER_FRAME) {
			return;
		}
		EditableSample last = this.samples.get(this.samples.size() - 1);
		for (int i = 0; i < Waveform.SAMPLES_PER_FRAME; i++) {
			this.samples.add(new EditableSample(last.frequency, last.intensity, i == Waveform.SAMPLES_PER_FRAME - 1));
		}
		this.rebuildList();
	}

	private void removeFrame() {
		if (this.samples.size() <= Waveform.SAMPLES_PER_FRAME) {
			return;
		}
		for (int i = 0; i < Waveform.SAMPLES_PER_FRAME; i++) {
			this.samples.remove(this.samples.size() - 1);
		}
		this.rebuildList();
	}

	private void paste() {
		Optional<Waveform> pasted = Waveform.parseCode(getClipboardString());
		if (!pasted.isPresent()) {
			this.status = EnumChatFormatting.RED + I18n.format(PASTE_FAILED_KEY);
			return;
		}
		this.load(pasted.get());
		this.rebuildList();
	}

	/** Replaces the rows after samples were added, removed, or pasted. */
	private void rebuildList() {
		this.entries.clear();
		for (int index = 0; index < this.samples.size(); index++) {
			this.entries.add(new SampleEntry(index));
		}
		// Keeps the scroll position within the new length.
		this.sampleList.scrollBy(0);
		this.refresh();
	}

	/**
	 * Recomputes the interpolated samples and brings every widget in line with the samples.
	 */
	private void refresh() {
		this.samples.get(0).manual = true;
		this.samples.get(this.samples.size() - 1).manual = true;
		int previous = 0;
		for (int index = 1; index < this.samples.size(); index++) {
			if (!this.samples.get(index).manual) {
				continue;
			}
			EditableSample from = this.samples.get(previous);
			EditableSample to = this.samples.get(index);
			for (int between = previous + 1; between < index; between++) {
				double share = (double) (between - previous) / (index - previous);
				EditableSample sample = this.samples.get(between);
				sample.frequency = (int) Math.round(from.frequency + (to.frequency - from.frequency) * share);
				sample.intensity = (int) Math.round(from.intensity + (to.intensity - from.intensity) * share);
			}
			previous = index;
		}

		for (SampleEntry entry : this.entries) {
			entry.refresh();
		}
		int frames = this.samples.size() / Waveform.SAMPLES_PER_FRAME;
		this.addButton.enabled = frames < Waveform.MAX_FRAMES;
		this.removeButton.enabled = frames > 1;
		this.status = I18n.format(DURATION_KEY, seconds(frames * Waveform.FRAME_MILLIS));
	}

	private SampleEntry hoveredEntry(final int mouseX, final int mouseY) {
		if (!this.sampleList.isMouseYWithinSlotBounds(mouseY)) {
			return null;
		}
		int index = this.sampleList.getSlotIndexFromScreenCoords(mouseX, mouseY);
		return index < 0 ? null : this.entries.get(index);
	}

	private static String seconds(final int millis) {
		return I18n.format(ChannelOption.SECONDS_KEY, String.format(Locale.ROOT, "%.3f", millis / MILLIS_PER_SECOND));
	}

	private final class SampleList extends GuiListExtended {
		private SampleList() {
			super(WaveformEditorScreen.this.mc, WaveformEditorScreen.this.width, WaveformEditorScreen.this.height,
					TITLE_Y + 2 * (WaveformEditorScreen.this.fontRendererObj.FONT_HEIGHT + SPACING) + PREVIEW_HEIGHT + SPACING,
					WaveformEditorScreen.this.height - FOOTER_HEIGHT, ROW_HEIGHT);
		}

		@Override
		public SampleEntry getListEntry(final int index) {
			return WaveformEditorScreen.this.entries.get(index);
		}

		@Override
		protected int getSize() {
			return WaveformEditorScreen.this.entries.size();
		}

		@Override
		public int getListWidth() {
			return ROW_WIDTH;
		}

		@Override
		protected int getScrollBarX() {
			return this.width / 2 + ROW_WIDTH / 2 + DgLabOptionsScreen.GAP;
		}
	}

	/**
	 * The row of one sample: when it starts, its two sliders, and whether it is set by hand.
	 */
	private final class SampleEntry implements GuiListExtended.IGuiListEntry {
		private final EditableSample sample;
		private final String time;
		private final IntSlider intensitySlider;
		private final IntSlider frequencySlider;
		private final GuiButton modeButton = new GuiButton(0, 0, 0, MODE_WIDTH, BUTTON_HEIGHT, "");

		private SampleEntry(final int index) {
			this.sample = WaveformEditorScreen.this.samples.get(index);
			this.time = seconds(index * Waveform.SAMPLE_MILLIS);
			this.intensitySlider = new IntSlider(SLIDER_WIDTH, 0, Waveform.MAX_INTENSITY, this.sample.intensity,
					value -> Texts.labelled(INTENSITY_KEY, Integer.toString(value)), value -> {
						this.sample.intensity = value;
						WaveformEditorScreen.this.refresh();
					});
			this.frequencySlider = new IntSlider(SLIDER_WIDTH, Waveform.MIN_FREQUENCY, Waveform.MAX_FREQUENCY, this.sample.frequency,
					value -> Texts.labelled(FREQUENCY_KEY, Integer.toString(value)), value -> {
						this.sample.frequency = value;
						WaveformEditorScreen.this.refresh();
					});
		}

		/** Shows the sample's current values. Interpolated samples cannot be dragged. */
		private void refresh() {
			List<EditableSample> all = WaveformEditorScreen.this.samples;
			boolean endpoint = this.sample == all.get(0) || this.sample == all.get(all.size() - 1);
			this.intensitySlider.setIntValue(this.sample.intensity);
			this.frequencySlider.setIntValue(this.sample.frequency);
			this.intensitySlider.enabled = this.sample.manual;
			this.frequencySlider.enabled = this.sample.manual;
			this.modeButton.displayString = I18n.format(this.sample.manual ? MANUAL_KEY : AUTOMATIC_KEY);
			this.modeButton.enabled = !endpoint;
		}

		@Override
		public void drawEntry(final int slotIndex, final int x, final int y, final int listWidth, final int slotHeight,
				final int mouseX, final int mouseY, final boolean isSelected) {
			int left = WaveformEditorScreen.this.width / 2 - ROW_WIDTH / 2;
			WaveformEditorScreen.this.fontRendererObj.drawStringWithShadow(this.time, left,
					y + (BUTTON_HEIGHT - WaveformEditorScreen.this.fontRendererObj.FONT_HEIGHT) / 2 + 1, TEXT_COLOR);
			this.intensitySlider.xPosition = left + TIME_WIDTH + SPACING;
			this.frequencySlider.xPosition = left + TIME_WIDTH + SLIDER_WIDTH + 2 * SPACING;
			this.modeButton.xPosition = left + ROW_WIDTH - MODE_WIDTH;
			this.intensitySlider.yPosition = y;
			this.frequencySlider.yPosition = y;
			this.modeButton.yPosition = y;
			this.intensitySlider.drawButton(WaveformEditorScreen.this.mc, mouseX, mouseY);
			this.frequencySlider.drawButton(WaveformEditorScreen.this.mc, mouseX, mouseY);
			this.modeButton.drawButton(WaveformEditorScreen.this.mc, mouseX, mouseY);
		}

		@Override
		public boolean mousePressed(final int slotIndex, final int mouseX, final int mouseY, final int mouseButton,
				final int relativeX, final int relativeY) {
			if (mouseButton != 0) {
				return false;
			}
			if (this.modeButton.mousePressed(WaveformEditorScreen.this.mc, mouseX, mouseY)) {
				this.modeButton.playPressSound(WaveformEditorScreen.this.mc.getSoundHandler());
				this.sample.manual = !this.sample.manual;
				WaveformEditorScreen.this.refresh();
				return true;
			}
			for (IntSlider slider : new IntSlider[] {this.intensitySlider, this.frequencySlider}) {
				if (slider.mousePressed(WaveformEditorScreen.this.mc, mouseX, mouseY)) {
					slider.playPressSound(WaveformEditorScreen.this.mc.getSoundHandler());
					return true;
				}
			}
			return false;
		}

		@Override
		public void mouseReleased(final int slotIndex, final int x, final int y, final int mouseButton,
				final int relativeX, final int relativeY) {
			this.intensitySlider.mouseReleased(x, y);
			this.frequencySlider.mouseReleased(x, y);
		}

		@Override
		public void setSelected(final int slotIndex, final int x, final int y) {
		}
	}
}
