package com.urntt.dglab.screen;

import com.urntt.dglab.DgLab;
import com.urntt.dglab.DgLabController;
import com.urntt.dglab.server.PairingQr;
import com.urntt.dglab.server.PairingServer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.EnumChatFormatting;
import org.lwjgl.input.Keyboard;

/**
 * Shows the QR code the DG-LAB app scans to connect, the state of the connection, and the safety notice.
 */
public final class PairingScreen extends GuiScreen {
	static final String TITLE_KEY = "options.dglab.pair.title";
	private static final int SPACING = 4;
	private static final int TEXT_WIDTH = 320;
	private static final int CONTENT_TOP = 33;
	private static final int FOOTER_HEIGHT = 33;
	private static final int DONE_BUTTON_WIDTH = 200;
	private static final int DONE_BUTTON_ID = 0;
	private static final int WHITE = 0xFFFFFF;
	private static final int DARK = 0xFF000000;
	private static final int LIGHT = 0xFFFFFFFF;

	private final GuiScreen parent;
	private GuiButton doneButton;
	private PairingServer.State shownState;
	private boolean[][] modules;
	private int moduleSize;
	private int qrLeft;
	private int qrTop;
	/** The lines of text below the code, already wrapped and colored. */
	private final List<String> lines = new ArrayList<>();
	private int linesTop;

	/**
	 * @param parent the screen to return to, or {@code null} to return to the game
	 */
	public PairingScreen(final GuiScreen parent) {
		this.parent = parent;
	}

	@Override
	public void initGui() {
		DgLabController controller = DgLab.controller();
		PairingServer.State state = controller.server().state();
		this.shownState = state;
		this.buttonList.clear();
		this.doneButton = new GuiButton(DONE_BUTTON_ID, this.width / 2 - DONE_BUTTON_WIDTH / 2, this.height - 27,
				DONE_BUTTON_WIDTH, 20, I18n.format(DgLabOptionsScreen.DONE_KEY));
		this.buttonList.add(this.doneButton);

		int textWidth = Math.min(TEXT_WIDTH, this.width - 2 * SPACING);
		boolean showCode = state == PairingServer.State.LISTENING || state == PairingServer.State.BOUND;
		this.lines.clear();
		String url = controller.pairingUrl();
		if (showCode) {
			this.lines.addAll(this.fontRendererObj.listFormattedStringToWidth(
					EnumChatFormatting.GRAY + url.substring(url.lastIndexOf('#') + 1), textWidth));
		}
		this.lines.addAll(this.fontRendererObj.listFormattedStringToWidth(stateMessage(state, controller.server().port()), textWidth));
		this.lines.addAll(this.fontRendererObj.listFormattedStringToWidth(DgLabController.safetyNotice().getFormattedText(), textWidth));

		int textHeight = this.lines.size() * this.fontRendererObj.FONT_HEIGHT;
		int available = this.height - CONTENT_TOP - FOOTER_HEIGHT;
		int codeHeight = 0;
		this.modules = null;
		if (showCode) {
			this.modules = PairingQr.encode(url);
			int modulesAcross = this.modules.length + 2 * PairingQr.QUIET_ZONE;
			int maxSize = Math.min(available - textHeight - SPACING, this.width - 2 * SPACING);
			this.moduleSize = Math.max(1, maxSize / modulesAcross);
			codeHeight = modulesAcross * this.moduleSize + SPACING;
			this.qrLeft = this.width / 2 - modulesAcross * this.moduleSize / 2;
		}
		this.qrTop = CONTENT_TOP + Math.max(0, (available - codeHeight - textHeight) / 2);
		this.linesTop = this.qrTop + codeHeight;
	}

	@Override
	public void updateScreen() {
		// The state changes while the screen is open, most importantly when the app binds.
		if (DgLab.controller().server().state() != this.shownState) {
			this.initGui();
		}
	}

	@Override
	protected void actionPerformed(final GuiButton button) {
		if (button.enabled && button.id == DONE_BUTTON_ID) {
			this.mc.displayGuiScreen(this.parent);
		}
	}

	@Override
	protected void keyTyped(final char typedChar, final int keyCode) {
		if (keyCode == Keyboard.KEY_ESCAPE) {
			this.mc.displayGuiScreen(this.parent);
		}
	}

	@Override
	public void drawScreen(final int mouseX, final int mouseY, final float partialTicks) {
		this.drawDefaultBackground();
		this.drawCenteredString(this.fontRendererObj, I18n.format(TITLE_KEY), this.width / 2, DgLabOptionsScreen.TITLE_Y, WHITE);
		if (this.modules != null) {
			this.drawCode();
		}
		int y = this.linesTop;
		for (String line : this.lines) {
			this.drawCenteredString(this.fontRendererObj, line, this.width / 2, y, WHITE);
			y += this.fontRendererObj.FONT_HEIGHT;
		}
		super.drawScreen(mouseX, mouseY, partialTicks);
	}

	/** The lines of text below the code, for the game test. */
	List<String> lines() {
		return Collections.unmodifiableList(this.lines);
	}

	/** The "Done" button by its caption's translation key, like the other screens' buttons. */
	Map<String, GuiButton> buttons() {
		return Collections.singletonMap(DgLabOptionsScreen.DONE_KEY, this.doneButton);
	}

	/**
	 * Draws the QR code with its quiet zone, at a whole number of pixels per module. Each run of dark modules in a row
	 * is drawn as one rectangle.
	 */
	private void drawCode() {
		int size = this.moduleSize;
		int across = this.modules.length + 2 * PairingQr.QUIET_ZONE;
		drawRect(this.qrLeft, this.qrTop, this.qrLeft + across * size, this.qrTop + across * size, LIGHT);
		int left = this.qrLeft + PairingQr.QUIET_ZONE * size;
		int top = this.qrTop + PairingQr.QUIET_ZONE * size;
		for (int row = 0; row < this.modules.length; row++) {
			int runStart = -1;
			for (int column = 0; column <= this.modules.length; column++) {
				boolean dark = column < this.modules.length && this.modules[row][column];
				if (dark && runStart < 0) {
					runStart = column;
				} else if (!dark && runStart >= 0) {
					drawRect(left + runStart * size, top + row * size, left + column * size, top + (row + 1) * size, DARK);
					runStart = -1;
				}
			}
		}
	}

	/**
	 * Describes a state of the connection server to the player, colored like the state.
	 */
	public static String stateMessage(final PairingServer.State state, final int port) {
		String message = I18n.format(stateKey(state), port);
		switch (state) {
			case BOUND:
				return EnumChatFormatting.GREEN + message;
			case FAILED:
				return EnumChatFormatting.RED + message;
			default:
				return message;
		}
	}

	/** Translation key of the description of a state. Only the one for a failed start uses the port. */
	public static String stateKey(final PairingServer.State state) {
		return "options.dglab.pair.state." + state.name().toLowerCase(Locale.ROOT);
	}
}
