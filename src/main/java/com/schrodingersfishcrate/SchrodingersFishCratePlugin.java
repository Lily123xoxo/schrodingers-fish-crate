package com.schrodingersfishcrate;

import com.google.inject.Provides;
import java.util.Arrays;
import javax.inject.Inject;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.Text;

/**
 * Shows how many raw fish are left in each fish crate in the inventory.
 *
 * <p>This class only passes what the client reports (clicks, the game's chat lines, the inventory,
 * game ticks) to a {@link CrateTracker}, and keeps the tracker's counts saved per account.
 */
@Slf4j
@PluginDescriptor(
	name = "Schrödinger's Fish Crate",
	description = "Shows how many raw fish are left inside a fish crate in your inventory",
	tags = {"sailing", "fish", "crate", "trawling", "uim", "ironman", "count", "schrodinger", "schrodingers"}
)
public class SchrodingersFishCratePlugin extends Plugin
{
	private static final String EMPTY_OPTION = "Empty";
	private static final String SAVED_CRATES_KEY = "trackedCrates";
	private static final int INVENTORY_SIZE = 28;
	private static final int NO_ITEM = -1;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ConfigManager configManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private FishCrateOverlay overlay;

	@Getter(AccessLevel.PACKAGE)
	private final CrateTracker tracker = new CrateTracker();

	/** Whether the plugin is active, checked by deferred startUp work on the client thread. */
	private volatile boolean running;
	/** Whether this account's saved counts have been read since login. Nothing is saved before that. */
	private boolean savedCratesLoaded;
	/** The tick of the last click on "Empty", only for the debug log. */
	private int lastEmptyClickTick = -1;

	/** Whether a chat line was printed by the game itself, not typed by a player. */
	static boolean isFromGame(ChatMessageType type)
	{
		return type == ChatMessageType.GAMEMESSAGE || type == ChatMessageType.SPAM;
	}

	@Override
	protected void startUp() throws Exception
	{
		running = true;
		overlayManager.add(overlay);
		clientThread.invokeLater(() ->
		{
			if (!running)
			{
				return;
			}
			forgetSession();
			if (client.getGameState() == GameState.LOGGED_IN)
			{
				loadSavedCrates();
			}
		});
	}

	@Override
	protected void shutDown() throws Exception
	{
		running = false;
		overlayManager.remove(overlay);
		clientThread.invokeLater(this::forgetSession);
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			forgetSession();
		}
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		// A different account, or a different kind of world: its crates are saved separately.
		forgetSession();
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (!savedCratesLoaded)
		{
			loadSavedCrates();
		}
		tracker.onTick(client.getTickCount());
		saveCratesIfChanged();
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() != InventoryID.INV)
		{
			return;
		}
		final ItemContainer inventory = event.getItemContainer();
		tracker.onInventory(itemIds(inventory), camphorCrateCount(inventory), client.getTickCount());
		saveCratesIfChanged();
	}

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		if (event.isConsumed() || !EMPTY_OPTION.equalsIgnoreCase(Text.removeTags(event.getMenuOption())))
		{
			return;
		}

		final Widget widget = event.getWidget();
		int itemId = event.getItemId();
		if (FishCrate.forCrateId(itemId) == null && widget != null)
		{
			itemId = widget.getItemId();
		}
		if (FishCrate.forCrateId(itemId) == null)
		{
			return;
		}

		final int slot = widget != null ? widget.getIndex() : event.getParam0();
		final int tick = client.getTickCount();
		lastEmptyClickTick = tick;
		log.debug("Empty clicked on item {} in slot {} at tick {}", itemId, slot, tick);
		tracker.onEmptyClicked(slot, itemId, tick);
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (!isFromGame(event.getType()))
		{
			return;
		}

		final String line = Text.removeTags(event.getMessage());
		if (!CrateTracker.isCrateLine(line))
		{
			return;
		}

		final int tick = client.getTickCount();
		log.debug("Crate line \"{}\" at tick {}, {} tick(s) after the last Empty click",
			line, tick, lastEmptyClickTick < 0 ? "?" : String.valueOf(tick - lastEmptyClickTick));
		tracker.onGameMessage(line, tick);
		saveCratesIfChanged();
	}

	@Provides
	SchrodingersFishCrateConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SchrodingersFishCrateConfig.class);
	}

	private void forgetSession()
	{
		tracker.reset();
		savedCratesLoaded = false;
		lastEmptyClickTick = -1;
	}

	private void loadSavedCrates()
	{
		if (client.getGameState() != GameState.LOGGED_IN || configManager.getRSProfileKey() == null)
		{
			return;
		}

		final ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		tracker.onInventory(itemIds(inventory), camphorCrateCount(inventory), client.getTickCount());
		tracker.restore(configManager.getRSProfileConfiguration(SchrodingersFishCrateConfig.GROUP, SAVED_CRATES_KEY));
		savedCratesLoaded = true;
	}

	private void saveCratesIfChanged()
	{
		if (!savedCratesLoaded || !tracker.pollChanged())
		{
			return;
		}

		final String saved = tracker.save();
		if (saved.isEmpty())
		{
			configManager.unsetRSProfileConfiguration(SchrodingersFishCrateConfig.GROUP, SAVED_CRATES_KEY);
		}
		else
		{
			configManager.setRSProfileConfiguration(SchrodingersFishCrateConfig.GROUP, SAVED_CRATES_KEY, saved);
		}
	}

	/** The item id in each inventory slot, with {@link #NO_ITEM} for an empty slot. */
	private static int[] itemIds(ItemContainer inventory)
	{
		final int[] ids = new int[INVENTORY_SIZE];
		Arrays.fill(ids, NO_ITEM);
		if (inventory != null)
		{
			final Item[] items = inventory.getItems();
			for (int slot = 0; slot < items.length && slot < INVENTORY_SIZE; slot++)
			{
				ids[slot] = items[slot].getId();
			}
		}
		return ids;
	}

	/** Total quantity of stacked camphor crates currently in the inventory. */
	private static int camphorCrateCount(ItemContainer inventory)
	{
		int total = 0;
		if (inventory != null)
		{
			for (Item item : inventory.getItems())
			{
				if (item.getId() == ItemID.CAMPHOR_CRATE)
				{
					total += item.getQuantity();
				}
			}
		}
		return total;
	}
}
