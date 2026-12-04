package com.urntt.dglab.feedback;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import java.util.concurrent.Executor;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S06PacketUpdateHealth;
import net.minecraft.network.play.server.S07PacketRespawn;

/**
 * Observes the health values the server sends for the local player, in the connection's network pipeline, without
 * changing anything. This covers every health update, as {@code EntityPlayerSP.setPlayerSPHealth} receives it, both
 * on servers and in singleplayer, where the integrated server sends the same packets through a local channel.
 *
 * <p>The values are handed to the client thread in the order they arrived. Joining and respawning, which create a new
 * player object, start a new baseline, so their first health value is not taken for damage or healing.
 */
public final class HealthPacketListener extends ChannelInboundHandlerAdapter {
	/** The handler's name in the pipeline. */
	public static final String NAME = "dglab:health";
	/** Vanilla's handler that processes the packets; this one is added right before it. */
	private static final String PACKET_HANDLER = "packet_handler";

	/** Receives the observed values on the client thread. */
	public interface Receiver {
		/** A new player object exists; its next health value is a baseline. */
		void onNewLocalPlayer();

		void onLocalHealth(float health);
	}

	private final Executor clientThread;
	private final Receiver receiver;

	private HealthPacketListener(final Executor clientThread, final Receiver receiver) {
		this.clientThread = clientThread;
		this.receiver = receiver;
	}

	/**
	 * Adds a listener to a connection's pipeline, unless the connection has one already or no packet handler.
	 */
	public static void install(final ChannelPipeline pipeline, final Executor clientThread, final Receiver receiver) {
		if (pipeline.get(NAME) == null && pipeline.get(PACKET_HANDLER) != null) {
			pipeline.addBefore(PACKET_HANDLER, NAME, new HealthPacketListener(clientThread, receiver));
		}
	}

	@Override
	public void channelRead(final ChannelHandlerContext context, final Object message) throws Exception {
		if (message instanceof S06PacketUpdateHealth) {
			final float health = ((S06PacketUpdateHealth) message).getHealth();
			this.clientThread.execute(() -> this.receiver.onLocalHealth(health));
		} else if (message instanceof S01PacketJoinGame || message instanceof S07PacketRespawn) {
			this.clientThread.execute(this.receiver::onNewLocalPlayer);
		}
		super.channelRead(context, message);
	}
}
