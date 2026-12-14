package com.schrodingersfishcrate;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class SchrodingersFishCratePluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(SchrodingersFishCratePlugin.class);
		RuneLite.main(args);
	}
}