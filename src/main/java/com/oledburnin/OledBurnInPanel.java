package com.oledburnin;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

class OledBurnInPanel extends PluginPanel
{
	private final OledBurnInPlugin plugin;
	private final JLabel[] titles = new JLabel[LayoutManager.SLOTS];
	private final JLabel[] statuses = new JLabel[LayoutManager.SLOTS];
	private final JButton[] applyButtons = new JButton[LayoutManager.SLOTS];
	private final JButton[] clearButtons = new JButton[LayoutManager.SLOTS];
	private int[] sizes = new int[LayoutManager.SLOTS];

	OledBurnInPanel(OledBurnInPlugin plugin)
	{
		this.plugin = plugin;

		setBorder(new EmptyBorder(10, 10, 10, 10));
		setLayout(new BorderLayout());

		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

		JLabel help = new JLabel("<html>Arrange your interfaces and overlays (hold <b>Alt</b> and drag), "
			+ "then <b>Save</b> them to a slot. Save two or three different layouts and they will be "
			+ "cycled automatically.<br><br>Timing, drift and dimming are in the plugin's settings.</html>");
		help.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		help.setAlignmentX(LEFT_ALIGNMENT);
		content.add(help);

		for (int i = 0; i < LayoutManager.SLOTS; i++)
		{
			content.add(Box.createVerticalStrut(10));
			JPanel card = createSlotCard(i + 1);
			card.setAlignmentX(LEFT_ALIGNMENT);
			content.add(card);
		}

		add(content, BorderLayout.NORTH);
		update(0, new int[]{-1, -1, -1});
	}

	private JPanel createSlotCard(int slot)
	{
		int i = slot - 1;
		JPanel card = new JPanel(new BorderLayout(0, 6));
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(new EmptyBorder(8, 8, 8, 8));

		JPanel labels = new JPanel(new GridLayout(2, 1));
		labels.setOpaque(false);
		titles[i] = new JLabel("Layout " + slot);
		titles[i].setFont(FontManager.getRunescapeBoldFont());
		statuses[i] = new JLabel();
		statuses[i].setFont(FontManager.getRunescapeSmallFont());
		labels.add(titles[i]);
		labels.add(statuses[i]);
		card.add(labels, BorderLayout.NORTH);

		JPanel buttons = new JPanel(new GridLayout(1, 3, 4, 0));
		buttons.setOpaque(false);

		JButton save = new JButton("Save");
		save.setToolTipText("Save the current position of every element to this slot");
		save.addActionListener(e ->
		{
			if (sizes[i] >= 0 && !confirm("Overwrite layout " + slot + " with the current positions?"))
			{
				return;
			}
			plugin.saveLayout(slot);
		});

		applyButtons[i] = new JButton("Apply");
		applyButtons[i].setToolTipText("Move every element to this layout now");
		applyButtons[i].addActionListener(e -> plugin.applyLayout(slot));

		clearButtons[i] = new JButton("Clear");
		clearButtons[i].setToolTipText("Delete this saved layout");
		clearButtons[i].addActionListener(e ->
		{
			if (confirm("Delete layout " + slot + "?"))
			{
				plugin.clearLayout(slot);
			}
		});

		buttons.add(save);
		buttons.add(applyButtons[i]);
		buttons.add(clearButtons[i]);
		card.add(buttons, BorderLayout.SOUTH);
		return card;
	}

	/**
	 * Must be called on the EDT.
	 *
	 * @param activeSlot 1-based active slot, 0 if none
	 * @param sizes      element count per slot, -1 if empty
	 */
	void update(int activeSlot, int[] sizes)
	{
		this.sizes = sizes;
		for (int i = 0; i < LayoutManager.SLOTS; i++)
		{
			boolean saved = sizes[i] >= 0;
			boolean active = activeSlot == i + 1;
			titles[i].setText("Layout " + (i + 1) + (active ? "  (active)" : ""));
			titles[i].setForeground(active ? ColorScheme.BRAND_ORANGE : Color.WHITE);
			statuses[i].setText(saved ? sizes[i] + " elements saved" : "Empty");
			statuses[i].setForeground(saved ? ColorScheme.LIGHT_GRAY_COLOR : ColorScheme.MEDIUM_GRAY_COLOR);
			applyButtons[i].setEnabled(saved);
			clearButtons[i].setEnabled(saved);
		}
		revalidate();
		repaint();
	}

	private boolean confirm(String message)
	{
		return JOptionPane.showConfirmDialog(this, message, "OLED Burn-in Preventer",
			JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
	}
}
