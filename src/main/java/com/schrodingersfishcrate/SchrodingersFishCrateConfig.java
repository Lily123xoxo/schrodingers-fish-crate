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
		position = 5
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
		name = "Show number on full crates",
		description = "Show 10 on fish crates that are still full",
		position = 0
	)
	default boolean showFullCrateCount()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showTooltips",
		name = "Show tooltips",
		description = "Show remaining fish count when hovering over a fish crate",
		position = 1
	)
	default boolean showTooltips()
	{
		return true;
	}

	@ConfigItem(
		keyName = "textPosition",
		name = "Text position",
		description = "Corner of the crate icon where the count is drawn",
		position = 2
	)
	default TextPosition textPosition()
	{
		return TextPosition.TOP_LEFT;
	}

	@ConfigItem(
		keyName = "fontStyle",
		name = "Font",
		description = "Font used for the count on fish crates",
		position = 3
	)
	default FontStyle fontStyle()
	{
		return FontStyle.SMALL;
	}

	@ConfigItem(
		keyName = "textStyle",
		name = "Text style",
		description = "Draw a drop shadow or a dark outline around the count",
		position = 4
	)
	default TextStyle textStyle()
	{
		return TextStyle.SHADOW;
	}

	@ConfigItem(
		keyName = "fullColor",
		name = "Full crate colour",
		description = "Text colour for full fish crates (10)",
		section = COLOURS_SECTION,
		position = 0
	)
	default Color fullColor()
	{
		return Color.GREEN;
	}

	@ConfigItem(
		keyName = "partialColor",
		name = "Partial crate colour",
		description = "Text colour for tracked partially emptied fish crates (1-9)",
		section = COLOURS_SECTION,
		position = 1
	)
	default Color partialColor()
	{
		return Color.WHITE;
	}

	@ConfigItem(
		keyName = "unknownColor",
		name = "Unknown crate colour",
		description = "Text colour for untracked partially emptied fish crates (?)",
		section = COLOURS_SECTION,
		position = 2
	)
	default Color unknownColor()
	{
		return Color.YELLOW;
	}
}
