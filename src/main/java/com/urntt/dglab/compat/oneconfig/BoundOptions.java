package com.urntt.dglab.compat.oneconfig;

import cc.polyfrost.oneconfig.gui.elements.config.ConfigDropdown;
import cc.polyfrost.oneconfig.gui.elements.config.ConfigNumber;
import cc.polyfrost.oneconfig.gui.elements.config.ConfigSlider;
import cc.polyfrost.oneconfig.gui.elements.config.ConfigSwitch;
import cc.polyfrost.oneconfig.gui.elements.config.ConfigTextBox;
import com.urntt.dglab.compat.OneConfigView;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * OneConfig's widgets, bound to a {@link OneConfigView.Binding} instead of a field. OneConfig's widgets read their
 * value with {@code get()} on every frame and write it with {@code set(Object)}, so overriding those two methods makes
 * a widget show and change {@code dglab.json} directly, with no copy that could go stale.
 */
final class BoundOptions {
	/** Every option is in this category; see {@link DgLabOneConfig#CATEGORY}. */
	private static final String CATEGORY = DgLabOneConfig.CATEGORY;
	/** OneConfig's size for an option that takes half a row. */
	static final int HALF = 1;
	/** OneConfig's size for an option that takes a whole row. */
	static final int FULL = 2;

	private BoundOptions() {
	}

	/** Writes a whole number that OneConfig hands over as a number of any type. */
	static Consumer<Object> integer(final OneConfigView.Binding<Integer> binding) {
		return value -> binding.set(Math.round(((Number) value).floatValue()));
	}

	static final class Switch extends ConfigSwitch {
		private final OneConfigView.Binding<Boolean> binding;

		Switch(final OneConfigView.Binding<Boolean> binding, final String name, final String description, final String subcategory,
				final int size) {
			super(null, null, name, description, CATEGORY, subcategory, size);
			this.binding = binding;
		}

		@Override
		public Object get() {
			return this.binding.get();
		}

		@Override
		protected void set(final Object value) {
			this.binding.set((Boolean) value);
		}
	}

	/**
	 * A slider. Its value's type decides how OneConfig treats it: an {@link Integer} makes it move in whole numbers.
	 */
	static final class Slider extends ConfigSlider {
		private final Supplier<?> getter;
		private final Consumer<Object> setter;

		Slider(final Supplier<?> getter, final Consumer<Object> setter, final String name, final String description,
				final String subcategory, final float min, final float max) {
			// No steps: the bound value rounds to what the setting can store, and fine settings would draw too many.
			super(null, null, name, description, CATEGORY, subcategory, min, max, 0);
			this.getter = getter;
			this.setter = setter;
		}

		@Override
		public Object get() {
			return this.getter.get();
		}

		@Override
		protected void set(final Object value) {
			this.setter.accept(value);
		}
	}

	/** A whole number typed into a field. */
	static final class NumberField extends ConfigNumber {
		private final OneConfigView.Binding<Integer> binding;

		NumberField(final OneConfigView.Binding<Integer> binding, final String name, final String description, final String subcategory,
				final int min, final int max) {
			super(null, null, name, description, CATEGORY, subcategory, min, max, 1, HALF);
			this.binding = binding;
		}

		@Override
		public Object get() {
			return this.binding.get();
		}

		@Override
		protected void set(final Object value) {
			integer(this.binding).accept(value);
		}
	}

	/**
	 * A line of text. OneConfig resets the field to the value on every frame, so while the field has the focus it
	 * shows the text as typed, and only valid text is written. Once it loses the focus, it shows the stored value
	 * again, which is the last valid text.
	 */
	static final class TextBox extends ConfigTextBox {
		private final OneConfigView.Binding<String> binding;
		private String draft = "";

		TextBox(final OneConfigView.Binding<String> binding, final String name, final String description, final String subcategory,
				final int size, final String placeholder) {
			super(null, null, name, description, CATEGORY, subcategory, size, placeholder, false, false);
			this.binding = binding;
		}

		@Override
		public Object get() {
			if (!this.hasFocus()) {
				this.draft = this.binding.get();
			}
			return this.draft;
		}

		@Override
		protected void set(final Object value) {
			this.draft = (String) value;
			this.binding.set(this.draft.trim());
		}
	}

	/** A choice from a list, by index. */
	static final class Dropdown extends ConfigDropdown {
		private final OneConfigView.Binding<Integer> binding;

		Dropdown(final OneConfigView.Binding<Integer> binding, final String name, final String description, final String subcategory,
				final int size, final String[] options) {
			super(null, null, name, description, CATEGORY, subcategory, size, options);
			this.binding = binding;
		}

		@Override
		public Object get() {
			return this.binding.get();
		}

		@Override
		protected void set(final Object value) {
			this.binding.set((Integer) value);
		}
	}
}
