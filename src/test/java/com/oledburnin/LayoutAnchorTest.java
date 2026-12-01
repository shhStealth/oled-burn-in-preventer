package com.oledburnin;

import static org.junit.Assert.assertEquals;
import java.awt.Dimension;
import java.awt.Point;
import org.junit.Test;

public class LayoutAnchorTest
{
	private static SavedLayout layout(int w, int h)
	{
		SavedLayout l = new SavedLayout();
		l.canvasWidth = w;
		l.canvasHeight = h;
		return l;
	}

	private static SavedLayout.Element element(int x, int y, int w, int h)
	{
		SavedLayout.Element e = new SavedLayout.Element();
		e.manual = true;
		e.onScreen = true;
		e.x = x;
		e.y = y;
		e.width = w;
		e.height = h;
		return e;
	}

	@Test
	public void sameCanvasKeepsPosition()
	{
		Point p = LayoutManager.anchor(element(100, 50, 40, 40), layout(1920, 1080), new Dimension(1920, 1080));
		assertEquals(new Point(100, 50), p);
	}

	@Test
	public void topLeftElementStaysTopLeftOnResize()
	{
		Point p = LayoutManager.anchor(element(10, 20, 40, 40), layout(1920, 1080), new Dimension(1280, 720));
		assertEquals(new Point(10, 20), p);
	}

	@Test
	public void bottomRightElementKeepsEdgeDistanceOnResize()
	{
		// 100px from the right edge, 80px from the bottom
		Point p = LayoutManager.anchor(element(1780, 960, 40, 40), layout(1920, 1080), new Dimension(1280, 720));
		assertEquals(new Point(1140, 600), p);
	}

	@Test
	public void clampsOnScreen()
	{
		Point p = LayoutManager.anchor(element(900, 10, 300, 40), layout(1000, 800), new Dimension(1000, 800));
		assertEquals(new Point(700, 10), p);
	}
}
