package com.schrodingersfishcrate;

import java.awt.Color;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.runelite.api.gameval.ItemID;

/**
 * The six kinds of fish crate. Each kind has two items: the full crate, and the partially emptied
 * crate it turns into once some of its fish have been taken out.
 */
enum FishCrate
{
	GIANT_KRILL("giant krill", "Kri", new Color(0xFF, 0x8D, 0xA1), ItemID.FISH_CRATE_GIANT_KRILL, ItemID.FISH_CRATE_GIANT_KRILL_VAR),
	HADDOCK("haddock", "Had", new Color(0xD1, 0xD5, 0xDB), ItemID.FISH_CRATE_HADDOCK, ItemID.FISH_CRATE_HADDOCK_VAR),
	YELLOWFIN("yellowfin", "Yel", new Color(0xFA, 0xCC, 0x15), ItemID.FISH_CRATE_YELLOWFIN, ItemID.FISH_CRATE_YELLOWFIN_VAR),
	HALIBUT("halibut", "Hal", new Color(0xD4, 0xA3, 0x73), ItemID.FISH_CRATE_HALIBUT, ItemID.FISH_CRATE_HALIBUT_VAR),
	BLUEFIN("bluefin", "Blu", new Color(0x60, 0xA5, 0xFA), ItemID.FISH_CRATE_BLUEFIN, ItemID.FISH_CRATE_BLUEFIN_VAR),
	MARLIN("marlin", "Mar", new Color(0x22, 0xD3, 0xEE), ItemID.FISH_CRATE_MARLIN, ItemID.FISH_CRATE_MARLIN_VAR);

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
	/** Short three-letter label drawn on crate icons when fish labels are enabled. */
	final String label;
	/** Colour of the short fish label, matched to the fish inside the crate. */
	final Color labelColor;
	final int fullId;
	final int partialId;

	FishCrate(String chatName, String label, Color labelColor, int fullId, int partialId)
	{
		this.chatName = chatName;
		this.label = label;
		this.labelColor = labelColor;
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
		return BY_CHAT_NAME.get(name.toLowerCase(Locale.ROOT));
	}
}
