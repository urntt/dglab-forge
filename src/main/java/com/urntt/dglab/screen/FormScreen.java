package com.urntt.dglab.screen;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import org.lwjgl.input.Keyboard;

/**
 * Base of the screens that edit several settings at once: "Done" saves and is disabled while a field is invalid,
 * "Cancel" or Escape discards the changes, and "Reset Page" fills in the defaults without saving them. Subclasses
 * create their widgets once, so the entered values survive a resize, and place them in {@link #layout()}.
 */
abstract class FormScreen extends GuiScreen {
	static final int FIELD_WIDTH = 180;
	static final int WIDGET_HEIGHT = 20;
	static final int SPACING = 8;
	/** {@link GuiTextField}'s default text color. */
	static final int DEFAULT_TEXT_COLOR = 0xE0E0E0;
	static final int INVALID_TEXT_COLOR = 0xFF0000;
	/** Top of the area between the title and the footer. */
	static final int CONTENT_TOP = 33;
	/** Height of the footer below that area. */
	static final int FOOTER_HEIGHT = 33;
	private static final int HINT_TEXT_COLOR = 0x808080;
	private static final int FOOTER_BUTTON_WIDTH = 100;
	private static final int FOOTER_Y_OFFSET = 27;
	private static final int RESET_PAGE_BUTTON_ID = 100;
	private static final int DONE_BUTTON_ID = 101;
	private static final int CANCEL_BUTTON_ID = 102;

	protected final GuiScreen parent;
	private final String titleKey;
	private final List<GuiTextField> fields = new ArrayList<>();
	/** Every button by its ID, so the game test can inspect and press them. */
	private final Map<String, GuiButton> buttons = new LinkedHashMap<>();
	private final List<Label> labels = new ArrayList<>();
	private GuiButton resetPageButton;
	private GuiButton doneButton;

	FormScreen(final GuiScreen parent, final String titleKey) {
		this.parent = parent;
		this.titleKey = titleKey;
	}

	/** Places the widgets; called whenever the screen is shown or resized. */
	protected abstract void layout();

	/** Puts the defaults into the widgets. Like every other change here, they are saved by "Done". */
	protected abstract void fillInDefaults();

	/** Saves what the widgets hold. Only called while {@link #refresh()} reports everything valid. */
	protected abstract void save();

	/**
	 * Brings the widgets in line with what was entered, for example by marking invalid fields in red. Called before
	 * every frame.
	 *
	 * @return whether everything entered is valid, which enables "Done"
	 */
	protected abstract boolean refresh();

	/** The translated tooltip for the mouse position, or an empty string for none. */
	protected String tooltip(final int mouseX, final int mouseY) {
		return "";
	}

	/** Handles a press of one of the subclass's buttons. */
	protected void buttonPressed(final GuiButton button) {
	}

	/** Creates a text field and lets the screen handle its input. Call it from the constructor. */
	protected final GuiTextField field(final int maxLength, final String value) {
		GuiTextField field = new GuiTextField(this.fields.size(), Minecraft.getMinecraft().fontRendererObj, 0, 0, FIELD_WIDTH,
				WIDGET_HEIGHT);
		field.setMaxStringLength(maxLength);
		field.setText(value);
		this.fields.add(field);
		return field;
	}

	/** Adds a button to the screen; called from {@link #layout()}. */
	protected final void addButton(final String id, final GuiButton button) {
		this.buttonList.add(button);
		this.buttons.put(id, button);
	}

	/** Draws a caption left of a widget at {@code (x, y)}, centered on the widget's height. */
	protected final void addLabel(final String key, final int x, final int y) {
		this.labels.add(new Label(key, x, y + (WIDGET_HEIGHT - this.fontRendererObj.FONT_HEIGHT) / 2 + 1));
	}

	/** Width of the widest translated caption, for the column the captions are in. */
	protected final int labelWidth(final String... keys) {
		int width = 0;
		for (String key : keys) {
			width = Math.max(width, this.fontRendererObj.getStringWidth(I18n.format(key)));
		}
		return width;
	}

	/** The top of a block of {@code height} pixels centered between the title and the footer. */
	protected final int centeredTop(final int height) {
		return CONTENT_TOP + Math.max(0, (this.height - CONTENT_TOP - FOOTER_HEIGHT - height) / 2);
	}

	/** Every button by its ID, including the footer's buttons by their captions. */
	Map<String, GuiButton> buttons() {
		return Collections.unmodifiableMap(this.buttons);
	}

	/** The screen's text fields in the order they were created. */
	List<GuiTextField> fields() {
		return Collections.unmodifiableList(this.fields);
	}

	@Override
	public void initGui() {
		Keyboard.enableRepeatEvents(true);
		this.buttonList.clear();
		this.buttons.clear();
		this.labels.clear();
		int x = this.width / 2 - (3 * FOOTER_BUTTON_WIDTH + 2 * SPACING) / 2;
		int y = this.height - FOOTER_Y_OFFSET;
		this.resetPageButton = new GuiButton(RESET_PAGE_BUTTON_ID, x, y, FOOTER_BUTTON_WIDTH, WIDGET_HEIGHT,
				I18n.format(DgLabOptionsScreen.RESET_PAGE_KEY));
		this.doneButton = new GuiButton(DONE_BUTTON_ID, x + FOOTER_BUTTON_WIDTH + SPACING, y, FOOTER_BUTTON_WIDTH, WIDGET_HEIGHT,
				I18n.format(DgLabOptionsScreen.DONE_KEY));
		this.addButton(DgLabOptionsScreen.RESET_PAGE_KEY, this.resetPageButton);
		this.addButton(DgLabOptionsScreen.DONE_KEY, this.doneButton);
		this.addButton(DgLabOptionsScreen.CANCEL_KEY, new GuiButton(CANCEL_BUTTON_ID, x + 2 * (FOOTER_BUTTON_WIDTH + SPACING), y,
				FOOTER_BUTTON_WIDTH, WIDGET_HEIGHT, I18n.format(DgLabOptionsScreen.CANCEL_KEY)));
		this.layout();
		this.doneButton.enabled = this.refresh();
	}

	@Override
	public void onGuiClosed() {
		Keyboard.enableRepeatEvents(false);
	}

	@Override
	public void updateScreen() {
		for (GuiTextField field : this.fields) {
			field.updateCursorCounter();
		}
	}

	@Override
	protected void mouseClicked(final int mouseX, final int mouseY, final int mouseButton) throws IOException {
		super.mouseClicked(mouseX, mouseY, mouseButton);
		for (GuiTextField field : this.fields) {
			// A field takes the focus when clicked and loses it when anything else is.
			field.mouseClicked(mouseX, mouseY, mouseButton);
		}
	}

	@Override
	protected void keyTyped(final char typedChar, final int keyCode) {
		if (keyCode == Keyboard.KEY_ESCAPE) {
			this.close();
			return;
		}
		for (GuiTextField field : this.fields) {
			if (field.isFocused()) {
				field.textboxKeyTyped(typedChar, keyCode);
				return;
			}
		}
		for (GuiButton button : this.buttonList) {
			if (button instanceof IntSlider && ((IntSlider) button).keyTyped(keyCode)) {
				return;
			}
		}
	}

	@Override
	protected void actionPerformed(final GuiButton button) {
		if (!button.enabled) {
			return;
		}
		switch (button.id) {
			case RESET_PAGE_BUTTON_ID:
				this.fillInDefaults();
				break;
			case DONE_BUTTON_ID:
				if (this.refresh()) {
					this.save();
					this.close();
				}
				break;
			case CANCEL_BUTTON_ID:
				this.close();
				break;
			default:
				this.buttonPressed(button);
				break;
		}
	}

	@Override
	public void drawScreen(final int mouseX, final int mouseY, final float partialTicks) {
		this.doneButton.enabled = this.refresh();
		this.drawDefaultBackground();
		this.drawCenteredString(this.fontRendererObj, I18n.format(this.titleKey), this.width / 2, DgLabOptionsScreen.TITLE_Y,
				DgLabOptionsScreen.WHITE);
		for (Label label : this.labels) {
			this.fontRendererObj.drawStringWithShadow(I18n.format(label.key), label.x, label.y, DgLabOptionsScreen.WHITE);
		}
		for (GuiTextField field : this.fields) {
			field.drawTextBox();
		}
		this.drawContents(mouseX, mouseY);
		super.drawScreen(mouseX, mouseY, partialTicks);

		String tooltip = this.resetPageButton.isMouseOver()
				? I18n.format(DgLabOptionsScreen.RESET_PAGE_UNSAVED_TOOLTIP_KEY)
				: this.tooltip(mouseX, mouseY);
		if (!tooltip.isEmpty()) {
			this.drawHoveringText(Tooltips.wrap(this.fontRendererObj, tooltip), mouseX, mouseY);
		}
	}

	/** Draws what the subclass shows besides labels, fields, and buttons. */
	protected void drawContents(final int mouseX, final int mouseY) {
	}

	/** Draws a gray hint in an empty field that does not have the focus, the way vanilla's search fields do. */
	protected final void drawHint(final GuiTextField field, final String hintKey) {
		if (field.getText().isEmpty() && !field.isFocused()) {
			this.fontRendererObj.drawStringWithShadow(I18n.format(hintKey), field.xPosition + 4,
					field.yPosition + (field.height - 8) / 2, HINT_TEXT_COLOR);
		}
	}

	/** Whether the mouse is over a text field. */
	protected static boolean isOver(final GuiTextField field, final int mouseX, final int mouseY) {
		return Tooltips.isOver(mouseX, mouseY, field.xPosition, field.yPosition, field.width, field.height);
	}

	private void close() {
		this.mc.displayGuiScreen(this.parent);
	}

	private static final class Label {
		private final String key;
		private final int x;
		private final int y;

		private Label(final String key, final int x, final int y) {
			this.key = key;
			this.x = x;
			this.y = y;
		}
	}
}
