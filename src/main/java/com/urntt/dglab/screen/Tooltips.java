package com.urntt.dglab.screen;

import java.util.List;
import net.minecraft.client.gui.FontRenderer;

/**
 * Wraps tooltips the way the screens draw them.
 */
final class Tooltips {
	/** Width at which tooltips wrap, close to the width of vanilla's tooltips in later versions. */
	static final int WIDTH = 220;

	private Tooltips() {
	}

	/** Splits an already translated tooltip into lines no wider than {@link #WIDTH}. */
	static List<String> wrap(final FontRenderer font, final String text) {
		return font.listFormattedStringToWidth(text, WIDTH);
	}

	/** Whether the mouse is over a rectangle; used for widgets that do not track hovering themselves. */
	static boolean isOver(final int mouseX, final int mouseY, final int x, final int y, final int width, final int height) {
		return mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
	}
}
