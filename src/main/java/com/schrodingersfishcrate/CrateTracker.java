package com.schrodingersfishcrate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.gameval.ItemID;

/**
 * Keeps the number of raw fish left in each partially emptied fish crate in the inventory.
 *
 * <p>The game never tells the client how many fish a crate holds, so the count is worked out from
 * what the plugin sees: a click on a crate's "Empty" option, then the game's chat line saying how
 * many fish came out. A crate is followed by its inventory slot. Whenever the tracker cannot be
 * sure of a crate's count it forgets it, and the crate shows "?"; it must never show a wrong number.
 *
 * <p>This class knows nothing about the game client. The plugin feeds it clicks, chat lines,
 * inventory contents and game ticks, and asks it what to draw.
 */
@Slf4j
class CrateTracker
{
	/** Shown as "?": a partially emptied crate whose count is not known. */
	static final int UNKNOWN = -1;
	/** The item is not a filled fish crate, so nothing is drawn. */
	static final int NOT_A_CRATE = -2;
	/** How many game ticks a click waits for the chat line that answers it. */
	static final int CLICK_TIMEOUT_TICKS = 3;

	private static final int NO_SLOT = -1;
	private static final int NO_GRACE = Integer.MIN_VALUE;

	private static final String EMPTIED_PREFIX = "You empty the crate";
	private static final Pattern EMPTIED_LINE =
		Pattern.compile("^You empty the crate and receive (\\d+) raw ([A-Za-z ]+)\\.$");
	private static final String NOT_AT_BANK_LINE = "This crate can only be emptied at a bank.";
	private static final String NOT_ENOUGH_SPACE_LINE = "You do not have enough inventory space to empty the crate.";
	/** The counter RuneLite's Chat Filter puts on a repeated line, such as " (2)". */
	private static final Pattern COLLAPSE_COUNTER = Pattern.compile(" \\(\\d+\\)$");

	/** Partially emptied crates with a known count, by inventory slot. */
	private final Map<Integer, TrackedCrate> tracked = new HashMap<>();
	/** Clicks on "Empty" that have not been answered by a chat line yet, oldest first. */
	private final Deque<PendingClick> pendingClicks = new ArrayDeque<>();
	/**
	 * Multi-crate clicks of the same fish waiting until end of tick so the updated inventory can
	 * prove which crate emptied completely and which crate kept the remainder.
	 */
	private final Map<FishCrate, PendingBatch> pendingBatches = new EnumMap<>(FishCrate.class);
	/** The item id in each inventory slot, as last seen. */
	private int[] inventory = new int[0];
	/** Total stacked quantity of empty camphor crates in the inventory, as last seen. */
	private int camphorCrateCount;
	private boolean changed;

	/** A crate's known count. */
	private static final class TrackedCrate
	{
		private final FishCrate fish;
		private final int count;
		/**
		 * The chat line can arrive before the inventory shows a full crate as partially emptied.
		 * Until this tick the count is kept even though the slot still holds the full crate.
		 */
		private final int graceUntilTick;

		private TrackedCrate(FishCrate fish, int count, int graceUntilTick)
		{
			this.fish = fish;
			this.count = count;
			this.graceUntilTick = graceUntilTick;
		}
	}

	/** One click on a crate's "Empty" option. */
	private static final class PendingClick
	{
		private int slot;
		private final FishCrate fish;
		private final boolean wasFull;
		private int countAtClick;
		private final int camphorCountAtClick;
		private final int tick;

		private PendingClick(int slot, FishCrate fish, boolean wasFull, int countAtClick, int camphorCountAtClick, int tick)
		{
			this.slot = slot;
			this.fish = fish;
			this.wasFull = wasFull;
			this.countAtClick = countAtClick;
			this.camphorCountAtClick = camphorCountAtClick;
			this.tick = tick;
		}
	}

	/**
	 * Chat responses for clicks on several crates of the same fish, held until the tick's
	 * inventory update has also landed.
	 */
	private static final class PendingBatch
	{
		private final FishCrate fish;
		private final int camphorCountBefore;
		private final Map<Integer, Integer> countBeforeBySlot = new LinkedHashMap<>();
		private final Map<Integer, Boolean> wasFullBySlot = new HashMap<>();
		private final List<Integer> receivedAmounts = new ArrayList<>();
		private int noOpCount;

		private PendingBatch(FishCrate fish, int camphorCountBefore)
		{
			this.fish = fish;
			this.camphorCountBefore = camphorCountBefore;
		}
	}

	/** Whether a game chat line is one this tracker acts on. */
	static boolean isCrateLine(String line)
	{
		final String plain = stripCollapseCounter(line);
		return plain.startsWith(EMPTIED_PREFIX) || isNoOpLine(plain);
	}

	private static boolean isNoOpLine(String plain)
	{
		return plain.equals(NOT_AT_BANK_LINE) || plain.equals(NOT_ENOUGH_SPACE_LINE);
	}

	/** Forgets everything, for logout or a change of account. */
	void reset()
	{
		tracked.clear();
		pendingClicks.clear();
		pendingBatches.clear();
		inventory = new int[0];
		camphorCrateCount = 0;
		changed = false;
	}

	/** Convenience overload when every camphor crate slot holds a single crate. */
	void onInventory(int[] itemIds, int tick)
	{
		int camphorCount = 0;
		for (int itemId : itemIds)
		{
			if (itemId == ItemID.CAMPHOR_CRATE)
			{
				camphorCount++;
			}
		}
		onInventory(itemIds, camphorCount, tick);
	}

	/**
	 * Takes the inventory as it now is. A count follows its crate when the crate is moved to
	 * another slot, and is forgotten when the crate is no longer in the inventory.
	 */
	void onInventory(int[] itemIds, int camphorCrateCount, int tick)
	{
		final int[] previous = inventory;
		inventory = itemIds.clone();
		this.camphorCrateCount = camphorCrateCount;

		// Dragging an item swaps two slots: only follow a swap when both slots have a unique partner
		// so two identical crates moving in the same tick safely drop to "?" instead of trading counts.
		final int shared = Math.min(previous.length, inventory.length);
		final int[] partner = new int[shared];
		Arrays.fill(partner, NO_SLOT);
		final boolean[] ambiguous = new boolean[shared];
		for (int a = 0; a < shared; a++)
		{
			for (int b = a + 1; b < shared; b++)
			{
				if (previous[a] != previous[b] && inventory[a] == previous[b] && inventory[b] == previous[a])
				{
					if (partner[a] != NO_SLOT)
					{
						ambiguous[a] = true;
					}
					else
					{
						partner[a] = b;
					}
					if (partner[b] != NO_SLOT)
					{
						ambiguous[b] = true;
					}
					else
					{
						partner[b] = a;
					}
				}
			}
		}
		for (int a = 0; a < shared; a++)
		{
			final int b = partner[a];
			if (b > a && !ambiguous[a] && !ambiguous[b])
			{
				swapSlots(a, b);
			}
		}

		dropCratesThatLeft(tick);
		for (PendingClick click : pendingClicks)
		{
			if (click.slot != NO_SLOT)
			{
				final int item = itemAt(click.slot);
				if (item != click.fish.fullId && item != click.fish.partialId
					&& camphorCrateCount <= click.camphorCountAtClick)
				{
					click.countAtClick = UNKNOWN;
				}
			}
		}
	}

	/** A click on the "Empty" option of the crate in an inventory slot. */
	void onEmptyClicked(int slot, int itemId, int tick)
	{
		final FishCrate fish = FishCrate.forCrateId(itemId);
		if (fish == null)
		{
			return;
		}

		if (pendingBatches.containsKey(fish))
		{
			resolveBatch(pendingBatches.remove(fish));
		}

		if (itemAt(slot) != itemId)
		{
			slot = onlySlotHolding(itemId);
		}
		final boolean wasFull = itemId == fish.fullId;
		final int countAtClick;
		if (wasFull)
		{
			countAtClick = FishCrate.CAPACITY;
		}
		else
		{
			final TrackedCrate current = tracked.get(slot);
			countAtClick = current != null && current.fish == fish ? current.count : UNKNOWN;
		}
		pendingClicks.addLast(new PendingClick(slot, fish, wasFull, countAtClick, camphorCrateCount, tick));
	}

	/**
	 * A chat line printed by the game itself. The caller must not pass anything a player typed.
	 * Lines that are not about emptying a crate are ignored.
	 */
	void onGameMessage(String message, int tick)
	{
		final String line = stripCollapseCounter(message);
		if (isNoOpLine(line))
		{
			// Nothing came out. Walk pending clicks in FIFO order, skipping clicks already answered
			// inside an open batch, and answer the first unanswered click.
			final Map<FishCrate, Integer> skipped = new EnumMap<>(FishCrate.class);
			for (PendingClick click : pendingClicks)
			{
				final PendingBatch batch = pendingBatches.get(click.fish);
				if (batch == null)
				{
					pendingClicks.remove(click);
					return;
				}
				final int alreadyAnswered = batch.receivedAmounts.size() + batch.noOpCount;
				final int seen = skipped.getOrDefault(click.fish, 0);
				if (seen < alreadyAnswered)
				{
					skipped.put(click.fish, seen + 1);
					continue;
				}
				batch.noOpCount++;
				return;
			}
			return;
		}
		if (!line.startsWith(EMPTIED_PREFIX))
		{
			return;
		}

		final Matcher matcher = EMPTIED_LINE.matcher(line);
		final FishCrate fish = matcher.matches() ? FishCrate.forChatName(matcher.group(2)) : null;
		final int amount = fish == null ? 0 : parseAmount(matcher.group(1));
		if (fish == null || amount < 1 || amount > FishCrate.CAPACITY)
		{
			// Fish came out of a crate, but the line cannot be read: no count can be trusted.
			log.debug("Cannot read crate line \"{}\"", line);
			abortAllBatches();
			final PendingClick click = pendingClicks.pollFirst();
			if (click == null || click.slot == NO_SLOT)
			{
				forgetAll(null);
			}
			else
			{
				forget(click.slot);
			}
			return;
		}

		final PendingBatch openBatch = pendingBatches.get(fish);
		if (openBatch != null)
		{
			openBatch.receivedAmounts.add(amount);
			return;
		}

		final List<PendingClick> clicks = new ArrayList<>();
		final Set<Integer> slots = new HashSet<>();
		for (PendingClick click : pendingClicks)
		{
			if (click.fish == fish)
			{
				clicks.add(click);
				slots.add(click.slot);
			}
		}

		if (clicks.isEmpty())
		{
			// The fish came out of a crate of this kind, but there is no telling which one.
			log.debug("Crate line for {} with no click waiting", fish);
			forgetAll(fish);
			final PendingClick other = pendingClicks.pollFirst();
			if (other != null && other.slot != NO_SLOT)
			{
				forget(other.slot);
			}
			return;
		}

		if (slots.contains(NO_SLOT))
		{
			// The clicked slot is not known, so no crate of this kind can be trusted.
			log.debug("Crate line for {} had an unknown clicked slot", fish);
			pendingClicks.removeAll(clicks);
			forgetAll(fish);
			return;
		}

		if (slots.size() > 1)
		{
			// Clicks on several crates of this kind are waiting: hold until tick end so the
			// updated inventory can prove which crate emptied completely and which survived.
			final PendingBatch batch = new PendingBatch(fish, clicks.get(0).camphorCountAtClick);
			for (PendingClick click : clicks)
			{
				if (!batch.countBeforeBySlot.containsKey(click.slot))
				{
					batch.countBeforeBySlot.put(click.slot, beforeCountFor(click));
					batch.wasFullBySlot.put(click.slot, click.wasFull);
				}
			}
			batch.receivedAmounts.add(amount);
			pendingBatches.put(fish, batch);
			return;
		}

		final PendingClick click = clicks.get(0);
		pendingClicks.remove(click);
		final int slot = click.slot;

		final TrackedCrate before = tracked.get(slot);
		final int countBefore;
		if (before != null && before.fish == fish)
		{
			countBefore = before.count;
		}
		else if (click.wasFull)
		{
			countBefore = FishCrate.CAPACITY;
		}
		else
		{
			// Fish came out of a crate that was already "?". It stays "?".
			return;
		}

		final int remaining = countBefore - amount;
		if (remaining > 0)
		{
			tracked.put(slot, new TrackedCrate(fish, remaining, tick + CLICK_TIMEOUT_TICKS));
			changed = true;
		}
		else
		{
			// Zero left: the crate becomes a camphor crate. Below zero: the count was wrong.
			forget(slot);
		}
	}

	/** Called once every game tick: resolves multi-crate ticks and expires old clicks. */
	void onTick(int tick)
	{
		resolvePendingBatches();
		pendingClicks.removeIf(click -> tick - click.tick > CLICK_TIMEOUT_TICKS);
		dropCratesThatLeft(tick);
	}

	/**
	 * What to draw on a filled fish crate in an inventory slot: 10 for a full crate, the fish
	 * left for a crate with a known count, {@link #UNKNOWN} for "?", or {@link #NOT_A_CRATE}.
	 */
	int displayCount(int slot, int itemId)
	{
		final FishCrate fish = FishCrate.forCrateId(itemId);
		if (fish == null)
		{
			return NOT_A_CRATE;
		}
		if (itemId == fish.fullId)
		{
			return FishCrate.CAPACITY;
		}

		if (itemAt(slot) != itemId)
		{
			slot = onlySlotHolding(itemId);
		}
		final PendingBatch openBatch = pendingBatches.get(fish);
		if (openBatch != null && openBatch.countBeforeBySlot.containsKey(slot))
		{
			return UNKNOWN;
		}
		final TrackedCrate crate = tracked.get(slot);
		return crate != null && crate.fish == fish && itemAt(slot) == itemId ? crate.count : UNKNOWN;
	}

	/** Whether the known counts have changed since this was last asked. */
	boolean pollChanged()
	{
		final boolean result = changed;
		changed = false;
		return result;
	}

	/** The known counts as text, to keep between sessions: "slot:item:count", comma separated. */
	String save()
	{
		final StringBuilder saved = new StringBuilder();
		for (Map.Entry<Integer, TrackedCrate> entry : new TreeMap<>(tracked).entrySet())
		{
			if (saved.length() > 0)
			{
				saved.append(',');
			}
			final TrackedCrate crate = entry.getValue();
			saved.append(entry.getKey()).append(':').append(crate.fish.partialId).append(':').append(crate.count);
		}
		return saved.toString();
	}

	/**
	 * Takes counts saved by {@link #save()} in an earlier session. A count is kept only when the
	 * same kind of partially emptied crate is still in the same slot of the current inventory.
	 */
	void restore(String saved)
	{
		tracked.clear();
		pendingClicks.clear();
		pendingBatches.clear();
		changed = false;
		if (saved == null || saved.isEmpty())
		{
			return;
		}

		for (String part : saved.split(","))
		{
			final String[] fields = part.split(":");
			try
			{
				final int slot = Integer.parseInt(fields[0]);
				final int itemId = Integer.parseInt(fields[1]);
				final int count = Integer.parseInt(fields[2]);
				final FishCrate fish = FishCrate.forCrateId(itemId);
				if (fish != null && itemId == fish.partialId && itemAt(slot) == itemId
					&& count >= 1 && count < FishCrate.CAPACITY)
				{
					tracked.put(slot, new TrackedCrate(fish, count, NO_GRACE));
					continue;
				}
			}
			catch (NumberFormatException | ArrayIndexOutOfBoundsException e)
			{
				log.debug("Ignoring saved crate \"{}\"", part);
			}
			// A saved count that no longer fits is dropped, so the saved text needs rewriting.
			changed = true;
		}
	}

	private static String stripCollapseCounter(String line)
	{
		return COLLAPSE_COUNTER.matcher(line).replaceFirst("");
	}

	private static int parseAmount(String digits)
	{
		try
		{
			return Integer.parseInt(digits);
		}
		catch (NumberFormatException e)
		{
			return 0;
		}
	}

	private int itemAt(int slot)
	{
		return slot >= 0 && slot < inventory.length ? inventory[slot] : -1;
	}

	/** The one slot holding an item, or {@link #NO_SLOT} when none or several do. */
	private int onlySlotHolding(int itemId)
	{
		int found = NO_SLOT;
		for (int slot = 0; slot < inventory.length; slot++)
		{
			if (inventory[slot] == itemId)
			{
				if (found != NO_SLOT)
				{
					return NO_SLOT;
				}
				found = slot;
			}
		}
		return found;
	}

	private void swapSlots(int a, int b)
	{
		final TrackedCrate atA = tracked.remove(a);
		final TrackedCrate atB = tracked.remove(b);
		if (atA != null)
		{
			tracked.put(b, atA);
		}
		if (atB != null)
		{
			tracked.put(a, atB);
		}
		if (atA != null || atB != null)
		{
			changed = true;
		}

		for (PendingClick click : pendingClicks)
		{
			if (click.slot == a)
			{
				click.slot = b;
			}
			else if (click.slot == b)
			{
				click.slot = a;
			}
		}

		for (PendingBatch batch : pendingBatches.values())
		{
			swapBatchSlot(batch.countBeforeBySlot, a, b);
			swapBatchSlot(batch.wasFullBySlot, a, b);
		}
	}

	private static <T> void swapBatchSlot(Map<Integer, T> map, int a, int b)
	{
		final T atA = map.remove(a);
		final T atB = map.remove(b);
		if (atA != null)
		{
			map.put(b, atA);
		}
		if (atB != null)
		{
			map.put(a, atB);
		}
	}

	private int beforeCountFor(PendingClick click)
	{
		final TrackedCrate current = tracked.get(click.slot);
		if (current != null && current.fish == click.fish)
		{
			return current.count;
		}
		if (click.wasFull)
		{
			return FishCrate.CAPACITY;
		}
		final int item = itemAt(click.slot);
		if (item != click.fish.fullId && item != click.fish.partialId
			&& camphorCrateCount > click.camphorCountAtClick)
		{
			return click.countAtClick;
		}
		return UNKNOWN;
	}

	private void resolvePendingBatches()
	{
		if (pendingBatches.isEmpty())
		{
			return;
		}
		final List<PendingBatch> batches = new ArrayList<>(pendingBatches.values());
		pendingBatches.clear();
		for (PendingBatch batch : batches)
		{
			resolveBatch(batch);
		}
	}

	private void abortAllBatches()
	{
		if (pendingBatches.isEmpty())
		{
			return;
		}
		final List<PendingBatch> batches = new ArrayList<>(pendingBatches.values());
		pendingBatches.clear();
		for (PendingBatch batch : batches)
		{
			abortBatch(batch);
		}
	}

	/**
	 * Resolves clicks on several crates of the same fish using the updated inventory. Only keeps a
	 * count when every emptied crate is accounted for and at most one partial crate took the
	 * remaining fish; otherwise forgets every crate in the batch.
	 */
	private void resolveBatch(PendingBatch batch)
	{
		final FishCrate fish = batch.fish;
		final List<Integer> emptied = new ArrayList<>();
		final List<Integer> stillFull = new ArrayList<>();
		final List<Integer> partial = new ArrayList<>();

		for (int slot : batch.countBeforeBySlot.keySet())
		{
			final int item = itemAt(slot);
			if (item == fish.fullId)
			{
				stillFull.add(slot);
			}
			else if (item == fish.partialId)
			{
				partial.add(slot);
			}
			else
			{
				emptied.add(slot);
			}
		}

		final int camphorGained = camphorCrateCount - batch.camphorCountBefore;
		if (camphorGained != emptied.size())
		{
			log.debug("Crate batch for {} saw {} emptied slot(s) but {} new camphor crate(s)",
				fish, emptied.size(), camphorGained);
			abortBatch(batch);
			return;
		}

		final List<Integer> remainingAmounts = new ArrayList<>(batch.receivedAmounts);
		int unknownEmptied = 0;
		for (int slot : emptied)
		{
			final int before = batch.countBeforeBySlot.get(slot);
			if (before == UNKNOWN)
			{
				unknownEmptied++;
			}
			else if (!remainingAmounts.remove(Integer.valueOf(before)))
			{
				log.debug("Crate batch for {} could not match emptied slot {} (count {})", fish, slot, before);
				abortBatch(batch);
				return;
			}
		}

		if (unknownEmptied > 0)
		{
			if (remainingAmounts.size() != unknownEmptied)
			{
				log.debug("Crate batch for {} could not separate unknown emptied crate(s)", fish);
				abortBatch(batch);
				return;
			}
			for (int amount : remainingAmounts)
			{
				if (amount >= FishCrate.CAPACITY)
				{
					log.debug("Crate batch for {} saw full-crate amount {} for unknown partial crate", fish, amount);
					abortBatch(batch);
					return;
				}
			}
			remainingAmounts.clear();
		}

		if (remainingAmounts.isEmpty())
		{
			for (int slot : partial)
			{
				if (Boolean.TRUE.equals(batch.wasFullBySlot.get(slot)))
				{
					log.debug("Crate batch for {} turned full slot {} partial with no amount left", fish, slot);
					abortBatch(batch);
					return;
				}
			}
			for (int slot : emptied)
			{
				forget(slot);
			}
		}
		else
		{
			if (partial.size() != 1)
			{
				log.debug("Crate batch for {} could belong to more than one crate", fish);
				abortBatch(batch);
				return;
			}

			final int partialSlot = partial.get(0);
			int taken = 0;
			for (int amount : remainingAmounts)
			{
				taken += amount;
			}

			final int countBefore = batch.countBeforeBySlot.get(partialSlot);
			if (countBefore != UNKNOWN)
			{
				final int remaining = countBefore - taken;
				if (remaining <= 0 || remaining >= FishCrate.CAPACITY)
				{
					log.debug("Crate batch for {} left impossible count {} in slot {}", fish, remaining, partialSlot);
					abortBatch(batch);
					return;
				}
				tracked.put(partialSlot, new TrackedCrate(fish, remaining, NO_GRACE));
				changed = true;
			}
			for (int slot : emptied)
			{
				forget(slot);
			}
		}

		final int fishClicks = countClicksFor(fish);
		final int responses = batch.receivedAmounts.size() + batch.noOpCount;
		if (responses < fishClicks && !stillFull.isEmpty())
		{
			final Set<Integer> handled = new HashSet<>(emptied);
			handled.addAll(partial);
			pendingClicks.removeIf(click -> click.fish == fish && handled.contains(click.slot));
		}
		else
		{
			pendingClicks.removeIf(click -> click.fish == fish);
		}
	}

	private int countClicksFor(FishCrate fish)
	{
		int count = 0;
		for (PendingClick click : pendingClicks)
		{
			if (click.fish == fish)
			{
				count++;
			}
		}
		return count;
	}

	private void abortBatch(PendingBatch batch)
	{
		pendingClicks.removeIf(click -> click.fish == batch.fish);
		for (int slot : batch.countBeforeBySlot.keySet())
		{
			forget(slot);
		}
	}

	/** Forgets every count whose slot no longer holds its partially emptied crate. */
	private void dropCratesThatLeft(int tick)
	{
		final Iterator<Map.Entry<Integer, TrackedCrate>> entries = tracked.entrySet().iterator();
		while (entries.hasNext())
		{
			final Map.Entry<Integer, TrackedCrate> entry = entries.next();
			final TrackedCrate crate = entry.getValue();
			final int itemId = itemAt(entry.getKey());
			final boolean stillTurningPartial = itemId == crate.fish.fullId && tick <= crate.graceUntilTick;
			if (itemId != crate.fish.partialId && !stillTurningPartial)
			{
				entries.remove();
				changed = true;
			}
		}
	}

	private void forget(int slot)
	{
		if (tracked.remove(slot) != null)
		{
			changed = true;
		}
	}

	/** Forgets every count of one kind of crate, or of all kinds when fish is null. */
	private void forgetAll(FishCrate fish)
	{
		if (tracked.values().removeIf(crate -> fish == null || crate.fish == fish))
		{
			changed = true;
		}
	}
}
