package com.urntt.dglab.screen;

import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.server.LanAddresses;
import com.urntt.dglab.server.PairingUrl;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;

/**
 * Edits the connection server's port and what the pairing QR code points to. "Done" saves and is disabled while a
 * field is invalid, "Cancel" or Escape discards the changes, and "Reset Page" fills in the defaults.
 */
public final class ConnectionScreen extends FormScreen {
	static final String TITLE_KEY = "options.dglab.connection.title";
	public static final String LISTEN_PORT_KEY = "options.dglab.connection.listen_port";
	public static final String QR_ADDRESS_KEY = "options.dglab.connection.qr_address";
	static final String CUSTOM_ADDRESS_KEY = "options.dglab.connection.custom_address";
	public static final String QR_PORT_KEY = "options.dglab.connection.qr_port";
	private static final String QR_PORT_HINT_KEY = "options.dglab.connection.qr_port.hint";
	public static final String AUTOMATIC_KEY = "options.dglab.connection.qr_address.automatic";
	private static final String CUSTOM_KEY = "options.dglab.connection.qr_address.custom";
	private static final String INTERFACE_KEY = "options.dglab.connection.qr_address.interface";
	private static final int MAX_PORT_LENGTH = 5;
	/** Longest host name the address field accepts. */
	private static final int MAX_ADDRESS_LENGTH = 253;
	private static final int ROWS = 4;

	/**
	 * A way to choose the address in the QR code.
	 */
	private static final class AddressChoice {
		/** The value stored in the configuration, or null for an address typed into the custom field. */
		private final String address;
		private final String labelKey;
		private final Object[] labelArguments;

		private AddressChoice(final String address, final String labelKey, final Object... labelArguments) {
			this.address = address;
			this.labelKey = labelKey;
			this.labelArguments = labelArguments;
		}

		private boolean isCustom() {
			return this.address == null;
		}

		private String label() {
			return I18n.format(this.labelKey, this.labelArguments);
		}
	}

	private final DgLabConfig config;
	private final List<AddressChoice> choices = new ArrayList<>();
	private final GuiTextField listenPortBox;
	private final GuiTextField customAddressBox;
	private final GuiTextField qrPortBox;
	private int choice;
	private GuiButton addressButton;

	public ConnectionScreen(final GuiScreen parent, final DgLabConfig config) {
		super(parent, TITLE_KEY);
		this.config = config;

		this.choices.add(new AddressChoice(DgLabConfig.QR_ADDRESS_AUTOMATIC, AUTOMATIC_KEY));
		for (LanAddresses.Candidate candidate : LanAddresses.list()) {
			this.choices.add(new AddressChoice(candidate.address(), INTERFACE_KEY, candidate.address(), candidate.interfaceName()));
		}
		this.choices.add(new AddressChoice(null, CUSTOM_KEY));
		String storedAddress = config.qrAddress();
		this.choice = this.choices.size() - 1;
		for (int index = 0; index < this.choices.size(); index++) {
			if (storedAddress.equals(this.choices.get(index).address)) {
				this.choice = index;
				break;
			}
		}

		this.listenPortBox = this.field(MAX_PORT_LENGTH, Integer.toString(config.listenPort()));
		this.customAddressBox = this.field(MAX_ADDRESS_LENGTH, this.choices.get(this.choice).isCustom() ? storedAddress : "");
		this.qrPortBox = this.field(MAX_PORT_LENGTH,
				config.qrPort() == DgLabConfig.QR_PORT_SAME_AS_LISTEN ? "" : Integer.toString(config.qrPort()));
	}

	@Override
	protected void layout() {
		int labelWidth = this.labelWidth(LISTEN_PORT_KEY, QR_ADDRESS_KEY, CUSTOM_ADDRESS_KEY, QR_PORT_KEY);
		int left = this.width / 2 - (labelWidth + SPACING + FIELD_WIDTH) / 2;
		int fieldX = left + labelWidth + SPACING;
		int top = this.centeredTop(ROWS * WIDGET_HEIGHT + (ROWS - 1) * SPACING);
		int pitch = WIDGET_HEIGHT + SPACING;

		this.addLabel(LISTEN_PORT_KEY, left, top);
		place(this.listenPortBox, fieldX, top);
		this.addLabel(QR_ADDRESS_KEY, left, top + pitch);
		this.addressButton = new GuiButton(0, fieldX, top + pitch, FIELD_WIDTH, WIDGET_HEIGHT, "");
		this.addButton(QR_ADDRESS_KEY, this.addressButton);
		this.addLabel(CUSTOM_ADDRESS_KEY, left, top + 2 * pitch);
		place(this.customAddressBox, fieldX, top + 2 * pitch);
		this.addLabel(QR_PORT_KEY, left, top + 3 * pitch);
		place(this.qrPortBox, fieldX, top + 3 * pitch);
	}

	/** Moves a field; its border is drawn one pixel outside, so it is inset to line up with the buttons. */
	private static void place(final GuiTextField field, final int x, final int y) {
		field.xPosition = x + 1;
		field.yPosition = y + 1;
		field.width = FIELD_WIDTH - 2;
		field.height = WIDGET_HEIGHT - 2;
	}

	@Override
	protected void buttonPressed(final GuiButton button) {
		if (button == this.addressButton) {
			this.choice = (this.choice + 1) % this.choices.size();
		}
	}

	@Override
	protected void fillInDefaults() {
		this.listenPortBox.setText(Integer.toString(DgLabConfig.DEFAULT_PORT));
		this.choice = 0;
		this.customAddressBox.setText("");
		this.qrPortBox.setText("");
	}

	@Override
	protected void save() {
		AddressChoice chosen = this.choices.get(this.choice);
		String address = chosen.isCustom() ? this.customAddressBox.getText().trim() : chosen.address;
		this.config.setConnection(
				parsePort(this.listenPortBox.getText()).orElse(DgLabConfig.DEFAULT_PORT),
				address,
				parsePort(this.qrPortBox.getText()).orElse(DgLabConfig.QR_PORT_SAME_AS_LISTEN));
	}

	/**
	 * Marks invalid fields in red and enables the custom address field only for the custom choice.
	 */
	@Override
	protected boolean refresh() {
		boolean custom = this.choices.get(this.choice).isCustom();
		this.customAddressBox.setEnabled(custom);
		if (!custom) {
			this.customAddressBox.setFocused(false);
		}
		if (this.addressButton != null) {
			this.addressButton.displayString = this.choices.get(this.choice).label();
		}

		boolean listenPortValid = parsePort(this.listenPortBox.getText()).isPresent();
		boolean addressValid = !custom || PairingUrl.isValidHost(this.customAddressBox.getText().trim());
		boolean qrPortValid = this.qrPortBox.getText().trim().isEmpty() || parsePort(this.qrPortBox.getText()).isPresent();
		mark(this.listenPortBox, listenPortValid);
		mark(this.customAddressBox, addressValid);
		mark(this.qrPortBox, qrPortValid);
		return listenPortValid && addressValid && qrPortValid;
	}

	@Override
	protected void drawContents(final int mouseX, final int mouseY) {
		this.drawHint(this.qrPortBox, QR_PORT_HINT_KEY);
	}

	@Override
	protected String tooltip(final int mouseX, final int mouseY) {
		if (isOver(this.listenPortBox, mouseX, mouseY)) {
			return I18n.format(LISTEN_PORT_KEY + DgLabOptionsScreen.TOOLTIP_SUFFIX);
		}
		if (this.addressButton.isMouseOver()) {
			return I18n.format(QR_ADDRESS_KEY + DgLabOptionsScreen.TOOLTIP_SUFFIX);
		}
		if (isOver(this.qrPortBox, mouseX, mouseY)) {
			return I18n.format(QR_PORT_KEY + DgLabOptionsScreen.TOOLTIP_SUFFIX);
		}
		return "";
	}

	private static void mark(final GuiTextField field, final boolean valid) {
		field.setTextColor(valid ? DEFAULT_TEXT_COLOR : INVALID_TEXT_COLOR);
	}

	private static OptionalInt parsePort(final String text) {
		try {
			int port = Integer.parseInt(text.trim());
			return port >= DgLabConfig.MIN_PORT && port <= DgLabConfig.MAX_PORT ? OptionalInt.of(port) : OptionalInt.empty();
		} catch (NumberFormatException e) {
			return OptionalInt.empty();
		}
	}
}
