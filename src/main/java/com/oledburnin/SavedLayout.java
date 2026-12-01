package com.oledburnin;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A snapshot of where every movable UI element was, serialized to JSON in the plugin config.
 */
class SavedLayout
{
	int canvasWidth;
	int canvasHeight;
	Map<String, Element> elements = new LinkedHashMap<>();

	static class Element
	{
		/**
		 * true if the element had a manual (dragged) location, false if it was in its default/snapped spot
		 */
		boolean manual;
		/**
		 * snap corner (OverlayPosition name) the element was assigned to, or null
		 */
		String snap;
		/**
		 * true if x/y/width/height hold the element's on-screen bounds
		 */
		boolean onScreen;
		int x;
		int y;
		int width;
		int height;
		/**
		 * raw preferred location, used if the element was not on screen when saved
		 */
		int rawX;
		int rawY;
	}
}
