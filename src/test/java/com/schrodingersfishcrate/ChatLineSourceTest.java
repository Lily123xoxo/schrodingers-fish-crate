package com.schrodingersfishcrate;

import net.runelite.api.ChatMessageType;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** Only lines printed by the game count; a player typing the same words must be ignored. */
public class ChatLineSourceTest
{
	@Test
	public void linesFromTheGameCount()
	{
		assertTrue(SchrodingersFishCratePlugin.isFromGame(ChatMessageType.GAMEMESSAGE));
		assertTrue(SchrodingersFishCratePlugin.isFromGame(ChatMessageType.SPAM));
	}

	@Test
	public void linesTypedByPlayersDoNot()
	{
		assertFalse(SchrodingersFishCratePlugin.isFromGame(ChatMessageType.PUBLICCHAT));
		assertFalse(SchrodingersFishCratePlugin.isFromGame(ChatMessageType.MODCHAT));
		assertFalse(SchrodingersFishCratePlugin.isFromGame(ChatMessageType.PRIVATECHAT));
		assertFalse(SchrodingersFishCratePlugin.isFromGame(ChatMessageType.FRIENDSCHAT));
		assertFalse(SchrodingersFishCratePlugin.isFromGame(ChatMessageType.CLAN_CHAT));
		assertFalse(SchrodingersFishCratePlugin.isFromGame(ChatMessageType.CLAN_GUEST_CHAT));
		assertFalse(SchrodingersFishCratePlugin.isFromGame(ChatMessageType.CLAN_GIM_CHAT));
	}
}
