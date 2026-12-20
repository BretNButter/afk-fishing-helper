package com.afkfishinghelper;

import java.awt.Rectangle;
import net.runelite.api.Experience;
import net.runelite.api.Item;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class EtaMathTest
{
	@Test
	public void minutesRemainingUsesHourlyRate()
	{
		// 14 free slots at 28 slots/hr = 30 minutes.
		assertEquals(Double.valueOf(30.0), EtaMath.minutesRemaining(14, 28));
	}

	@Test
	public void minutesRemainingIsNullWithoutRate()
	{
		assertNull(EtaMath.minutesRemaining(10, Double.NaN));
		assertNull(EtaMath.minutesRemaining(10, 0));
		assertNull(EtaMath.minutesRemaining(10, -5));
		assertEquals(Double.valueOf(0.0), EtaMath.minutesRemaining(0, 100));
	}

	@Test
	public void xpToNextLevelUsesExperienceTable()
	{
		assertEquals(Experience.getXpForLevel(2) - 0, EtaMath.xpToNextLevel(0, 1));
		assertEquals(0, EtaMath.xpToNextLevel(Experience.MAX_SKILL_XP, Experience.MAX_VIRT_LEVEL));
	}

	@Test
	public void droppingLikelyNeedsCatchesAndNoInventoryGrowth()
	{
		assertTrue(EtaMath.droppingLikely(10, 0, 60));
		assertFalse(EtaMath.droppingLikely(9, 0, 60));
		assertFalse(EtaMath.droppingLikely(20, 1, 60));
		assertFalse(EtaMath.droppingLikely(20, 0, 59));
	}

	@Test
	public void freeSlotsFromSlotItemsCountsSlotsNotQuantities()
	{
		// null and id -1 are empty; a stack of 100 is still one slot.
		Item[] slots = {null, new Item(-1, 0), new Item(123, 100), new Item(456, 1)};
		assertEquals(2, EtaMath.freeSlotsFromSlotItems(slots));
		assertEquals(-1, EtaMath.freeSlotsFromSlotItems(null));
		assertEquals(0, EtaMath.freeSlotsFromSlotItems(new Item[]{new Item(1, 1)}));
	}

	@Test
	public void washRectsWithoutHoleCoversWholeCanvas()
	{
		Rectangle[] rects = EtaMath.washRects(800, 600, null);
		assertEquals(1, rects.length);
		assertEquals(new Rectangle(0, 0, 800, 600), rects[0]);
	}

	@Test
	public void washRectsWithHoleLeavesHoleUndimmed()
	{
		Rectangle[] rects = EtaMath.washRects(800, 600, new Rectangle(600, 100, 200, 400));
		int covered = 0;
		for (Rectangle rect : rects)
		{
			assertFalse(rect.intersects(new Rectangle(600, 100, 200, 400)));
			covered += rect.width * rect.height;
		}
		// Whole canvas minus the hole.
		assertEquals(800 * 600 - 200 * 400, covered);
	}

	@Test
	public void washRectsWithHoleCoveringCanvasReturnsNothing()
	{
		assertEquals(0, EtaMath.washRects(800, 600, new Rectangle(0, 0, 800, 600)).length);
		assertEquals(0, EtaMath.washRects(0, 600, null).length);
	}

	@Test
	public void formatRateGroupsThousandsAndHandlesMissingRates()
	{
		// Math.round() returns a long, so this must use %d, not %f.
		assertEquals("1,234", EtaMath.formatRate(1234.4));
		assertEquals("45", EtaMath.formatRate(45.2));
		assertEquals("\u2014", EtaMath.formatRate(Double.NaN));
		assertEquals("\u2014", EtaMath.formatRate(0));
	}

	@Test
	public void formatDurationCoversSecondsMinutesAndHours()
	{
		assertEquals("30s", EtaMath.formatDuration(0.5));
		assertEquals("12:34", EtaMath.formatDuration(12.5667));
		assertEquals("1:05:20", EtaMath.formatDuration(65.3333));
	}
}
