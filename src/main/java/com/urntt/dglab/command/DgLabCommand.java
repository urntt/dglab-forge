package com.urntt.dglab.command;

import com.urntt.dglab.DgLab;
import com.urntt.dglab.DgLabController;
import com.urntt.dglab.Texts;
import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.feedback.StrengthController;
import com.urntt.dglab.protocol.AppCommands;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.screen.DgLabConfigScreen;
import com.urntt.dglab.screen.PairingScreen;
import com.urntt.dglab.server.PairingServer;
import com.urntt.dglab.waveform.WaveformSlot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

/**
 * The {@code /dglab} client command. It offers the configuration screen's functions from the chat.
 */
public final class DgLabCommand extends CommandBase {
	public static final String NAME = "dglab";
	public static final String USAGE_KEY = "commands.dglab.usage";
	public static final String NOT_BOUND_KEY = "commands.dglab.not_bound";

	private static final String STATUS = "status";
	private static final String SETTINGS = "settings";
	private static final String PAIR = "pair";
	private static final String SERVER = "server";
	private static final String START = "start";
	private static final String STOP = "stop";
	private static final String STRENGTH = "strength";
	private static final String GET = "get";
	private static final String SET = "set";
	private static final String MULTIPLIER = "multiplier";
	private static final String TOGGLE = "toggle";
	private static final String CONFIG = "config";
	private static final String TEST = "test";

	@Override
	public String getCommandName() {
		return NAME;
	}

	@Override
	public String getCommandUsage(final ICommandSender sender) {
		return USAGE_KEY;
	}

	/** A client command; everyone may use it. */
	@Override
	public boolean canCommandSenderUseCommand(final ICommandSender sender) {
		return true;
	}

	@Override
	public int getRequiredPermissionLevel() {
		return 0;
	}

	@Override
	public void processCommand(final ICommandSender sender, final String[] args) throws CommandException {
		if (args.length == 0 || args[0].equals(STATUS) && args.length == 1) {
			status(sender);
			return;
		}
		switch (args[0]) {
			case SETTINGS:
				expectArguments(args, 1);
				openScreen(DgLabConfigScreen::new);
				return;
			case PAIR:
				expectArguments(args, 1);
				openScreen(PairingScreen::new);
				return;
			case SERVER:
				expectArguments(args, 2);
				if (args[1].equals(START) || args[1].equals(STOP)) {
					setServer(sender, args[1].equals(START));
					return;
				}
				break;
			case STRENGTH:
				if (args.length == 2 && args[1].equals(GET)) {
					showStrength(sender);
					return;
				}
				if (args.length == 4 && args[1].equals(SET)) {
					setStrength(sender, parseInt(args[2], 0, AppCommands.MAX_STRENGTH), parseInt(args[3], 0, AppCommands.MAX_STRENGTH));
					return;
				}
				break;
			case MULTIPLIER:
				if (args.length == 2) {
					DgLab.config().setOutputMultiplier(parseInt(args[1], 0, DgLabConfig.MAX_OUTPUT_MULTIPLIER));
				}
				if (args.length <= 2) {
					sender.addChatMessage(new ChatComponentTranslation("commands.dglab.multiplier", DgLab.config().outputMultiplier()));
					return;
				}
				break;
			case TOGGLE:
				expectArguments(args, 2);
				toggle(sender, args[1]);
				return;
			case CONFIG:
				if (args.length == 2 && args[1].equals(GET)) {
					for (ChannelOption option : ChannelOption.values()) {
						sender.addChatMessage(describe(option));
					}
					return;
				}
				if (args.length == 5 && args[1].equals(SET)) {
					setConfig(sender, args[2], parseDouble(args[3], 0.0), parseDouble(args[4], 0.0));
					return;
				}
				break;
			case TEST:
				expectArguments(args, 2);
				test(sender, args[1]);
				return;
			default:
				break;
		}
		throw new WrongUsageException(USAGE_KEY);
	}

	@Override
	public List<String> addTabCompletionOptions(final ICommandSender sender, final String[] args, final BlockPos pos) {
		if (args.length == 1) {
			return getListOfStringsMatchingLastWord(args, STATUS, SETTINGS, PAIR, SERVER, STRENGTH, MULTIPLIER, TOGGLE, CONFIG, TEST);
		}
		if (args.length == 2) {
			switch (args[0]) {
				case SERVER:
					return getListOfStringsMatchingLastWord(args, START, STOP);
				case STRENGTH:
				case CONFIG:
					return getListOfStringsMatchingLastWord(args, GET, SET);
				case TOGGLE:
					List<String> settings = new ArrayList<>();
					for (ToggleSetting setting : ToggleSetting.values()) {
						settings.add(setting.id());
					}
					return getListOfStringsMatchingLastWord(args, settings);
				case TEST:
					List<String> slots = new ArrayList<>();
					for (WaveformSlot slot : WaveformSlot.values()) {
						slots.add(slot.id());
					}
					return getListOfStringsMatchingLastWord(args, slots);
				default:
					break;
			}
		}
		if (args.length == 3 && args[0].equals(CONFIG) && args[1].equals(SET)) {
			List<String> options = new ArrayList<>();
			for (ChannelOption option : ChannelOption.values()) {
				options.add(option.id());
			}
			return getListOfStringsMatchingLastWord(args, options);
		}
		return Collections.emptyList();
	}

	/** Translation key of a state of the connection server, as the status shows it. */
	public static String serverStateKey(final PairingServer.State state) {
		return "commands.dglab.server_state." + state.name().toLowerCase(Locale.ROOT);
	}

	private static void status(final ICommandSender sender) {
		PairingServer server = DgLab.controller().server();
		sender.addChatMessage(new ChatComponentTranslation("commands.dglab.status.server",
				new ChatComponentTranslation(serverStateKey(server.state())), server.port()));
		showStrength(sender);
	}

	private static void openScreen(final Function<GuiScreen, GuiScreen> screen) {
		// The chat screen closes itself after the command ran, so the new screen is opened once that is done.
		DgLab.clientThread().execute(() -> Minecraft.getMinecraft().displayGuiScreen(screen.apply(null)));
	}

	private static void setServer(final ICommandSender sender, final boolean enabled) {
		DgLabController controller = DgLab.controller();
		DgLab.config().set(ToggleSetting.SERVER_ENABLED, enabled);
		if (enabled && controller.server().state() == PairingServer.State.FAILED) {
			// The controller leaves a server alone whose port could not be opened; asking again retries it.
			controller.restartServer();
		}
		sender.addChatMessage(new ChatComponentText(Texts.optionStatus(ToggleSetting.SERVER_ENABLED.captionKey(), enabled)));
	}

	private static void showStrength(final ICommandSender sender) {
		StrengthController strength = DgLab.controller().strength();
		if (!strength.isBound()) {
			sender.addChatMessage(new ChatComponentTranslation(NOT_BOUND_KEY));
			return;
		}
		sender.addChatMessage(new ChatComponentTranslation("commands.dglab.strength",
				strength.strength(Channel.A), strength.limit(Channel.A), strength.strength(Channel.B), strength.limit(Channel.B)));
	}

	private static void setStrength(final ICommandSender sender, final int a, final int b) throws CommandException {
		StrengthController strength = requireBound();
		strength.setStrength(Channel.A, a);
		strength.setStrength(Channel.B, b);
		showStrength(sender);
	}

	private static void toggle(final ICommandSender sender, final String id) throws CommandException {
		Optional<ToggleSetting> setting = ToggleSetting.byId(id);
		if (!setting.isPresent()) {
			throw new CommandException("commands.dglab.unknown_setting", id);
		}
		boolean value = DgLab.config().toggle(setting.get());
		sender.addChatMessage(new ChatComponentText(Texts.optionStatus(setting.get().captionKey(), value)));
	}

	private static void setConfig(final ICommandSender sender, final String id, final double a, final double b) throws CommandException {
		Optional<ChannelOption> option = ChannelOption.byId(id);
		if (!option.isPresent()) {
			throw new CommandException("commands.dglab.unknown_option", id);
		}
		DgLabConfig config = DgLab.config();
		config.setValue(Channel.A, option.get(), a);
		config.setValue(Channel.B, option.get(), b);
		sender.addChatMessage(describe(option.get()));
	}

	private static void test(final ICommandSender sender, final String id) throws CommandException {
		Optional<WaveformSlot> slot = WaveformSlot.byId(id);
		if (!slot.isPresent()) {
			throw new CommandException("commands.dglab.unknown_slot", id);
		}
		StrengthController strength = requireBound();
		strength.preview(slot.get().channel(), DgLab.config().waveform(slot.get()));
		sender.addChatMessage(new ChatComponentTranslation("commands.dglab.test", new ChatComponentTranslation(slot.get().labelKey())));
	}

	private static StrengthController requireBound() throws CommandException {
		StrengthController strength = DgLab.controller().strength();
		if (!strength.isBound()) {
			throw new CommandException(NOT_BOUND_KEY);
		}
		return strength;
	}

	private static IChatComponent describe(final ChannelOption option) {
		DgLabConfig config = DgLab.config();
		return new ChatComponentText(I18n.format("commands.dglab.config.value", I18n.format(option.captionKey()),
				option.format(config.value(Channel.A, option)), option.format(config.value(Channel.B, option))));
	}

	private static void expectArguments(final String[] args, final int count) throws WrongUsageException {
		if (args.length != count) {
			throw new WrongUsageException(USAGE_KEY);
		}
	}
}
