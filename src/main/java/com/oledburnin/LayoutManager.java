package com.oledburnin;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.Text;

/**
 * Saves, applies and drifts the positions of the game's main interfaces (chatbox, inventory, minimap...),
 * which RuneLite exposes as movable overlays in resizable mode.
 * <p>
 * All methods must be called on the client thread.
 * <p>
 * An overlay's preferred location is stored relative to an "origin" (canvas edge, chatbox, etc.) that
 * plugins can't read, but on-screen position is always {@code preferredLocation + originOffset}. So
 * to move an overlay to an absolute screen position, we shift its preferred location by the difference
 * between where it is drawn and where we want it, then verify on the following frames.
 */
@Slf4j
@Singleton
class LayoutManager
{
	static final int SLOTS = 3;

	private static final String LAYOUT_KEY_PREFIX = "layout";
	private static final String ACTIVE_KEY = "activeLayout";

	// After applying a layout, wait for a fresh frame before checking where overlays were drawn
	private static final int CORRECTION_FIRST_FRAME = 2;
	private static final int CORRECTION_LAST_FRAME = 10;

	// Number of points on the drift orbit
	private static final int DRIFT_POINTS = 8;

	private final Client client;
	private final OverlayManager overlayManager;
	private final ConfigManager configManager;
	private final OledBurnInConfig config;
	private final Gson gson;

	private final SavedLayout[] layouts = new SavedLayout[SLOTS];

	/**
	 * 1-based slot of the most recently applied/saved layout, 0 if none
	 */
	@Getter
	private int activeSlot;

	/**
	 * Our own dim overlay, excluded from layouts and also used to trigger a layer rebuild
	 */
	@Setter
	private Overlay self;

	/**
	 * Overlays of the game interfaces this plugin handles, refreshed every game tick
	 */
	@Getter
	private List<Overlay> elements = Collections.emptyList();

	/**
	 * Tooltip overlays, which should never be dimmed
	 */
	@Getter
	private List<Overlay> tooltips = Collections.emptyList();

	private final Map<Overlay, DriftState> drift = new IdentityHashMap<>();
	private int driftIndex;
	/**
	 * Canvas size that pinned drift positions were computed for
	 */
	private Dimension driftCanvas;

	private final Map<Overlay, Point> pendingTargets = new IdentityHashMap<>();
	private int pendingFrames;

	private static class DriftState
	{
		/**
		 * undrifted preferred location
		 */
		Point base;
		/**
		 * true if the overlay had no preferred location before drift pinned it in place
		 */
		boolean pinned;
		/**
		 * preferred location we last set, used to detect the user dragging the overlay
		 */
		Point lastSet;

		DriftState(Point base, boolean pinned)
		{
			this.base = base;
			this.pinned = pinned;
		}
	}

	@Inject
	LayoutManager(Client client, OverlayManager overlayManager, ConfigManager configManager, OledBurnInConfig config, Gson gson)
	{
		this.client = client;
		this.overlayManager = overlayManager;
		this.configManager = configManager;
		this.config = config;
		this.gson = gson;
	}

	void load()
	{
		for (int slot = 1; slot <= SLOTS; slot++)
		{
			layouts[slot - 1] = null;
			String json = configManager.getConfiguration(OledBurnInConfig.GROUP, LAYOUT_KEY_PREFIX + slot);
			if (json == null || json.isEmpty())
			{
				continue;
			}

			try
			{
				layouts[slot - 1] = gson.fromJson(json, SavedLayout.class);
			}
			catch (JsonParseException ex)
			{
				log.warn("Unable to parse saved layout {}", slot, ex);
			}
		}

		Integer active = configManager.getConfiguration(OledBurnInConfig.GROUP, ACTIVE_KEY, Integer.class);
		activeSlot = active != null && active >= 1 && active <= SLOTS ? active : 0;
	}

	void shutDown()
	{
		resetDrift();
		pendingTargets.clear();
		elements = Collections.emptyList();
		tooltips = Collections.emptyList();
	}

	/**
	 * The profile was switched: RuneLite has reloaded every overlay position from the new profile.
	 */
	void onProfileChanged()
	{
		drift.clear();
		driftIndex = 0;
		driftCanvas = null;
		pendingTargets.clear();
		load();
		refreshElements();
	}

	void refreshElements()
	{
		List<Overlay> all = new ArrayList<>();
		// OverlayManager has no public getter for its overlays; anyMatch is the public way to visit them
		overlayManager.anyMatch(o ->
		{
			all.add(o);
			return false;
		});

		Set<String> excluded = new HashSet<>(Text.fromCSV(config.excludedElements()));
		List<Overlay> movable = new ArrayList<>();
		List<Overlay> tips = new ArrayList<>();
		for (Overlay o : all)
		{
			if (o == self || excluded.contains(o.getName()))
			{
				continue;
			}

			if (o.getPosition() == OverlayPosition.TOOLTIP)
			{
				tips.add(o);
			}
			// Only touch the game's main interfaces, which the client wraps in overlays of its own.
			// Never overlays belonging to other plugins: not every plugin sets itself as its overlays' owner,
			// so match the client's interface overlays by name rather than by a missing owner.
			else if (o.isMovable() && o.getPlugin() == null && GameInterfaces.ROOTS.containsKey(o.getName()))
			{
				movable.add(o);
			}
		}

		elements = movable;
		tooltips = tips;
	}

	/**
	 * @return number of elements in each slot, or -1 if the slot is empty
	 */
	int[] getSlotSizes()
	{
		int[] sizes = new int[SLOTS];
		for (int i = 0; i < SLOTS; i++)
		{
			sizes[i] = layouts[i] == null ? -1 : layouts[i].elements.size();
		}
		return sizes;
	}

	/**
	 * @return the next saved slot after the active one, or 0 if fewer than two layouts are saved
	 */
	int nextSlot()
	{
		int saved = 0;
		for (SavedLayout l : layouts)
		{
			if (l != null)
			{
				saved++;
			}
		}

		if (saved < 2)
		{
			return 0;
		}

		for (int i = 1; i <= SLOTS; i++)
		{
			int slot = (activeSlot - 1 + i + SLOTS) % SLOTS + 1;
			if (layouts[slot - 1] != null && slot != activeSlot)
			{
				return slot;
			}
		}
		return 0;
	}

	void saveLayout(int slot)
	{
		refreshElements();

		Dimension canvas = client.getRealDimensions();
		SavedLayout layout = new SavedLayout();
		layout.canvasWidth = canvas.width;
		layout.canvasHeight = canvas.height;

		for (Overlay o : elements)
		{
			Point location = o.getPreferredLocation();
			Rectangle bounds = o.getBounds();
			DriftState st = drift.get(o);
			int dx = 0;
			int dy = 0;

			// Save the undrifted position
			if (st != null && Objects.equals(location, st.lastSet))
			{
				dx = location.x - st.base.x;
				dy = location.y - st.base.y;
				location = st.pinned ? null : st.base;
			}

			SavedLayout.Element e = new SavedLayout.Element();
			e.manual = location != null;
			e.snap = o.getPreferredPosition() != null ? o.getPreferredPosition().name() : null;
			if (location != null)
			{
				e.rawX = location.x;
				e.rawY = location.y;
				if (!bounds.isEmpty())
				{
					e.onScreen = true;
					e.x = bounds.x - dx;
					e.y = bounds.y - dy;
					e.width = bounds.width;
					e.height = bounds.height;
				}
			}

			layout.elements.put(o.getName(), e);
		}

		layouts[slot - 1] = layout;
		configManager.setConfiguration(OledBurnInConfig.GROUP, LAYOUT_KEY_PREFIX + slot, gson.toJson(layout));
		setActiveSlot(slot);
		log.debug("Saved layout {} with {} elements", slot, layout.elements.size());
	}

	void clearLayout(int slot)
	{
		layouts[slot - 1] = null;
		configManager.unsetConfiguration(OledBurnInConfig.GROUP, LAYOUT_KEY_PREFIX + slot);
		if (activeSlot == slot)
		{
			setActiveSlot(0);
		}
	}

	void applyLayout(int slot)
	{
		SavedLayout layout = layouts[slot - 1];
		if (layout == null)
		{
			return;
		}

		resetDrift();
		refreshElements();
		pendingTargets.clear();
		pendingFrames = 0;

		Dimension canvas = client.getRealDimensions();
		for (Overlay o : elements)
		{
			SavedLayout.Element e = layout.elements.get(o.getName());
			if (e == null)
			{
				// element didn't exist when the layout was saved, leave it where it is
				continue;
			}

			if (o.isSnappable())
			{
				o.setPreferredPosition(parsePosition(e.snap));
			}

			if (!e.manual)
			{
				o.setPreferredLocation(null);
			}
			else if (!e.onScreen)
			{
				// best effort: wasn't drawn when saved, so restore the raw value
				o.setPreferredLocation(new Point(e.rawX, e.rawY));
			}
			else
			{
				Point target = anchor(e, layout, canvas);
				Point location = o.getPreferredLocation();
				Rectangle bounds = o.getBounds();
				if (location != null && !bounds.isEmpty())
				{
					o.setPreferredLocation(new Point(location.x + target.x - bounds.x, location.y + target.y - bounds.y));
				}
				else
				{
					// overlays without a preferred location use absolute coordinates
					o.setPreferredLocation(target);
				}
				pendingTargets.put(o, target);
			}

			o.revalidate();
			overlayManager.saveOverlay(o);
		}

		rebuildLayers();
		setActiveSlot(slot);
		log.debug("Applied layout {}", slot);
	}

	/**
	 * Called before every frame. Nudges overlays from the last applied layout onto their exact target positions.
	 */
	void onBeforeRender()
	{
		followCanvasResize();

		if (pendingTargets.isEmpty() || ++pendingFrames < CORRECTION_FIRST_FRAME)
		{
			return;
		}

		boolean last = pendingFrames >= CORRECTION_LAST_FRAME;
		for (Iterator<Map.Entry<Overlay, Point>> it = pendingTargets.entrySet().iterator(); it.hasNext(); )
		{
			Map.Entry<Overlay, Point> entry = it.next();
			Overlay o = entry.getKey();
			Point target = entry.getValue();
			Point location = o.getPreferredLocation();
			Rectangle bounds = o.getBounds();

			if (location == null)
			{
				it.remove();
				continue;
			}

			if (bounds.isEmpty())
			{
				// not drawn (yet); try again next frame
				continue;
			}

			int dx = target.x - bounds.x;
			int dy = target.y - bounds.y;
			if (dx != 0 || dy != 0)
			{
				o.setPreferredLocation(new Point(location.x + dx, location.y + dy));
				overlayManager.saveOverlay(o);
			}
			else
			{
				it.remove();
			}
		}

		if (last)
		{
			pendingTargets.clear();
		}
	}

	void driftStep()
	{
		refreshElements();
		if (driftCanvas == null)
		{
			driftCanvas = client.getRealDimensions();
		}
		Set<Overlay> current = Collections.newSetFromMap(new IdentityHashMap<>());
		current.addAll(elements);
		drift.keySet().retainAll(current);

		driftIndex = (driftIndex + 1) % DRIFT_POINTS;
		double angle = 2 * Math.PI * driftIndex / DRIFT_POINTS;
		int radius = config.driftRadius();
		int dx = (int) Math.round(radius * Math.cos(angle));
		int dy = (int) Math.round(radius * Math.sin(angle));

		boolean pinnedAny = false;
		for (Overlay o : elements)
		{
			if (pendingTargets.containsKey(o)
				|| (config.driftExcludeInventory() && GameInterfaces.INVENTORY.contains(o.getName())))
			{
				continue;
			}

			Point location = o.getPreferredLocation();
			Rectangle bounds = o.getBounds();
			DriftState st = drift.get(o);

			if (st != null && !Objects.equals(location, st.lastSet))
			{
				// moved or reset by the user (or something else) since our last step
				if (location == null)
				{
					drift.remove(o);
					st = null;
				}
				else
				{
					st.base = location;
					st.pinned = false;
				}
			}

			if (st == null)
			{
				if (location != null)
				{
					st = new DriftState(location, false);
				}
				else if (config.driftUnmoved() && !bounds.isEmpty())
				{
					// Overlays without a preferred location have an absolute origin,
					// so the current bounds are a valid preferred location
					st = new DriftState(new Point(bounds.x, bounds.y), true);
					pinnedAny = true;
				}
				else
				{
					continue;
				}
				drift.put(o, st);
			}

			Point next = new Point(st.base.x + dx, st.base.y + dy);
			o.setPreferredLocation(next);
			st.lastSet = next;
		}

		if (pinnedAny)
		{
			rebuildLayers();
		}
	}

	/**
	 * Return every drifted element to its undrifted position. Drift is never saved to config,
	 * so this also matches what is persisted.
	 */
	void resetDrift()
	{
		boolean unpinnedAny = false;
		for (Map.Entry<Overlay, DriftState> entry : drift.entrySet())
		{
			Overlay o = entry.getKey();
			DriftState st = entry.getValue();
			if (!Objects.equals(o.getPreferredLocation(), st.lastSet))
			{
				// the user moved it, leave it where they put it
				continue;
			}

			if (st.pinned)
			{
				o.setPreferredLocation(null);
				o.revalidate();
				unpinnedAny = true;
			}
			else
			{
				o.setPreferredLocation(st.base);
			}
		}

		drift.clear();
		driftIndex = 0;
		driftCanvas = null;

		if (unpinnedAny)
		{
			rebuildLayers();
		}
	}

	/**
	 * Pinned elements have absolute positions, unlike elements in their default spot, which follow
	 * the canvas edges. When the canvas changes size (window resized, RuneLite sidebar opened), move
	 * pinned elements on the right/bottom half with that edge, as they would have moved unpinned.
	 */
	private void followCanvasResize()
	{
		if (driftCanvas == null)
		{
			return;
		}

		Dimension canvas = client.getRealDimensions();
		int dw = canvas.width - driftCanvas.width;
		int dh = canvas.height - driftCanvas.height;
		if (dw == 0 && dh == 0)
		{
			return;
		}

		for (Map.Entry<Overlay, DriftState> entry : drift.entrySet())
		{
			Overlay o = entry.getKey();
			DriftState st = entry.getValue();
			if (!st.pinned || st.lastSet == null || !Objects.equals(o.getPreferredLocation(), st.lastSet))
			{
				continue;
			}

			Rectangle bounds = o.getBounds();
			int sx = st.base.x + bounds.width / 2 > driftCanvas.width / 2 ? dw : 0;
			int sy = st.base.y + bounds.height / 2 > driftCanvas.height / 2 ? dh : 0;
			if (sx == 0 && sy == 0)
			{
				continue;
			}

			st.base = new Point(st.base.x + sx, st.base.y + sy);
			st.lastSet = new Point(st.lastSet.x + sx, st.lastSet.y + sy);
			o.setPreferredLocation(st.lastSet);
		}

		driftCanvas = canvas;
	}

	private void setActiveSlot(int slot)
	{
		activeSlot = slot;
		if (slot == 0)
		{
			configManager.unsetConfiguration(OledBurnInConfig.GROUP, ACTIVE_KEY);
		}
		else
		{
			configManager.setConfiguration(OledBurnInConfig.GROUP, ACTIVE_KEY, slot);
		}
	}

	/**
	 * Overlays are drawn on a different layer depending on whether they have a preferred location.
	 * OverlayManager only rebuilds its layers when an overlay is added or removed, so re-add our own.
	 */
	private void rebuildLayers()
	{
		if (self != null && overlayManager.remove(self))
		{
			overlayManager.add(self);
		}
	}

	/**
	 * Where the element should go on the current canvas. Elements saved on the right/bottom half
	 * keep their distance from the right/bottom edge if the window has been resized since.
	 */
	static Point anchor(SavedLayout.Element e, SavedLayout layout, Dimension canvas)
	{
		int x = e.x;
		int y = e.y;
		if (layout.canvasWidth > 0 && e.x + e.width / 2 > layout.canvasWidth / 2)
		{
			x += canvas.width - layout.canvasWidth;
		}
		if (layout.canvasHeight > 0 && e.y + e.height / 2 > layout.canvasHeight / 2)
		{
			y += canvas.height - layout.canvasHeight;
		}

		x = Math.max(0, Math.min(x, canvas.width - e.width));
		y = Math.max(0, Math.min(y, canvas.height - e.height));
		return new Point(x, y);
	}

	private static OverlayPosition parsePosition(String name)
	{
		if (name == null)
		{
			return null;
		}

		try
		{
			return OverlayPosition.valueOf(name);
		}
		catch (IllegalArgumentException ex)
		{
			return null;
		}
	}
}
