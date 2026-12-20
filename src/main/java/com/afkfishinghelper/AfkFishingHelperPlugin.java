package com.afkfishinghelper;

import com.google.common.collect.ImmutableSet;
import com.google.inject.Provides;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.regex.Pattern;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Actor;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.InventoryID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.ItemID;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.InteractingChanged;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.AnimationID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;

/**
 * Greys the screen while fishing (the AFK Crab Helper idea, for fishing)
 * and estimates how long until the inventory fills, the next level, or a
 * configured XP goal — measured live from the current session.
 *
 * <p>Display-only: it never clicks, moves, or interacts with the game.</p>
 */
@Slf4j
@PluginDescriptor(
	name = "AFK Fishing Helper",
	description = "Greys the screen while fishing and estimates time to a full inventory, next level, or XP goal",
	tags = {"afk", "fishing", "training", "overlay", "distraction", "timer"}
)
public class AfkFishingHelperPlugin extends Plugin
{
	// Same animation set the core Fishing plugin uses to recognise fishing.
	private static final Set<Integer> FISHING_ANIMATIONS = ImmutableSet.of(
		AnimationID.HUMAN_HARPOON_BARBED,
		AnimationID.BRUT_PLAYER_HAND_FISHING_END_BLANK,
		AnimationID.BRUT_PLAYER_HAND_FISHING_END_SHARK_2,
		AnimationID.BRUT_PLAYER_HAND_FISHING_END_SHARK_1,
		AnimationID.BRUT_PLAYER_HAND_FISHING_END_SWORDFISH_1,
		AnimationID.BRUT_PLAYER_HAND_FISHING_END_SWORDFISH_2,
		AnimationID.BRUT_PLAYER_HAND_FISHING_END_TUNA_1,
		AnimationID.BRUT_PLAYER_HAND_FISHING_END_TUNA_2,
		AnimationID.BRUT_PLAYER_HAND_FISHING_START,
		AnimationID.BRUT_PLAYER_HAND_FISHING_READY,
		AnimationID.HUMAN_LARGENET,
		AnimationID.HUMAN_LOBSTER,
		AnimationID.HUMAN_HARPOON_CRYSTAL,
		AnimationID.HUMAN_HARPOON_DRAGON,
		AnimationID.HUMAN_HARPOON_TRAILBLAZER_NO_INFERNAL,
		AnimationID.HUMAN_HARPOON,
		AnimationID.HUMAN_HARPOON_INFERNAL,
		AnimationID.HUMAN_HARPOON_TRAILBLAZER,
		AnimationID.HUMAN_HARPOON_TRAILBLAZER_RELOADED,
		AnimationID.HUMAN_HARPOON_LEAGUE_TRAILBLAZER,
		AnimationID.HUMAN_HARPOON_TRAILBLAZER_RELOADED_NO_INFERNAL,
		AnimationID.HUMAN_OCTOPUS_POT,
		AnimationID.HUMAN_SMALLNET,
		AnimationID.HUMAN_FISHING_CASTING,
		AnimationID.HUMAN_FISH_ONSPOT,
		AnimationID.HUMAN_FISHING_CASTING_PEARL,
		AnimationID.HUMAN_FISHING_CASTING_PEARL_FLY,
		AnimationID.HUMAN_FISHING_CASTING_PEARL_BRUT,
		AnimationID.HUMAN_FISH_ONSPOT_PEARL,
		AnimationID.HUMAN_FISH_ONSPOT_PEARL_FLY,
		AnimationID.HUMAN_FISH_ONSPOT_PEARL_BRUT,
		AnimationID.HUMAN_FISHING_CASTING_PEARL_OILY,
		AnimationID.HUMAN_FISHING_ONSPOT_BRUT
	);

	// Same catch pattern the core Fishing plugin uses.
	private static final Pattern FISHING_CATCH_REGEX = Pattern.compile(
		"You catch (?:a|an|some) |Your cormorant returns with its catch\\.|You catch .* Karambwanji");

	private static final int MIN_SESSION_SECONDS = 30;

	// Fish barrel (25582) and its open form (25584), plus the equipable
	// fish sack barrel (25585) and its open form (25587, cape slot).
	// All four hold a shared pool of up to 28 raw fish, and only fill
	// while open. The barrel's contents are not readable via the API,
	// so fill is tracked from catches vs. inventory changes (see
	// trackBarrelFill). Plain fish sack (22838) stores nothing by itself.
	private static final Set<Integer> BARREL_IDS = ImmutableSet.of(
		ItemID.FISH_BARREL, ItemID.OPEN_FISH_BARREL,
		ItemID.FISH_SACK_BARREL, ItemID.OPEN_FISH_SACK_BARREL);
	private static final Set<Integer> OPEN_BARREL_IDS = ImmutableSet.of(
		ItemID.OPEN_FISH_BARREL, ItemID.OPEN_FISH_SACK_BARREL);
	private static final int BARREL_CAPACITY = 28;

	@Inject
	private Client client;

	@Inject
	private AfkFishingHelperConfig config;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private AfkFishingHelperOverlay overlay;

	private boolean fishing;
	private long lastFishingTime;
	private long overlayStartTime;
	private Instant lastCatchTime;

	// Session counters, reset after sessionResetMinutes without a catch.
	private Instant sessionStartTime;
	private int sessionStartXp;
	private int sessionStartFreeSlots;
	private int catches;
	private int lastSeenFishingXp = -1;

	// Fish barrel fill for this session (0-28). The barrel only fills
	// while open, so this is only ever increased when it is open.
	private int barrelFishCount;
	private int lastSeenCatches;
	private int lastSeenFreeSlots = -1;

	@Override
	protected void startUp() throws Exception
	{
		overlayManager.add(overlay);
		log.info("AFK Fishing Helper started!");
	}

	@Override
	protected void shutDown() throws Exception
	{
		overlayManager.remove(overlay);
		resetAll();
		log.info("AFK Fishing Helper stopped!");
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGIN_SCREEN
			|| event.getGameState() == GameState.CONNECTION_LOST)
		{
			resetAll();
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		Player localPlayer = client.getLocalPlayer();
		if (localPlayer == null)
		{
			return;
		}

		boolean animating = FISHING_ANIMATIONS.contains(localPlayer.getAnimation());
		if (animating)
		{
			lastFishingTime = System.currentTimeMillis();
		}

		boolean nowFishing = animating
			|| (lastFishingTime > 0
				&& System.currentTimeMillis() - lastFishingTime <= config.hideDelay() * 1000L);

		if (nowFishing && !fishing)
		{
			overlayStartTime = System.currentTimeMillis();
		}
		fishing = nowFishing;

		trackBarrelFill();

		// End a stale session once we have been idle for the reset window.
		if (!fishing && lastCatchTime != null
			&& Duration.between(lastCatchTime, Instant.now()).toMinutes() >= config.sessionResetMinutes())
		{
			resetSession();
		}
	}

	@Subscribe
	public void onInteractingChanged(InteractingChanged event)
	{
		// Between casts the animation stops but the spot is still targeted.
		if (event.getSource() != client.getLocalPlayer())
		{
			return;
		}
		Actor target = event.getTarget();
		if (target != null && target.getName() != null && target.getName().contains("Fishing spot"))
		{
			lastFishingTime = System.currentTimeMillis();
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (event.getType() != ChatMessageType.GAMEMESSAGE || event.getMessage() == null)
		{
			return;
		}
		if (!FISHING_CATCH_REGEX.matcher(event.getMessage()).find())
		{
			return;
		}
		ensureSession();
		catches++;
		lastCatchTime = Instant.now();
		lastFishingTime = System.currentTimeMillis();
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		if (event.getSkill() != Skill.FISHING || event.getXp() <= lastSeenFishingXp)
		{
			return;
		}
		lastSeenFishingXp = event.getXp();
		ensureSession();
		lastCatchTime = Instant.now();
		lastFishingTime = System.currentTimeMillis();
	}

	private void ensureSession()
	{
		if (sessionStartTime != null)
		{
			return;
		}
		sessionStartTime = Instant.now();
		sessionStartXp = client.getSkillExperience(Skill.FISHING);
		int free = freeSlots();
		sessionStartFreeSlots = free >= 0 ? free : 28;
		barrelFishCount = 0;
		lastSeenCatches = catches;
		lastSeenFreeSlots = sessionStartFreeSlots;
	}

	private void resetSession()
	{
		sessionStartTime = null;
		sessionStartXp = 0;
		sessionStartFreeSlots = 0;
		catches = 0;
		barrelFishCount = 0;
		lastSeenCatches = 0;
		lastSeenFreeSlots = -1;
		lastCatchTime = null;
		lastSeenFishingXp = -1;
	}

	private void resetAll()
	{
		fishing = false;
		lastFishingTime = 0;
		overlayStartTime = 0;
		resetSession();
	}

	// -- Overlay-facing API ---------------------------------------------------

	public boolean isShowingOverlay()
	{
		if (!fishing)
		{
			return false;
		}
		return System.currentTimeMillis() - overlayStartTime >= config.activationDelay() * 1000L;
	}

	public boolean shouldFlash()
	{
		if (!config.enableLowInventoryFlash() || !fishing)
		{
			return false;
		}
		int remaining = totalRemainingSlots();
		return remaining >= 0 && remaining <= config.lowInventoryThreshold();
	}

	public String getPrimaryText()
	{
		if (sessionStartTime == null)
		{
			return "Fishing…";
		}

		switch (config.displayMode())
		{
			case TIME_TO_NEXT_LEVEL:
				return "Next level: " + etaText(EtaMath.xpToNextLevel(
					client.getSkillExperience(Skill.FISHING), client.getRealSkillLevel(Skill.FISHING)), xpPerHour());
			case XP_GOAL:
				return "XP goal: " + etaText(Math.max(0, config.xpGoal() - sessionXpGain()), xpPerHour());
			case ALL:
				return "Full: " + timeToFullText()
					+ "  ·  Next level: " + etaText(EtaMath.xpToNextLevel(
						client.getSkillExperience(Skill.FISHING), client.getRealSkillLevel(Skill.FISHING)), xpPerHour());
			case TIME_TO_FULL:
			default:
				return "Full in: " + timeToFullText();
		}
	}

	public String getSecondaryText()
	{
		if (!config.showSecondaryLine() || sessionStartTime == null)
		{
			return null;
		}
		int free = freeSlots();
		String text = String.format("Caught: %d  ·  %s/hr  ·  %s XP/hr  ·  %s  ·  Free: %s",
			catches,
			EtaMath.formatRate(catchesPerHour()) + " fish",
			EtaMath.formatRate(xpPerHour()),
			elapsedText(),
			free >= 0 ? Integer.toString(free) : "—");
		if (hasBarrel())
		{
			text += String.format("  ·  Barrel: %d/%d (%s)",
				barrelFishCount, BARREL_CAPACITY, isBarrelOpen() ? "open" : "closed");
		}
		return text;
	}

	// -- Rates and estimates --------------------------------------------------

	private String etaText(int remaining, double ratePerHour)
	{
		if (remaining <= 0)
		{
			return "done";
		}
		Double minutes = EtaMath.minutesRemaining(remaining, ratePerHour);
		return minutes == null ? "measuring…" : EtaMath.formatDuration(minutes);
	}

	/**
	 * Free slots left, or -1 if the inventory is not readable yet.
	 *
	 * <p>Use {@code size() - count()}: {@code size()} includes empty slots
	 * (28 for the player inventory) while {@code count()} is the number of
	 * filled slots. {@code getItems()} only returns filled slots, so it
	 * can never be used to count empty ones.</p>
	 */
	private int freeSlots()
	{
		ItemContainer container = client.getItemContainer(InventoryID.INVENTORY);
		if (container == null || container.size() <= 0)
		{
			return -1;
		}
		return Math.max(0, container.size() - container.count());
	}

	/** True if a fish barrel / fish sack barrel is carried or worn. */
	private boolean hasBarrel()
	{
		if (!config.enableFishBarrel())
		{
			return false;
		}
		return containsAny(client.getItemContainer(InventoryID.INVENTORY), BARREL_IDS)
			|| containsAny(client.getItemContainer(InventoryID.EQUIPMENT), BARREL_IDS);
	}

	/** True if a barrel is present and in its open (filling) form. */
	private boolean isBarrelOpen()
	{
		if (!config.enableFishBarrel())
		{
			return false;
		}
		return containsAny(client.getItemContainer(InventoryID.INVENTORY), OPEN_BARREL_IDS)
			|| containsAny(client.getItemContainer(InventoryID.EQUIPMENT), OPEN_BARREL_IDS);
	}

	private static boolean containsAny(ItemContainer container, Set<Integer> ids)
	{
		if (container == null)
		{
			return false;
		}
		for (Item item : container.getItems())
		{
			if (ids.contains(item.getId()))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Infers barrel fill from catches vs. inventory changes: a catch
	 * that did not consume an inventory slot while the barrel was open
	 * went into the barrel. The barrel only ever fills (it empties at
	 * a bank), so the count never decreases mid-session.
	 */
	private void trackBarrelFill()
	{
		if (sessionStartTime == null || !isBarrelOpen())
		{
			return;
		}
		int free = freeSlots();
		if (free < 0)
		{
			return;
		}
		if (lastSeenFreeSlots < 0)
		{
			lastSeenCatches = catches;
			lastSeenFreeSlots = free;
			return;
		}
		int catchDelta = catches - lastSeenCatches;
		int inventorySlotsUsed = lastSeenFreeSlots - free;
		int barrelDelta = catchDelta - inventorySlotsUsed;
		if (barrelDelta > 0)
		{
			barrelFishCount = Math.min(BARREL_CAPACITY, barrelFishCount + barrelDelta);
		}
		lastSeenCatches = catches;
		lastSeenFreeSlots = free;
	}

	private int sessionXpGain()
	{
		return Math.max(0, client.getSkillExperience(Skill.FISHING) - sessionStartXp);
	}

	private double elapsedHours()
	{
		if (sessionStartTime == null)
		{
			return 0;
		}
		return Duration.between(sessionStartTime, Instant.now()).toMillis() / 3_600_000.0;
	}

	private boolean hasUsableRate()
	{
		return sessionStartTime != null && elapsedHours() >= MIN_SESSION_SECONDS / 3600.0;
	}

	private double catchesPerHour()
	{
		return hasUsableRate() ? catches / elapsedHours() : Double.NaN;
	}

	private double xpPerHour()
	{
		return hasUsableRate() ? sessionXpGain() / elapsedHours() : Double.NaN;
	}

	/**
	 * Slots consumed per hour, measured directly from free-slot changes.
	 * With an open barrel, fish fill the barrel first, so barrel fill
	 * counts as consumed capacity too.
	 */
	private double slotsPerHour()
	{
		if (!hasUsableRate())
		{
			return Double.NaN;
		}
		int free = freeSlots();
		if (free < 0)
		{
			return Double.NaN;
		}
		int used = sessionStartFreeSlots - free + (isBarrelOpen() ? barrelFishCount : 0);
		return used <= 0 ? Double.NaN : used / elapsedHours();
	}

	private String timeToFullText()
	{
		if (timeToFullRemaining() < 0)
		{
			return "dropping (n/a)";
		}
		return etaText(timeToFullRemaining(), slotsPerHour());
	}

	private int timeToFullRemaining()
	{
		int free = freeSlots();
		if (free < 0)
		{
			return 1; // unreadable: fall through to "measuring…"
		}
		if (isBarrelOpen() && barrelFishCount < BARREL_CAPACITY)
		{
			// Barrel still taking fish: it fills before the inventory.
			return free + (BARREL_CAPACITY - barrelFishCount);
		}
		if (free == 0)
		{
			return 0;
		}
		if (EtaMath.droppingLikely(catches, sessionStartFreeSlots - free,
			sessionStartTime == null ? 0 : Duration.between(sessionStartTime, Instant.now()).toSeconds()))
		{
			// Dropping (e.g. Barbarian / aerial fishing): nothing is
			// being stored, so a time-to-full number would be fiction.
			// (With an open barrel this only fires once the barrel is
			// full and the inventory still is not filling.)
			return -1;
		}
		return free;
	}

	/** Slots left before you must bank: inventory, plus an open barrel. */
	private int totalRemainingSlots()
	{
		int free = freeSlots();
		if (free < 0)
		{
			return -1;
		}
		return isBarrelOpen() ? free + (BARREL_CAPACITY - barrelFishCount) : free;
	}

	private String elapsedText()
	{
		if (sessionStartTime == null)
		{
			return "0:00";
		}
		return EtaMath.formatDuration(Duration.between(sessionStartTime, Instant.now()).toMillis() / 60_000.0);
	}

	@Provides
	AfkFishingHelperConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(AfkFishingHelperConfig.class);
	}
}
