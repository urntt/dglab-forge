package com.urntt.dglab.compat.oneconfig;

import cc.polyfrost.oneconfig.config.Config;
import cc.polyfrost.oneconfig.config.data.Mod;
import cc.polyfrost.oneconfig.config.data.ModType;
import cc.polyfrost.oneconfig.config.elements.BasicOption;
import cc.polyfrost.oneconfig.config.elements.OptionCategory;
import cc.polyfrost.oneconfig.config.elements.OptionSubcategory;
import cc.polyfrost.oneconfig.gui.elements.config.ConfigButton;
import cc.polyfrost.oneconfig.utils.gui.GuiUtils;
import com.urntt.dglab.DgLab;
import com.urntt.dglab.compat.OneConfigView;
import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.config.DgLabConfig;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.protocol.AppCommands;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.screen.ConnectionScreen;
import com.urntt.dglab.screen.DgLabConfigScreen;
import com.urntt.dglab.screen.PairingScreen;
import com.urntt.dglab.screen.StrengthScreen;
import com.urntt.dglab.screen.TwoPlayerScreen;
import com.urntt.dglab.screen.WaveformScreen;
import com.urntt.dglab.waveform.WaveformSlot;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.Locale;

/**
 * The mod's page in OneConfig 0.2.2, with every setting. The settings stay in {@link DgLabConfig}, the single source
 * of truth: the options read and write it through {@link OneConfigView}, and {@link #load()} and {@link #save()} are
 * overridden so OneConfig never stores a copy of its own. The switch on the mod's card is OneConfig's
 * {@link #enabled} field; it is kept equal to the master switch, {@link ToggleSetting#ENABLED}.
 */
public final class DgLabOneConfig extends Config {
	/**
	 * Every option is in this one category. OneConfig's screen remembers the category it shows by its name, and the
	 * names change with the language, so the sections are subcategories instead.
	 */
	static final String CATEGORY = "";
	/** The file OneConfig would store the page in. It is never written; the name keeps it apart from dglab.json. */
	static final String FILE_NAME = DgLab.MOD_ID + "-oneconfig.json";
	/** The mod icon, as named in {@code mcmod.info}, as a resource path for OneConfig's mod card. */
	private static final String ICON_PATH = "/assets/" + DgLab.MOD_ID + "/icon.png";
	private static final String OPEN_KEY = "options.dglab.oneconfig.open";
	private static final String CHANNEL_VALUE_KEY = "options.dglab.oneconfig.channel_value";
	private static final String WITH_UNIT_KEY = "options.dglab.oneconfig.with_unit";
	private static final String SECONDS_KEY = "options.dglab.oneconfig.unit.seconds";
	private static final String TOOLTIP_SUFFIX = ".tooltip";
	/** The language of the page when OneConfig cannot draw the game's; see {@link OneConfigView#isDrawable(String)}. */
	private static final String FALLBACK_LANGUAGE = "en_US";

	private final transient DgLabConfig config;
	private final transient OneConfigView view;
	/** The texts of {@link #FALLBACK_LANGUAGE} while the page is in it, otherwise {@code null} for the game's language. */
	private transient Locale fallback;
	/** Whether a text of the page built so far has a character OneConfig cannot draw. */
	private transient boolean undrawable;

	DgLabOneConfig(final DgLabConfig config, final OneConfigView view) {
		super(new Mod(DgLab.MOD_ID, ModType.UTIL_QOL, ICON_PATH), FILE_NAME, config.get(ToggleSetting.ENABLED), true);
		this.config = config;
		this.view = view;
		config.addListener(() -> this.enabled = config.get(ToggleSetting.ENABLED));
		this.initialize();
		this.rebuild();
	}

	/** OneConfig stores nothing for this mod, so there is nothing to load. */
	@Override
	public void load() {
	}

	/**
	 * OneConfig calls this after the card's switch changed {@link #enabled}, and whenever it saves every mod. Nothing
	 * is written to OneConfig's files; the switch is passed on to the master switch.
	 */
	@Override
	public void save() {
		if (this.config != null && this.enabled != this.config.get(ToggleSetting.ENABLED)) {
			this.config.set(ToggleSetting.ENABLED, this.enabled);
		}
	}

	/**
	 * Builds the page's options again, with names and descriptions in the game's language, or in English if OneConfig
	 * cannot draw them, which is the case for Chinese. It runs when the game loads its resources, which it does again
	 * when the language changes.
	 */
	void rebuild() {
		OptionCategory category = this.mod.defaultPage.categories.get(CATEGORY);
		if (category == null) {
			category = new OptionCategory();
			this.mod.defaultPage.categories.put(CATEGORY, category);
		}
		this.fallback = null;
		this.build(category);
		if (this.undrawable) {
			Locale fallback = new Locale();
			fallback.loadLocaleDataFiles(Minecraft.getMinecraft().getResourceManager(), Collections.singletonList(FALLBACK_LANGUAGE));
			this.fallback = fallback;
			this.build(category);
		}
	}

	private void build(final OptionCategory category) {
		this.undrawable = false;
		// The category stays the same object, so a OneConfig screen that shows this page keeps working.
		category.subcategories.clear();
		this.addOptions(category.subcategories);
	}

	/** The text of a translation key in the page's language. */
	String text(final String key, final Object... arguments) {
		String text = this.fallback != null ? this.fallback.formatMessage(key, arguments) : I18n.format(key, arguments);
		if (!OneConfigView.isDrawable(text)) {
			this.undrawable = true;
		}
		return text;
	}

	private void addOptions(final List<OptionSubcategory> subcategories) {
		OneConfigView view = this.view;

		// The first subcategory has no name, so it has no header.
		Section general = new Section(subcategories, "");
		general.button(DgLabConfigScreen.TITLE_KEY, "options.dglab.oneconfig.settings.tooltip", DgLabConfigScreen::new);

		Section connection = new Section(subcategories, this.text(DgLabConfigScreen.CONNECTION_SECTION_KEY));
		connection.toggle(ToggleSetting.SERVER_ENABLED, BoundOptions.HALF);
		connection.button(DgLabConfigScreen.PAIR_KEY, DgLabConfigScreen.PAIR_KEY + TOOLTIP_SUFFIX, PairingScreen::new);
		connection.add(new BoundOptions.NumberField(view.listenPort(), this.text(ConnectionScreen.LISTEN_PORT_KEY),
				this.text(ConnectionScreen.LISTEN_PORT_KEY + TOOLTIP_SUFFIX), connection.name, DgLabConfig.MIN_PORT, DgLabConfig.MAX_PORT));
		connection.add(new BoundOptions.NumberField(view.qrPort(), this.text(ConnectionScreen.QR_PORT_KEY),
				this.text("options.dglab.oneconfig.qr_port.tooltip"), connection.name, DgLabConfig.QR_PORT_SAME_AS_LISTEN,
				DgLabConfig.MAX_PORT));
		connection.add(new BoundOptions.TextBox(view.qrAddress(), this.text(ConnectionScreen.QR_ADDRESS_KEY),
				this.text("options.dglab.oneconfig.qr_address.tooltip"), connection.name, BoundOptions.FULL,
				this.text(ConnectionScreen.AUTOMATIC_KEY)));

		Section output = new Section(subcategories, this.text(DgLabConfigScreen.OUTPUT_SECTION_KEY));
		output.toggle(ToggleSetting.ENABLED, BoundOptions.FULL);
		output.intSlider(view.outputMultiplier(), DgLabConfigScreen.OUTPUT_MULTIPLIER_KEY, DgLabConfig.MAX_OUTPUT_MULTIPLIER);
		output.toggle(ToggleSetting.CHANNEL_A, BoundOptions.HALF);
		output.toggle(ToggleSetting.CHANNEL_B, BoundOptions.HALF);
		output.toggle(ToggleSetting.DAMAGE_RESPONSE, BoundOptions.HALF);
		output.toggle(ToggleSetting.DEATH_RESPONSE, BoundOptions.HALF);
		output.toggle(ToggleSetting.HEALTH_FLOOR, BoundOptions.HALF);

		Section strength = new Section(subcategories, this.text(StrengthScreen.TITLE_KEY));
		for (ChannelOption option : ChannelOption.values()) {
			for (Channel channel : Channel.values()) {
				OneConfigView.Binding<Number> binding = view.channelValue(channel, option);
				strength.add(new BoundOptions.Slider(binding::get, value -> binding.set((Number) value), this.channelValueName(option, channel),
						this.text(option.tooltipKey()), strength.name,
						(float) option.toDisplayUnit(option.min()), (float) option.toDisplayUnit(option.max())));
			}
		}

		Section waveforms = new Section(subcategories, this.text(WaveformScreen.TITLE_KEY));
		List<String> choiceKeys = OneConfigView.waveformChoiceKeys();
		String[] choices = new String[choiceKeys.size()];
		for (int index = 0; index < choices.length; index++) {
			choices[index] = this.text(choiceKeys.get(index));
		}
		for (WaveformSlot slot : WaveformSlot.values()) {
			waveforms.add(new BoundOptions.Dropdown(view.waveformChoice(slot), this.text(slot.labelKey()),
					this.text("options.dglab.waveform.preset.tooltip"), waveforms.name, BoundOptions.HALF, choices));
		}
		waveforms.button(DgLabConfigScreen.WAVEFORMS_KEY, DgLabConfigScreen.WAVEFORMS_KEY + TOOLTIP_SUFFIX, WaveformScreen::new);

		Section hud = new Section(subcategories, this.text(DgLabConfigScreen.HUD_SECTION_KEY));
		hud.toggle(ToggleSetting.HUD, BoundOptions.HALF);
		hud.toggle(ToggleSetting.HUD_LIMIT, BoundOptions.HALF);
		hud.intSlider(view.hudX(), DgLabConfigScreen.HUD_X_KEY, DgLabConfig.MAX_HUD_PERCENT);
		hud.intSlider(view.hudY(), DgLabConfigScreen.HUD_Y_KEY, DgLabConfig.MAX_HUD_PERCENT);

		Section twoPlayer = new Section(subcategories, this.text(DgLabConfigScreen.TWO_PLAYER_SECTION_KEY));
		twoPlayer.toggle(ToggleSetting.TWO_PLAYER, BoundOptions.HALF);
		twoPlayer.add(new BoundOptions.TextBox(view.secondPlayer(), this.text(TwoPlayerScreen.PLAYER_KEY),
				this.text(TwoPlayerScreen.DESCRIPTION_KEY), twoPlayer.name, BoundOptions.HALF,
				this.text(TwoPlayerScreen.PLAYER_HINT_KEY)));
		twoPlayer.intSlider(view.quitStrength(), TwoPlayerScreen.QUIT_STRENGTH_KEY, AppCommands.MAX_STRENGTH);
	}

	/** The name of the option for a channel's value of {@code option}, in the page's language. */
	String channelValueName(final ChannelOption option, final Channel channel) {
		String name = this.text(CHANNEL_VALUE_KEY, this.text(option.captionKey()), this.text(DgLab.channelNameKey(channel)));
		return option.unit() == ChannelOption.Unit.TICKS ? this.text(WITH_UNIT_KEY, name, this.text(SECONDS_KEY)) : name;
	}

	/** The options under one header. Names and descriptions are translated when the page is built. */
	private final class Section {
		private final String name;
		private final OptionSubcategory subcategory;

		private Section(final List<OptionSubcategory> subcategories, final String name) {
			this.name = name;
			this.subcategory = new OptionSubcategory(name, CATEGORY);
			subcategories.add(this.subcategory);
		}

		private void add(final BasicOption option) {
			this.subcategory.options.add(option);
		}

		private void toggle(final ToggleSetting setting, final int size) {
			DgLabOneConfig page = DgLabOneConfig.this;
			this.add(new BoundOptions.Switch(page.view.toggle(setting), page.text(setting.captionKey()), page.text(setting.tooltipKey()),
					this.name, size));
		}

		/** A slider over whole numbers from 0 to {@code max}, described by the translation of {@code captionKey + ".tooltip"}. */
		private void intSlider(final OneConfigView.Binding<Integer> binding, final String captionKey, final int max) {
			DgLabOneConfig page = DgLabOneConfig.this;
			this.add(new BoundOptions.Slider(binding::get, BoundOptions.integer(binding), page.text(captionKey),
					page.text(captionKey + TOOLTIP_SUFFIX), this.name, 0, max));
		}

		/**
		 * A button that opens one of the mod's own screens, which returns to the page when it is closed. Its
		 * description is the translation of {@code descriptionKey}.
		 */
		private void button(final String captionKey, final String descriptionKey, final Function<GuiScreen, GuiScreen> screen) {
			// OneConfig runs this while it draws, so the screen is shown on the next tick.
			DgLabOneConfig page = DgLabOneConfig.this;
			this.add(new ConfigButton(() -> GuiUtils.displayScreen(screen.apply(new ReturnToPage())), null, page.text(captionKey),
					page.text(descriptionKey), CATEGORY, this.name, BoundOptions.HALF, page.text(OPEN_KEY)));
		}
	}

	/**
	 * Where the mod's screens opened from the page return to: the page, opened again the way its mod card opens it.
	 * Going back to the OneConfig screen the button was on would not do: with OneConfig's default "smart reset", that
	 * screen shows the list of mods instead once it has been closed for 15 seconds, and pairing takes longer.
	 */
	private final class ReturnToPage extends GuiScreen {
		private boolean opened;

		@Override
		public void initGui() {
			// This runs again if the window is resized in the 2 ticks before OneConfig's screen is shown.
			if (!this.opened) {
				this.opened = true;
				DgLabOneConfig.this.openGui();
			}
		}

		@Override
		public void drawScreen(final int mouseX, final int mouseY, final float partialTicks) {
			this.drawDefaultBackground();
		}
	}
}
