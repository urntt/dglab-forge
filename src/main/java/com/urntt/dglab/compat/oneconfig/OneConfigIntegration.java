package com.urntt.dglab.compat.oneconfig;

import com.urntt.dglab.compat.OneConfigView;
import com.urntt.dglab.config.DgLabConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Registers the mod's page with OneConfig. The mod only calls this when OneConfig is installed, so this package is
 * the only place that may reference OneConfig classes.
 */
public final class OneConfigIntegration {
	private static DgLabOneConfig page;

	private OneConfigIntegration() {
	}

	public static void register(final DgLabConfig config) {
		OneConfigView view = new OneConfigView(config);
		DgLabOneConfig registered = new DgLabOneConfig(config, view);
		page = registered;
		MinecraftForge.EVENT_BUS.register(new Ticker(view));
		// The page's names are translated when it is built, so it is built again whenever the language may have changed.
		((IReloadableResourceManager) Minecraft.getMinecraft().getResourceManager())
				.registerReloadListener(resourceManager -> registered.rebuild());
	}

	/** The registered page, or {@code null} if OneConfig is not installed. */
	public static DgLabOneConfig page() {
		return page;
	}

	/** Applies a listen port typed into OneConfig once it has settled. */
	public static final class Ticker {
		private final OneConfigView view;

		private Ticker(final OneConfigView view) {
			this.view = view;
		}

		@SubscribeEvent
		public void onClientTick(final TickEvent.ClientTickEvent event) {
			if (event.phase == TickEvent.Phase.END) {
				this.view.tick();
			}
		}
	}
}
