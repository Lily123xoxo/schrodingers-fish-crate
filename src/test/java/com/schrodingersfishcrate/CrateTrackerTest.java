package com.schrodingersfishcrate;

import java.util.Arrays;
import net.runelite.api.gameval.ItemID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * The counting rules of the spec, one test per rule, run against made-up clicks, chat lines and
 * inventories. No game client is involved.
 */
public class CrateTrackerTest
{
	private static final int FULL = FishCrate.BLUEFIN.fullId;
	private static final int PARTIAL = FishCrate.BLUEFIN.partialId;
	private static final int YELLOWFIN_FULL = FishCrate.YELLOWFIN.fullId;
	private static final int YELLOWFIN_PARTIAL = FishCrate.YELLOWFIN.partialId;
	private static final int CAMPHOR = ItemID.CAMPHOR_CRATE;
	private static final int RAW = ItemID.RAW_BLUEFIN;

	private static final String NOT_AT_BANK = "This crate can only be emptied at a bank.";
	private static final String NOT_ENOUGH_SPACE = "You do not have enough inventory space to empty the crate.";

	private final CrateTracker tracker = new CrateTracker();

	/** An inventory of 28 slots from pairs of slot and item id; every other slot is empty. */
	private static int[] inventory(int... slotsAndItems)
	{
		final int[] ids = new int[28];
		Arrays.fill(ids, -1);
		for (int i = 0; i < slotsAndItems.length; i += 2)
		{
			ids[slotsAndItems[i]] = slotsAndItems[i + 1];
		}
		return ids;
	}

	private static String line(int amount, String fish)
	{
		return "You empty the crate and receive " + amount + " raw " + fish + ".";
	}

	/** Puts a bluefin crate in a slot and takes fish out of it until it holds the given count. */
	private void crateWithCount(int[] inventoryAfter, int slot, int count, int tick)
	{
		final int[] before = inventoryAfter.clone();
		before[slot] = FULL;
		tracker.onInventory(before, tick);
		tracker.onEmptyClicked(slot, FULL, tick);
		tracker.onGameMessage(line(FishCrate.CAPACITY - count, "bluefin"), tick + 1);
		tracker.onInventory(inventoryAfter, tick + 1);
		assertEquals(count, tracker.displayCount(slot, PARTIAL));
	}

	@Test
	public void fullCrateShowsTen()
	{
		tracker.onInventory(inventory(3, FULL), 100);
		assertEquals(10, tracker.displayCount(3, FULL));
	}

	@Test
	public void otherItemsShowNothing()
	{
		tracker.onInventory(inventory(3, RAW, 4, CAMPHOR), 100);
		assertEquals(CrateTracker.NOT_A_CRATE, tracker.displayCount(3, RAW));
		assertEquals(CrateTracker.NOT_A_CRATE, tracker.displayCount(4, CAMPHOR));
	}

	@Test
	public void partialCrateNeverWatchedShowsQuestionMark()
	{
		tracker.onInventory(inventory(3, PARTIAL), 100);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void fishOutOfFullCrateWhenInventoryUpdatesBeforeChatLine()
	{
		tracker.onInventory(inventory(3, FULL), 100);
		tracker.onEmptyClicked(3, FULL, 100);

		tracker.onInventory(inventory(3, PARTIAL, 4, RAW, 5, RAW, 6, RAW, 7, RAW), 101);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));

		tracker.onGameMessage(line(4, "bluefin"), 101);
		assertEquals(6, tracker.displayCount(3, PARTIAL));
		assertTrue(tracker.pollChanged());
	}

	@Test
	public void fishOutOfFullCrateWhenChatLineArrivesBeforeInventory()
	{
		tracker.onInventory(inventory(3, FULL), 100);
		tracker.onEmptyClicked(3, FULL, 100);

		tracker.onGameMessage(line(4, "bluefin"), 101);
		assertEquals(10, tracker.displayCount(3, FULL));

		tracker.onInventory(inventory(3, PARTIAL, 4, RAW, 5, RAW, 6, RAW, 7, RAW), 101);
		tracker.onTick(150);
		assertEquals(6, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void countIsDroppedWhenCrateNeverTurnsPartial()
	{
		tracker.onInventory(inventory(3, FULL), 100);
		tracker.onEmptyClicked(3, FULL, 100);
		tracker.onGameMessage(line(4, "bluefin"), 101);

		tracker.onTick(101 + CrateTracker.CLICK_TIMEOUT_TICKS + 1);
		assertEquals("", tracker.save());
	}

	@Test
	public void fishOutOfTrackedCrateLowersItsNumber()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);

		tracker.onEmptyClicked(3, PARTIAL, 110);
		tracker.onGameMessage(line(4, "bluefin"), 111);
		assertEquals(2, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void lastFishOutEndsTracking()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);

		tracker.onEmptyClicked(3, PARTIAL, 110);
		tracker.onGameMessage(line(6, "bluefin"), 111);
		tracker.onInventory(inventory(3, CAMPHOR), 111);

		assertEquals(CrateTracker.NOT_A_CRATE, tracker.displayCount(3, CAMPHOR));
		assertEquals("", tracker.save());
	}

	@Test
	public void fullCrateEmptiedInOneGoIsNotTracked()
	{
		tracker.onInventory(inventory(3, FULL), 100);
		tracker.onEmptyClicked(3, FULL, 100);
		tracker.onGameMessage(line(10, "bluefin"), 101);
		tracker.onInventory(inventory(3, CAMPHOR), 101);
		assertEquals("", tracker.save());
	}

	@Test
	public void numberFollowsCrateMovedToEmptySlot()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);

		tracker.onInventory(inventory(9, PARTIAL), 110);
		assertEquals(6, tracker.displayCount(9, PARTIAL));
	}

	@Test
	public void numberFollowsCrateSwappedWithAnotherItem()
	{
		crateWithCount(inventory(3, PARTIAL, 9, RAW), 3, 6, 100);

		tracker.onInventory(inventory(3, RAW, 9, PARTIAL), 110);
		assertEquals(6, tracker.displayCount(9, PARTIAL));
	}

	@Test
	public void numbersFollowTwoDifferentCratesSwappedWithEachOther()
	{
		crateWithCount(inventory(3, PARTIAL, 9, YELLOWFIN_FULL), 3, 6, 100);
		tracker.onEmptyClicked(9, YELLOWFIN_FULL, 110);
		tracker.onGameMessage(line(3, "yellowfin"), 111);
		tracker.onInventory(inventory(3, PARTIAL, 9, YELLOWFIN_PARTIAL), 111);

		tracker.onInventory(inventory(3, YELLOWFIN_PARTIAL, 9, PARTIAL), 120);
		assertEquals(7, tracker.displayCount(3, YELLOWFIN_PARTIAL));
		assertEquals(6, tracker.displayCount(9, PARTIAL));
	}

	@Test
	public void crateThatLeavesTheInventoryComesBackAsQuestionMark()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);

		tracker.onInventory(inventory(), 110);
		tracker.onInventory(inventory(3, PARTIAL), 120);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void fishOutOfQuestionMarkCrateLeavesItQuestionMark()
	{
		tracker.onInventory(inventory(3, PARTIAL), 100);
		tracker.onEmptyClicked(3, PARTIAL, 100);
		tracker.onGameMessage(line(2, "bluefin"), 101);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void clickOutsideBankChangesNothingAndIsUsedUp()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);

		tracker.onEmptyClicked(3, PARTIAL, 110);
		tracker.onGameMessage(NOT_AT_BANK, 111);
		assertEquals(6, tracker.displayCount(3, PARTIAL));

		// The click was answered, so a later line has no click waiting for it.
		tracker.onGameMessage(line(2, "bluefin"), 112);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void lineWithNoClickWaitingTurnsThatFishToQuestionMark()
	{
		crateWithCount(inventory(3, PARTIAL, 9, YELLOWFIN_FULL), 3, 6, 100);
		tracker.onEmptyClicked(9, YELLOWFIN_FULL, 110);
		tracker.onGameMessage(line(3, "yellowfin"), 111);
		tracker.onInventory(inventory(3, PARTIAL, 9, YELLOWFIN_PARTIAL), 111);

		tracker.onGameMessage(line(2, "bluefin"), 130);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
		assertEquals(7, tracker.displayCount(9, YELLOWFIN_PARTIAL));
	}

	@Test
	public void lineNamingAnotherFishTurnsClickedCrateToQuestionMark()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);

		tracker.onEmptyClicked(3, PARTIAL, 110);
		tracker.onGameMessage(line(2, "yellowfin"), 111);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void lineThatCannotBeReadTurnsOnlyClickedCrateToQuestionMark()
	{
		crateWithCount(inventory(3, PARTIAL, 4, FULL), 3, 6, 100);
		crateWithCount(inventory(3, PARTIAL, 4, PARTIAL), 4, 5, 110);
		assertEquals(6, tracker.displayCount(3, PARTIAL));

		tracker.onEmptyClicked(3, PARTIAL, 120);
		tracker.onGameMessage("You empty the crate and receive a raw bluefin.", 121);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
		assertEquals(5, tracker.displayCount(4, PARTIAL));
	}

	@Test
	public void unreadableLineWithNoClickTurnsEveryCrateToQuestionMark()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);

		tracker.onGameMessage("You empty the crate and something new happens.", 130);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void collapseCounterOnTheLineIsIgnored()
	{
		tracker.onInventory(inventory(3, FULL), 100);
		tracker.onEmptyClicked(3, FULL, 100);
		tracker.onGameMessage(line(4, "bluefin") + " (2)", 101);
		tracker.onInventory(inventory(3, PARTIAL), 101);
		assertEquals(6, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void repeatedWithdrawalsOfTheSameSizeEachCount()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 9, 100);

		for (int i = 0; i < 4; i++)
		{
			tracker.onEmptyClicked(3, PARTIAL, 110 + 2 * i);
			tracker.onGameMessage(line(1, "bluefin"), 111 + 2 * i);
		}
		assertEquals(5, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void lineInsideTheWaitCounts()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);

		tracker.onEmptyClicked(3, PARTIAL, 110);
		tracker.onTick(110 + CrateTracker.CLICK_TIMEOUT_TICKS);
		tracker.onGameMessage(line(2, "bluefin"), 110 + CrateTracker.CLICK_TIMEOUT_TICKS);
		assertEquals(4, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void clickStopsWaitingAfterTheWait()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);

		tracker.onEmptyClicked(3, PARTIAL, 110);
		tracker.onTick(110 + CrateTracker.CLICK_TIMEOUT_TICKS + 1);
		tracker.onGameMessage(line(2, "bluefin"), 110 + CrateTracker.CLICK_TIMEOUT_TICKS + 1);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void clicksWaitingOnTwoCratesOfTheSameFishTurnBothToQuestionMark()
	{
		crateWithCount(inventory(3, PARTIAL, 4, FULL), 3, 6, 100);
		crateWithCount(inventory(3, PARTIAL, 4, PARTIAL), 4, 5, 110);

		tracker.onEmptyClicked(3, PARTIAL, 120);
		tracker.onEmptyClicked(4, PARTIAL, 120);
		tracker.onGameMessage(line(2, "bluefin"), 121);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(4, PARTIAL));
	}

	@Test
	public void twoClicksOnTheSameCrateEachTakeTheirOwnLine()
	{
		tracker.onInventory(inventory(3, FULL), 100);
		tracker.onEmptyClicked(3, FULL, 100);
		tracker.onEmptyClicked(3, FULL, 100);

		tracker.onGameMessage(line(4, "bluefin"), 101);
		tracker.onInventory(inventory(3, PARTIAL), 101);
		tracker.onGameMessage(line(2, "bluefin"), 102);
		assertEquals(4, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void moreFishOutThanTheCountTurnsCrateToQuestionMark()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 3, 100);

		tracker.onEmptyClicked(3, PARTIAL, 110);
		tracker.onGameMessage(line(5, "bluefin"), 111);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void clickReportingTheWrongSlotUsesTheOnlyCrateOfThatKind()
	{
		tracker.onInventory(inventory(3, FULL), 100);
		tracker.onEmptyClicked(20, FULL, 100);
		tracker.onGameMessage(line(4, "bluefin"), 101);
		tracker.onInventory(inventory(3, PARTIAL), 101);
		assertEquals(6, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void drawingWithTheWrongSlotUsesTheOnlyCrateOfThatKind()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);
		assertEquals(6, tracker.displayCount(20, PARTIAL));
	}

	@Test
	public void everyFishNameIsRead()
	{
		int slot = 0;
		for (FishCrate fish : FishCrate.values())
		{
			tracker.onInventory(inventory(slot, fish.fullId), 100);
			tracker.onEmptyClicked(slot, fish.fullId, 100);
			tracker.onGameMessage(line(3, fish.chatName), 101);
			tracker.onInventory(inventory(slot, fish.partialId), 101);
			assertEquals(fish.name(), 7, tracker.displayCount(slot, fish.partialId));
			slot++;
		}
	}

	@Test
	public void savedCountComesBackWhenCrateIsInTheSameSlot()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);
		final String saved = tracker.save();
		assertEquals("3:" + PARTIAL + ":6", saved);

		final CrateTracker nextSession = new CrateTracker();
		nextSession.onInventory(inventory(3, PARTIAL), 5);
		nextSession.restore(saved);
		assertEquals(6, nextSession.displayCount(3, PARTIAL));
		assertFalse(nextSession.pollChanged());

		// With no grace period left over from saving, the count survives later ticks.
		nextSession.onTick(50);
		assertEquals(6, nextSession.displayCount(3, PARTIAL));
	}

	@Test
	public void savedCountIsDroppedWhenCrateIsNotInTheSameSlot()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);
		final String saved = tracker.save();

		final CrateTracker nextSession = new CrateTracker();
		nextSession.onInventory(inventory(4, PARTIAL), 5);
		nextSession.restore(saved);
		assertEquals(CrateTracker.UNKNOWN, nextSession.displayCount(4, PARTIAL));
		assertTrue(nextSession.pollChanged());
		assertEquals("", nextSession.save());
	}

	@Test
	public void damagedSavedTextIsIgnored()
	{
		tracker.onInventory(inventory(3, PARTIAL), 100);
		tracker.restore("nonsense,3:" + PARTIAL + ",3:" + PARTIAL + ":0,3:" + PARTIAL + ":10,,3:1:5");
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));

		tracker.restore(null);
		tracker.restore("");
		assertEquals("", tracker.save());
	}

	@Test
	public void resetForgetsEverything()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);
		tracker.reset();
		assertEquals("", tracker.save());
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void clickWithFullInventoryChangesNothingAndIsUsedUp()
	{
		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);

		tracker.onEmptyClicked(3, PARTIAL, 110);
		tracker.onGameMessage(NOT_ENOUGH_SPACE, 111);
		assertEquals(6, tracker.displayCount(3, PARTIAL));

		// The click was answered, so a later line has no click waiting for it.
		tracker.onGameMessage(line(2, "bluefin"), 112);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void twoFullCratesEmptiedInSameTickKeepRemainderOnSurvivingCrate()
	{
		tracker.onInventory(inventory(3, FULL, 4, FULL), 100);
		tracker.onEmptyClicked(3, FULL, 100);
		tracker.onEmptyClicked(4, FULL, 100);

		tracker.onGameMessage(line(10, "bluefin"), 100);
		tracker.onGameMessage(line(4, "bluefin"), 100);
		tracker.onInventory(inventory(3, CAMPHOR, 4, PARTIAL), 100);
		tracker.onTick(101);

		assertEquals(CrateTracker.NOT_A_CRATE, tracker.displayCount(3, CAMPHOR));
		assertEquals(6, tracker.displayCount(4, PARTIAL));
	}

	@Test
	public void twoFullCratesEmptiedInSameTickWhenInventoryUpdatesBeforeChatLines()
	{
		tracker.onInventory(inventory(3, FULL, 4, FULL), 100);
		tracker.onEmptyClicked(3, FULL, 100);
		tracker.onEmptyClicked(4, FULL, 100);

		tracker.onInventory(inventory(3, CAMPHOR, 4, PARTIAL), 100);
		tracker.onGameMessage(line(10, "bluefin"), 100);
		tracker.onGameMessage(line(4, "bluefin"), 100);
		tracker.onTick(101);

		assertEquals(6, tracker.displayCount(4, PARTIAL));
	}

	@Test
	public void partialCrateEmptiedAndSecondCrateBlockedByFullInventoryKeepsSecondCount()
	{
		crateWithCount(inventory(3, PARTIAL, 4, FULL), 3, 5, 100);
		crateWithCount(inventory(3, PARTIAL, 4, PARTIAL), 4, 4, 110);

		tracker.onEmptyClicked(3, PARTIAL, 120);
		tracker.onEmptyClicked(4, PARTIAL, 120);
		tracker.onGameMessage(line(5, "bluefin"), 120);
		tracker.onGameMessage(NOT_ENOUGH_SPACE, 120);
		tracker.onInventory(inventory(3, CAMPHOR, 4, PARTIAL), 120);
		tracker.onTick(121);

		assertEquals(CrateTracker.NOT_A_CRATE, tracker.displayCount(3, CAMPHOR));
		assertEquals(4, tracker.displayCount(4, PARTIAL));
	}

	@Test
	public void partialCrateEmptiedAndFullCratePartiallyEmptiedInSameTick()
	{
		crateWithCount(inventory(3, PARTIAL, 4, FULL), 3, 5, 100);

		tracker.onEmptyClicked(3, PARTIAL, 120);
		tracker.onEmptyClicked(4, FULL, 120);
		tracker.onGameMessage(line(5, "bluefin"), 120);
		tracker.onGameMessage(line(3, "bluefin"), 120);
		tracker.onInventory(inventory(3, CAMPHOR, 4, PARTIAL), 120);
		tracker.onTick(121);

		assertEquals(7, tracker.displayCount(4, PARTIAL));
	}

	@Test
	public void partialCrateEmptiedAndSecondPartialEmptiedWhenInventoryUpdatesBeforeChat()
	{
		crateWithCount(inventory(3, PARTIAL, 4, FULL), 3, 5, 100);
		crateWithCount(inventory(3, PARTIAL, 4, PARTIAL), 4, 6, 110);

		tracker.onEmptyClicked(3, PARTIAL, 120);
		tracker.onEmptyClicked(4, PARTIAL, 120);
		tracker.onInventory(inventory(3, CAMPHOR, 4, PARTIAL), 120);
		tracker.onGameMessage(line(5, "bluefin"), 120);
		tracker.onGameMessage(line(2, "bluefin"), 120);
		tracker.onTick(121);

		assertEquals(4, tracker.displayCount(4, PARTIAL));
	}

	@Test
	public void twoFullCratesWhereFirstPartiallyEmptiesAndSecondHitsFullInventory()
	{
		tracker.onInventory(inventory(3, FULL, 4, FULL), 100);
		tracker.onEmptyClicked(3, FULL, 100);
		tracker.onEmptyClicked(4, FULL, 100);

		tracker.onGameMessage(line(4, "bluefin"), 100);
		tracker.onGameMessage(NOT_ENOUGH_SPACE, 100);
		tracker.onInventory(inventory(3, PARTIAL, 4, FULL), 100);
		tracker.onTick(101);

		assertEquals(6, tracker.displayCount(3, PARTIAL));
		assertEquals(10, tracker.displayCount(4, FULL));
	}

	@Test
	public void unknownCrateEmptiedWithTrackedCratePartiallyEmptiedDropsToQuestionMark()
	{
		tracker.onInventory(inventory(3, PARTIAL, 4, FULL), 100);
		tracker.onEmptyClicked(3, PARTIAL, 100);
		tracker.onEmptyClicked(4, FULL, 100);

		tracker.onGameMessage(line(7, "bluefin"), 100);
		tracker.onGameMessage(line(5, "bluefin"), 100);
		tracker.onInventory(inventory(3, CAMPHOR, 4, PARTIAL), 100);
		tracker.onTick(101);

		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(4, PARTIAL));
	}

	@Test
	public void twoPartialCratesBothSurvivingAfterOneLineDropBothToQuestionMark()
	{
		crateWithCount(inventory(3, PARTIAL, 4, FULL), 3, 6, 100);
		crateWithCount(inventory(3, PARTIAL, 4, PARTIAL), 4, 5, 110);

		tracker.onEmptyClicked(3, PARTIAL, 120);
		tracker.onEmptyClicked(4, PARTIAL, 120);
		tracker.onGameMessage(line(2, "bluefin"), 120);
		tracker.onGameMessage(NOT_ENOUGH_SPACE, 120);
		tracker.onTick(121);

		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(4, PARTIAL));
	}

	@Test
	public void threeFullCratesEmptiedInSameTickKeepRemainderOnThird()
	{
		tracker.onInventory(inventory(3, FULL, 4, FULL, 5, FULL), 0, 100);
		tracker.onEmptyClicked(3, FULL, 100);
		tracker.onEmptyClicked(4, FULL, 100);
		tracker.onEmptyClicked(5, FULL, 100);

		tracker.onGameMessage(line(10, "bluefin"), 100);
		tracker.onGameMessage(line(10, "bluefin"), 100);
		tracker.onGameMessage(line(3, "bluefin"), 100);
		// Emptied camphor crates stack into one slot (0 -> 2); slot 4 receives a raw fish.
		tracker.onInventory(inventory(3, CAMPHOR, 4, RAW, 5, PARTIAL), 2, 100);
		tracker.onTick(101);

		assertEquals(7, tracker.displayCount(5, PARTIAL));
	}

	@Test
	public void sameTickEmptyStacksOntoExistingCamphorCrate()
	{
		tracker.onInventory(inventory(3, FULL, 4, FULL, 12, CAMPHOR), 5, 100);
		tracker.onEmptyClicked(3, FULL, 100);
		tracker.onEmptyClicked(4, FULL, 100);

		tracker.onGameMessage(line(10, "bluefin"), 100);
		tracker.onGameMessage(line(4, "bluefin"), 100);
		// Existing camphor stack in slot 12 grows 5 -> 6; slot 3 holds a raw bluefin.
		tracker.onInventory(inventory(3, RAW, 4, PARTIAL, 12, CAMPHOR), 6, 100);
		tracker.onTick(101);

		assertEquals(6, tracker.displayCount(4, PARTIAL));
	}

	@Test
	public void sameTickPartialEmptyStacksOntoExistingCamphorCrateWhenInventoryUpdatesFirst()
	{
		crateWithCount(inventory(3, PARTIAL, 4, FULL, 12, CAMPHOR), 3, 5, 100);
		crateWithCount(inventory(3, PARTIAL, 4, PARTIAL, 12, CAMPHOR), 4, 6, 110);
		tracker.onInventory(inventory(3, PARTIAL, 4, PARTIAL, 12, CAMPHOR), 5, 115);

		tracker.onEmptyClicked(3, PARTIAL, 120);
		tracker.onEmptyClicked(4, PARTIAL, 120);
		tracker.onInventory(inventory(3, RAW, 4, PARTIAL, 12, CAMPHOR), 6, 120);
		tracker.onGameMessage(line(5, "bluefin"), 120);
		tracker.onGameMessage(line(2, "bluefin"), 120);
		tracker.onTick(121);

		assertEquals(4, tracker.displayCount(4, PARTIAL));
	}

	@Test
	public void crateDroppedDuringMultiClickBatchWithoutCamphorGainDropsToQuestionMark()
	{
		tracker.onInventory(inventory(3, FULL, 4, FULL, 12, CAMPHOR), 5, 100);
		tracker.onEmptyClicked(3, FULL, 100);
		tracker.onEmptyClicked(4, FULL, 100);

		tracker.onGameMessage(line(10, "bluefin"), 100);
		tracker.onGameMessage(line(4, "bluefin"), 100);
		// Slot 3 disappeared without increasing the camphor stack (still 5).
		tracker.onInventory(inventory(4, PARTIAL, 12, CAMPHOR), 5, 100);
		tracker.onTick(101);

		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(4, PARTIAL));
	}

	@Test
	public void twoSameFishPartialCratesMovedInSameTickDropToQuestionMark()
	{
		crateWithCount(inventory(0, PARTIAL, 2, FULL), 0, 6, 100);
		crateWithCount(inventory(0, PARTIAL, 2, PARTIAL), 2, 3, 110);

		// Moving both identical partial crates into empty slots in one tick is ambiguous.
		tracker.onInventory(inventory(1, PARTIAL, 3, PARTIAL), 120);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(1, PARTIAL));
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(3, PARTIAL));
	}

	@Test
	public void onePartialCrateMovedWhileSameFishPartialDroppedInSameTickDropsToQuestionMark()
	{
		crateWithCount(inventory(0, PARTIAL, 2, FULL), 0, 3, 100);
		crateWithCount(inventory(0, PARTIAL, 2, PARTIAL), 2, 6, 110);

		// Slot 0 moved to slot 1 while slot 2 was dropped in the same tick.
		tracker.onInventory(inventory(1, PARTIAL), 120);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(1, PARTIAL));
	}

	@Test
	public void twoDifferentFishCratesMovedInSameTickBothKeepTheirCounts()
	{
		crateWithCount(inventory(0, PARTIAL, 2, YELLOWFIN_FULL), 0, 6, 100);
		tracker.onEmptyClicked(2, YELLOWFIN_FULL, 110);
		tracker.onGameMessage(line(3, "yellowfin"), 111);
		tracker.onInventory(inventory(0, PARTIAL, 2, YELLOWFIN_PARTIAL), 111);

		tracker.onInventory(inventory(1, PARTIAL, 3, YELLOWFIN_PARTIAL), 120);
		assertEquals(6, tracker.displayCount(1, PARTIAL));
		assertEquals(7, tracker.displayCount(3, YELLOWFIN_PARTIAL));
	}

	@Test
	public void fullInventoryWithExistingCamphorStackEmptiesLastFishCleanly()
	{
		crateWithCount(inventory(3, PARTIAL, 12, CAMPHOR), 3, 1, 100);
		tracker.onInventory(inventory(3, PARTIAL, 12, CAMPHOR), 5, 105);

		tracker.onEmptyClicked(3, PARTIAL, 110);
		tracker.onGameMessage(line(1, "bluefin"), 110);
		tracker.onInventory(inventory(3, RAW, 12, CAMPHOR), 6, 110);
		tracker.onTick(111);

		assertEquals(CrateTracker.NOT_A_CRATE, tracker.displayCount(3, RAW));
		assertEquals("", tracker.save());
	}

	@Test
	public void multiClickBatchAcrossDifferentFishWithFullInventoryNoOpAnswersBoth()
	{
		crateWithCount(inventory(3, PARTIAL, 4, FULL, 5, YELLOWFIN_FULL), 3, 5, 100);
		crateWithCount(inventory(3, PARTIAL, 4, PARTIAL, 5, YELLOWFIN_FULL), 4, 4, 110);
		tracker.onEmptyClicked(5, YELLOWFIN_FULL, 115);
		tracker.onGameMessage(line(3, "yellowfin"), 116);
		tracker.onInventory(inventory(3, PARTIAL, 4, PARTIAL, 5, YELLOWFIN_PARTIAL), 0, 116);

		tracker.onEmptyClicked(3, PARTIAL, 120);
		tracker.onEmptyClicked(4, PARTIAL, 120);
		tracker.onEmptyClicked(5, YELLOWFIN_PARTIAL, 120);
		tracker.onGameMessage(line(5, "bluefin"), 120);
		tracker.onGameMessage(NOT_ENOUGH_SPACE, 120);
		tracker.onGameMessage(NOT_ENOUGH_SPACE, 120);
		tracker.onInventory(inventory(3, CAMPHOR, 4, PARTIAL, 5, YELLOWFIN_PARTIAL), 1, 120);
		tracker.onTick(121);

		assertEquals(4, tracker.displayCount(4, PARTIAL));
		assertEquals(7, tracker.displayCount(5, YELLOWFIN_PARTIAL));

		// Yellowfin's click was consumed by the second no-op, so an unclicked line turns it to "?".
		tracker.onGameMessage(line(1, "yellowfin"), 122);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(5, YELLOWFIN_PARTIAL));
	}

	@Test
	public void interleavedCrossFishNoOpAnswersMiddleClickInsteadOfOpenBatch()
	{
		crateWithCount(inventory(3, PARTIAL, 4, FULL, 5, YELLOWFIN_FULL), 3, 5, 100);
		crateWithCount(inventory(3, PARTIAL, 4, PARTIAL, 5, YELLOWFIN_FULL), 4, 4, 110);
		tracker.onEmptyClicked(5, YELLOWFIN_FULL, 115);
		tracker.onGameMessage(line(3, "yellowfin"), 116);
		tracker.onInventory(inventory(3, PARTIAL, 4, PARTIAL, 5, YELLOWFIN_PARTIAL), 0, 116);

		// Click order: bluefin(3), yellowfin(5), bluefin(4).
		tracker.onEmptyClicked(3, PARTIAL, 120);
		tracker.onEmptyClicked(5, YELLOWFIN_PARTIAL, 120);
		tracker.onEmptyClicked(4, PARTIAL, 120);
		tracker.onGameMessage(line(5, "bluefin"), 120);
		tracker.onGameMessage(NOT_ENOUGH_SPACE, 120);
		tracker.onGameMessage(line(2, "bluefin"), 120);
		tracker.onInventory(inventory(3, CAMPHOR, 4, PARTIAL, 5, YELLOWFIN_PARTIAL), 1, 120);
		tracker.onTick(121);

		assertEquals(2, tracker.displayCount(4, PARTIAL));
		assertEquals(7, tracker.displayCount(5, YELLOWFIN_PARTIAL));

		// Yellowfin's click was answered by the middle no-op, so an unclicked yellowfin line drops it to "?".
		tracker.onGameMessage(line(1, "yellowfin"), 122);
		assertEquals(CrateTracker.UNKNOWN, tracker.displayCount(5, YELLOWFIN_PARTIAL));
	}

	@Test
	public void everyFishCrateLookupAndUniqueLabel()
	{
		final java.util.Set<String> labels = new java.util.HashSet<>();
		for (FishCrate fish : FishCrate.values())
		{
			assertEquals(fish, FishCrate.forCrateId(fish.fullId));
			assertEquals(fish, FishCrate.forCrateId(fish.partialId));
			assertEquals(fish, FishCrate.forChatName(fish.chatName));
			assertEquals(fish, FishCrate.forChatName(fish.chatName.toUpperCase(java.util.Locale.ROOT)));
			assertTrue("Duplicate label " + fish.label, labels.add(fish.label));
		}
	}

	@Test
	public void onlyCrateLinesAreActedOn()
	{
		assertTrue(CrateTracker.isCrateLine(line(6, "bluefin")));
		assertTrue(CrateTracker.isCrateLine(line(1, "yellowfin") + " (4)"));
		assertTrue(CrateTracker.isCrateLine(NOT_AT_BANK + " (13)"));
		assertTrue(CrateTracker.isCrateLine(NOT_ENOUGH_SPACE));
		assertFalse(CrateTracker.isCrateLine("You successfully cook the yellowfin."));

		crateWithCount(inventory(3, PARTIAL), 3, 6, 100);
		tracker.onEmptyClicked(3, PARTIAL, 110);
		tracker.onGameMessage("You successfully cook the yellowfin.", 111);
		tracker.onGameMessage(line(2, "bluefin"), 111);
		assertEquals(4, tracker.displayCount(3, PARTIAL));
	}
}
