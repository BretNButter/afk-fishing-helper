package com.afkfishinghelper;

import com.google.common.collect.ImmutableSet;
import com.google.inject.Provides;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.regex.Pattern;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Actor;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.NPC;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.InteractingChanged;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.StatChanged;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;

/**
 * Greys the screen while fishing (the AFK Crab Helper idea, for fishing)
 * and estimates how long until the inventory fills, the next level, or a
 * configured XP goal - measured live from the current session.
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
	// Same catch pattern the core Fishing plugin uses.
	private static final Pattern FISHING_CATCH_REGEX = Pattern.compile(
		"You catch (?:a|an|some) |Your cormorant returns with its catch\\.|You catch .* Karambwanji");

	private static final int MIN_SESSION_SECONDS = 10;
	private static final int INVENTORY_CAPACITY = 28;
	// Freeing at least this many slots in one tick is a bank deposit
	// (not eating or dropping one fish), so it starts a new trip.
	private static final int BANKING_FREE_THRESHOLD = 5;

	// Fish barrel (25582) and its open form (25584), plus the equipable
	// fish sack barrel (25585) and its open form (25587, cape slot).
	// All four hold a shared pool of up to 28 raw fish, and only fill
	// while open. The barrel's contents are not readable via the API,
	// so fill is tracked from catches vs. inventory changes (see
	// trackBarrelFill). Plain fish sack (22838) stores nothing by itself.
	private static final Set<Integer> BARREL_IDS = ImmutableSet.of(
		ItemID.FISH_BARREL_CLOSED, ItemID.FISH_BARREL_OPEN,
		ItemID.FISH_SACK_BARREL_CLOSED, ItemID.FISH_SACK_BARREL_OPEN);
	private static final Set<Integer> OPEN_BARREL_IDS = ImmutableSet.of(
		ItemID.FISH_BARREL_OPEN, ItemID.FISH_SACK_BARREL_OPEN);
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
	private WorldPoint lastFishingLocation;
	private long overlayStartTime;
	private Instant lastCatchTime;

	// XP session (goal and XP rate) and current trip (catch rate and
	// inventory/barrel baselines). Banking ends a trip, not the XP
	// session, so the goal clock survives depositing fish.
	private Instant sessionStartTime;
	private Instant tripStartTime;
	private int sessionStartXp;
	private int sessionStartFreeSlots;
	private int catches;
	private int lastSeenFishingXp = -1;

	// The fishing spot NPC currently targeted, and where it was when
	// first targeted. Losing it (despawned, or moved away) while
	// fishing triggers the spot-gone flash.
	private NPC currentSpot;
	private WorldPoint currentSpotLocation;
	private long flashUntil;
	private boolean flashInventoryFull;
	private boolean wasFull;

	// Fish barrel fill for this session (0-28). The barrel only fills
	// while open, so this is only ever increased when it is open.
	private int barrelFishCount;
	private int lastSeenCatches;
	private int lastSeenFreeSlots = -1;
	private int lastFreeSlotsForBanking = -1;

	// Completed trips, newest last, kept for the generalised
	// catch-rate average. Only trips with a usable sample are kept.
	private final Deque<TripStats> completedTrips = new ArrayDeque<>();
	private static final int MAX_COMPLETED_TRIPS = 3;

	private static final class TripStats
	{
		final int catches;
		final long seconds;

		TripStats(int catches, long seconds)
		{
			this.catches = catches;
			this.seconds = seconds;
		}
	}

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
		// Fresh state on every login: a previous session (or a stale
		// fishing timestamp) must never light the overlay on login.
		if (event.getGameState() == GameState.LOGGED_IN
			|| event.getGameState() == GameState.LOGIN_SCREEN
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

		// Spot-based detection only: no animation checks. The dimmed
		// screen activates when the player is targeting a fishing spot
		// NPC, and goes away as soon as they stop (or are full). The
		// hide delay only bridges brief target flickers while still
		// fishing; a full inventory hides it immediately.
		Actor target = localPlayer.getInteracting();
		boolean atFishingSpot = target instanceof NPC
			&& target.getName() != null
			&& target.getName().contains("Fishing spot");
		if (atFishingSpot)
		{
			lastFishingTime = System.currentTimeMillis();
			lastFishingLocation = localPlayer.getWorldLocation();
		}
		else if (lastFishingLocation != null
			&& !lastFishingLocation.equals(localPlayer.getWorldLocation()))
		{
			// Walked away from the spot: interrupted, not a flicker.
			lastFishingTime = 0;
		}

		boolean full = totalRemainingSlots() == 0;
		checkInventoryFullFlash(full);
		boolean nowFishing = !full && (atFishingSpot
			|| (lastFishingTime > 0
				&& System.currentTimeMillis() - lastFishingTime <= config.hideDelay() * 1000L));

		trackFishingSpot(target, nowFishing);

		if (nowFishing && !fishing)
		{
			overlayStartTime = System.currentTimeMillis();
		}
		fishing = nowFishing;

		checkBanking();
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
		if (target instanceof NPC && target.getName() != null && target.getName().contains("Fishing spot"))
		{
			lastFishingTime = System.currentTimeMillis();
			if (currentSpot != target)
			{
				currentSpot = (NPC) target;
				currentSpotLocation = currentSpot.getWorldLocation();
			}
		}
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		NPC npc = event.getNpc();
		if (npc == currentSpot)
		{
			triggerSpotGone();
		}
		else if (npc.getName() != null && npc.getName().contains("Fishing spot")
			&& lastFishingTime > 0
			&& System.currentTimeMillis() - lastFishingTime <= config.hideDelay() * 1000L)
		{
			// Despawned between GameTicks, before we re-tracked it.
			triggerSpotGone();
		}
	}

	/**
	 * Remembers the targeted spot, and flashes when it disappears
	 * (despawned from the world) or moves away from where it was
	 * first targeted while the player was fishing at it.
	 */
	private void trackFishingSpot(Actor target, boolean nowFishing)
	{
		if (target instanceof NPC && target.getName() != null && target.getName().contains("Fishing spot"))
		{
			if (currentSpot != target)
			{
				currentSpot = (NPC) target;
				currentSpotLocation = currentSpot.getWorldLocation();
			}
			return;
		}

		if (currentSpot == null)
		{
			return;
		}

		// No longer targeting the spot. Only flash if we were actually
		// fishing at it, not if the player simply walked away.
		boolean wasFishingRecently = nowFishing
			|| (lastFishingTime > 0
				&& System.currentTimeMillis() - lastFishingTime <= config.hideDelay() * 1000L);
		if (!wasFishingRecently)
		{
			currentSpot = null;
			currentSpotLocation = null;
			return;
		}
		if (!client.getNpcs().contains(currentSpot))
		{
			triggerSpotGone();
			return;
		}
		WorldPoint now = currentSpot.getWorldLocation();
		if (currentSpotLocation != null && now != null && !now.equals(currentSpotLocation))
		{
			triggerSpotGone();
		}
		else
		{
			// Spot is still where we left it: we stopped targeting it
			// deliberately, so don't flash.
			currentSpot = null;
			currentSpotLocation = null;
		}
	}

	private void triggerSpotGone()
	{
		currentSpot = null;
		currentSpotLocation = null;
		if (!config.enableSpotGoneFlash())
		{
			return;
		}
		startFlash(false);
		log.info("Fishing spot gone - flashing for {}s", config.spotFlashDuration());
	}

	/** Flashes once when capacity goes from available to full while fishing. */
	private void checkInventoryFullFlash(boolean full)
	{
		if (full && !wasFull && fishing && config.enableInventoryFullFlash())
		{
			startFlash(true);
			log.info("Inventory full - flashing for {}s", config.spotFlashDuration());
		}
		wasFull = full;
	}

	private void startFlash(boolean inventoryFull)
	{
		flashUntil = System.currentTimeMillis() + config.spotFlashDuration() * 1000L;
		flashInventoryFull = inventoryFull;
	}

	public boolean isFlashing()
	{
		return System.currentTimeMillis() < flashUntil;
	}

	public boolean isFlashOn()
	{
		return isFlashing() && (System.currentTimeMillis() / 500) % 2 == 0;
	}

	public boolean isInventoryFullFlash()
	{
		return isFlashing() && flashInventoryFull;
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		// Catch messages arrive as SPAM, not GAMEMESSAGE (verified
		// against the core Fishing plugin and the client log).
		if (event.getType() != ChatMessageType.SPAM || event.getMessage() == null)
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

	/** Banking (depositing a load of fish) starts a fresh trip. */
	private void checkBanking()
	{
		if (sessionStartTime == null)
		{
			return;
		}
		int free = freeSlots();
		if (free < 0)
		{
			return;
		}
		if (lastFreeSlotsForBanking >= 0
			&& free - lastFreeSlotsForBanking >= BANKING_FREE_THRESHOLD)
		{
			resetTrip();
		}
		lastFreeSlotsForBanking = free;
	}

	private void ensureSession()
	{
		if (sessionStartTime != null)
		{
			return;
		}
		sessionStartTime = Instant.now();
		sessionStartXp = client.getSkillExperience(Skill.FISHING);
		resetTrip();
	}

	/** Records the finished trip for the generalised average, if usable. */
	private void recordTrip()
	{
		if (tripStartTime == null || catches < 2)
		{
			return;
		}
		long seconds = Duration.between(tripStartTime, Instant.now()).toSeconds();
		if (seconds < MIN_SESSION_SECONDS)
		{
			return;
		}
		completedTrips.addLast(new TripStats(catches, seconds));
		while (completedTrips.size() > MAX_COMPLETED_TRIPS)
		{
			completedTrips.removeFirst();
		}
	}

	/** Starts a new trip: fresh catch/barrel/inventory baselines. */
	private void resetTrip()
	{
		recordTrip();
		tripStartTime = Instant.now();
		int free = freeSlots();
		sessionStartFreeSlots = free >= 0 ? free : INVENTORY_CAPACITY;
		catches = 0;
		barrelFishCount = 0;
		lastSeenCatches = 0;
		lastSeenFreeSlots = -1;
	}

	private void resetSession()
	{
		recordTrip();
		sessionStartTime = null;
		tripStartTime = null;
		sessionStartXp = 0;
		sessionStartFreeSlots = 0;
		catches = 0;
		barrelFishCount = 0;
		lastSeenCatches = 0;
		lastSeenFreeSlots = -1;
		lastFreeSlotsForBanking = -1;
		lastCatchTime = null;
		lastSeenFishingXp = -1;
	}

	private void resetAll()
	{
		fishing = false;
		lastFishingTime = 0;
		lastFishingLocation = null;
		overlayStartTime = 0;
		currentSpot = null;
		currentSpotLocation = null;
		flashUntil = 0;
		flashInventoryFull = false;
		wasFull = false;
		resetSession();
	}

	// -- Overlay-facing API ---------------------------------------------------

	public boolean isShowingOverlay()
	{
		if (!fishing || totalRemainingSlots() == 0)
		{
			// Full (inventory + open barrel): hide immediately so the
			// player can see and interact, don't wait out the delay.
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
			return "Fishing...";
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
				+ "  |  Next level: " + etaText(EtaMath.xpToNextLevel(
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
		String text = String.format("Caught: %d  |  %s/hr  |  %s XP/hr  |  %s  |  Free: %s",
			catches,
			EtaMath.formatRate(catchesPerHour()) + " fish",
			EtaMath.formatRate(xpPerHour()),
			elapsedText(),
			free >= 0 ? Integer.toString(free) : "-");
		if (hasBarrel())
		{
			text += String.format("  |  Barrel: %d/%d (%s)",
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
		return minutes == null ? "measuring..." : EtaMath.formatDuration(minutes);
	}

	/**
	 * Free slots left, or -1 if the inventory is not readable yet.
	 *
	 * <p>Counted slot by slot ({@code getItem(0..27)}), not via
	 * {@code size() - count()} or {@code getItems()} (which only
	 * returns filled slots) - both gave wrong counts in practice.
	 * A stack still occupies exactly one slot.</p>
	 */
	private int freeSlots()
	{
		ItemContainer container = client.getItemContainer(InventoryID.INV);
		if (container == null)
		{
			return -1;
		}
		Item[] slotItems = new Item[INVENTORY_CAPACITY];
		for (int slot = 0; slot < INVENTORY_CAPACITY; slot++)
		{
			slotItems[slot] = container.getItem(slot);
		}
		return EtaMath.freeSlotsFromSlotItems(slotItems);
	}

	/** True if a fish barrel / fish sack barrel is carried or worn. */
	private boolean hasBarrel()
	{
		if (!config.enableFishBarrel())
		{
			return false;
		}
		return containsAny(client.getItemContainer(InventoryID.INV), BARREL_IDS)
			|| containsAny(client.getItemContainer(InventoryID.WORN), BARREL_IDS);
	}

	/** True if a barrel is present and in its open (filling) form. */
	private boolean isBarrelOpen()
	{
		if (!config.enableFishBarrel())
		{
			return false;
		}
		return containsAny(client.getItemContainer(InventoryID.INV), OPEN_BARREL_IDS)
			|| containsAny(client.getItemContainer(InventoryID.WORN), OPEN_BARREL_IDS);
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
		if (inventorySlotsUsed < 0)
		{
			// Slots were freed (depositing, eating, dropping): that is
			// not a barrel fill. Banking is handled by checkBanking().
			lastSeenCatches = catches;
			lastSeenFreeSlots = free;
			return;
		}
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
		return sessionStartTime != null
			&& elapsedHours() >= MIN_SESSION_SECONDS / 3600.0;
	}

	/**
	 * Generalised catch rate: total catches over total elapsed time
	 * across the current trip plus the last few completed trips.
	 * A new trip therefore gets an estimate immediately instead of
	 * waiting for its own sample, and one bad trip does not swing
	 * the estimate.
	 */
	private double catchesPerHour()
	{
		long totalCatches = catches;
		double totalSeconds = tripStartTime == null ? 0 : Duration.between(tripStartTime, Instant.now()).toMillis() / 1000.0;
		for (TripStats trip : completedTrips)
		{
			totalCatches += trip.catches;
			totalSeconds += trip.seconds;
		}
		return totalCatches > 0 && totalSeconds >= MIN_SESSION_SECONDS
			? totalCatches / (totalSeconds / 3600.0) : Double.NaN;
	}

	private double xpPerHour()
	{
		return hasUsableRate() ? sessionXpGain() / elapsedHours() : Double.NaN;
	}

	/**
	 * Slots consumed per hour. One catch fills one slot (inventory
	 * or open barrel), so the catch rate is the fill rate. Using
	 * catches, not inventory deltas, keeps this working when fish
	 * go to the barrel or are dropped.
	 */
	private double slotsPerHour()
	{
		return catchesPerHour();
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
			return 1; // unreadable: fall through to "measuring..."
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
			tripStartTime == null ? 0 : Duration.between(tripStartTime, Instant.now()).toSeconds()))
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
		if (tripStartTime == null)
		{
			return "0:00";
		}
		return EtaMath.formatDuration(Duration.between(tripStartTime, Instant.now()).toMillis() / 60_000.0);
	}

	@Provides
	AfkFishingHelperConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(AfkFishingHelperConfig.class);
	}
}
