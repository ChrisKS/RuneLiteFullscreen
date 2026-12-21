package com.centeredui;

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(CenteredUiConfig.GROUP)
public interface CenteredUiConfig extends Config
{
	String GROUP = "centered-ui";
	String WIDTH = "width";
	String HEIGHT = "height";
	String CAPTURE = "captureSize";

	@ConfigItem(
		keyName = WIDTH,
		name = "UI box width",
		description = "Width of the box the interface is laid out in. 0 = take the window size the first time the plugin runs.",
		position = 0
	)
	@Range(max = 10000)
	@Units(Units.PIXELS)
	default int width()
	{
		return 0;
	}

	@ConfigItem(
		keyName = HEIGHT,
		name = "UI box height",
		description = "Height of the box the interface is laid out in. 0 = take the window size the first time the plugin runs.",
		position = 1
	)
	@Range(max = 10000)
	@Units(Units.PIXELS)
	default int height()
	{
		return 0;
	}

	@ConfigItem(
		keyName = CAPTURE,
		name = "Use current window size",
		description = "Tick while the window is at the size you want the UI box to be (un-maximize first). Unticks itself.",
		position = 2
	)
	default boolean captureSize()
	{
		return false;
	}

	@ConfigItem(
		keyName = "showBorder",
		name = "Show border",
		description = "Draw an outline around the UI box",
		position = 3
	)
	default boolean showBorder()
	{
		return false;
	}

	@Alpha
	@ConfigItem(
		keyName = "borderColor",
		name = "Border color",
		description = "Color of the UI box outline",
		position = 4
	)
	default Color borderColor()
	{
		return new Color(255, 255, 255, 90);
	}
}
