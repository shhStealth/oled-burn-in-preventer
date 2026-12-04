package com.oledburnin;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.FontTypeFace;
import net.runelite.api.SpritePixels;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.util.Text;

/**
 * Builds an opaque mask of the pixels each game HUD interface actually draws (sprites with their real
 * transparency, text, items, the round minimap), so dimming follows the shape of the interface
 * instead of its bounding box.
 * <p>
 * Masks are in coordinates relative to the interface's top-left corner, so they stay valid while the
 * interface is moved. They are rebuilt a few times a second to pick up content changes.
 * <p>
 * All methods must be called on the client thread.
 */
@Singleton
@Slf4j
class WidgetMasks
{
	private static final long REBUILD_INTERVAL_MS = 200;
	private static final int OPAQUE = 0xFF000000;
	// Text line height above the font baseline
	private static final int TEXT_DESCENT = 4;
	private static final int MAX_OVERRIDE_CACHE = 1000;
	// How many builds in a row a mask may be kept while its interface is being rebuilt
	private static final int MAX_DEFERRED_BUILDS = 8;
	// A mask losing more than this fraction of its area at once is checked again before it is used
	private static final double MAX_SUDDEN_LOSS = 0.3;
	/**
	 * Margin around each interface's bounds included in its mask. Masks are drawn offset by this amount.
	 */
	static final int PADDING = 64;
	// Widget content types the engine draws itself
	private static final int CONTENT_MINIMAP = 1338;
	private static final int CONTENT_COMPASS = 1339;

	private final Client client;
	private final SpriteManager spriteManager;
	private final ItemManager itemManager;

	private final Map<String, BufferedImage> masks = new HashMap<>();
	// second buffer per mask, painted into and swapped in only when the build is complete
	private final Map<String, BufferedImage> spares = new HashMap<>();
	private final Map<String, Integer> deferred = new HashMap<>();
	private final Map<String, Integer> coverage = new HashMap<>();
	private final Map<String, Rectangle> maskArea = new HashMap<>();
	private final Map<Integer, BufferedImage> spriteSilhouettes = new HashMap<>();
	private final Map<Integer, BufferedImage> itemSilhouettes = new HashMap<>();
	private final Map<SpritePixels, BufferedImage> overrideSilhouettes = new IdentityHashMap<>();
	private long lastBuild;

	@Inject
	WidgetMasks(Client client, SpriteManager spriteManager, ItemManager itemManager)
	{
		this.client = client;
		this.spriteManager = spriteManager;
		this.itemManager = itemManager;
	}

	/**
	 * @return the mask for a game interface overlay, or null if it isn't a known interface or isn't drawn
	 */
	@Nullable
	BufferedImage getMask(String overlayName)
	{
		return masks.get(overlayName);
	}

	void clear()
	{
		masks.clear();
		spares.clear();
		deferred.clear();
		coverage.clear();
		maskArea.clear();
		spriteSilhouettes.clear();
		itemSilhouettes.clear();
		overrideSilhouettes.clear();
		lastBuild = 0;
	}

	void update(List<Overlay> elements)
	{
		long now = System.currentTimeMillis();
		if (now - lastBuild < REBUILD_INTERVAL_MS)
		{
			return;
		}
		lastBuild = now;
		boolean retry = false;

		for (Overlay o : elements)
		{
			String name = o.getName();
			Integer componentId = GameInterfaces.ROOTS.get(name);
			if (componentId == null)
			{
				continue;
			}

			Widget root = client.getWidget(componentId);
			Rectangle bounds = root == null || root.isHidden() ? null : root.getBounds();
			if (bounds == null || bounds.isEmpty())
			{
				masks.remove(name);
				spares.remove(name);
				deferred.remove(name);
				coverage.remove(name);
				maskArea.remove(name);
				continue;
			}

			// Parts of an interface can be drawn outside its root bounds (e.g. the compass and XP button
			// sticking out of the minimap container), so the mask has a margin on every side
			Rectangle area = new Rectangle(bounds.x - PADDING, bounds.y - PADDING,
				bounds.width + 2 * PADDING, bounds.height + 2 * PADDING);

			BufferedImage mask = spares.remove(name);
			if (mask == null || mask.getWidth() != area.width || mask.getHeight() != area.height)
			{
				mask = new BufferedImage(area.width, area.height, BufferedImage.TYPE_INT_ARGB);
			}

			Graphics2D g = mask.createGraphics();
			g.setComposite(AlphaComposite.Clear);
			g.fillRect(0, 0, area.width, area.height);
			g.setComposite(AlphaComposite.SrcOver);
			g.setColor(Color.BLACK);
			// draw in canvas coordinates
			g.translate(-area.x, -area.y);
			paint(g, root, area, true);
			g.dispose();

			// While the game rebuilds an interface (e.g. the chatbox background when the bank opens), its new
			// widgets can be unpositioned or unsized for a frame or two. A mask built then would be missing them
			// and flash bright, so if the mask suddenly lost much of its area while the interface stayed put,
			// keep the previous mask and check again over the next frames.
			BufferedImage previous = masks.get(name);
			int covered = countCovered(mask);
			Integer before = coverage.get(name);
			boolean suddenLoss = before != null && area.equals(maskArea.get(name)) && covered < before * (1 - MAX_SUDDEN_LOSS);
			int tries = deferred.getOrDefault(name, 0);
			if (suddenLoss && previous != null && tries < MAX_DEFERRED_BUILDS)
			{
				deferred.put(name, tries + 1);
				spares.put(name, mask);
				retry = true;
				continue;
			}

			if (suddenLoss)
			{
				log.debug("{} mask lost area for {} builds, using it (coverage {} -> {})", name, tries, before, covered);
			}
			deferred.remove(name);
			coverage.put(name, covered);
			maskArea.put(name, area);
			masks.put(name, mask);
			if (previous != null)
			{
				spares.put(name, previous);
			}
		}

		if (retry)
		{
			lastBuild = 0;
		}
	}

	private void paint(Graphics2D g, Widget w, Rectangle clip, boolean root)
	{
		if (w.isSelfHidden())
		{
			return;
		}

		Rectangle b = w.getBounds();
		switch (w.getType())
		{
			case WidgetType.LAYER:
				// layers clip their children, except the root, whose children can stick out of it
				if (!root)
				{
					clip = clip.intersection(b);
				}
				break;
			case WidgetType.GRAPHIC:
				paintGraphic(g, w, b, clip);
				break;
			case WidgetType.TEXT:
				paintText(g, w, b, clip);
				break;
			case WidgetType.RECTANGLE:
				// opacity 255 is fully transparent
				if (w.getOpacity() < 255)
				{
					g.setClip(clip);
					if (w.isFilled())
					{
						g.fill(b);
					}
					else
					{
						g.drawRect(b.x, b.y, b.width - 1, b.height - 1);
					}
				}
				break;
			case WidgetType.MODEL:
				g.setClip(clip);
				g.fill(b);
				break;
		}

		if (clip.isEmpty())
		{
			return;
		}

		paintAll(g, w.getStaticChildren(), clip);
		paintAll(g, w.getDynamicChildren(), clip);
		paintAll(g, w.getNestedChildren(), clip);
	}

	private static int countCovered(BufferedImage mask)
	{
		int covered = 0;
		for (int p : ((DataBufferInt) mask.getRaster().getDataBuffer()).getData())
		{
			if (p != 0)
			{
				covered++;
			}
		}
		return covered;
	}

	private void paintAll(Graphics2D g, Widget[] children, Rectangle clip)
	{
		if (children == null)
		{
			return;
		}

		for (Widget child : children)
		{
			if (child != null)
			{
				paint(g, child, clip, false);
			}
		}
	}

	private void paintGraphic(Graphics2D g, Widget w, Rectangle b, Rectangle clip)
	{
		g.setClip(clip);

		int itemId = w.getItemId();
		if (itemId > 0)
		{
			BufferedImage item = itemSilhouette(itemId);
			if (item != null)
			{
				g.drawImage(item, b.x, b.y, null);
			}
			else
			{
				g.fill(b);
			}
			return;
		}

		if (w.getContentType() == CONTENT_MINIMAP)
		{
			g.fill(new Ellipse2D.Float(b.x, b.y, b.width, b.height));
			return;
		}

		if (w.getContentType() == CONTENT_COMPASS)
		{
			// The engine draws the rotating compass sprite cut to a round mask (the widget's own sprite),
			// centred on the widget. Resource packs can replace that mask with one bigger than the widget,
			// so use a circle the size of the mask. The mask's pixels don't carry the round shape in their
			// alpha, so it can't be used as a silhouette directly. Not clipped to its layer, as it can be
			// drawn over the minimap frame.
			g.setClip(null);
			BufferedImage mask = w.getSpriteId() >= 0 ? spriteSilhouette(w.getSpriteId(), w.getId()) : null;
			int mw = mask != null ? Math.max(b.width, mask.getWidth()) : b.width;
			int mh = mask != null ? Math.max(b.height, mask.getHeight()) : b.height;
			g.fill(new Ellipse2D.Float(b.x + (b.width - mw) / 2f, b.y + (b.height - mh) / 2f, mw, mh));
			return;
		}

		int spriteId = w.getSpriteId();
		if (spriteId >= 0)
		{
			BufferedImage sprite = spriteSilhouette(spriteId, w.getId());
			if (sprite == null)
			{
				return;
			}

			if (w.getSpriteTiling())
			{
				g.clip(b);
				for (int x = b.x; x < b.x + b.width; x += sprite.getWidth())
				{
					for (int y = b.y; y < b.y + b.height; y += sprite.getHeight())
					{
						g.drawImage(sprite, x, y, null);
					}
				}
			}
			else
			{
				g.drawImage(sprite, b.x, b.y, b.width, b.height, null);
			}
			return;
		}
	}

	private void paintText(Graphics2D g, Widget w, Rectangle b, Rectangle clip)
	{
		String text = w.getText();
		if (text == null || text.isEmpty())
		{
			return;
		}

		g.setClip(clip);

		FontTypeFace font = w.getFont();
		if (font == null)
		{
			g.fill(b);
			return;
		}

		String[] lines = text.split("<br>");
		int width = 0;
		for (String line : lines)
		{
			width = Math.max(width, font.getTextWidth(Text.removeTags(line)));
		}
		if (width <= 0)
		{
			return;
		}

		width = Math.min(width, b.width);
		int height = Math.min(b.height, lines.length * (font.getBaseline() + TEXT_DESCENT));

		int x = b.x;
		if (w.getXTextAlignment() == 1)
		{
			x += (b.width - width) / 2;
		}
		else if (w.getXTextAlignment() == 2)
		{
			x += b.width - width;
		}

		int y = b.y;
		if (w.getYTextAlignment() == 1)
		{
			y += (b.height - height) / 2;
		}
		else if (w.getYTextAlignment() == 2)
		{
			y += b.height - height;
		}

		g.fillRect(x, y, width, height);
	}

	/**
	 * Silhouette of the sprite a widget actually draws. Sprites replaced by other plugins (e.g. Resource Packs,
	 * Interface Styles) through the client's sprite overrides take precedence over the game cache.
	 *
	 * @param widgetId widget drawing the sprite, or -1
	 */
	@Nullable
	private BufferedImage spriteSilhouette(int spriteId, int widgetId)
	{
		SpritePixels override = widgetId != -1 ? client.getWidgetSpriteOverrides().get(widgetId) : null;
		if (override == null)
		{
			override = client.getSpriteOverrides().get(spriteId);
		}

		if (override != null)
		{
			// overrides are replaced with new objects when a pack changes, so cache by identity
			if (overrideSilhouettes.containsKey(override))
			{
				return overrideSilhouettes.get(override);
			}
			if (overrideSilhouettes.size() > MAX_OVERRIDE_CACHE)
			{
				overrideSilhouettes.clear();
			}
			BufferedImage silhouette = silhouette(override.toBufferedImage());
			overrideSilhouettes.put(override, silhouette);
			return silhouette;
		}

		if (spriteSilhouettes.containsKey(spriteId))
		{
			return spriteSilhouettes.get(spriteId);
		}

		BufferedImage sprite = spriteManager.getSprite(spriteId, 0);
		BufferedImage silhouette = sprite == null ? null : silhouette(sprite);
		spriteSilhouettes.put(spriteId, silhouette);
		return silhouette;
	}

	@Nullable
	private BufferedImage itemSilhouette(int itemId)
	{
		BufferedImage cached = itemSilhouettes.get(itemId);
		if (cached != null)
		{
			return cached;
		}

		BufferedImage silhouette = silhouette(itemManager.getImage(itemId));
		if (silhouette == null)
		{
			// item image not loaded yet
			return null;
		}

		itemSilhouettes.put(itemId, silhouette);
		return silhouette;
	}

	/**
	 * @return an image that is opaque black wherever the source is not fully transparent, or null if the
	 * source is entirely transparent
	 */
	@Nullable
	private static BufferedImage silhouette(BufferedImage src)
	{
		int w = src.getWidth();
		int h = src.getHeight();
		if (w <= 0 || h <= 0)
		{
			return null;
		}

		int[] pixels = src.getRGB(0, 0, w, h, null, 0, w);
		boolean any = false;
		for (int i = 0; i < pixels.length; i++)
		{
			if ((pixels[i] >>> 24) != 0)
			{
				pixels[i] = OPAQUE;
				any = true;
			}
			else
			{
				pixels[i] = 0;
			}
		}

		if (!any)
		{
			return null;
		}

		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		out.setRGB(0, 0, w, h, pixels, 0, w);
		return out;
	}
}
