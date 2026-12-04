package com.urntt.dglab.screen;

import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.waveform.Waveform;
import com.urntt.dglab.waveform.WaveformSlot;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

/**
 * Lets the client game test, which lives in another package, find the mod's screens' buttons by ID and click them
 * the way the mouse does. Call it on the client thread, after the screen has been drawn at least once, so the buttons
 * in lists have their positions.
 */
public final class ScreenAccess {
	public static final String DONE = DgLabOptionsScreen.DONE_KEY;
	public static final String CANCEL = DgLabOptionsScreen.CANCEL_KEY;
	public static final String RESET_PAGE = DgLabOptionsScreen.RESET_PAGE_KEY;
	public static final String OUTPUT_MULTIPLIER = DgLabConfigScreen.OUTPUT_MULTIPLIER_KEY;
	public static final String HUD_X = DgLabConfigScreen.HUD_X_KEY;
	public static final String QUIT_STRENGTH = TwoPlayerScreen.QUIT_STRENGTH_KEY;
	public static final String EDITOR_ADD = WaveformEditorScreen.ADD_KEY;

	private ScreenAccess() {
	}

	/** The ID of the button that resets the slider with ID {@code sliderId}. */
	public static String reset(final String sliderId) {
		return sliderId + DgLabOptionsScreen.RESET_SUFFIX;
	}

	/** The ID of the slider of a strength setting. */
	public static String strengthSlider(final ChannelOption option, final Channel channel) {
		return StrengthScreen.sliderId(option, channel);
	}

	/** The ID of the button that opens the editor of a slot's custom waveform. */
	public static String editWaveform(final WaveformSlot slot) {
		return WaveformScreen.controlId(WaveformScreen.EDIT_KEY, slot);
	}

	/** The buttons of one of the mod's screens by their IDs. */
	public static Map<String, GuiButton> buttons(final GuiScreen screen) {
		if (screen instanceof DgLabOptionsScreen) {
			return ((DgLabOptionsScreen) screen).buttons();
		}
		if (screen instanceof FormScreen) {
			return ((FormScreen) screen).buttons();
		}
		if (screen instanceof WaveformEditorScreen) {
			return ((WaveformEditorScreen) screen).buttons();
		}
		if (screen instanceof PairingScreen) {
			return ((PairingScreen) screen).buttons();
		}
		throw new AssertionError("not one of the mod's screens: " + screen);
	}

	/** The IDs of the reset buttons on a screen that can be pressed, because their setting is not at its default. */
	public static List<String> activeResetButtons(final GuiScreen screen) {
		List<String> active = new ArrayList<>();
		for (Map.Entry<String, GuiButton> entry : buttons(screen).entrySet()) {
			if (entry.getKey().endsWith(DgLabOptionsScreen.RESET_SUFFIX) && entry.getValue().enabled) {
				active.add(entry.getKey());
			}
		}
		return active;
	}

	/**
	 * Presses and releases the left mouse button over the center of the button with ID {@code id}, which must be
	 * visible and enabled.
	 */
	public static void click(final GuiScreen screen, final String id) {
		GuiButton button = buttons(screen).get(id);
		if (button == null) {
			throw new AssertionError("no button " + id + " on " + screen);
		}
		if (!button.visible || !button.enabled) {
			throw new AssertionError("button " + id + " cannot be pressed: visible " + button.visible + ", enabled " + button.enabled);
		}
		int x = button.xPosition + button.width / 2;
		int y = button.yPosition + button.height / 2;
		if (y < 0 || y >= screen.height) {
			throw new AssertionError("button " + id + " is outside the screen at y " + y);
		}
		try {
			if (screen instanceof DgLabOptionsScreen) {
				((DgLabOptionsScreen) screen).mouseClicked(x, y, 0);
				((DgLabOptionsScreen) screen).mouseReleased(x, y, 0);
			} else if (screen instanceof FormScreen) {
				((FormScreen) screen).mouseClicked(x, y, 0);
				button.mouseReleased(x, y);
			} else if (screen instanceof WaveformEditorScreen) {
				((WaveformEditorScreen) screen).mouseClicked(x, y, 0);
				((WaveformEditorScreen) screen).mouseReleased(x, y, 0);
			} else {
				// What vanilla's screen does for its buttons, which the pairing screen does not change.
				if (button.mousePressed(Minecraft.getMinecraft(), x, y)) {
					((PairingScreen) screen).actionPerformed(button);
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** The lines of text under the pairing QR code. */
	public static List<String> pairingLines(final GuiScreen screen) {
		return ((PairingScreen) screen).lines();
	}

	/** The waveform as edited so far in the waveform editor. */
	public static Waveform editedWaveform(final GuiScreen screen) {
		return ((WaveformEditorScreen) screen).waveform();
	}
}
