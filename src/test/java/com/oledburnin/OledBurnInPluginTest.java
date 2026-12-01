package com.oledburnin;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class OledBurnInPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(OledBurnInPlugin.class);
		RuneLite.main(args);
	}
}
