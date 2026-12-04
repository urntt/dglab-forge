package com.urntt.dglab;

import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.feedback.HealthPacketListener;
import com.urntt.dglab.feedback.HealthTracker;
import com.urntt.dglab.feedback.SecondPlayerMonitor;
import com.urntt.dglab.feedback.StrengthController;
import com.urntt.dglab.protocol.StrengthReport;
import com.urntt.dglab.server.PairingServer;
import com.urntt.dglab.server.PairingUrl;
import java.util.concurrent.Executor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

/**
 * The single owner of the mod's runtime state. Once per client tick it brings the connection server in line with
 * the configuration and feeds the game's state into the {@link StrengthController}.
 */
public final class DgLabController implements PairingServer.Listener, HealthPacketListener.Receiver {
	/** Translation key of the warning shown in chat when an app binds, and on the pairing screen. */
	public static final String SAFETY_NOTICE_KEY = "message.dglab.safety_notice";
	public static final String BOUND_MESSAGE_KEY = "message.dglab.bound";
	public static final String UNBOUND_MESSAGE_KEY = "message.dglab.unbound";

	private final DgLabConfig config;
	private final PairingServer server;
	private final StrengthController strength;
	private final SecondPlayerMonitor secondPlayer;
	/** The local player's health as the server sent it. */
	private final HealthTracker localHealth = new HealthTracker();
	private String secondPlayerName = "";

	/**
	 * @param clientThread runs tasks on the client thread, one after another in submission order
	 */
	public DgLabController(final DgLabConfig config, final Executor clientThread) {
		this.config = config;
		this.server = new PairingServer(clientThread, this);
		this.strength = new StrengthController(config, this.server::send);
		this.secondPlayer = new SecondPlayerMonitor(config);
	}

	public PairingServer server() {
		return this.server;
	}

	public StrengthController strength() {
		return this.strength;
	}

	/** The text of the pairing QR code for the current settings. */
	public String pairingUrl() {
		return PairingUrl.of(this.config, this.server.terminalId());
	}

	/** The name of the player who currently drives channel B, or an empty string outside two-player mode. */
	public String secondPlayerName() {
		return this.secondPlayerName;
	}

	/**
	 * Called at the end of every client tick, in a world or not.
	 */
	public void tick(final Minecraft client) {
		this.reconcileServer();

		EntityPlayerSP player = client.thePlayer;
		boolean inWorld = player != null && client.theWorld != null;
		float localLostHealth = inWorld ? HealthTracker.lostShare(player.getHealth(), player.getMaxHealth()) : 0.0F;

		SecondPlayerMonitor.Reading second = this.secondPlayer.tick(client);
		this.secondPlayerName = second.name();
		this.onHealthChange(StrengthController.Source.SECOND, second.change());
		if (second.left()) {
			this.strength.onSecondPlayerLeft();
		}

		this.strength.tick(inWorld, second.active(), localLostHealth, second.lostHealth());
	}

	@Override
	public void onNewLocalPlayer() {
		this.localHealth.reset();
	}

	@Override
	public void onLocalHealth(final float health) {
		this.onHealthChange(StrengthController.Source.LOCAL, this.localHealth.sample(health));
	}

	/**
	 * Applies what happened to a player's health since it was last looked at.
	 */
	public void onHealthChange(final StrengthController.Source source, final HealthTracker.Change change) {
		if (change.damage() > 0.0F) {
			this.strength.onDamage(source, change.damage());
		}
		if (change.died()) {
			this.strength.onDeath(source);
		}
	}

	/**
	 * Starts the connection server again, for example after its port turned out to be in use.
	 */
	public void restartServer() {
		this.stopServer();
		if (this.config.get(ToggleSetting.SERVER_ENABLED)) {
			this.server.start(this.config.listenPort());
		}
	}

	/**
	 * Brings both channels to zero and shuts the connection server down for good. Called when the game exits.
	 */
	public void close() {
		this.zeroOutput();
		this.server.close();
	}

	@Override
	public void onBound() {
		this.strength.onBound();
		notifyPlayer(new ChatComponentTranslation(BOUND_MESSAGE_KEY));
		notifyPlayer(safetyNotice());
	}

	@Override
	public void onUnbound() {
		this.strength.onUnbound();
		notifyPlayer(new ChatComponentTranslation(UNBOUND_MESSAGE_KEY));
	}

	@Override
	public void onStrengthReport(final StrengthReport report) {
		this.strength.onReport(report);
	}

	/** The safety warning, in the yellow it is always shown in. */
	public static IChatComponent safetyNotice() {
		return new ChatComponentTranslation(SAFETY_NOTICE_KEY).setChatStyle(new ChatStyle().setColor(EnumChatFormatting.YELLOW));
	}

	private void reconcileServer() {
		PairingServer.State state = this.server.state();
		if (!this.config.get(ToggleSetting.SERVER_ENABLED)) {
			if (state != PairingServer.State.STOPPED) {
				this.stopServer();
			}
		} else if (state == PairingServer.State.STOPPED || this.server.port() != this.config.listenPort()) {
			// A server that failed to start is left alone until the port changes or the server is toggled.
			this.stopServer();
			this.server.start(this.config.listenPort());
		}
	}

	private void stopServer() {
		this.zeroOutput();
		this.server.stop();
	}

	/** Leaves the device silent before the connection goes away. */
	private void zeroOutput() {
		this.strength.silenceAll();
	}

	private static void notifyPlayer(final IChatComponent message) {
		EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
		if (player != null) {
			player.addChatMessage(message);
		}
	}
}
