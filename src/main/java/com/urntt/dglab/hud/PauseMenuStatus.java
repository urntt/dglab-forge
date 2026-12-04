package com.urntt.dglab.hud;

import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.server.PairingServer;
import java.util.Collections;
import java.util.List;

/**
 * Tells the player on the pause menu why the HUD shows no strength: no app is connected, or the connection server
 * could not start. It is drawn at the HUD's position and follows the HUD's on/off setting.
 */
public final class PauseMenuStatus {
	public static final String NOT_CONNECTED_KEY = "hud.dglab.not_connected";
	public static final String SERVER_FAILED_KEY = "hud.dglab.server_failed";

	/** Red, as vanilla's {@code EnumChatFormatting.RED}. */
	public static final int WARNING_COLOR = 0xFF5555;

	private PauseMenuStatus() {
	}

	/**
	 * Returns the translation keys of the lines the pause menu shows right now. Nothing is shown while an app is bound
	 * or the connection server is switched off.
	 */
	public static List<String> lines(final DgLabConfig config, final boolean bound, final PairingServer.State state) {
		if (!config.get(ToggleSetting.HUD) || bound) {
			return Collections.emptyList();
		}
		switch (state) {
			case STOPPED:
				return Collections.emptyList();
			case FAILED:
				return Collections.singletonList(SERVER_FAILED_KEY);
			default:
				return Collections.singletonList(NOT_CONNECTED_KEY);
		}
	}
}
