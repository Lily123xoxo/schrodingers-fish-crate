package com.schrodingersfishcrate;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import javax.inject.Inject;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.WidgetItemOverlay;
import net.runelite.client.ui.overlay.components.TextComponent;

/**
 * Draws the number of fish left on each filled fish crate in the inventory, in the same place and
 * font as RuneLite's Item Charges numbers. A crate with an unknown count gets "?".
 */
class FishCrateOverlay extends WidgetItemOverlay
{
	private final SchrodingersFishCratePlugin plugin;
	private final SchrodingersFishCrateConfig config;

	@Inject
	FishCrateOverlay(SchrodingersFishCratePlugin plugin, SchrodingersFishCrateConfig config)
	{
		this.plugin = plugin;
		this.config = config;
		showOnInventory();
		// The inventory as shown beside the open cargo hold.
		showOnInterfaces(InterfaceID.SAILING_BOAT_CARGOHOLD_SIDE);
	}

	@Override
	public void renderItemOverlay(Graphics2D graphics, int itemId, WidgetItem widgetItem)
	{
		final FishCrate fish = FishCrate.forCrateId(itemId);
		if (fish == null)
		{
			return;
		}
		if (itemId == fish.fullId && !config.showFullCrateCount())
		{
			return;
		}

		final int count = plugin.getTracker().displayCount(widgetItem.getWidget().getIndex(), itemId);
		if (count == CrateTracker.NOT_A_CRATE)
		{
			return;
		}

		graphics.setFont(FontManager.getRunescapeSmallFont());

		final Rectangle bounds = widgetItem.getCanvasBounds();
		final TextComponent text = new TextComponent();
		text.setPosition(new Point(bounds.x - 1, bounds.y + 15));
		text.setText(count == CrateTracker.UNKNOWN ? "?" : String.valueOf(count));
		text.setColor(Color.WHITE);
		text.render(graphics);
	}
}
