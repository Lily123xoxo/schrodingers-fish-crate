package com.schrodingersfishcrate;

import java.awt.Color;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;

@ConfigGroup(SchrodingersFishCrateConfig.GROUP)
public interface SchrodingersFishCrateConfig extends Config
{
	String GROUP = "schrodingersfishcrate";

	@ConfigSection(
		name = "Colours",
		description = "Text colours for full, partial, and unknown crates",
		position = 7
	)
	String COLOURS_SECTION = "colours";

	@Getter
	@RequiredArgsConstructor
	enum TextPosition
	{
		TOP_LEFT("Top left"),
		TOP_RIGHT("Top right"),
		BOTTOM_LEFT("Bottom left"),
		BOTTOM_RIGHT("Bottom right");

		private final String label;

		@Override
		public String toString()
		{
			return label;
		}
	}

	@Getter
	@RequiredArgsConstructor
	enum FontStyle
	{
		SMALL("Small"),
		REGULAR("Regular"),
		BOLD("Bold");

		private final String label;

		@Override
		public String toString()
		{
			return label;
		}
	}

	@Getter
	@RequiredArgsConstructor
	enum TextStyle
	{
		SHADOW("Shadow"),
		OUTLINE("Outline");

		private final String label;

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigItem(
		keyName = "showFullCrateCount",
		name = "Show number on full fish crates",
		description = "Shows '10' on fish crates that are still full",
		position = 0
	)
	default boolean showFullCrateCount()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showTooltips",
		name = "Show tooltips",
		description = "Shows remaining fish count when hovering over a fish crate",
		position = 1
	)
	default boolean showTooltips()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showFishLabels",
		name = "Show fish labels",
		description = "Shows a short fish label (e.g. Blu, Mar) on fish crates in your inventory, bank, and cargo hold",
		position = 2
	)
	default boolean showFishLabels()
	{
		return true;
	}

	@ConfigItem(
		keyName = "textPosition",
		name = "Number position",
		description = "Corner of the crate icon where the number is drawn",
		position = 3
	)
	default TextPosition textPosition()
	{
		return TextPosition.TOP_LEFT;
	}

	@ConfigItem(
		keyName = "fishLabelPosition",
		name = "Fish label position",
		description = "Corner of the crate icon where the fish label is drawn",
		position = 4
	)
	default TextPosition fishLabelPosition()
	{
		return TextPosition.BOTTOM_RIGHT;
	}

	@ConfigItem(
		keyName = "fontStyle",
		name = "Font",
		description = "Font used for the number and fish label on fish crates",
		position = 5
	)
	default FontStyle fontStyle()
	{
		return FontStyle.SMALL;
	}

	@ConfigItem(
		keyName = "textStyle",
		name = "Number style",
		description = "Draws a drop shadow or a dark outline around crate text",
		position = 6
	)
	default TextStyle textStyle()
	{
		return TextStyle.SHADOW;
	}

	@ConfigItem(
		keyName = "fullColor",
		name = "Full crates",
		description = "Colour for full fish crates (10)",
		section = COLOURS_SECTION,
		position = 0
	)
	default Color fullColor()
	{
		return Color.GREEN;
	}

	@ConfigItem(
		keyName = "partialColor",
		name = "Partial crates",
		description = "Colour for tracked partially emptied fish crates (1-9)",
		section = COLOURS_SECTION,
		position = 1
	)
	default Color partialColor()
	{
		return Color.WHITE;
	}

	@ConfigItem(
		keyName = "unknownColor",
		name = "Unknown crates",
		description = "Colour for untracked partially emptied fish crates (?)",
		section = COLOURS_SECTION,
		position = 2
	)
	default Color unknownColor()
	{
		return Color.YELLOW;
	}
}
