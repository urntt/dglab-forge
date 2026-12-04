package com.urntt.dglab.screen;

import com.urntt.dglab.DgLab;
import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.protocol.Channel;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;

/**
 * The strength rules: one section per {@link ChannelOption}, with a slider for each channel.
 */
public final class StrengthScreen extends DgLabOptionsScreen {
	public static final String TITLE_KEY = "options.dglab.strength.title";

	public StrengthScreen(final GuiScreen parent) {
		super(parent, TITLE_KEY);
	}

	/** ID of the slider that sets {@code option} for {@code channel}. */
	static String sliderId(final ChannelOption option, final Channel channel) {
		return option.captionKey() + "/" + channel.id();
	}

	@Override
	protected void addOptions() {
		DgLabConfig config = DgLab.config();
		for (ChannelOption option : ChannelOption.values()) {
			this.header(option.captionKey());
			String tooltip = I18n.format(option.tooltipKey());
			for (Channel channel : Channel.values()) {
				// The slider is labeled with the channel, because the section header already names the option.
				this.slider(sliderId(option, channel), DgLab.channelNameKey(channel), tooltip,
						step -> option.format(option.fromStep(step)), option.minStep(), option.maxStep(),
						option.toStep(config.value(channel, option)), option.toStep(option.defaultValue()),
						step -> config.setValue(channel, option, option.fromStep(step)));
			}
		}
	}

	@Override
	protected void resetPage() {
		DgLabConfig config = DgLab.config();
		for (Channel channel : Channel.values()) {
			for (ChannelOption option : ChannelOption.values()) {
				config.setValue(channel, option, option.defaultValue());
			}
		}
	}
}
