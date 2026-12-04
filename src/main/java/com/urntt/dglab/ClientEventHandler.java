package com.urntt.dglab;

import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.feedback.HealthPacketListener;
import com.urntt.dglab.hud.PauseMenuStatus;
import com.urntt.dglab.hud.StrengthHud;
import com.urntt.dglab.screen.DgLabConfigScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

/**
 * Connects the {@link DgLabController} to the game: runs it every client tick, handles the key bindings, watches the
 * local player's health on each connection, and draws the HUD and the pause menu's connection state.
 */
final class ClientEventHandler {
	private final Minecraft minecraft = Minecraft.getMinecraft();
	private final DgLabConfig config;
	private final DgLabController controller;
	private final ClientThreadQueue clientThread;
	private final KeyBinding openSettingsKey;
	private final Map<ToggleSetting, KeyBinding> toggleKeys;

	ClientEventHandler(final DgLabConfig config, final DgLabController controller, final ClientThreadQueue clientThread,
			final KeyBinding openSettingsKey, final Map<ToggleSetting, KeyBinding> toggleKeys) {
		this.config = config;
		this.controller = controller;
		this.clientThread = clientThread;
		this.openSettingsKey = openSettingsKey;
		this.toggleKeys = toggleKeys;
	}

	@SubscribeEvent
	public void onClientTick(final TickEvent.ClientTickEvent event) {
		if (event.phase == TickEvent.Phase.START) {
			// Events from the connection server and the network, in the order they happened.
			this.clientThread.runAll();
			return;
		}
		while (this.openSettingsKey.isPressed()) {
			this.minecraft.displayGuiScreen(new DgLabConfigScreen(this.minecraft.currentScreen));
		}
		for (Map.Entry<ToggleSetting, KeyBinding> entry : this.toggleKeys.entrySet()) {
			while (entry.getValue().isPressed()) {
				this.toggle(entry.getKey());
			}
		}
		this.controller.tick(this.minecraft);
	}

	/**
	 * Fired once the connection to a server, including the integrated one, is established, possibly on a network
	 * thread. The new connection's player starts without a known health.
	 */
	@SubscribeEvent
	public void onConnected(final FMLNetworkEvent.ClientConnectedToServerEvent event) {
		this.clientThread.execute(this.controller::onNewLocalPlayer);
		HealthPacketListener.install(event.manager.channel().pipeline(), this.clientThread, this.controller);
	}

	@SubscribeEvent
	public void onRenderOverlay(final RenderGameOverlayEvent.Post event) {
		if (event.type != RenderGameOverlayEvent.ElementType.ALL || !this.config.get(ToggleSetting.HUD)
				|| this.minecraft.thePlayer == null) {
			return;
		}
		StrengthHud.draw(this.minecraft.fontRendererObj,
				StrengthHud.lines(this.config, this.controller, this.minecraft.getSession().getUsername()), StrengthHud.TEXT_COLOR,
				this.config, event.resolution.getScaledWidth(), event.resolution.getScaledHeight());
	}

	@SubscribeEvent
	public void onDrawScreen(final GuiScreenEvent.DrawScreenEvent.Post event) {
		if (!(event.gui instanceof GuiIngameMenu)) {
			return;
		}
		List<String> lines = new ArrayList<>();
		for (String key : PauseMenuStatus.lines(this.config, this.controller.strength().isBound(), this.controller.server().state())) {
			lines.add(I18n.format(key));
		}
		StrengthHud.draw(this.minecraft.fontRendererObj, lines, PauseMenuStatus.WARNING_COLOR, this.config, event.gui.width,
				event.gui.height);
	}

	/**
	 * Flips a setting, saves it, and shows the new state on the action bar.
	 */
	private void toggle(final ToggleSetting setting) {
		boolean value = this.config.toggle(setting);
		if (this.minecraft.thePlayer != null) {
			// Vanilla 1.8.9 shows action bar messages (chat type 2) through the record overlay.
			this.minecraft.ingameGUI.setRecordPlaying(Texts.optionStatus(setting.captionKey(), value), false);
		}
	}
}
