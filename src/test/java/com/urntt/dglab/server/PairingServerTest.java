package com.urntt.dglab.server;

import static com.urntt.dglab.testing.FakeDgLabApp.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.urntt.dglab.protocol.SocketMessage;
import com.urntt.dglab.protocol.StrengthReport;
import com.urntt.dglab.testing.FakeDgLabApp;
import java.io.IOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The connection server, talking to a simulated DG-LAB app over a real WebSocket on the loopback address. */
class PairingServerTest {
	private static final String LOOPBACK = "127.0.0.1";
	private static final String REPORT = "strength-0+0+100+100";

	private final List<String> events = Collections.synchronizedList(new ArrayList<>());
	private PairingServer server;
	private int port;

	@BeforeEach
	void start() throws IOException {
		this.server = new PairingServer(Runnable::run, new PairingServer.Listener() {
			@Override
			public void onBound() {
				PairingServerTest.this.events.add("bound");
			}

			@Override
			public void onUnbound() {
				PairingServerTest.this.events.add("unbound");
			}

			@Override
			public void onStrengthReport(final StrengthReport report) {
				PairingServerTest.this.events.add(report.toMessage());
			}
		});
		this.port = freePort();
		assertEquals(PairingServer.State.STOPPED, this.server.state(), "state before the first start");
		this.server.start(this.port);
		await("the server to listen", () -> this.server.state() == PairingServer.State.LISTENING);
		assertEquals(this.port, this.server.port());
	}

	@AfterEach
	void close() {
		this.server.close();
	}

	@Test
	void appThatDoesNotKnowTheTerminalCannotBind() {
		assertFalse(this.server.send("clear-1"), "a command without a bound app must not be sent");
		try (FakeDgLabApp stranger = FakeDgLabApp.connect(PairingUrl.of(LOOPBACK, this.port, "someone-else"))) {
			assertEquals(SocketMessage.CODE_NO_SUCH_TARGET, stranger.requestBind("someone-else"), "bind with a wrong terminal ID");
			assertEquals(PairingServer.State.LISTENING, this.server.state(), "state after a refused bind");
			stranger.send(new SocketMessage(SocketMessage.TYPE_MSG, this.server.terminalId(), stranger.awaitAppId(), "strength-9+9+9+9"));
			stranger.await("the error for a message from an unbound app", message -> message.type().equals(SocketMessage.TYPE_ERROR)
					&& message.message().equals(SocketMessage.CODE_NOT_BOUND));
			assertEquals(Collections.emptyList(), this.events, "an unbound app must not cause events");
		}
	}

	@Test
	void boundAppReceivesCommandsAndReportsStrength() {
		try (FakeDgLabApp app = FakeDgLabApp.connect(this.pairingUrl())) {
			app.bind(100, 80);
			await("the bind and the first report", () -> this.events.equals(Arrays.asList("bound", "strength-0+0+100+80")));
			assertEquals(PairingServer.State.BOUND, this.server.state(), "state after a bind");

			assertTrue(this.server.send("strength-2+1+95"), "a command to the bound app must be sent");
			SocketMessage command = app.await("the strength command", message -> message.message().equals("strength-2+1+95"));
			assertEquals(new SocketMessage(SocketMessage.TYPE_MSG, this.server.terminalId(), app.awaitAppId(), "strength-2+1+95"), command,
					"the command as the app received it");
			// The fake app raised channel B to its limit of 80 and reported that, as the real app does.
			await("the report after the command", () -> this.events.contains("strength-0+80+100+80"));

			char[] tooLong = new char[SocketMessage.MAX_LENGTH];
			Arrays.fill(tooLong, 'x');
			assertFalse(this.server.send(new String(tooLong)), "a command that makes the message too long must be refused");
			app.sendRaw("this is not JSON");
			app.await("the error for malformed text", message -> message.type().equals(SocketMessage.TYPE_ERROR)
					&& message.message().equals(SocketMessage.CODE_NOT_JSON));
		}
		await("the unbind after the app left", () -> this.lastEvent().equals("unbound"));
		await("the server to listen again", () -> this.server.state() == PairingServer.State.LISTENING);
	}

	/** An app that scans the code while another is bound takes over, and the other's device is left silent. */
	@Test
	void secondAppTakesOver() {
		try (FakeDgLabApp first = FakeDgLabApp.connect(this.pairingUrl()); FakeDgLabApp second = FakeDgLabApp.connect(this.pairingUrl())) {
			first.bind(100, 100);
			await("the first app to be bound", () -> this.events.equals(Arrays.asList("bound", REPORT)));
			second.bind(100, 100);
			first.await("the notice that the first app was replaced", message -> message.type().equals(SocketMessage.TYPE_BREAK)
					&& message.message().equals(SocketMessage.CODE_PEER_DISCONNECTED));
			assertEquals(Arrays.asList("strength-1+2+0", "clear-1", "strength-2+2+0", "clear-2"), first.commands(), "commands to the replaced app");
			first.awaitClosed();
			await("the takeover", () -> this.events.equals(Arrays.asList("bound", REPORT, "unbound", "bound", REPORT)));
			assertTrue(this.server.send("clear-2"), "a command after a takeover must be sent");
			second.await("the command after the takeover", message -> message.message().equals("clear-2"));
			assertEquals(4, first.commands().size(), "commands the replaced app received in total");

			// A second bind request from the bound app changes nothing.
			assertEquals(SocketMessage.CODE_OK, second.requestBind(this.server.terminalId()), "a repeated bind request");
			assertEquals(5, this.events.size(), "events after a repeated bind request");

			// Stopping the server disconnects the app.
			this.server.stop();
			assertEquals(PairingServer.State.STOPPED, this.server.state(), "state after stopping");
			second.awaitClosed();
			assertEquals("unbound", this.lastEvent(), "last event when the server stops");
		}
	}

	/** A port that is taken is reported instead of retried, and the server can start again afterwards. */
	@Test
	void takenPortFails() throws IOException {
		try (ServerSocket taken = new ServerSocket(0)) {
			this.server.start(taken.getLocalPort());
			await("the start on a taken port to fail", () -> this.server.state() == PairingServer.State.FAILED);
		}
		this.server.start(this.port);
		await("the server to listen after a failure", () -> this.server.state() == PairingServer.State.LISTENING);
		try (FakeDgLabApp app = FakeDgLabApp.connect(this.pairingUrl())) {
			app.bind(10, 10);
			await("the bind after a restart", () -> this.events.contains("bound"));
		}
	}

	private String pairingUrl() {
		return PairingUrl.of(LOOPBACK, this.port, this.server.terminalId());
	}

	private String lastEvent() {
		synchronized (this.events) {
			return this.events.isEmpty() ? "" : this.events.get(this.events.size() - 1);
		}
	}

	private static int freePort() throws IOException {
		try (ServerSocket socket = new ServerSocket(0)) {
			return socket.getLocalPort();
		}
	}
}
