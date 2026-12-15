package com.schrodingersfishcrate;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(SchrodingersFishCrateConfig.GROUP)
public interface SchrodingersFishCrateConfig extends Config
{
	String GROUP = "schrodingersfishcrate";

	@ConfigItem(
		keyName = "showFullCrateCount",
		name = "Show number on full crates",
		description = "Show 10 on fish crates that are still full"
	)
	default boolean showFullCrateCount()
	{
		return true;
	}
}
