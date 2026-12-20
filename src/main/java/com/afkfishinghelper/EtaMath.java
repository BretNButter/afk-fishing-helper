package com.afkfishinghelper;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Experience;
import net.runelite.api.Item;

/**
 * Pure, client-free estimation maths, kept separate so it can be unit-tested
 * without a game client.
 *
 * <p>Fishing has no fixed lifetime like the Gemstone Crab (whose HP bar drains
 * on a ~10 minute schedule), so every estimate here is measured from the
 * current session: catches, XP gained and inventory slots used since the
 * session started, divided by the elapsed session time.</p>
 */
final class EtaMath
{
	private EtaMath()
	{
	}

	/**
	 * Minutes until {@code remainingAmount} is consumed at
	 * {@code ratePerHour}, or {@code null} when there is no usable rate yet
	 * (no time measured, or a zero/negative rate).
	 */
	static Double minutesRemaining(double remainingAmount, double ratePerHour)
	{
		if (remainingAmount < 0 || ratePerHour <= 0 || Double.isNaN(ratePerHour))
		{
			return null;
		}
		if (remainingAmount == 0)
		{
			return 0.0;
		}
		return remainingAmount / (ratePerHour / 60.0);
	}

	/**
	 * XP still needed to reach the next real level, or 0 at the maximum
	 * virtual level (126).
	 */
	static int xpToNextLevel(int currentXp, int currentLevel)
	{
		if (currentLevel >= Experience.MAX_VIRT_LEVEL)
		{
			return 0;
		}
		return Math.max(0, Experience.getXpForLevel(currentLevel + 1) - currentXp);
	}

	/**
	 * Heuristic for "the player is dropping what they catch" (Barbarian
	 * fishing, aerial fishing, ...): catches are happening but the inventory
	 * is not filling. In that case a time-to-full estimate is meaningless.
	 */
	static boolean droppingLikely(int catches, int slotsUsed, long elapsedSeconds)
	{
		return catches >= 10 && elapsedSeconds >= 60 && slotsUsed <= 0;
	}

	/**
	 * Formats a duration in minutes as {@code 45s}, {@code 12:34} or
	 * {@code 1:05:20} (h:mm:ss).
	 */
	static String formatDuration(double minutes)
	{
		if (minutes < 0)
		{
			minutes = 0;
		}
		if (minutes < 1.0)
		{
			return String.format("%.0fs", minutes * 60.0);
		}
		long totalSeconds = Math.round(minutes * 60.0);
		if (totalSeconds < 3600)
		{
			return String.format("%d:%02d", totalSeconds / 60, totalSeconds % 60);
		}
		return String.format("%d:%02d:%02d", totalSeconds / 3600, (totalSeconds % 3600) / 60, totalSeconds % 60);
	}

	/**
	 * Rectangles covering a {@code width x height} canvas with a
	 * rectangular hole (e.g. the inventory panel) left undimmed.
	 * Returns one full-canvas rectangle when there is no hole, and
	 * no rectangles when the hole covers everything.
	 */
	static Rectangle[] washRects(int width, int height, Rectangle hole)
	{
		List<Rectangle> rects = new ArrayList<>();
		if (width <= 0 || height <= 0)
		{
			return rects.toArray(new Rectangle[0]);
		}
		if (hole == null || hole.width <= 0 || hole.height <= 0)
		{
			rects.add(new Rectangle(0, 0, width, height));
			return rects.toArray(new Rectangle[0]);
		}
		int x = Math.max(0, hole.x);
		int y = Math.max(0, hole.y);
		int right = Math.min(width, hole.x + hole.width);
		int bottom = Math.min(height, hole.y + hole.height);
		if (right <= x || bottom <= y)
		{
			// Hole lies entirely outside the canvas.
			rects.add(new Rectangle(0, 0, width, height));
			return rects.toArray(new Rectangle[0]);
		}
		if (y > 0)
		{
			rects.add(new Rectangle(0, 0, width, y));
		}
		if (bottom < height)
		{
			rects.add(new Rectangle(0, bottom, width, height - bottom));
		}
		if (x > 0)
		{
			rects.add(new Rectangle(0, y, x, bottom - y));
		}
		if (right < width)
		{
			rects.add(new Rectangle(right, y, width - right, bottom - y));
		}
		return rects.toArray(new Rectangle[0]);
	}

	/**
	 * Free slots in a slot-by-slot inventory snapshot. A slot is free
	 * when it is {@code null} or holds id -1; a stack (quantity &gt; 1)
	 * still occupies exactly one slot. Counting slots directly avoids
	 * relying on {@code ItemContainer.size()}/{@code count()}, whose
	 * meaning is ambiguous in practice.
	 */
	static int freeSlotsFromSlotItems(Item[] slotItems)
	{
		if (slotItems == null)
		{
			return -1;
		}
		int filled = 0;
		for (Item item : slotItems)
		{
			if (item != null && item.getId() != -1)
			{
				filled++;
			}
		}
		return Math.max(0, slotItems.length - filled);
	}

	/**
	 * Formats a rate such as 1,234/hr without locale-dependent grouping quirks.
	 */
	static String formatRate(double perHour)
	{
		if (Double.isNaN(perHour) || perHour <= 0)
		{
			return "—";
		}
		return String.format("%,d", Math.round(perHour));
	}
}
