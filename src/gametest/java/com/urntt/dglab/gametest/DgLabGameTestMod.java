package com.urntt.dglab.gametest;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Development-only mod, loaded by the {@code runClientGameTest} Gradle task, that runs the client game tests once
 * the title screen opens and then quits the game with exit code 0 on success and 1 on failure.
 */
@Mod(modid = "dglab_gametest", name = "dglab client game tests", version = "test", clientSideOnly = true,
		acceptableRemoteVersions = "*")
public final class DgLabGameTestMod {
	/** Upper bound for the whole run, so a hanging test cannot block CI. */
	private static final long RUN_TIMEOUT_MINUTES = 20;
	/** Time allowed for a normal shutdown before the process is halted. */
	private static final long SHUTDOWN_TIMEOUT_SECONDS = 60;

	private final AtomicBoolean started = new AtomicBoolean();

	@Mod.EventHandler
	public void init(final FMLInitializationEvent event) {
		MinecraftForge.EVENT_BUS.register(this);
	}

	@SubscribeEvent
	public void onGuiOpen(final GuiOpenEvent event) {
		if (event.gui instanceof GuiMainMenu && this.started.compareAndSet(false, true)) {
			ClientGameTestContext context = new ClientGameTestContext();
			MinecraftForge.EVENT_BUS.register(context);
			startDaemon("dglab game test watchdog", () -> {
				sleep(TimeUnit.MINUTES.toMillis(RUN_TIMEOUT_MINUTES));
				ClientGameTestContext.LOGGER.error("Client game tests timed out after {} minutes", RUN_TIMEOUT_MINUTES);
				FMLCommonHandler.instance().exitJava(1, true);
			});
			startDaemon("dglab game test", () -> run(context));
		}
	}

	private static void run(final ClientGameTestContext context) {
		int exitCode;
		try {
			new DgLabClientGameTest(context).run();
			ClientGameTestContext.LOGGER.info("All client game tests passed");
			exitCode = 0;
		} catch (Throwable e) {
			ClientGameTestContext.LOGGER.error("Client game test failed", e);
			context.tryTakeScreenshot("failure");
			exitCode = 1;
		}
		final int code = exitCode;
		startDaemon("dglab game test shutdown watchdog", () -> {
			sleep(TimeUnit.SECONDS.toMillis(SHUTDOWN_TIMEOUT_SECONDS));
			FMLCommonHandler.instance().exitJava(code, true);
		});
		FMLCommonHandler.instance().exitJava(code, false);
	}

	private static void startDaemon(final String name, final Runnable task) {
		Thread thread = new Thread(task, name);
		thread.setDaemon(true);
		thread.start();
	}

	private static void sleep(final long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
