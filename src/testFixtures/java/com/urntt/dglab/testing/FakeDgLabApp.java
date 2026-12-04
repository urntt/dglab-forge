package com.urntt.dglab.testing;

import com.urntt.dglab.protocol.AppCommands;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.protocol.SocketMessage;
import com.urntt.dglab.protocol.StrengthReport;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshaker;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshakerFactory;
import io.netty.handler.codec.http.websocketx.WebSocketClientProtocolHandler;
import io.netty.handler.codec.http.websocketx.WebSocketFrameAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketVersion;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stands in for the DG-LAB app in the tests. It connects to the address a pairing QR code holds, binds the way the
 * app does, records every message it receives, and answers strength commands with strength reports like the app: the
 * strength changes as commanded, but never beyond the limit. It uses the Netty that comes with Minecraft 1.8.9.
 */
public final class FakeDgLabApp implements AutoCloseable {
	private static final long TIMEOUT_MILLIS = 10_000;
	private static final long POLL_MILLIS = 10;
	private static final int MAX_FRAME_LENGTH = 65_536;
	private static final Pattern STRENGTH_COMMAND = Pattern.compile("strength-([12])\\+([012])\\+(\\d+)");

	private final EventLoopGroup group = new NioEventLoopGroup(1);
	private final io.netty.channel.Channel channel;
	private final WebSocketClientHandshaker handshaker;
	private final String terminalId;
	private final List<SocketMessage> messages = new CopyOnWriteArrayList<>();
	private volatile boolean closed;
	private final int[] strength = new int[2];
	private final int[] limit = new int[2];

	private FakeDgLabApp(final String webSocketUrl) {
		this.terminalId = webSocketUrl.substring(webSocketUrl.lastIndexOf('/') + 1);
		URI uri = URI.create(webSocketUrl);
		this.handshaker = WebSocketClientHandshakerFactory.newHandshaker(uri, WebSocketVersion.V13, null, false,
				new DefaultHttpHeaders(), MAX_FRAME_LENGTH);
		this.channel = new Bootstrap()
				.group(this.group)
				.channel(NioSocketChannel.class)
				.handler(new ChannelInitializer<SocketChannel>() {
					@Override
					protected void initChannel(final SocketChannel channel) {
						channel.pipeline().addLast(
								new HttpClientCodec(),
								new HttpObjectAggregator(MAX_FRAME_LENGTH),
								new WebSocketClientProtocolHandler(FakeDgLabApp.this.handshaker),
								new WebSocketFrameAggregator(MAX_FRAME_LENGTH),
								new Receiver());
					}
				})
				.connect(uri.getHost(), uri.getPort())
				.syncUninterruptibly()
				.channel();
		this.awaitCondition("the WebSocket handshake", this.handshaker::isHandshakeComplete);
	}

	/**
	 * Connects to the WebSocket address at the end of {@code pairingUrl}, as the app does after scanning the code.
	 */
	public static FakeDgLabApp connect(final String pairingUrl) {
		return new FakeDgLabApp(pairingUrl.substring(pairingUrl.lastIndexOf('#') + 1));
	}

	/**
	 * Waits for the ID the server assigns to this connection.
	 */
	public String awaitAppId() {
		return this.await("the assigned app ID",
				message -> message.type().equals(SocketMessage.TYPE_BIND) && message.message().equals(SocketMessage.MESSAGE_ASSIGN_ID))
				.clientId();
	}

	/**
	 * Asks to be bound to the terminal named {@code terminalId} and returns the server's status code.
	 */
	public String requestBind(final String terminalId) {
		String appId = this.awaitAppId();
		int answered = this.count(FakeDgLabApp::isBindAnswer);
		this.send(new SocketMessage(SocketMessage.TYPE_BIND, terminalId, appId, SocketMessage.MESSAGE_BIND_REQUEST));
		this.awaitCondition("an answer to the bind request", () -> this.count(FakeDgLabApp::isBindAnswer) > answered);
		SocketMessage last = null;
		for (SocketMessage message : this.messages) {
			if (isBindAnswer(message)) {
				last = message;
			}
		}
		return last.message();
	}

	/**
	 * Binds to the terminal whose ID was in the pairing address, then reports the given limits with zero strength.
	 */
	public void bind(final int limitA, final int limitB) {
		String code = this.requestBind(this.terminalId);
		if (!code.equals(SocketMessage.CODE_OK)) {
			throw new AssertionError("expected the bind to succeed, got code " + code);
		}
		synchronized (this) {
			this.limit[0] = limitA;
			this.limit[1] = limitB;
		}
		this.report();
	}

	/** Sends the current strengths and limits, as the app does whenever one of them changes. */
	public synchronized void report() {
		String appId = this.awaitAppId();
		this.send(new SocketMessage(SocketMessage.TYPE_MSG, this.terminalId, appId,
				new StrengthReport(this.strength[0], this.strength[1], this.limit[0], this.limit[1]).toMessage()));
	}

	/** Changes a channel's strength as if the user had done it in the app. */
	public synchronized void setStrength(final Channel channel, final int value) {
		this.strength[channel.ordinal()] = Math.max(0, Math.min(value, this.limit[channel.ordinal()]));
		this.report();
	}

	public synchronized int strength(final Channel channel) {
		return this.strength[channel.ordinal()];
	}

	public void send(final SocketMessage message) {
		this.sendRaw(message.toJson());
	}

	/** Sends a text message; Netty keeps the order of messages sent from any thread. */
	public void sendRaw(final String text) {
		this.channel.writeAndFlush(new TextWebSocketFrame(text));
	}

	/** Every message received so far, in order. */
	public List<SocketMessage> messages() {
		return new ArrayList<>(this.messages);
	}

	/** The commands received so far, in order: the {@code message} of every {@code msg} message. */
	public List<String> commands() {
		List<String> commands = new ArrayList<>();
		for (SocketMessage message : this.messages) {
			if (message.type().equals(SocketMessage.TYPE_MSG)) {
				commands.add(message.message());
			}
		}
		return commands;
	}

	/** The commands received after the first {@code skip} ones. */
	public List<String> commandsAfter(final int skip) {
		List<String> commands = this.commands();
		return new ArrayList<>(commands.subList(Math.min(skip, commands.size()), commands.size()));
	}

	/**
	 * Waits until a message matching {@code condition} has been received and returns the first one.
	 */
	public SocketMessage await(final String description, final Predicate<SocketMessage> condition) {
		this.awaitCondition(description, () -> this.first(condition).isPresent());
		return this.first(condition).get();
	}

	/** Waits until the server has closed the connection. */
	public void awaitClosed() {
		this.awaitCondition("the connection to close", () -> this.closed);
	}

	public boolean isClosed() {
		return this.closed;
	}

	/**
	 * Disconnects. The connection is dropped without a closing handshake, as when a phone leaves the network.
	 */
	@Override
	public void close() {
		this.channel.close().syncUninterruptibly();
		this.closed = true;
		this.group.shutdownGracefully(0, 1, TimeUnit.SECONDS).syncUninterruptibly();
	}

	/** Waits for {@code condition}, failing with {@code description} after ten seconds. */
	public static void await(final String description, final BooleanSupplier condition) {
		long deadline = System.currentTimeMillis() + TIMEOUT_MILLIS;
		while (!condition.getAsBoolean()) {
			if (System.currentTimeMillis() > deadline) {
				throw new AssertionError("timed out waiting for " + description);
			}
			try {
				Thread.sleep(POLL_MILLIS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new AssertionError("interrupted while waiting for " + description, e);
			}
		}
	}

	private void awaitCondition(final String description, final BooleanSupplier condition) {
		try {
			await(description, condition);
		} catch (AssertionError e) {
			throw new AssertionError(e.getMessage() + "; received " + this.messages, e);
		}
	}

	private Optional<SocketMessage> first(final Predicate<SocketMessage> condition) {
		for (SocketMessage message : this.messages) {
			if (condition.test(message)) {
				return Optional.of(message);
			}
		}
		return Optional.empty();
	}

	private void receive(final String text) {
		Optional<SocketMessage> message = SocketMessage.parse(text);
		if (!message.isPresent()) {
			throw new AssertionError("the server sent something that is not a protocol message: " + text);
		}
		if (text.length() > SocketMessage.MAX_LENGTH) {
			throw new AssertionError("the server sent a message of " + text.length() + " characters");
		}
		this.messages.add(message.get());
		this.applyStrengthCommand(message.get());
	}

	private synchronized void applyStrengthCommand(final SocketMessage message) {
		if (!message.type().equals(SocketMessage.TYPE_MSG)) {
			return;
		}
		Matcher matcher = STRENGTH_COMMAND.matcher(message.message());
		if (!matcher.matches()) {
			return;
		}
		int channel = Integer.parseInt(matcher.group(1)) - 1;
		int value = Integer.parseInt(matcher.group(3));
		int changed;
		switch (matcher.group(2)) {
			case "0":
				changed = this.strength[channel] - value;
				break;
			case "1":
				changed = this.strength[channel] + value;
				break;
			default:
				changed = value;
				break;
		}
		this.strength[channel] = Math.max(0, Math.min(changed, Math.min(this.limit[channel], AppCommands.MAX_STRENGTH)));
		this.report();
	}

	private int count(final Predicate<SocketMessage> condition) {
		int count = 0;
		for (SocketMessage message : this.messages) {
			if (condition.test(message)) {
				count++;
			}
		}
		return count;
	}

	private static boolean isBindAnswer(final SocketMessage message) {
		return message.type().equals(SocketMessage.TYPE_BIND) && !message.message().equals(SocketMessage.MESSAGE_ASSIGN_ID);
	}

	/** Records the text messages and notices when the server closes the connection. */
	private final class Receiver extends SimpleChannelInboundHandler<TextWebSocketFrame> {
		@Override
		protected void channelRead0(final ChannelHandlerContext context, final TextWebSocketFrame frame) {
			FakeDgLabApp.this.receive(frame.text());
		}

		@Override
		public void channelInactive(final ChannelHandlerContext context) throws Exception {
			FakeDgLabApp.this.closed = true;
			super.channelInactive(context);
		}

		@Override
		public void exceptionCaught(final ChannelHandlerContext context, final Throwable cause) {
			FakeDgLabApp.this.closed = true;
			context.close();
		}
	}
}
