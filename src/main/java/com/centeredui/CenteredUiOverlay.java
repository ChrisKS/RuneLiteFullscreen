package com.centeredui;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

class CenteredUiOverlay extends Overlay
{
	private final CenteredUiPlugin plugin;
	private final CenteredUiConfig config;

	@Inject
	CenteredUiOverlay(CenteredUiPlugin plugin, CenteredUiConfig config)
	{
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.UNDER_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Rectangle box = plugin.getBox();
		if (!config.showBorder() || box.isEmpty())
		{
			return null;
		}

		graphics.setColor(config.borderColor());
		graphics.setStroke(new BasicStroke(1));
		graphics.drawRect(box.x, box.y, box.width - 1, box.height - 1);
		return null;
	}
}
