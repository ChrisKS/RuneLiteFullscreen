package com.centeredui;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

class CenteredUiOverlay extends Overlay
{
	private final Client client;
	private final CenteredUiPlugin plugin;
	private final CenteredUiConfig config;

	@Inject
	CenteredUiOverlay(Client client, CenteredUiPlugin plugin, CenteredUiConfig config)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.UNDER_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Rectangle box = plugin.getBox();
		if (box.isEmpty())
		{
			return null;
		}

		if (config.dimOutside())
		{
			// Four bands around the box: top, bottom, left, right.
			int cw = client.getCanvasWidth();
			int ch = client.getCanvasHeight();
			graphics.setColor(config.dimColor());
			graphics.fillRect(0, 0, cw, box.y);
			graphics.fillRect(0, box.y + box.height, cw, ch - box.y - box.height);
			graphics.fillRect(0, box.y, box.x, box.height);
			graphics.fillRect(box.x + box.width, box.y, cw - box.x - box.width, box.height);
		}

		if (!config.showBorder())
		{
			return null;
		}

		graphics.setColor(config.borderColor());
		graphics.setStroke(new BasicStroke(1));
		graphics.drawRect(box.x, box.y, box.width - 1, box.height - 1);
		return null;
	}
}
