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
	String MINIMUM_SIZE = "minimumSize";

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
		description = "Click (tick or untick) while the window is at the size you want the UI box to be. Does nothing while maximized.",
		position = 2
	)
	default boolean captureSize()
	{
		return false;
	}

	@ConfigItem(
		keyName = MINIMUM_SIZE,
		name = "Box is minimum window size",
		description = "Stop the window from being made smaller than the UI box",
		position = 3
	)
	default boolean minimumSize()
	{
		return false;
	}

	@ConfigItem(
		keyName = "restoreToBox",
		name = "Un-maximize to box size",
		description = "When the window leaves maximized, size it so the game area is exactly the UI box",
		position = 4
	)
	default boolean restoreToBox()
	{
		return true;
	}

	@ConfigItem(
		keyName = "dimOutside",
		name = "Dim outside box",
		description = "Shade the game view outside the UI box",
		position = 5
	)
	default boolean dimOutside()
	{
		return false;
	}

	@Alpha
	@ConfigItem(
		keyName = "dimColor",
		name = "Dim color",
		description = "Color used outside the UI box; the alpha sets how strong it is",
		position = 6
	)
	default Color dimColor()
	{
		return new Color(0, 0, 0, 120);
	}

	@ConfigItem(
		keyName = "showBorder",
		name = "Show border",
		description = "Draw an outline around the UI box",
		position = 7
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
		position = 8
	)
	default Color borderColor()
	{
		return new Color(255, 255, 255, 90);
	}
}
