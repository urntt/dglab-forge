package com.urntt.dglab.screen;

import static com.urntt.dglab.util.Clamp.clamp;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;

/**
 * A slider over a range of whole numbers, drawn like vanilla's option sliders. While the mouse is over it, the left
 * and right arrow keys move it by exactly one.
 */
final class IntSlider extends GuiButton {
	static final int HEIGHT = 20;
	/** Width of the handle, as vanilla draws it. */
	private static final int HANDLE_WIDTH = 8;
	/** Where vanilla's widget texture has the handle: the disabled button's row. */
	private static final int HANDLE_TEXTURE_Y = 46;
	private static final int TEXTURE_WIDTH = 200;

	private final int min;
	private final int max;
	private final IntFunction<String> label;
	private final IntConsumer onChange;
	private int value;
	private boolean dragging;

	/**
	 * @param label turns a value into the text on the slider
	 * @param onChange called when the player changes the value, but not by {@link #setIntValue(int)}
	 */
	IntSlider(final int width, final int min, final int max, final int value, final IntFunction<String> label,
			final IntConsumer onChange) {
		super(0, 0, 0, width, HEIGHT, "");
		this.min = min;
		this.max = max;
		this.label = label;
		this.onChange = onChange;
		this.setIntValue(value);
	}

	int intValue() {
		return this.value;
	}

	/**
	 * Moves the slider without reporting a change.
	 */
	void setIntValue(final int value) {
		this.value = clamp(value, this.min, this.max);
		this.displayString = this.label.apply(this.value);
	}

	/**
	 * Handles a key press while the slider is on screen.
	 *
	 * @return whether the key moved the slider
	 */
	boolean keyTyped(final int keyCode) {
		if (!this.enabled || !this.visible || !this.hovered || keyCode != Keyboard.KEY_LEFT && keyCode != Keyboard.KEY_RIGHT) {
			return false;
		}
		this.change(this.value + (keyCode == Keyboard.KEY_LEFT ? -1 : 1));
		return true;
	}

	/** The slider's background never lights up; only the handle does. */
	@Override
	protected int getHoverState(final boolean mouseOver) {
		return 0;
	}

	@Override
	protected void mouseDragged(final Minecraft mc, final int mouseX, final int mouseY) {
		if (!this.visible) {
			return;
		}
		if (this.dragging) {
			this.change(this.valueAt(mouseX));
		}
		mc.getTextureManager().bindTexture(buttonTextures);
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		int handleX = this.xPosition + (int) ((long) (this.value - this.min) * (this.width - HANDLE_WIDTH) / Math.max(1, this.max - this.min));
		int textureY = HANDLE_TEXTURE_Y + (this.enabled ? (this.hovered ? 2 : 1) : 0) * HEIGHT;
		this.drawTexturedModalRect(handleX, this.yPosition, 0, textureY, HANDLE_WIDTH / 2, HEIGHT);
		this.drawTexturedModalRect(handleX + HANDLE_WIDTH / 2, this.yPosition, TEXTURE_WIDTH - HANDLE_WIDTH / 2, textureY,
				HANDLE_WIDTH / 2, HEIGHT);
	}

	@Override
	public boolean mousePressed(final Minecraft mc, final int mouseX, final int mouseY) {
		if (!super.mousePressed(mc, mouseX, mouseY)) {
			return false;
		}
		this.change(this.valueAt(mouseX));
		this.dragging = true;
		return true;
	}

	@Override
	public void mouseReleased(final int mouseX, final int mouseY) {
		this.dragging = false;
	}

	/** The whole number under the mouse, so the handle snaps to the values the label shows. */
	private int valueAt(final int mouseX) {
		double share = (double) (mouseX - (this.xPosition + HANDLE_WIDTH / 2)) / (this.width - HANDLE_WIDTH);
		return this.min + (int) Math.round(clamp(share, 0.0, 1.0) * (this.max - this.min));
	}

	private void change(final int value) {
		int clamped = clamp(value, this.min, this.max);
		if (clamped != this.value) {
			this.setIntValue(clamped);
			this.onChange.accept(clamped);
		}
	}
}
