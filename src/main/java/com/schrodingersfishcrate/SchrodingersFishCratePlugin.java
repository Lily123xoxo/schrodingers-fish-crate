package com.schrodingersfishcrate;

import com.google.inject.Provides;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;

/**
 * Shows how many raw fish are left in each fish crate in the inventory.
 * Only the project skeleton so far: the counting and the number on the icon are not written yet.
 */
@Slf4j
@PluginDescriptor(
	name = "Schrödinger's Fish Crate",
	description = "Shows how many raw fish are left in each fish crate in your inventory",
	tags = {"sailing", "fish", "crate", "trawling", "uim", "ironman", "count", "schrodinger", "schrodingers"}
)
public class SchrodingersFishCratePlugin extends Plugin
{
	@Override
	protected void startUp() throws Exception
	{
		log.debug("Schrödinger's Fish Crate started");
	}

	@Override
	protected void shutDown() throws Exception
	{
		log.debug("Schrödinger's Fish Crate stopped");
	}

	@Provides
	SchrodingersFishCrateConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SchrodingersFishCrateConfig.class);
	}
}
