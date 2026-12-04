package com.urntt.dglab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.urntt.dglab.command.DgLabCommand;
import com.urntt.dglab.compat.OneConfigView;
import com.urntt.dglab.config.ChannelOption;
import com.urntt.dglab.config.ToggleSetting;
import com.urntt.dglab.protocol.Channel;
import com.urntt.dglab.screen.PairingScreen;
import com.urntt.dglab.server.PairingServer;
import com.urntt.dglab.waveform.WaveformPreset;
import com.urntt.dglab.waveform.WaveformSlot;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The language files: both have the same keys, their values use only the placeholders 1.8.9 understands, and every
 * key the code uses has a translation.
 */
class TranslationsTest {
	private static final String ENGLISH = "/assets/" + DgLab.MOD_ID + "/lang/en_US.lang";
	private static final String CHINESE = "/assets/" + DgLab.MOD_ID + "/lang/zh_CN.lang";
	/** Vanilla's English file, which is inside the Minecraft jar. */
	private static final String VANILLA_ENGLISH = "/assets/minecraft/lang/en_US.lang";
	/**
	 * The placeholders {@code ChatComponentTranslation} understands, which the 1.8.9 {@code I18n} also does:
	 * {@code %s}, {@code %1$s}, and a literal {@code %%}.
	 */
	private static final Pattern PLACEHOLDER = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%])");
	/** A translation key written out in the code, as opposed to the start of a key that the code completes. */
	private static final Pattern KEY_LITERAL = Pattern.compile("\"((?:options|key|hud|message|commands|gui|controls)\\.[a-z0-9_.]*[a-z0-9_])\"");

	@Test
	void bothLanguagesHaveTheSameKeys() throws IOException {
		Map<String, String> english = load(ENGLISH);
		Map<String, String> chinese = load(CHINESE);
		assertEquals(new TreeSet<>(english.keySet()), new TreeSet<>(chinese.keySet()));
	}

	@Test
	void placeholdersMatchAndAreSupported() throws IOException {
		Map<String, String> english = load(ENGLISH);
		Map<String, String> chinese = load(CHINESE);
		for (Map.Entry<String, String> entry : english.entrySet()) {
			List<String> placeholders = placeholders(entry.getKey(), entry.getValue());
			String translated = chinese.get(entry.getKey());
			if (translated != null) {
				assertEquals(placeholders, placeholders(entry.getKey(), translated), "placeholders of " + entry.getKey());
			}
		}
	}

	/** Every name the code derives from an enum or a state needs its translation. */
	@Test
	void derivedKeysAreTranslated() throws IOException {
		List<String> keys = new ArrayList<>();
		for (ToggleSetting setting : ToggleSetting.values()) {
			keys.add(setting.captionKey());
			keys.add(setting.tooltipKey());
			keys.add(setting.keyName());
		}
		for (ChannelOption option : ChannelOption.values()) {
			keys.add(option.captionKey());
			keys.add(option.tooltipKey());
		}
		keys.add(ChannelOption.SECONDS_KEY);
		for (WaveformPreset preset : WaveformPreset.values()) {
			keys.add(preset.labelKey());
		}
		for (WaveformSlot slot : WaveformSlot.values()) {
			keys.add(slot.labelKey());
		}
		for (Channel channel : Channel.values()) {
			keys.add(DgLab.channelNameKey(channel));
		}
		for (PairingServer.State state : PairingServer.State.values()) {
			keys.add(DgLabCommand.serverStateKey(state));
			keys.add(PairingScreen.stateKey(state));
		}
		keys.addAll(OneConfigView.waveformChoiceKeys());
		Map<String, String> english = load(ENGLISH);
		Map<String, String> chinese = load(CHINESE);
		for (String key : keys) {
			assertTrue(english.containsKey(key), "missing English translation: " + key);
			assertTrue(chinese.containsKey(key), "missing Chinese translation: " + key);
		}
	}

	/**
	 * OneConfig cannot draw Chinese, so the mod's page in OneConfig falls back to English, which it must be able to draw
	 * completely.
	 */
	@Test
	void oneConfigCanDrawTheEnglishTexts() throws IOException {
		for (Map.Entry<String, String> entry : load(ENGLISH).entrySet()) {
			assertTrue(OneConfigView.isDrawable(entry.getValue()), "OneConfig cannot draw the English text of " + entry.getKey());
		}
		assertFalse(load(CHINESE).values().stream().allMatch(OneConfigView::isDrawable), "OneConfig is expected to be unable to draw Chinese");
	}

	/** Every key written out in the code is in the mod's files, or, if it is not the mod's own, in vanilla's. */
	@Test
	void keysInTheCodeAreTranslated() throws IOException {
		Map<String, String> english = load(ENGLISH);
		Map<String, String> vanilla = load(VANILLA_ENGLISH);
		List<String> literals = keyLiterals(Paths.get("src", "main", "java"));
		assertFalse(literals.isEmpty(), "no translation keys found in the code");
		for (String key : literals) {
			Map<String, String> file = key.contains("." + DgLab.MOD_ID + ".") ? english : vanilla;
			assertTrue(file.containsKey(key), "missing translation of a key in the code: " + key);
		}
	}

	private static List<String> keyLiterals(final Path sources) throws IOException {
		List<Path> files;
		try (Stream<Path> walk = Files.walk(sources)) {
			files = walk.filter(path -> path.toString().endsWith(".java")).collect(Collectors.toList());
		}
		TreeSet<String> keys = new TreeSet<>();
		for (Path file : files) {
			Matcher matcher = KEY_LITERAL.matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
			while (matcher.find()) {
				keys.add(matcher.group(1));
			}
		}
		return new ArrayList<>(keys);
	}

	/** The placeholders of a value, in a form that ignores their order: positional ones by position. */
	private static List<String> placeholders(final String key, final String value) {
		List<String> found = new ArrayList<>();
		Matcher matcher = PLACEHOLDER.matcher(value);
		int next = 1;
		while (matcher.find()) {
			String conversion = matcher.group(2);
			if (conversion.equals("%")) {
				continue;
			}
			assertEquals("s", conversion, "only %s placeholders work in 1.8.9, in " + key + "=" + value);
			found.add(matcher.group(1) != null ? matcher.group(1) : Integer.toString(next++));
		}
		Collections.sort(found);
		return found;
	}

	/**
	 * Reads a {@code .lang} file the way 1.8.9 does: UTF-8, one {@code key=value} per line, {@code #} comments. The
	 * mod's own files must also have no malformed lines, duplicate keys, or empty values.
	 */
	private static Map<String, String> load(final String resource) throws IOException {
		boolean strict = !resource.equals(VANILLA_ENGLISH);
		Map<String, String> entries = new LinkedHashMap<>();
		try (InputStream stream = TranslationsTest.class.getResourceAsStream(resource)) {
			assertNotNull(stream, "missing " + resource);
			BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
			String line;
			while ((line = reader.readLine()) != null) {
				if (line.isEmpty() || line.startsWith("#")) {
					continue;
				}
				int separator = line.indexOf('=');
				if (strict) {
					assertTrue(separator > 0, "not a translation in " + resource + ": " + line);
				} else if (separator <= 0) {
					continue;
				}
				String key = line.substring(0, separator);
				String value = line.substring(separator + 1);
				if (strict) {
					assertFalse(entries.containsKey(key), "duplicate key in " + resource + ": " + key);
					assertFalse(value.trim().isEmpty(), "empty translation in " + resource + ": " + key);
				}
				entries.put(key, value);
			}
		}
		return entries;
	}
}
