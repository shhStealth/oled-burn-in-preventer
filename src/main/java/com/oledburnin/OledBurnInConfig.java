package com.oledburnin;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(OledBurnInConfig.GROUP)
public interface OledBurnInConfig extends Config
{
	String GROUP = "oledburninpreventer";

	@ConfigSection(
		name = "Layout cycling",
		description = "Cycle between saved layouts. Save layouts from the side panel.",
		position = 0
	)
	String cyclingSection = "cycling";

	@ConfigSection(
		name = "Drift",
		description = "Slowly move every UI element a few pixels around its position",
		position = 1
	)
	String driftSection = "drift";

	@ConfigSection(
		name = "Dimming",
		description = "Darken static UI elements",
		position = 2
	)
	String dimSection = "dimming";

	@ConfigItem(
		keyName = "excludedElements",
		name = "Excluded elements",
		description = "Comma-separated overlay names this plugin should never dim, drift or save in layouts.<br>"
			+ "Overlays from other plugins are always left alone.",
		position = 10
	)
	default String excludedElements()
	{
		return "";
	}

	@ConfigItem(
		keyName = "cycleLayouts",
		name = "Cycle layouts",
		description = "Switch to the next saved layout on a timer. Needs at least two saved layouts.",
		section = cyclingSection,
		position = 0
	)
	default boolean cycleLayouts()
	{
		return true;
	}

	@Range(min = 1, max = 1440)
	@Units(Units.MINUTES)
	@ConfigItem(
		keyName = "cycleIntervalMinutes",
		name = "Cycle interval",
		description = "How long each layout stays active",
		section = cyclingSection,
		position = 1
	)
	default int cycleIntervalMinutes()
	{
		return 60;
	}

	@ConfigItem(
		keyName = "driftEnabled",
		name = "Enable drift",
		description = "Slowly orbit every UI element a few pixels around its position",
		section = driftSection,
		position = 0
	)
	default boolean driftEnabled()
	{
		return false;
	}

	@Range(min = 1, max = 30)
	@Units(Units.PIXELS)
	@ConfigItem(
		keyName = "driftRadius",
		name = "Drift distance",
		description = "Maximum distance an element drifts from its position",
		section = driftSection,
		position = 1
	)
	default int driftRadius()
	{
		return 4;
	}

	@Range(min = 5, max = 3600)
	@Units(Units.SECONDS)
	@ConfigItem(
		keyName = "driftIntervalSeconds",
		name = "Drift step interval",
		description = "Time between each drift step",
		section = driftSection,
		position = 2
	)
	default int driftIntervalSeconds()
	{
		return 60;
	}

	@ConfigItem(
		keyName = "driftUnmoved",
		name = "Drift unmoved elements",
		description = "Also drift elements that are in their default or snapped position (e.g. chatbox, inventory, minimap).<br>"
			+ "They are pinned in place while drifting and released when drift is turned off.",
		section = driftSection,
		position = 3
	)
	default boolean driftUnmoved()
	{
		return true;
	}

	@ConfigItem(
		keyName = "driftExcludeInventory",
		name = "Keep inventory still",
		description = "Don't drift the inventory and its tabs, so items don't move under the mouse.<br>"
			+ "Layout cycling still moves it.",
		section = driftSection,
		position = 4
	)
	default boolean driftExcludeInventory()
	{
		return true;
	}

	@Range(max = 90)
	@Units(Units.PERCENT)
	@ConfigItem(
		keyName = "dimPercent",
		name = "Dim UI elements",
		description = "How much to darken every UI element (chatbox, inventory, minimap, XP tracker...). 0 disables.",
		section = dimSection,
		position = 0
	)
	default int dimPercent()
	{
		return 25;
	}

	@ConfigItem(
		keyName = "brightenOnHover",
		name = "Brighten on hover",
		description = "Show an element at full brightness while the mouse is over it",
		section = dimSection,
		position = 1
	)
	default boolean brightenOnHover()
	{
		return false;
	}

	@Range(max = 300)
	@Units(Units.SECONDS)
	@ConfigItem(
		keyName = "brightenSeconds",
		name = "Stay bright for",
		description = "How long an element stays at full brightness after the mouse leaves it. 0 dims it again straight away.",
		section = dimSection,
		position = 2
	)
	default int brightenSeconds()
	{
		return 10;
	}

	@ConfigItem(
		keyName = "idleDimEnabled",
		name = "Dim screen when idle",
		description = "Darken the whole game screen after a period without mouse or keyboard input",
		section = dimSection,
		position = 3
	)
	default boolean idleDimEnabled()
	{
		return true;
	}

	@Range(min = 1, max = 120)
	@Units(Units.MINUTES)
	@ConfigItem(
		keyName = "idleMinutes",
		name = "Idle after",
		description = "Minutes without input before the screen is dimmed",
		section = dimSection,
		position = 4
	)
	default int idleMinutes()
	{
		return 5;
	}

	@Range(max = 95)
	@Units(Units.PERCENT)
	@ConfigItem(
		keyName = "idleDimPercent",
		name = "Idle dim amount",
		description = "How much to darken the whole screen while idle",
		section = dimSection,
		position = 5
	)
	default int idleDimPercent()
	{
		return 60;
	}
}
