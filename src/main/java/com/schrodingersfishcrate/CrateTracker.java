package com.schrodingersfishcrate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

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
	/** The counter RuneLite's Chat Filter puts on a repeated line, such as " (2)". */
	private static final Pattern COLLAPSE_COUNTER = Pattern.compile(" \\(\\d+\\)$");

	/** Partially emptied crates with a known count, by inventory slot. */
	private final Map<Integer, TrackedCrate> tracked = new HashMap<>();
	/** Clicks on "Empty" that have not been answered by a chat line yet, oldest first. */
	private final Deque<PendingClick> pendingClicks = new ArrayDeque<>();
	/** The item id in each inventory slot, as last seen. */
	private int[] inventory = new int[0];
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
		private final int tick;

		private PendingClick(int slot, FishCrate fish, boolean wasFull, int tick)
		{
			this.slot = slot;
			this.fish = fish;
			this.wasFull = wasFull;
			this.tick = tick;
		}
	}

	/** Whether a game chat line is one this tracker acts on. */
	static boolean isCrateLine(String line)
	{
		final String plain = stripCollapseCounter(line);
		return plain.startsWith(EMPTIED_PREFIX) || plain.equals(NOT_AT_BANK_LINE);
	}

	/** Forgets everything, for logout or a change of account. */
	void reset()
	{
		tracked.clear();
		pendingClicks.clear();
		inventory = new int[0];
		changed = false;
	}

	/**
	 * Takes the inventory as it now is. A count follows its crate when the crate is moved to
	 * another slot, and is forgotten when the crate is no longer in the inventory.
	 */
	void onInventory(int[] itemIds, int tick)
	{
		final int[] previous = inventory;
		inventory = itemIds.clone();

		// Dragging an item swaps two slots: each slot now holds what the other held.
		final int shared = Math.min(previous.length, inventory.length);
		for (int a = 0; a < shared; a++)
		{
			for (int b = a + 1; b < shared; b++)
			{
				if (previous[a] != previous[b] && inventory[a] == previous[b] && inventory[b] == previous[a])
				{
					swapSlots(a, b);
				}
			}
		}

		dropCratesThatLeft(tick);
	}

	/** A click on the "Empty" option of the crate in an inventory slot. */
	void onEmptyClicked(int slot, int itemId, int tick)
	{
		final FishCrate fish = FishCrate.forCrateId(itemId);
		if (fish == null)
		{
			return;
		}

		if (itemAt(slot) != itemId)
		{
			slot = onlySlotHolding(itemId);
		}
		pendingClicks.addLast(new PendingClick(slot, fish, itemId == fish.fullId, tick));
	}

	/**
	 * A chat line printed by the game itself. The caller must not pass anything a player typed.
	 * Lines that are not about emptying a crate are ignored.
	 */
	void onGameMessage(String message, int tick)
	{
		final String line = stripCollapseCounter(message);
		if (line.equals(NOT_AT_BANK_LINE))
		{
			// Nothing came out. The line answers the oldest waiting click.
			pendingClicks.pollFirst();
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

		if (slots.size() > 1 || slots.contains(NO_SLOT))
		{
			// Clicks on several crates of this kind are waiting, or the clicked slot is not known.
			log.debug("Crate line for {} could belong to more than one crate", fish);
			pendingClicks.removeAll(clicks);
			if (slots.contains(NO_SLOT))
			{
				forgetAll(fish);
			}
			for (int slot : slots)
			{
				forget(slot);
			}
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

	/** Called once every game tick: clicks stop waiting once their time is up. */
	void onTick(int tick)
	{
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
