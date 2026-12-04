package com.urntt.dglab.screen;

import com.urntt.dglab.DgLab;
import com.urntt.dglab.Texts;
import com.urntt.dglab.config.ToggleSetting;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.EnumChatFormatting;
import org.lwjgl.input.Keyboard;

/**
 * Base of the settings screens whose changes are saved immediately, laid out like vanilla's video settings: a
 * scrolling list of controls under section headers, one full-width control or two half-width controls per row.
 * Sliders come with their own reset button, and the footer has a button that resets the whole page next to "Done".
 */
abstract class DgLabOptionsScreen extends GuiScreen {
	static final String DONE_KEY = "gui.done";
	static final String CANCEL_KEY = "gui.cancel";
	/** Vanilla's label of the button that resets one key binding. */
	static final String RESET_KEY = "controls.reset";
	static final String RESET_TOOLTIP_KEY = "options.dglab.reset.tooltip";
	static final String RESET_PAGE_KEY = "options.dglab.reset_page";
	static final String RESET_PAGE_TOOLTIP_KEY = "options.dglab.reset_page.tooltip";
	static final String RESET_PAGE_UNSAVED_TOOLTIP_KEY = "options.dglab.reset_page.tooltip.unsaved";
	/** Appended to a slider's ID to get the ID of its reset button. */
	static final String RESET_SUFFIX = "#reset";
	static final String TOOLTIP_SUFFIX = ".tooltip";
	static final String PERCENT_KEY = "options.dglab.value.percent";

	static final int ROW_WIDTH = 310;
	/** Horizontal space between two controls in a row. */
	static final int GAP = 10;
	static final int BUTTON_HEIGHT = 20;
	/** Width of the button next to a setting, as on vanilla's key binds screen. */
	static final int RESET_BUTTON_WIDTH = 50;
	static final int TITLE_Y = 15;
	static final int WHITE = 0xFFFFFF;
	private static final int ROW_HEIGHT = 25;
	private static final int LIST_TOP = 32;
	private static final int LIST_BOTTOM_MARGIN = 32;
	private static final int FOOTER_BUTTON_WIDTH = 150;
	private static final int FOOTER_Y_OFFSET = 27;
	private static final int RESET_PAGE_BUTTON_ID = 199;
	private static final int DONE_BUTTON_ID = 200;

	protected final GuiScreen parent;
	private final String titleKey;
	/** Every control on the page by its ID, so the game test can inspect and press them. */
	private final Map<String, GuiButton> buttons = new LinkedHashMap<>();
	private final List<Entry> entries = new ArrayList<>();
	private OptionList optionList;
	private GuiButton resetPageButton;
	private int lastMouseX;
	private int lastMouseY;

	/**
	 * @param parent the screen to return to, or {@code null} to return to the game
	 */
	DgLabOptionsScreen(final GuiScreen parent, final String titleKey) {
		this.parent = parent;
		this.titleKey = titleKey;
	}

	/**
	 * Adds the page's rows with {@link #header(String)}, {@link #row(Control...)}, and
	 * {@link #slider(String, String, String, IntFunction, int, int, int, int, IntConsumer)}. It runs whenever the
	 * screen is shown or resized, so every control starts from the current configuration.
	 */
	protected abstract void addOptions();

	/**
	 * Restores every setting on this page to its default.
	 */
	protected abstract void resetPage();

	@Override
	public void initGui() {
		this.buttonList.clear();
		this.buttons.clear();
		this.entries.clear();
		int y = this.height - FOOTER_Y_OFFSET;
		this.resetPageButton = new GuiButton(RESET_PAGE_BUTTON_ID, this.width / 2 - ROW_WIDTH / 2, y, FOOTER_BUTTON_WIDTH,
				BUTTON_HEIGHT, I18n.format(RESET_PAGE_KEY));
		GuiButton doneButton = new GuiButton(DONE_BUTTON_ID, this.width / 2 + ROW_WIDTH / 2 - FOOTER_BUTTON_WIDTH, y,
				FOOTER_BUTTON_WIDTH, BUTTON_HEIGHT, I18n.format(DONE_KEY));
		this.buttonList.add(this.resetPageButton);
		this.buttonList.add(doneButton);
		this.buttons.put(RESET_PAGE_KEY, this.resetPageButton);
		this.buttons.put(DONE_KEY, doneButton);

		this.addOptions();
		this.optionList = new OptionList();
	}

	/** Adds a bold, centered section header. */
	protected final void header(final String key) {
		this.entries.add(new HeaderEntry(key));
	}

	/** Adds a row of one full-width or several equally wide controls; reset buttons keep their own width. */
	protected final void row(final Control... controls) {
		int flexible = 0;
		int remaining = ROW_WIDTH - GAP * (controls.length - 1);
		for (Control control : controls) {
			if (control.fixedWidth > 0) {
				remaining -= control.fixedWidth;
			} else {
				flexible++;
			}
		}
		for (Control control : controls) {
			control.button.width = control.fixedWidth > 0 ? control.fixedWidth : remaining / flexible;
			this.buttons.put(control.id, control.button);
		}
		this.entries.add(new RowEntry(controls));
	}

	/**
	 * Adds a row with a slider over whole numbers and the button that resets it to its default.
	 *
	 * @param id identifies the slider among the page's controls; its reset button gets {@link #RESET_SUFFIX} appended
	 * @param tooltip the slider's translated tooltip
	 * @param valueText turns a value into the text shown after the caption
	 * @param onChange saves a value the player chose
	 */
	protected final void slider(final String id, final String captionKey, final String tooltip, final IntFunction<String> valueText,
			final int min, final int max, final int value, final int defaultValue, final IntConsumer onChange) {
		IntSlider slider = new IntSlider(0, min, max, value, current -> Texts.labelled(captionKey, valueText.apply(current)), onChange);
		Control reset = new Control(id + RESET_SUFFIX, new GuiButton(0, 0, 0, RESET_BUTTON_WIDTH, BUTTON_HEIGHT, ""), RESET_BUTTON_WIDTH)
				.label(() -> I18n.format(RESET_KEY))
				.tooltip(() -> I18n.format(RESET_TOOLTIP_KEY, valueText.apply(defaultValue)))
				.enabledWhen(() -> slider.intValue() != defaultValue)
				.action(() -> {
					slider.setIntValue(defaultValue);
					onChange.accept(defaultValue);
				});
		this.row(new Control(id, slider, 0).tooltip(() -> tooltip), reset);
	}

	/** Creates the on/off button of a setting, labeled like vanilla's options and saved on every press. */
	protected static Control toggle(final ToggleSetting setting) {
		return Control.button(setting.captionKey())
				.label(() -> Texts.optionStatus(setting.captionKey(), DgLab.config().get(setting)))
				.tooltip(() -> I18n.format(setting.tooltipKey()))
				.action(() -> DgLab.config().toggle(setting));
	}

	/**
	 * Creates a button that opens another screen. Its tooltip is the translation of {@code captionKey + ".tooltip"}.
	 */
	protected final Control screenButton(final String captionKey, final Supplier<GuiScreen> screen) {
		return Control.button(captionKey)
				.label(() -> I18n.format(captionKey))
				.tooltip(() -> I18n.format(captionKey + TOOLTIP_SUFFIX))
				.action(() -> this.mc.displayGuiScreen(screen.get()));
	}

	/** Shows a whole number as a percentage. */
	static String percent(final int value) {
		return I18n.format(PERCENT_KEY, value);
	}

	/** Every control on the page by its ID, including the footer's "Reset Page" and "Done" by their captions. */
	Map<String, GuiButton> buttons() {
		return Collections.unmodifiableMap(this.buttons);
	}

	@Override
	public void handleMouseInput() throws IOException {
		super.handleMouseInput();
		this.optionList.handleMouseInput();
	}

	@Override
	protected void mouseClicked(final int mouseX, final int mouseY, final int mouseButton) throws IOException {
		super.mouseClicked(mouseX, mouseY, mouseButton);
		this.optionList.mouseClicked(mouseX, mouseY, mouseButton);
	}

	@Override
	protected void mouseReleased(final int mouseX, final int mouseY, final int state) {
		super.mouseReleased(mouseX, mouseY, state);
		this.optionList.mouseReleased(mouseX, mouseY, state);
	}

	@Override
	protected void actionPerformed(final GuiButton button) {
		if (!button.enabled) {
			return;
		}
		if (button.id == DONE_BUTTON_ID) {
			this.close();
		} else if (button.id == RESET_PAGE_BUTTON_ID) {
			this.resetPage();
			// Every control is rebuilt from the configuration, which now holds the defaults.
			this.initGui();
		}
	}

	@Override
	protected void keyTyped(final char typedChar, final int keyCode) {
		if (keyCode == Keyboard.KEY_ESCAPE) {
			this.close();
			return;
		}
		Entry hovered = this.hoveredEntry(this.lastMouseX, this.lastMouseY);
		if (hovered instanceof RowEntry) {
			for (Control control : ((RowEntry) hovered).controls) {
				if (control.button instanceof IntSlider && ((IntSlider) control.button).keyTyped(keyCode)) {
					return;
				}
			}
		}
	}

	@Override
	public void drawScreen(final int mouseX, final int mouseY, final float partialTicks) {
		this.lastMouseX = mouseX;
		this.lastMouseY = mouseY;
		this.drawDefaultBackground();
		this.optionList.drawScreen(mouseX, mouseY, partialTicks);
		this.drawCenteredString(this.fontRendererObj, I18n.format(this.titleKey), this.width / 2, TITLE_Y, WHITE);
		super.drawScreen(mouseX, mouseY, partialTicks);

		String tooltip = this.resetPageButton.isMouseOver() ? I18n.format(RESET_PAGE_TOOLTIP_KEY) : this.hoveredTooltip(mouseX, mouseY);
		if (!tooltip.isEmpty()) {
			this.drawHoveringText(Tooltips.wrap(this.fontRendererObj, tooltip), mouseX, mouseY);
		}
	}

	private void close() {
		this.mc.displayGuiScreen(this.parent);
	}

	private Entry hoveredEntry(final int mouseX, final int mouseY) {
		if (!this.optionList.isMouseYWithinSlotBounds(mouseY)) {
			return null;
		}
		int index = this.optionList.getSlotIndexFromScreenCoords(mouseX, mouseY);
		return index < 0 ? null : this.entries.get(index);
	}

	/** Returns the translated tooltip of the control under the mouse, or an empty string if there is none. */
	private String hoveredTooltip(final int mouseX, final int mouseY) {
		Entry entry = this.hoveredEntry(mouseX, mouseY);
		if (entry instanceof RowEntry) {
			for (Control control : ((RowEntry) entry).controls) {
				if (control.button.isMouseOver() && control.tooltip != null) {
					return control.tooltip.get();
				}
			}
		}
		return "";
	}

	/**
	 * A control in a row: a button or a slider, with an optional live label, tooltip, and condition for being enabled.
	 */
	static final class Control {
		final String id;
		final GuiButton button;
		/** The width the control keeps in a row, or 0 to share the row's width with the other controls. */
		final int fixedWidth;
		private Supplier<String> label;
		private Supplier<String> tooltip;
		private BooleanSupplier enabled;
		private Runnable action;

		Control(final String id, final GuiButton button, final int fixedWidth) {
			this.id = id;
			this.button = button;
			this.fixedWidth = fixedWidth;
		}

		/** Starts a plain button. */
		static Control button(final String id) {
			return new Control(id, new GuiButton(0, 0, 0, ROW_WIDTH, BUTTON_HEIGHT, ""), 0);
		}

		/** Sets the text shown on the button, read again every time it is drawn. */
		Control label(final Supplier<String> newLabel) {
			this.label = newLabel;
			return this;
		}

		/** Sets the translated tooltip, read when the mouse is over the control. */
		Control tooltip(final Supplier<String> newTooltip) {
			this.tooltip = newTooltip;
			return this;
		}

		/** Sets the condition for the control to be enabled, read every time it is drawn. */
		Control enabledWhen(final BooleanSupplier condition) {
			this.enabled = condition;
			return this;
		}

		Control action(final Runnable newAction) {
			this.action = newAction;
			return this;
		}

		/** Brings the label and the enabled state up to date. */
		void refresh() {
			if (this.label != null) {
				this.button.displayString = this.label.get();
			}
			if (this.enabled != null) {
				this.button.enabled = this.enabled.getAsBoolean();
			}
		}
	}

	private final class OptionList extends GuiListExtended {
		private OptionList() {
			super(DgLabOptionsScreen.this.mc, DgLabOptionsScreen.this.width, DgLabOptionsScreen.this.height, LIST_TOP,
					DgLabOptionsScreen.this.height - LIST_BOTTOM_MARGIN, ROW_HEIGHT);
		}

		@Override
		public Entry getListEntry(final int index) {
			return DgLabOptionsScreen.this.entries.get(index);
		}

		@Override
		protected int getSize() {
			return DgLabOptionsScreen.this.entries.size();
		}

		@Override
		public int getListWidth() {
			return ROW_WIDTH;
		}

		@Override
		protected int getScrollBarX() {
			return this.width / 2 + ROW_WIDTH / 2 + GAP;
		}
	}

	private abstract static class Entry implements GuiListExtended.IGuiListEntry {
		@Override
		public void setSelected(final int slotIndex, final int x, final int y) {
		}

		@Override
		public boolean mousePressed(final int slotIndex, final int mouseX, final int mouseY, final int mouseButton,
				final int relativeX, final int relativeY) {
			return false;
		}

		@Override
		public void mouseReleased(final int slotIndex, final int x, final int y, final int mouseButton,
				final int relativeX, final int relativeY) {
		}
	}

	private final class HeaderEntry extends Entry {
		private final String key;

		private HeaderEntry(final String key) {
			this.key = key;
		}

		@Override
		public void drawEntry(final int slotIndex, final int x, final int y, final int listWidth, final int slotHeight,
				final int mouseX, final int mouseY, final boolean isSelected) {
			String text = EnumChatFormatting.BOLD + I18n.format(this.key);
			int textY = y + (BUTTON_HEIGHT - DgLabOptionsScreen.this.fontRendererObj.FONT_HEIGHT) / 2 + 1;
			DgLabOptionsScreen.this.drawCenteredString(DgLabOptionsScreen.this.fontRendererObj, text,
					DgLabOptionsScreen.this.width / 2, textY, WHITE);
		}
	}

	private final class RowEntry extends Entry {
		private final Control[] controls;

		private RowEntry(final Control[] controls) {
			this.controls = controls;
		}

		@Override
		public void drawEntry(final int slotIndex, final int x, final int y, final int listWidth, final int slotHeight,
				final int mouseX, final int mouseY, final boolean isSelected) {
			int left = DgLabOptionsScreen.this.width / 2 - ROW_WIDTH / 2;
			for (Control control : this.controls) {
				control.button.xPosition = left;
				control.button.yPosition = y;
				control.refresh();
				control.button.drawButton(DgLabOptionsScreen.this.mc, mouseX, mouseY);
				left += control.button.width + GAP;
			}
		}

		@Override
		public boolean mousePressed(final int slotIndex, final int mouseX, final int mouseY, final int mouseButton,
				final int relativeX, final int relativeY) {
			for (Control control : this.controls) {
				// A disabled button never reports a press.
				if (mouseButton == 0 && control.button.mousePressed(DgLabOptionsScreen.this.mc, mouseX, mouseY)) {
					control.button.playPressSound(DgLabOptionsScreen.this.mc.getSoundHandler());
					if (control.action != null) {
						control.action.run();
					}
					control.refresh();
					return true;
				}
			}
			return false;
		}

		@Override
		public void mouseReleased(final int slotIndex, final int x, final int y, final int mouseButton,
				final int relativeX, final int relativeY) {
			for (Control control : this.controls) {
				control.button.mouseReleased(x, y);
			}
		}
	}
}
