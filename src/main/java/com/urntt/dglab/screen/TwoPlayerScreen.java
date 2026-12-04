package com.urntt.dglab.screen;

import com.urntt.dglab.Texts;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.protocol.AppCommands;
import java.util.List;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;

/**
 * Edits who the second player of two-player mode is. "Done" saves, "Cancel" or Escape discards the changes, and
 * "Reset Page" fills in the defaults.
 */
public final class TwoPlayerScreen extends FormScreen {
	static final String TITLE_KEY = "options.dglab.two_player.title";
	public static final String PLAYER_KEY = "options.dglab.two_player.player";
	public static final String QUIT_STRENGTH_KEY = "options.dglab.two_player.quit_strength";
	public static final String DESCRIPTION_KEY = "options.dglab.two_player.description";
	public static final String PLAYER_HINT_KEY = "options.dglab.two_player.player.hint";
	private static final int DESCRIPTION_WIDTH = 320;
	private static final int DESCRIPTION_COLOR = 0xFFFFFF;
	/** The name field is as wide as the slider and its reset button together. */
	private static final int PLAYER_FIELD_WIDTH = FIELD_WIDTH + SPACING + DgLabOptionsScreen.RESET_BUTTON_WIDTH;

	private final DgLabConfig config;
	private final GuiTextField playerBox;
	private final IntSlider quitStrengthSlider;
	private GuiButton resetQuitStrengthButton;
	private List<String> description;
	private int descriptionTop;

	public TwoPlayerScreen(final GuiScreen parent, final DgLabConfig config) {
		super(parent, TITLE_KEY);
		this.config = config;
		this.playerBox = this.field(DgLabConfig.MAX_PLAYER_NAME_LENGTH, config.secondPlayer());
		this.quitStrengthSlider = new IntSlider(FIELD_WIDTH, 0, AppCommands.MAX_STRENGTH, config.secondPlayerQuitStrength(),
				TwoPlayerScreen::quitStrengthText, value -> {
				});
	}

	@Override
	protected void layout() {
		this.description = this.fontRendererObj.listFormattedStringToWidth(I18n.format(DESCRIPTION_KEY),
				Math.min(DESCRIPTION_WIDTH, this.width - 2 * SPACING));
		int descriptionHeight = this.description.size() * this.fontRendererObj.FONT_HEIGHT;
		int labelWidth = this.labelWidth(PLAYER_KEY, QUIT_STRENGTH_KEY);
		int left = this.width / 2 - (labelWidth + SPACING + PLAYER_FIELD_WIDTH) / 2;
		int fieldX = left + labelWidth + SPACING;
		this.descriptionTop = this.centeredTop(descriptionHeight + SPACING + 2 * WIDGET_HEIGHT + SPACING);
		int top = this.descriptionTop + descriptionHeight + SPACING;

		this.addLabel(PLAYER_KEY, left, top);
		this.playerBox.xPosition = fieldX + 1;
		this.playerBox.yPosition = top + 1;
		this.playerBox.width = PLAYER_FIELD_WIDTH - 2;
		this.playerBox.height = WIDGET_HEIGHT - 2;

		int sliderY = top + WIDGET_HEIGHT + SPACING;
		this.addLabel(QUIT_STRENGTH_KEY, left, sliderY);
		this.quitStrengthSlider.xPosition = fieldX;
		this.quitStrengthSlider.yPosition = sliderY;
		this.addButton(QUIT_STRENGTH_KEY, this.quitStrengthSlider);
		this.resetQuitStrengthButton = new GuiButton(0, fieldX + FIELD_WIDTH + SPACING, sliderY,
				DgLabOptionsScreen.RESET_BUTTON_WIDTH, WIDGET_HEIGHT, I18n.format(DgLabOptionsScreen.RESET_KEY));
		this.addButton(QUIT_STRENGTH_KEY + DgLabOptionsScreen.RESET_SUFFIX, this.resetQuitStrengthButton);
	}

	@Override
	protected void buttonPressed(final GuiButton button) {
		if (button == this.resetQuitStrengthButton) {
			this.quitStrengthSlider.setIntValue(DgLabConfig.DEFAULT_QUIT_STRENGTH);
		}
	}

	@Override
	protected void fillInDefaults() {
		this.playerBox.setText("");
		this.quitStrengthSlider.setIntValue(DgLabConfig.DEFAULT_QUIT_STRENGTH);
	}

	@Override
	protected void save() {
		this.config.setTwoPlayer(this.playerBox.getText().trim(), this.quitStrengthSlider.intValue());
	}

	@Override
	protected boolean refresh() {
		if (this.resetQuitStrengthButton != null) {
			this.resetQuitStrengthButton.enabled = this.quitStrengthSlider.intValue() != DgLabConfig.DEFAULT_QUIT_STRENGTH;
		}
		return true;
	}

	@Override
	protected void drawContents(final int mouseX, final int mouseY) {
		int y = this.descriptionTop;
		for (String line : this.description) {
			this.drawCenteredString(this.fontRendererObj, line, this.width / 2, y, DESCRIPTION_COLOR);
			y += this.fontRendererObj.FONT_HEIGHT;
		}
		this.drawHint(this.playerBox, PLAYER_HINT_KEY);
	}

	@Override
	protected String tooltip(final int mouseX, final int mouseY) {
		if (this.quitStrengthSlider.isMouseOver()) {
			return I18n.format(QUIT_STRENGTH_KEY + DgLabOptionsScreen.TOOLTIP_SUFFIX);
		}
		if (this.resetQuitStrengthButton.isMouseOver()) {
			return I18n.format(DgLabOptionsScreen.RESET_TOOLTIP_KEY, quitStrengthText(DgLabConfig.DEFAULT_QUIT_STRENGTH));
		}
		return "";
	}

	private static String quitStrengthText(final int strength) {
		return strength == 0 ? Texts.onOff(false) : Integer.toString(strength);
	}
}
