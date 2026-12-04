package com.urntt.dglab.hud;

import com.urntt.dglab.DgLab;
import com.urntt.dglab.DgLabController;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.feedback.StrengthController;
import com.urntt.dglab.protocol.Channel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.I18n;

/**
 * Shows both channels' strength while an app is bound. Without an app the HUD stays empty; the state of the
 * connection is shown on the pause menu instead, by {@link PauseMenuStatus}.
 */
public final class StrengthHud {
	public static final String STRENGTH_KEY = "hud.dglab.strength";
	public static final String STRENGTH_WITH_LIMIT_KEY = "hud.dglab.strength_with_limit";
	public static final int TEXT_COLOR = 0xFFFFFF;

	private StrengthHud() {
	}

	/**
	 * Returns the lines the HUD shows right now: one per channel while an app is bound, none otherwise.
	 *
	 * @param localPlayerName labels channel A in two-player mode
	 */
	public static List<String> lines(final DgLabConfig config, final DgLabController controller, final String localPlayerName) {
		StrengthController strength = controller.strength();
		if (!strength.isBound()) {
			return Collections.emptyList();
		}

		List<String> lines = new ArrayList<>();
		for (Channel channel : Channel.values()) {
			// In two-player mode each channel belongs to a player, so it is labeled with that player's name.
			String name = controller.secondPlayerName().isEmpty()
					? I18n.format(DgLab.channelNameKey(channel))
					: channel == Channel.A ? localPlayerName : controller.secondPlayerName();
			lines.add(config.get(ToggleSetting.HUD_LIMIT)
					? I18n.format(STRENGTH_WITH_LIMIT_KEY, name, strength.strength(channel), strength.limit(channel))
					: I18n.format(STRENGTH_KEY, name, strength.strength(channel)));
		}
		return lines;
	}

	/**
	 * Draws lines of text at the configured HUD position on a screen of the given scaled size. The position is the
	 * share of the free space to the left of and above the text, so 100% touches the far edge.
	 */
	public static void draw(final FontRenderer font, final List<String> lines, final int color, final DgLabConfig config,
			final int screenWidth, final int screenHeight) {
		int width = 0;
		for (String line : lines) {
			width = Math.max(width, font.getStringWidth(line));
		}
		int height = lines.size() * font.FONT_HEIGHT;
		int x = (screenWidth - width) * config.hudX() / DgLabConfig.MAX_HUD_PERCENT;
		int y = (screenHeight - height) * config.hudY() / DgLabConfig.MAX_HUD_PERCENT;
		for (String line : lines) {
			font.drawStringWithShadow(line, x, y, color);
			y += font.FONT_HEIGHT;
		}
	}
}
