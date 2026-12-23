package com.afkfishinghelper;

import java.awt.Color;
import java.awt.Font;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

@ConfigGroup("afkfishinghelper")
public interface AfkFishingHelperConfig extends Config
{
	@ConfigSection(
		name = "Display",
		description = "Configure what information to display",
		position = 0
	)
	String displaySection = "display";

	@ConfigSection(
		name = "Appearance",
		description = "Configure overlay appearance",
		position = 1
	)
	String appearanceSection = "appearance";

	@ConfigSection(
		name = "Font",
		description = "Configure text font settings",
		position = 2
	)
	String fontSection = "font";

	@ConfigSection(
		name = "Alerts",
		description = "Configure low-inventory alerts",
		position = 3
	)
	String alertSection = "alerts";

	@ConfigSection(
		name = "Timing",
		description = "Configure overlay timing",
		position = 4
	)
	String timingSection = "timing";

	@ConfigSection(
		name = "Goals",
		description = "Configure the XP goal used for time-remaining estimates",
		position = 5
	)
	String goalsSection = "goals";

	@ConfigItem(
		keyName = "displayMode",
		name = "Display Mode",
		description = "Which time-remaining estimate to show in the main line",
		section = displaySection,
		position = 0
	)
	default DisplayMode displayMode()
	{
		return DisplayMode.XP_GOAL;
	}

	@ConfigItem(
		keyName = "enableFishBarrel",
		name = "Count fish barrel capacity",
		description = "Add up to 28 extra slots for a carried fish barrel or worn fish sack barrel. The barrel only fills while open; its fill is estimated from catches, as the barrel contents are not readable.",
		section = displaySection,
		position = 1
	)
	default boolean enableFishBarrel()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showOverlayText",
		name = "Show overlay text",
		description = "Show the estimate text over the dimmed screen. Turn off for no text at all - just the grey wash (and flashes, if enabled).",
		section = displaySection,
		position = 3
	)
	default boolean showOverlayText()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showSecondaryLine",
		name = "Show secondary line",
		description = "Show catches/hr, XP/hr, elapsed time and free inventory slots under the main line",
		section = displaySection,
		position = 2
	)
	default boolean showSecondaryLine()
	{
		return true;
	}

	@ConfigItem(
		keyName = "overlayColor",
		name = "Overlay Color",
		description = "Color of the distraction overlay. Grey by default, like a dimmed screen.",
		section = appearanceSection,
		position = 0
	)
	default Color overlayColor()
	{
		return new Color(128, 128, 128);
	}

	@ConfigItem(
		keyName = "overlayOpacity",
		name = "Overlay Opacity",
		description = "Opacity of the distraction overlay (0-255)",
		section = appearanceSection,
		position = 1
	)
	@Range(min = 0, max = 255)
	default int overlayOpacity()
	{
		return 180;
	}

	@ConfigItem(
		keyName = "keepInventoryVisible",
		name = "Keep inventory visible",
		description = "Don't dim the inventory panel while fishing, so you can see and use your inventory. Turn off to dim the whole screen.",
		section = appearanceSection,
		position = 2
	)
	default boolean keepInventoryVisible()
	{
		return true;
	}

	@ConfigItem(
		keyName = "fontFamily",
		name = "Font Family",
		description = "Font family for the overlay text",
		section = fontSection,
		position = 0
	)
	default FontFamily fontFamily()
	{
		return FontFamily.SANS_SERIF;
	}

	@ConfigItem(
		keyName = "fontSize",
		name = "Font Size",
		description = "Size of the overlay text",
		section = fontSection,
		position = 1
	)
	@Range(min = 12, max = 200)
	default int fontSize()
	{
		return 36;
	}

	@ConfigItem(
		keyName = "fontColor",
		name = "Font Color",
		description = "Color of the overlay text",
		section = fontSection,
		position = 2
	)
	default Color fontColor()
	{
		return Color.WHITE;
	}

	@ConfigItem(
		keyName = "fontStyle",
		name = "Font Style",
		description = "Style of the overlay text",
		section = fontSection,
		position = 3
	)
	default FontStyle fontStyle()
	{
		return FontStyle.BOLD;
	}

	@ConfigItem(
		keyName = "enableLowInventoryFlash",
		name = "Enable Low Inventory Flash",
		description = "Flash the text when your inventory is close to full",
		section = alertSection,
		position = 0
	)
	default boolean enableLowInventoryFlash()
	{
		return true;
	}

	@ConfigItem(
		keyName = "lowInventoryThreshold",
		name = "Low Inventory Threshold",
		description = "Start flashing when free inventory slots fall to this number or below",
		section = alertSection,
		position = 1
	)
	@Range(min = 1, max = 10)
	default int lowInventoryThreshold()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "enableSpotGoneFlash",
		name = "Enable Spot Gone Flash",
		description = "Flash the whole screen when the fishing spot you are at disappears or moves away",
		section = alertSection,
		position = 2
	)
	default boolean enableSpotGoneFlash()
	{
		return false;
	}

	@ConfigItem(
		keyName = "spotFlashDuration",
		name = "Flash Duration (seconds)",
		description = "How long to flash the screen when a fishing spot disappears or moves away, or when your inventory fills",
		section = alertSection,
		position = 3
	)
	@Range(min = 1, max = 30)
	default int spotFlashDuration()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "spotFlashColor",
		name = "Flash Color",
		description = "Color of the full-screen flash when a fishing spot disappears or moves away, or when your inventory fills",
		section = alertSection,
		position = 4
	)
	default Color spotFlashColor()
	{
		return Color.RED;
	}

	@ConfigItem(
		keyName = "spotFlashOpacity",
		name = "Flash Opacity",
		description = "Opacity of the full-screen flash when a fishing spot disappears or moves away, or when your inventory fills (0-255)",
		section = alertSection,
		position = 5
	)
	@Range(min = 0, max = 255)
	default int spotFlashOpacity()
	{
		return 75;
	}

	@ConfigItem(
		keyName = "enableInventoryFullFlash",
		name = "Enable Inventory Full Flash",
		description = "Flash the whole screen when your inventory (and open fish barrel) fills. Uses the flash duration, color and opacity above.",
		section = alertSection,
		position = 6
	)
	default boolean enableInventoryFullFlash()
	{
		return false;
	}

	@ConfigItem(
		keyName = "activationDelay",
		name = "Activation Delay",
		description = "Seconds to wait after fishing starts before showing the overlay",
		section = timingSection,
		position = 0
	)
	@Range(min = 0, max = 30)
	default int activationDelay()
	{
		return 3;
	}

	@ConfigItem(
		keyName = "hideDelay",
		name = "Hide Delay",
		description = "Seconds to wait after losing the fishing spot before hiding the overlay. Bridges brief target flickers; a full inventory hides immediately instead.",
		section = timingSection,
		position = 1
	)
	@Range(min = 0, max = 30)
	default int hideDelay()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "sessionResetMinutes",
		name = "Session Reset (minutes)",
		description = "Reset catch/XP counters after this long without a catch. Estimates are measured from the session start, so they take a few catches to stabilise.",
		section = timingSection,
		position = 2
	)
	@Range(min = 1, max = 60)
	default int sessionResetMinutes()
	{
		return 5;
	}

	@ConfigItem(
		keyName = "xpGoal",
		name = "XP Goal (session gain)",
		description = "XP gained in the current session to aim for, used by the XP Goal display mode",
		section = goalsSection,
		position = 0
	)
	@Range(min = 1000, max = 200000000)
	default int xpGoal()
	{
		return 50000;
	}

	enum DisplayMode
	{
		TIME_TO_FULL("Time to Full Inventory"),
		TIME_TO_NEXT_LEVEL("Time to Next Level"),
		XP_GOAL("Time to XP Goal"),
		ALL("All Estimates");

		private final String name;

		DisplayMode(String name)
		{
			this.name = name;
		}

		@Override
		public String toString()
		{
			return name;
		}
	}

	enum FontFamily
	{
		SANS_SERIF("Sans Serif"),
		SERIF("Serif"),
		MONOSPACED("Monospaced"),
		DIALOG("Dialog"),
		DIALOG_INPUT("Dialog Input");

		private final String name;

		FontFamily(String name)
		{
			this.name = name;
		}

		@Override
		public String toString()
		{
			return name;
		}

		public String getJavaFontName()
		{
			switch (this)
			{
				case SANS_SERIF:
					return Font.SANS_SERIF;
				case SERIF:
					return Font.SERIF;
				case MONOSPACED:
					return Font.MONOSPACED;
				case DIALOG:
					return Font.DIALOG;
				case DIALOG_INPUT:
					return Font.DIALOG_INPUT;
				default:
					return Font.SANS_SERIF;
			}
		}
	}

	enum FontStyle
	{
		PLAIN("Plain"),
		BOLD("Bold"),
		ITALIC("Italic"),
		BOLD_ITALIC("Bold Italic");

		private final String name;

		FontStyle(String name)
		{
			this.name = name;
		}

		@Override
		public String toString()
		{
			return name;
		}

		public int getJavaFontStyle()
		{
			switch (this)
			{
				case PLAIN:
					return Font.PLAIN;
				case BOLD:
					return Font.BOLD;
				case ITALIC:
					return Font.ITALIC;
				case BOLD_ITALIC:
					return Font.BOLD | Font.ITALIC;
				default:
					return Font.PLAIN;
			}
		}
	}
}
