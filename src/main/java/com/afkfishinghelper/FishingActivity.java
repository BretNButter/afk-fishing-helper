package com.afkfishinghelper;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fishing activity classification, used to decide whether the overlay
 * should be active. Classification is by fish caught (from the
 * "You catch ..." chat message), with location overrides for
 * minigames, raids and drift-net fishing handled by the plugin.
 *
 * <p>Kept client-free so the mapping can be unit-tested.</p>
 */
final class FishingActivity
{
	enum Activity
	{
		MINIGAME,
		RAID,
		BARBARIAN,
		AERIAL,
		DRIFT_NET,
		HARPOON,
		FLY,
		NET,
		POT,
		KARAMBWAN,
		LEECHFIN,
		CRYSTAL,
		LANTERN,
		OTHER
	}

	private static final Pattern CATCH_PATTERN = Pattern.compile(
		"You catch (?:a|an|some) ([^.]+)\\.|You catch .* Karambwanji");

	private FishingActivity()
	{
	}

	/**
	 * Extracts the normalised fish name from a catch message, e.g.
	 * "leaping salmon" or "shrimps", or {@code null} if the message
	 * is not a catch.
	 */
	static String parseCatch(String message)
	{
		if (message == null)
		{
			return null;
		}
		Matcher matcher = CATCH_PATTERN.matcher(message);
		if (!matcher.find())
		{
			return null;
		}
		if (matcher.group(1) == null)
		{
			// The Karambwanji alternative matched.
			return "karambwanji";
		}
		String fish = matcher.group(1).trim().toLowerCase();
		if (fish.startsWith("raw "))
		{
			fish = fish.substring(4);
		}
		return fish;
	}

	/** Classifies a normalised fish name into an activity. */
	static Activity classify(String fish)
	{
		if (fish == null)
		{
			return Activity.OTHER;
		}
		switch (fish)
		{
			// Barbarian (heavy rod) fishing.
			case "leaping salmon":
			case "leaping trout":
			case "leaping sturgeon":
				return Activity.BARBARIAN;
			// Aerial fishing at Lake Molch.
			case "bluegill":
			case "common tench":
			case "mottled eel":
			case "greater siren":
			case "golden tench":
				return Activity.AERIAL;
			// Karambwan.
			case "karambwan":
			case "karambwanji":
				return Activity.KARAMBWAN;
			// Leechfin and crystal harpoon.
			case "leechfin":
				return Activity.LEECHFIN;
			case "lava eel":
				return Activity.CRYSTAL;
			// Harpoon (also barehanded barbarian, but the harpoon
			// toggle covers both catch styles).
			case "harpoonfish":
			case "shark":
			case "swordfish":
			case "tuna":
			case "manta ray":
			case "sea turtle":
				return Activity.HARPOON;
			// Lantern harpooning (Sailing).
			case "swordtip squid":
			case "jumbo squid":
				return Activity.LANTERN;
			// Rod / bait and fly fishing.
			case "trout":
			case "salmon":
			case "rainbow fish":
			case "pike":
			case "perch":
			case "bass":
			case "catfish":
			case "sturgeon":
			case "sacred eel":
			case "infernal eel":
			case "slimy eel":
			case "cave eel":
			case "anglerfish":
				return Activity.FLY;
			// Small and big nets.
			case "monkfish":
			case "shrimps":
			case "shrimp":
			case "anchovies":
			case "anchovy":
			case "herring":
			case "sardines":
			case "sardine":
			case "minnow":
			case "minnows":
				return Activity.NET;
			// Pots.
			case "lobster":
			case "octopus":
				return Activity.POT;
			default:
				return Activity.OTHER;
		}
	}
}
