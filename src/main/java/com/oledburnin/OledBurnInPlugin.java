package com.oledburnin;

import com.google.inject.Provides;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.time.Instant;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameTick;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;

@Slf4j
@PluginDescriptor(
	name = "OLED Burn-in Preventer",
	description = "Cycles saved UI layouts, drifts UI elements and dims static UI to reduce OLED burn-in",
	tags = {"oled", "burn-in", "burn", "monitor", "screen", "dim", "layout", "overlay", "hud", "pixel shift"}
)
public class OledBurnInPlugin extends Plugin
{
	@Inject
	private ClientThread clientThread;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private OledBurnInConfig config;

	@Inject
	private LayoutManager layoutManager;

	@Inject
	private DimOverlay dimOverlay;

	@Inject
	private WidgetMasks widgetMasks;

	private OledBurnInPanel panel;
	private NavigationButton navButton;

	// only accessed on the client thread
	private Instant lastCycle;
	private Instant lastDrift;

	@Provides
	OledBurnInConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(OledBurnInConfig.class);
	}

	@Override
	protected void startUp()
	{
		layoutManager.setSelf(dimOverlay);
		overlayManager.add(dimOverlay);

		panel = new OledBurnInPanel(this);
		navButton = NavigationButton.builder()
			.tooltip("OLED Burn-in Preventer")
			.icon(createIcon())
			.priority(10)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);

		clientThread.invokeLater(() ->
		{
			lastCycle = Instant.now();
			lastDrift = Instant.now();
			layoutManager.load();
			layoutManager.refreshElements();
			updatePanel();
		});
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
		navButton = null;
		panel = null;

		clientThread.invokeLater(() ->
		{
			// put drifted elements back before removing our overlay, which also rebuilds the overlay layers
			layoutManager.shutDown();
			overlayManager.remove(dimOverlay);
			widgetMasks.clear();
		});
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		layoutManager.refreshElements();

		Instant now = Instant.now();
		if (config.cycleLayouts() && lastCycle != null
			&& Duration.between(lastCycle, now).toMinutes() >= config.cycleIntervalMinutes())
		{
			lastCycle = now;
			int next = layoutManager.nextSlot();
			if (next != 0)
			{
				layoutManager.applyLayout(next);
				updatePanel();
			}
		}

		if (config.driftEnabled() && lastDrift != null
			&& Duration.between(lastDrift, now).getSeconds() >= config.driftIntervalSeconds())
		{
			lastDrift = now;
			layoutManager.driftStep();
		}
	}

	@Subscribe
	public void onBeforeRender(BeforeRender event)
	{
		layoutManager.onBeforeRender();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!OledBurnInConfig.GROUP.equals(event.getGroup()))
		{
			return;
		}

		if ("driftEnabled".equals(event.getKey()) && !config.driftEnabled())
		{
			clientThread.invokeLater(layoutManager::resetDrift);
		}
		else if ("driftUnmoved".equals(event.getKey()) || "driftRadius".equals(event.getKey())
			|| "driftExcludeInventory".equals(event.getKey()) || "excludedElements".equals(event.getKey()))
		{
			// start again from the undrifted positions with the new settings
			clientThread.invokeLater(layoutManager::resetDrift);
		}
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		clientThread.invokeLater(() ->
		{
			layoutManager.onProfileChanged();
			updatePanel();
		});
	}

	void saveLayout(int slot)
	{
		clientThread.invokeLater(() ->
		{
			layoutManager.saveLayout(slot);
			lastCycle = Instant.now();
			updatePanel();
		});
	}

	void applyLayout(int slot)
	{
		clientThread.invokeLater(() ->
		{
			layoutManager.applyLayout(slot);
			lastCycle = Instant.now();
			updatePanel();
		});
	}

	void clearLayout(int slot)
	{
		clientThread.invokeLater(() ->
		{
			layoutManager.clearLayout(slot);
			updatePanel();
		});
	}

	/**
	 * Must be called on the client thread
	 */
	private void updatePanel()
	{
		int active = layoutManager.getActiveSlot();
		int[] sizes = layoutManager.getSlotSizes();
		OledBurnInPanel p = panel;
		if (p != null)
		{
			SwingUtilities.invokeLater(() -> p.update(active, sizes));
		}
	}

	/**
	 * A small monitor icon, drawn at runtime so the plugin ships no image assets
	 */
	private static BufferedImage createIcon()
	{
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(new Color(200, 200, 200));
		g.setStroke(new BasicStroke(1.5f));
		g.drawRoundRect(1, 2, 14, 9, 2, 2);
		g.fillRect(7, 11, 2, 2);
		g.fillRect(4, 13, 8, 1);
		g.setColor(new Color(255, 152, 31));
		g.fillRect(4, 5, 4, 3);
		g.dispose();
		return image;
	}
}
