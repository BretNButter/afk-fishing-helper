package com.afkfishinghelper;

import org.junit.Test;

import static com.afkfishinghelper.FishingActivity.Activity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class FishingActivityTest
{
	@Test
	public void parseCatchExtractsFishName()
	{
		assertEquals("leaping salmon", FishingActivity.parseCatch("You catch a leaping salmon."));
		assertEquals("shrimps", FishingActivity.parseCatch("You catch some shrimps."));
		assertEquals("shark", FishingActivity.parseCatch("You catch a raw shark."));
		assertEquals("karambwanji", FishingActivity.parseCatch("You catch some karambwanji."));
		assertNull(FishingActivity.parseCatch("You cast out your line..."));
		assertNull(FishingActivity.parseCatch(null));
	}

	@Test
	public void classifyCoversMainMethods()
	{
		assertEquals(Activity.BARBARIAN, FishingActivity.classify("leaping trout"));
		assertEquals(Activity.BARBARIAN, FishingActivity.classify("leaping sturgeon"));
		assertEquals(Activity.AERIAL, FishingActivity.classify("common tench"));
		assertEquals(Activity.AERIAL, FishingActivity.classify("greater siren"));
		assertEquals(Activity.KARAMBWAN, FishingActivity.classify("karambwan"));
		assertEquals(Activity.LEECHFIN, FishingActivity.classify("leechfin"));
		assertEquals(Activity.CRYSTAL, FishingActivity.classify("lava eel"));
		assertEquals(Activity.HARPOON, FishingActivity.classify("shark"));
		assertEquals(Activity.HARPOON, FishingActivity.classify("harpoonfish"));
		assertEquals(Activity.LANTERN, FishingActivity.classify("jumbo squid"));
		assertEquals(Activity.FLY, FishingActivity.classify("trout"));
		assertEquals(Activity.FLY, FishingActivity.classify("infernal eel"));
		assertEquals(Activity.NET, FishingActivity.classify("monkfish"));
		assertEquals(Activity.NET, FishingActivity.classify("minnow"));
		assertEquals(Activity.POT, FishingActivity.classify("lobster"));
		assertEquals(Activity.POT, FishingActivity.classify("octopus"));
		assertEquals(Activity.OTHER, FishingActivity.classify("something new"));
		assertEquals(Activity.OTHER, FishingActivity.classify(null));
	}
}
