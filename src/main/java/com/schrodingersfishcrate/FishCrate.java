package com.schrodingersfishcrate;

import java.util.HashMap;
import java.util.Map;
import net.runelite.api.gameval.ItemID;

/**
 * The six kinds of fish crate. Each kind has two items: the full crate, and the partially emptied
 * crate it turns into once some of its fish have been taken out.
 */
enum FishCrate
{
	GIANT_KRILL("giant krill", ItemID.FISH_CRATE_GIANT_KRILL, ItemID.FISH_CRATE_GIANT_KRILL_VAR),
	HADDOCK("haddock", ItemID.FISH_CRATE_HADDOCK, ItemID.FISH_CRATE_HADDOCK_VAR),
	YELLOWFIN("yellowfin", ItemID.FISH_CRATE_YELLOWFIN, ItemID.FISH_CRATE_YELLOWFIN_VAR),
	HALIBUT("halibut", ItemID.FISH_CRATE_HALIBUT, ItemID.FISH_CRATE_HALIBUT_VAR),
	BLUEFIN("bluefin", ItemID.FISH_CRATE_BLUEFIN, ItemID.FISH_CRATE_BLUEFIN_VAR),
	MARLIN("marlin", ItemID.FISH_CRATE_MARLIN, ItemID.FISH_CRATE_MARLIN_VAR);

	/** How many raw fish a full crate holds. */
	static final int CAPACITY = 10;

	private static final Map<Integer, FishCrate> BY_CRATE_ID = new HashMap<>();
	private static final Map<String, FishCrate> BY_CHAT_NAME = new HashMap<>();

	static
	{
		for (FishCrate crate : values())
		{
			BY_CRATE_ID.put(crate.fullId, crate);
			BY_CRATE_ID.put(crate.partialId, crate);
			BY_CHAT_NAME.put(crate.chatName, crate);
		}
	}

	/** The fish's name as the game's chat line writes it after "raw". */
	final String chatName;
	final int fullId;
	final int partialId;

	FishCrate(String chatName, int fullId, int partialId)
	{
		this.chatName = chatName;
		this.fullId = fullId;
		this.partialId = partialId;
	}

	/** The kind of crate an item is, or null when the item is not a filled fish crate. */
	static FishCrate forCrateId(int itemId)
	{
		return BY_CRATE_ID.get(itemId);
	}

	/** The kind of crate a chat line's fish name belongs to, or null when the name is not known. */
	static FishCrate forChatName(String name)
	{
		return BY_CHAT_NAME.get(name.toLowerCase());
	}
}
