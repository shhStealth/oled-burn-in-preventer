package com.oledburnin;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Menu;
import net.runelite.api.Point;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Darkens every UI element, or the whole screen while idle.
 * <p>
 * Game interfaces are darkened through a mask of the pixels they draw (see {@link WidgetMasks});
 * an interface without a mask yet is darkened over its bounds.
 */
class DimOverlay extends Overlay
{
	// Client idle ticks are 20ms each
	private static final int IDLE_TICKS_PER_MINUTE = 60 * 50;

	private final Client client;
	private final OledBurnInConfig config;
	private final LayoutManager layoutManager;
	private final WidgetMasks widgetMasks;

	/**
	 * When the mouse was last over each element, for "brighten on hover". Only used on the client thread.
	 */
	private final Map<Overlay, Long> lastHovered = new IdentityHashMap<>();

	@Inject
	DimOverlay(OledBurnInPlugin plugin, Client client, OledBurnInConfig config, LayoutManager layoutManager, WidgetMasks widgetMasks)
	{
		super(plugin);
		this.client = client;
		this.config = config;
		this.layoutManager = layoutManager;
		this.widgetMasks = widgetMasks;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
		// dynamic overlays with higher priority draw later, i.e. on top of everything else
		setPriority(PRIORITY_HIGHEST);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		boolean idle = isIdle() && config.idleDimPercent() > config.dimPercent();
		int percent = idle ? config.idleDimPercent() : config.dimPercent();
		if (percent <= 0)
		{
			return null;
		}

		Dimension canvas = client.getRealDimensions();
		Area canvasArea = new Area(new Rectangle(0, 0, canvas.width, canvas.height));

		// Never dim tooltips or the right-click menu
		Area allowed = new Area(canvasArea);
		for (Overlay tooltip : layoutManager.getTooltips())
		{
			if (!tooltip.getBounds().isEmpty())
			{
				allowed.subtract(new Area(tooltip.getBounds()));
			}
		}
		if (client.isMenuOpen())
		{
			Menu menu = client.getMenu();
			allowed.subtract(new Area(new Rectangle(menu.getMenuX(), menu.getMenuY(), menu.getMenuWidth(), menu.getMenuHeight())));
		}

		Shape oldClip = graphics.getClip();
		Composite oldComposite = graphics.getComposite();
		graphics.clip(allowed);
		graphics.setColor(new Color(0, 0, 0, Math.round(percent * 2.55f)));

		if (idle)
		{
			graphics.fill(canvasArea);
		}
		else
		{
			renderElements(graphics, percent, canvasArea);
		}

		graphics.setComposite(oldComposite);
		graphics.setClip(oldClip);
		return null;
	}

	private void renderElements(Graphics2D graphics, int percent, Area canvasArea)
	{
		List<Overlay> elements = layoutManager.getElements();
		widgetMasks.update(elements);

		Point mouse = null;
		long now = System.currentTimeMillis();
		if (config.brightenOnHover())
		{
			mouse = client.getMouseCanvasPosition();
			long keepMs = config.brightenSeconds() * 1000L;
			lastHovered.values().removeIf(t -> now - t > keepMs);
		}
		else
		{
			lastHovered.clear();
		}
		Area rects = new Area();
		List<BufferedImage> masks = new ArrayList<>();
		List<Rectangle> maskBounds = new ArrayList<>();

		for (Overlay o : elements)
		{
			Rectangle bounds = o.getBounds();
			if (bounds.isEmpty())
			{
				continue;
			}

			if (mouse != null)
			{
				if (bounds.contains(mouse.getX(), mouse.getY()))
				{
					lastHovered.put(o, now);
				}
				if (lastHovered.containsKey(o))
				{
					// hovered recently: leave it at full brightness
					continue;
				}
			}

			BufferedImage mask = widgetMasks.getMask(o.getName());
			if (mask != null)
			{
				masks.add(mask);
				maskBounds.add(bounds);
			}
			else
			{
				rects.add(new Area(bounds));
			}
		}

		graphics.fill(rects);

		if (!masks.isEmpty())
		{
			// don't darken twice where a rectangular element sits on top of an interface
			Area outsideRects = new Area(canvasArea);
			outsideRects.subtract(rects);
			graphics.clip(outsideRects);
			graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, percent / 100f));
			for (int i = 0; i < masks.size(); i++)
			{
				Rectangle b = maskBounds.get(i);
				graphics.drawImage(masks.get(i), b.x - WidgetMasks.PADDING, b.y - WidgetMasks.PADDING, null);
			}
		}
	}

	private boolean isIdle()
	{
		if (!config.idleDimEnabled())
		{
			return false;
		}

		int idleTicks = Math.min(client.getMouseIdleTicks(), client.getKeyboardIdleTicks());
		return idleTicks >= config.idleMinutes() * IDLE_TICKS_PER_MINUTE;
	}
}
