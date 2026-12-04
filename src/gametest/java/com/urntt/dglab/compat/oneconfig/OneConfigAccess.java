package com.urntt.dglab.compat.oneconfig;

import cc.polyfrost.oneconfig.config.core.ConfigUtils;
import cc.polyfrost.oneconfig.config.elements.BasicOption;
import cc.polyfrost.oneconfig.config.elements.OptionCategory;
import cc.polyfrost.oneconfig.config.elements.OptionSubcategory;
import cc.polyfrost.oneconfig.gui.elements.BasicButton;
import cc.polyfrost.oneconfig.gui.elements.config.ConfigButton;
import cc.polyfrost.oneconfig.gui.pages.ModConfigPage;
import cc.polyfrost.oneconfig.gui.pages.ModsPage;
import cc.polyfrost.oneconfig.gui.pages.Page;
import cc.polyfrost.oneconfig.utils.gui.GuiUtils;
import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.protocol.Channel;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.GuiScreen;

/**
 * Lets the client game test, which lives in another package, look into the mod's OneConfig page and use its options
 * the way OneConfig's widgets do. Call it on the client thread. OneConfig's screen is only used reflectively, because
 * compiling against it needs OneConfig's libraries, which the build leaves out.
 */
public final class OneConfigAccess {
	private static final String SCREEN_CLASS = "cc.polyfrost.oneconfig.gui.OneConfigGui";

	private OneConfigAccess() {
	}

	public static DgLabOneConfig page() {
		DgLabOneConfig page = OneConfigIntegration.page();
		if (page == null) {
			throw new AssertionError("the mod's OneConfig page is not registered");
		}
		return page;
	}

	/** The page's sections; there must be exactly one category, the one whose name never changes. */
	public static List<OptionSubcategory> sections() {
		DgLabOneConfig page = page();
		if (!new ArrayList<>(page.mod.defaultPage.categories.keySet()).equals(Collections.singletonList(DgLabOneConfig.CATEGORY))) {
			throw new AssertionError("the page must have one category, has " + page.mod.defaultPage.categories.keySet());
		}
		OptionCategory category = page.mod.defaultPage.categories.get(DgLabOneConfig.CATEGORY);
		return category.subcategories;
	}

	/** Every option on the page, in order. */
	public static List<BasicOption> options() {
		List<BasicOption> options = new ArrayList<>();
		for (OptionSubcategory section : sections()) {
			options.addAll(section.options);
		}
		return options;
	}

	/** The option named {@code name}, as shown in the current language. */
	public static BasicOption option(final String name) {
		BasicOption found = null;
		for (BasicOption option : options()) {
			if (option.name.equals(name)) {
				if (found != null) {
					throw new AssertionError("two options are named " + name);
				}
				found = option;
			}
		}
		if (found == null) {
			throw new AssertionError("no option named " + name);
		}
		return found;
	}

	/** The name of the option for a channel's value of {@code option}, in the page's language. */
	public static String channelValueName(final ChannelOption option, final Channel channel) {
		return page().channelValueName(option, channel);
	}

	/** The text of a translation key in the page's language, which is English if OneConfig cannot draw the game's. */
	public static String text(final String key) {
		return page().text(key);
	}

	/** The option's value, as OneConfig's widget reads it on every frame. */
	public static Object get(final BasicOption option) {
		try {
			return option.get();
		} catch (IllegalAccessException e) {
			throw new AssertionError(e);
		}
	}

	/** Writes a value the way OneConfig's widget does, through its protected {@code set}. */
	public static void set(final BasicOption option, final Object value) {
		try {
			Method set = BasicOption.class.getDeclaredMethod("set", Object.class);
			set.setAccessible(true);
			set.invoke(option, value);
		} catch (NoSuchMethodException | IllegalAccessException e) {
			throw new AssertionError(e);
		} catch (InvocationTargetException e) {
			throw new AssertionError(e.getCause());
		}
	}

	/** Clicks a button option as the player does. */
	public static void click(final ConfigButton option) {
		try {
			Field field = ConfigButton.class.getDeclaredField("button");
			field.setAccessible(true);
			((BasicButton) field.get(option)).onClick();
		} catch (NoSuchFieldException | IllegalAccessException e) {
			throw new AssertionError(e);
		}
	}

	/** The files OneConfig would store the page in. Neither may exist. */
	public static List<File> storageFiles() {
		return Arrays.asList(ConfigUtils.getProfileFile(DgLabOneConfig.FILE_NAME),
				ConfigUtils.getNonProfileSpecificFile(DgLabOneConfig.FILE_NAME));
	}

	/** The name of the file OneConfig would store the page in. */
	public static String fileName() {
		return DgLabOneConfig.FILE_NAME;
	}

	/** Shows OneConfig's list of mods, as its key or command does; the screen opens 2 ticks later. */
	public static void openModList() {
		try {
			GuiUtils.displayScreen((GuiScreen) screenClass().getConstructor().newInstance());
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** Whether {@code screen} is OneConfig's showing the list of mods. */
	public static boolean showsModList(final GuiScreen screen) {
		return screenClass().isInstance(screen) && currentPage(screen) instanceof ModsPage;
	}

	/** Whether {@code screen} is OneConfig's showing the mod's page. */
	public static boolean showsModPage(final GuiScreen screen) {
		if (!screenClass().isInstance(screen)) {
			return false;
		}
		Page shown = currentPage(screen);
		return shown instanceof ModConfigPage && ((ModConfigPage) shown).getPage() == page().mod.defaultPage;
	}

	/** What OneConfig's screen shows, for failure messages. */
	public static String describe(final GuiScreen screen) {
		if (!screenClass().isInstance(screen)) {
			return String.valueOf(screen);
		}
		Page shown = currentPage(screen);
		return "OneConfig showing " + (shown == null ? null : shown.getClass().getSimpleName() + " " + shown.getTitle());
	}

	private static Class<?> screenClass() {
		try {
			return Class.forName(SCREEN_CLASS);
		} catch (ClassNotFoundException e) {
			throw new AssertionError(e);
		}
	}

	private static Page currentPage(final GuiScreen screen) {
		try {
			Field field = screenClass().getDeclaredField("currentPage");
			field.setAccessible(true);
			return (Page) field.get(screen);
		} catch (NoSuchFieldException | IllegalAccessException e) {
			throw new AssertionError(e);
		}
	}

	/** OneConfig's preference for which page its screen shows when it opens again; 3, its default, is "smart reset". */
	public static int openingBehavior() {
		return preference("openingBehavior");
	}

	/** Seconds after which OneConfig's "smart reset" shows the list of mods again. */
	public static int timeUntilReset() {
		return preference("timeUntilReset");
	}

	private static int preference(final String name) {
		try {
			return Class.forName("cc.polyfrost.oneconfig.internal.config.Preferences").getField(name).getInt(null);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("OneConfig's preference " + name + " could not be read", e);
		}
	}

	/** Whether OneConfig lists the mod: its mod list is built from this collection. */
	public static boolean isListed() {
		try {
			Class<?> core = Class.forName("cc.polyfrost.oneconfig.internal.config.core.ConfigCore");
			Collection<?> mods = (Collection<?>) core.getField("mods").get(null);
			return mods.contains(page().mod);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("OneConfig's list of mods could not be read", e);
		}
	}
}
