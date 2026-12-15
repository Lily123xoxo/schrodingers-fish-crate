package com.schrodingersfishcrate;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.api.widgets.WidgetUtil;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.WidgetItemOverlay;
import net.runelite.client.ui.overlay.components.TextComponent;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import net.runelite.client.util.ColorUtil;

/**
 * Draws the number of fish left on each unstacked filled fish crate in the inventory, an optional
 * hover tooltip, and an optional short fish label (also shown in the bank and cargo hold grids).
 */
class FishCrateOverlay extends WidgetItemOverlay
{
	private final Client client;
	private final TooltipManager tooltipManager;
	private final SchrodingersFishCratePlugin plugin;
	private final SchrodingersFishCrateConfig config;
	private final TextComponent textComponent = new TextComponent();

	@Inject
	FishCrateOverlay(
		Client client,
		TooltipManager tooltipManager,
		SchrodingersFishCratePlugin plugin,
		SchrodingersFishCrateConfig config)
	{
		this.client = client;
		this.tooltipManager = tooltipManager;
		this.plugin = plugin;
		this.config = config;
		showOnInventory();
		showOnBank();
		// Cargo hold grid (for fish labels), plus cargo hold and GIM shared storage side inventories.
		showOnInterfaces(
			InterfaceID.SAILING_BOAT_CARGOHOLD,
			InterfaceID.SAILING_BOAT_CARGOHOLD_SIDE,
			InterfaceID.SHARED_BANK_SIDE
		);
	}

	@Override
	public void renderItemOverlay(Graphics2D graphics, int itemId, WidgetItem widgetItem)
	{
		final FishCrate fish = FishCrate.forCrateId(itemId);
		if (fish == null)
		{
			return;
		}

		final int componentId = widgetItem.getWidget().getId();
		final int interfaceId = WidgetUtil.componentToInterface(componentId);
		final boolean isNonInventory = interfaceId == InterfaceID.BANKMAIN
			|| interfaceId == InterfaceID.SHARED_BANK
			|| interfaceId == InterfaceID.TRADEMAIN
			|| interfaceId == InterfaceID.SAILING_BOAT_CARGOHOLD
			|| componentId == InterfaceID.Bankside.LOOTINGBAG_ITEMS;
		final boolean skipCount = isNonInventory || widgetItem.getQuantity() > 1;
		if (skipCount && !config.showFishLabels())
		{
			return;
		}

		final Rectangle bounds = widgetItem.getCanvasBounds();
		final boolean outline = config.textStyle() == SchrodingersFishCrateConfig.TextStyle.OUTLINE;

		graphics.setFont(fontFor(config.fontStyle()));
		final FontMetrics metrics = graphics.getFontMetrics();

		if (config.showFishLabels())
		{
			renderText(graphics, bounds, metrics, fish.label, fish.labelColor, config.fishLabelPosition(), outline);
		}

		if (skipCount)
		{
			return;
		}

		final int count = plugin.getTracker().displayCount(widgetItem.getWidget().getIndex(), itemId);
		if (count == CrateTracker.NOT_A_CRATE)
		{
			return;
		}

		final String countLabel = count == CrateTracker.UNKNOWN ? "?" : String.valueOf(count);
		final Color countColor = colorFor(count);

		if (config.showTooltips() && !client.isMenuOpen())
		{
			final net.runelite.api.Point mouse = client.getMouseCanvasPosition();
			if (mouse != null && bounds.contains(mouse.getX(), mouse.getY()))
			{
				final String colouredCount = ColorUtil.wrapWithColorTag(countLabel, countColor);
				tooltipManager.add(new Tooltip("Raw " + fish.chatName + ": " + colouredCount + " / " + FishCrate.CAPACITY));
			}
		}

		if (itemId == fish.fullId && !config.showFullCrateCount())
		{
			return;
		}

		renderText(graphics, bounds, metrics, countLabel, countColor, config.textPosition(), outline);
	}

	private void renderText(
		Graphics2D graphics,
		Rectangle bounds,
		FontMetrics metrics,
		String label,
		Color color,
		SchrodingersFishCrateConfig.TextPosition position,
		boolean outline)
	{
		textComponent.setPosition(positionFor(bounds, metrics, label, position));
		textComponent.setText(label);
		textComponent.setColor(color);
		textComponent.setOutline(outline);
		textComponent.render(graphics);
	}

	private Color colorFor(int count)
	{
		if (count == CrateTracker.UNKNOWN)
		{
			return config.unknownColor();
		}
		if (count == FishCrate.CAPACITY)
		{
			return config.fullColor();
		}
		return config.partialColor();
	}

	private static Font fontFor(SchrodingersFishCrateConfig.FontStyle style)
	{
		switch (style)
		{
			case REGULAR:
				return FontManager.getRunescapeFont();
			case BOLD:
				return FontManager.getRunescapeBoldFont();
			case SMALL:
			default:
				return FontManager.getRunescapeSmallFont();
		}
	}

	private static Point positionFor(
		Rectangle bounds,
		FontMetrics metrics,
		String label,
		SchrodingersFishCrateConfig.TextPosition position)
	{
		final int leftX = bounds.x - 1;
		final int rightX = bounds.x + bounds.width - metrics.stringWidth(label);
		final int topY = bounds.y + Math.max(15, metrics.getAscent() + 2);
		final int bottomY = bounds.y + bounds.height - 1;

		switch (position)
		{
			case TOP_RIGHT:
				return new Point(rightX, topY);
			case BOTTOM_LEFT:
				return new Point(leftX, bottomY);
			case BOTTOM_RIGHT:
				return new Point(rightX, bottomY);
			case TOP_LEFT:
			default:
				return new Point(leftX, topY);
		}
	}
}
