package com.urntt.dglab.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.server.PairingServer;
import java.nio.file.Path;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The pause menu names the state of a connection server that has no app, unless the server is switched off. */
class PauseMenuStatusTest {
	@TempDir
	Path directory;

	@Test
	void lines() {
		DgLabConfig config = DgLabConfig.load(this.directory.resolve("config.json"));
		assertEquals(Collections.emptyList(), PauseMenuStatus.lines(config, false, PairingServer.State.STOPPED), "a stopped server");
		assertEquals(Collections.singletonList(PauseMenuStatus.NOT_CONNECTED_KEY), PauseMenuStatus.lines(config, false, PairingServer.State.LISTENING),
				"a server without an app");
		assertEquals(Collections.singletonList(PauseMenuStatus.SERVER_FAILED_KEY), PauseMenuStatus.lines(config, false, PairingServer.State.FAILED),
				"a failed server");
		assertEquals(Collections.emptyList(), PauseMenuStatus.lines(config, true, PairingServer.State.BOUND), "a bound app");
		config.set(ToggleSetting.HUD, false);
		assertEquals(Collections.emptyList(), PauseMenuStatus.lines(config, false, PairingServer.State.FAILED), "the HUD switched off");
	}
}
