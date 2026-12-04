package com.urntt.dglab.server;

import com.google.common.util.concurrent.ThreadFactoryBuilder;
import com.urntt.dglab.DgLab;
import com.urntt.dglab.protocol.AppCommands;
import com.urntt.dglab.protocol.SocketMessage;
import com.urntt.dglab.protocol.StrengthReport;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketFrameAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.util.AttributeKey;
import io.netty.util.concurrent.GlobalEventExecutor;
import io.netty.util.concurrent.ScheduledFuture;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The WebSocket server the DG-LAB app connects to after scanning the pairing QR code. In the app's socket control
 * protocol a relay server sits between the app and a controlling terminal; this class plays both of those parts.
 *
 * <p>Any number of apps may connect, but only one at a time is bound, and only by naming this server's terminal ID,
 * which is random for each game start and only shown in the QR code. An app that binds replaces the one bound
 * before it.
 */
public final class PairingServer {
	public enum State {
		STOPPED,
		STARTING,
		/** Listening, with no app bound. */
		LISTENING,
		/** An app is bound and receives commands. */
		BOUND,
		/** The port could not be opened. */
		FAILED
	}

	/** Receives the server's events, in the order they happened, through the executor given to the constructor. */
	public interface Listener {
		void onBound();

		void onUnbound();

		void onStrengthReport(StrengthReport report);
	}

	private static final Logger LOGGER = LogManager.getLogger(DgLab.MOD_ID);
	private static final int MAX_MESSAGE_BYTES = 65536;
	private static final long HEARTBEAT_SECONDS = 60;
	/** How long an app has to close its connection after the server asked it to, before the server drops it. */
	private static final long CLOSE_TIMEOUT_MILLIS = 1000;
	/** Marks a connection the server has asked to close: nothing more is sent on it, and what it sends is ignored. */
	private static final AttributeKey<Boolean> CLOSING = AttributeKey.valueOf("dglab.closing");

	private final String terminalId = UUID.randomUUID().toString();
	private final Executor callbacks;
	private final Listener listener;
	private final EventLoopGroup group = new NioEventLoopGroup(
			1, new ThreadFactoryBuilder().setNameFormat("dglab pairing server IO #%d").setDaemon(true).build());
	private final ChannelGroup connections = new DefaultChannelGroup(GlobalEventExecutor.INSTANCE);

	private State state = State.STOPPED;
	private int port;
	private Channel serverChannel;
	private Channel boundChannel;
	private String boundAppId;

	/**
	 * @param callbacks runs the listener's methods; it must run them one after another in submission order
	 */
	public PairingServer(final Executor callbacks, final Listener listener) {
		this.callbacks = callbacks;
		this.listener = listener;
	}

	/** The ID the app must name to bind. It is part of the pairing QR code. */
	public String terminalId() {
		return this.terminalId;
	}

	public synchronized State state() {
		return this.state;
	}

	/** The port of the last {@link #start(int)}. */
	public synchronized int port() {
		return this.port;
	}

	/**
	 * Starts listening on {@code port} on all network interfaces, after stopping the server if it runs.
	 */
	public synchronized void start(final int port) {
		this.stop();
		this.port = port;
		this.state = State.STARTING;

		ChannelFuture bind = new ServerBootstrap()
				.group(this.group)
				.channel(NioServerSocketChannel.class)
				.childHandler(new ChannelInitializer<Channel>() {
					@Override
					protected void initChannel(final Channel channel) {
						channel.pipeline()
								.addLast(new HttpServerCodec())
								.addLast(new HttpObjectAggregator(MAX_MESSAGE_BYTES))
								// The app connects to the address in the QR code, whose path is the terminal ID. Netty 4.0
								// accepts the handshake on any path, so the terminal ID is checked when the app binds.
								.addLast(new WebSocketServerProtocolHandler("/", null, false, MAX_MESSAGE_BYTES))
								.addLast(new WebSocketFrameAggregator(MAX_MESSAGE_BYTES))
								.addLast(new AppConnection());
					}
				})
				.bind(port);
		Channel channel = bind.channel();
		this.serverChannel = channel;
		bind.addListener((ChannelFutureListener) future -> this.onBindFinished(channel, future.isSuccess(), future.cause()));
	}

	/**
	 * Stops listening and disconnects every app.
	 */
	public synchronized void stop() {
		if (this.serverChannel != null) {
			this.serverChannel.close();
			this.serverChannel = null;
		}
		for (Channel connection : this.connections) {
			disconnect(connection);
		}
		this.unbind();
		this.state = State.STOPPED;
	}

	/**
	 * Sends a command to the bound app. Returns false if no app is bound or the message would exceed the protocol's
	 * length limit.
	 */
	public synchronized boolean send(final String command) {
		if (this.boundChannel == null || this.boundAppId == null) {
			return false;
		}
		String json = new SocketMessage(SocketMessage.TYPE_MSG, this.terminalId, this.boundAppId, command).toJson();
		if (json.length() > SocketMessage.MAX_LENGTH) {
			LOGGER.warn("Dropped a command of {} characters, the app accepts at most {}", json.length(), SocketMessage.MAX_LENGTH);
			return false;
		}
		this.boundChannel.writeAndFlush(new TextWebSocketFrame(json));
		return true;
	}

	/**
	 * Stops the server for good and releases its thread. It waits until the apps have closed their connections, so
	 * the last commands reach them, but no longer than an app is given to close.
	 */
	public void close() {
		this.stop();
		long deadline = System.currentTimeMillis() + CLOSE_TIMEOUT_MILLIS;
		for (Channel connection : this.connections) {
			connection.closeFuture().awaitUninterruptibly(Math.max(0, deadline - System.currentTimeMillis()));
		}
		this.group.shutdownGracefully(0, 1, TimeUnit.SECONDS);
	}

	private synchronized void onBindFinished(final Channel channel, final boolean success, final Throwable cause) {
		if (channel != this.serverChannel) {
			// The server was stopped or restarted in the meantime.
			channel.close();
			return;
		}
		if (success) {
			this.state = State.LISTENING;
			LOGGER.info("Pairing server listening on port {}", this.port);
		} else {
			this.state = State.FAILED;
			this.serverChannel = null;
			LOGGER.warn("Pairing server could not listen on port {}", this.port, cause);
		}
	}

	private synchronized void handleBind(final Channel channel, final String appId, final SocketMessage request) {
		if (this.serverChannel == null) {
			return;
		}
		String code;
		if (!SocketMessage.MESSAGE_BIND_REQUEST.equals(request.message())
				|| !this.terminalId.equals(request.clientId())
				|| !appId.equals(request.targetId())) {
			code = SocketMessage.CODE_NO_SUCH_TARGET;
		} else {
			code = SocketMessage.CODE_OK;
			if (channel != this.boundChannel) {
				this.releaseBoundApp();
				this.boundChannel = channel;
				this.boundAppId = appId;
				this.state = State.BOUND;
				this.scheduleHeartbeat(channel, appId);
				this.callbacks.execute(this.listener::onBound);
			}
		}
		write(channel, new SocketMessage(SocketMessage.TYPE_BIND, request.clientId(), request.targetId(), code));
	}

	/**
	 * Drops the bound app in favor of one that just named the terminal ID. Whoever scanned the current QR code
	 * takes over, because the previous app may be gone without having closed its connection, as when a phone leaves
	 * the network. In case it is still there, its device is left silent.
	 */
	private void releaseBoundApp() {
		Channel previous = this.boundChannel;
		String previousAppId = this.boundAppId;
		if (previous == null || previousAppId == null) {
			return;
		}
		for (String command : AppCommands.silenceAll()) {
			write(previous, new SocketMessage(SocketMessage.TYPE_MSG, this.terminalId, previousAppId, command));
		}
		write(previous, new SocketMessage(SocketMessage.TYPE_BREAK, this.terminalId, previousAppId, SocketMessage.CODE_PEER_DISCONNECTED));
		this.unbind();
		disconnect(previous);
	}

	private synchronized void handleMessage(final Channel channel, final SocketMessage message) {
		if (channel != this.boundChannel) {
			write(channel, new SocketMessage(SocketMessage.TYPE_ERROR, message.clientId(), message.targetId(), SocketMessage.CODE_NOT_BOUND));
			return;
		}
		Optional<StrengthReport> report = StrengthReport.parse(message.message());
		report.ifPresent(strengthReport -> this.callbacks.execute(() -> this.listener.onStrengthReport(strengthReport)));
	}

	private synchronized void handleDisconnect(final Channel channel) {
		if (channel == this.boundChannel) {
			this.unbind();
			if (this.state == State.BOUND) {
				this.state = State.LISTENING;
			}
		}
	}

	private void unbind() {
		if (this.boundChannel != null) {
			this.boundChannel = null;
			this.boundAppId = null;
			this.callbacks.execute(this.listener::onUnbound);
		}
	}

	private void scheduleHeartbeat(final Channel channel, final String appId) {
		SocketMessage heartbeat = new SocketMessage(SocketMessage.TYPE_HEARTBEAT, appId, this.terminalId, SocketMessage.CODE_OK);
		ScheduledFuture<?> task = channel.eventLoop().scheduleAtFixedRate(
				() -> write(channel, heartbeat), HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
		channel.closeFuture().addListener((ChannelFutureListener) future -> task.cancel(false));
	}

	private static void write(final Channel channel, final SocketMessage message) {
		// Nothing may follow the close frame.
		if (!isClosing(channel)) {
			channel.writeAndFlush(new TextWebSocketFrame(message.toJson()));
		}
	}

	/**
	 * Ends a connection with the WebSocket closing handshake instead of dropping it. An app that is still there
	 * answers the last commands with strength reports, and closing a socket that has unread data resets the
	 * connection, which can discard commands the app has not read yet, such as the ones that leave its device
	 * silent. So the server sends a close frame and keeps reading until the app closes the connection, and only
	 * drops it if the app has not done so after {@link #CLOSE_TIMEOUT_MILLIS}.
	 */
	private static void disconnect(final Channel channel) {
		if (channel.attr(CLOSING).getAndSet(Boolean.TRUE) != null) {
			return;
		}
		channel.writeAndFlush(new CloseWebSocketFrame());
		channel.eventLoop().schedule(() -> {
			channel.close();
		}, CLOSE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
	}

	private static boolean isClosing(final Channel channel) {
		return channel.attr(CLOSING).get() != null;
	}

	/**
	 * Handles one connected app. Each connection gets its own app ID.
	 */
	private final class AppConnection extends SimpleChannelInboundHandler<TextWebSocketFrame> {
		private final String appId = UUID.randomUUID().toString();

		@Override
		public void userEventTriggered(final ChannelHandlerContext context, final Object event) throws Exception {
			if (event == WebSocketServerProtocolHandler.ServerHandshakeStateEvent.HANDSHAKE_COMPLETE) {
				PairingServer.this.connections.add(context.channel());
				// The protocol's first message tells a connection its own ID.
				write(context.channel(), new SocketMessage(SocketMessage.TYPE_BIND, this.appId, "", SocketMessage.MESSAGE_ASSIGN_ID));
			}
			super.userEventTriggered(context, event);
		}

		@Override
		protected void channelRead0(final ChannelHandlerContext context, final TextWebSocketFrame frame) {
			if (isClosing(context.channel())) {
				// Read only so the connection can close cleanly; an app being disconnected can no longer bind.
				return;
			}
			Optional<SocketMessage> parsed = SocketMessage.parse(frame.text());
			if (!parsed.isPresent()) {
				write(context.channel(), new SocketMessage(SocketMessage.TYPE_ERROR, "", "", SocketMessage.CODE_NOT_JSON));
				return;
			}
			SocketMessage message = parsed.get();
			// Heartbeats, breaks, and errors from the app need no answer.
			if (SocketMessage.TYPE_BIND.equals(message.type())) {
				PairingServer.this.handleBind(context.channel(), this.appId, message);
			} else if (SocketMessage.TYPE_MSG.equals(message.type())) {
				PairingServer.this.handleMessage(context.channel(), message);
			}
		}

		@Override
		public void channelInactive(final ChannelHandlerContext context) throws Exception {
			PairingServer.this.handleDisconnect(context.channel());
			super.channelInactive(context);
		}

		@Override
		public void exceptionCaught(final ChannelHandlerContext context, final Throwable cause) {
			LOGGER.debug("Closing a pairing connection after an error", cause);
			context.close();
		}
	}
}
