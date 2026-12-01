package com.oledburnin;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.gameval.InterfaceID;

/**
 * The game's HUD interfaces, keyed by the name RuneLite gives the movable overlay that wraps them.
 */
final class GameInterfaces
{
	/**
	 * overlay name -> root component of the interface it moves
	 */
	static final Map<String, Integer> ROOTS = ImmutableMap.<String, Integer>builder()
		// Resizable - Classic
		.put("RESIZABLE_VIEWPORT_CHATBOX_PARENT", InterfaceID.ToplevelOsrsStretch.CHAT_CONTAINER)
		.put("RESIZABLE_VIEWPORT_INVENTORY_PARENT", InterfaceID.ToplevelOsrsStretch.SIDE_MENU)
		.put("RESIZABLE_MINIMAP_STONES_WIDGET", InterfaceID.ToplevelOsrsStretch.MAP_CONTAINER)
		// Resizable - Modern
		.put("RESIZABLE_VIEWPORT_BOTTOM_LINE_CHATBOX_PARENT", InterfaceID.ToplevelPreEoc.CHAT_CONTAINER)
		.put("RESIZABLE_MINIMAP_WIDGET", InterfaceID.ToplevelPreEoc.MAP_CONTAINER)
		.put("RESIZABLE_VIEWPORT_BOTTOM_LINE_TABS1", InterfaceID.ToplevelPreEoc.SIDE_STATIC_LAYER)
		.put("RESIZABLE_VIEWPORT_BOTTOM_LINE_TABS2", InterfaceID.ToplevelPreEoc.SIDE_MOVABLE_LAYER)
		.put("RESIZABLE_VIEWPORT_BOTTOM_LINE_INVENTORY_PARENT", InterfaceID.ToplevelPreEoc.SIDE_CONTAINER)
		// XP drops
		.put("EXPERIENCE_TRACKER_WIDGET", InterfaceID.XpDrops.CONTAINER)
		.build();

	/**
	 * The inventory/side panel and its tabs, in both resizable layouts
	 */
	static final Set<String> INVENTORY = ImmutableSet.of(
		"RESIZABLE_VIEWPORT_INVENTORY_PARENT",
		"RESIZABLE_VIEWPORT_BOTTOM_LINE_INVENTORY_PARENT",
		"RESIZABLE_VIEWPORT_BOTTOM_LINE_TABS1",
		"RESIZABLE_VIEWPORT_BOTTOM_LINE_TABS2"
	);

	private GameInterfaces()
	{
	}
}
