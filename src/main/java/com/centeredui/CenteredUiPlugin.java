package com.centeredui;

import com.google.inject.Provides;
import java.awt.Canvas;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.ComponentListener;
import java.awt.event.WindowEvent;
import java.awt.event.WindowStateListener;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ContainableFrame;
import net.runelite.client.ui.overlay.OverlayManager;

/**
 * Lets the 3D game view fill a maximized/fullscreen window while the interface
 * (minimap, chatbox, inventory, HUD, bank and other modals) is laid out as if the
 * window were still a smaller size, centered on the screen.
 * <p>
 * Both resizable layouts (classic and modern) share one structure: a full-canvas
 * "gameframe" layer holding the 3D viewport plus every UI container. The viewport is
 * left alone. Every other child of the gameframe is re-laid out against a virtual
 * parent of the configured size, offset to the middle of the canvas: positions via
 * forced positions, and sizes that depend on the parent by adjusting their original
 * width/height. The viewport trackers (which hold the HUD and modals and which the
 * game sizes to the full viewport) are clamped to the box.
 */
@Slf4j
@PluginDescriptor(
	name = "Centered UI",
	description = "Fullscreen game view with the interface kept at a smaller, centered size",
	tags = {"fullscreen", "maximize", "resizable", "center", "interface", "widescreen", "ultrawide"}
)
public class CenteredUiPlugin extends Plugin
{
	/** Client code of the 3D viewport component. */
	private static final int VIEWPORT_CONTENT_TYPE = 1337;

	private static final int[] GAMEFRAMES = {
		InterfaceID.ToplevelOsrsStretch.GAMEFRAME,
		InterfaceID.ToplevelPreEoc.GAMEFRAME,
	};

	/** Sized by the game to the whole viewport; these get clamped to the box. */
	private static final Set<Integer> TRACKERS = Set.of(
		InterfaceID.ToplevelOsrsStretch.VIEWPORT_TRACKER_BACK,
		InterfaceID.ToplevelOsrsStretch.VIEWPORT_TRACKER_FRONT,
		InterfaceID.ToplevelPreEoc.VIEWPORT_TRACKER_BACK,
		InterfaceID.ToplevelPreEoc.VIEWPORT_TRACKER_FRONT
	);

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private CenteredUiConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private CenteredUiOverlay overlay;

	/** The game's own original width/height values, and the ones we last wrote, per component. */
	private final Map<Integer, SizeState> sizeStates = new HashMap<>();
	/** Components we have given a forced position. */
	private final Set<Integer> forced = new HashSet<>();
	private int activeGameframe = -1;

	/** The UI box in canvas coordinates; empty while the plugin is not changing anything. */
	private final Rectangle box = new Rectangle();

	// Window handling; only touched on the Swing event thread.
	private JFrame frame;
	/** RuneLite's panel holding the game; its minimum size sets the window's minimum size. */
	private Component gamePanel;
	private Dimension gamePanelOriginalMinimum;
	private final WindowStateListener windowStateListener = this::onWindowStateChanged;
	private final ComponentListener windowResizeListener = new ComponentAdapter()
	{
		@Override
		public void componentResized(ComponentEvent e)
		{
			// A fast drag can take the window below its minimum size; put it back after the drag step.
			SwingUtilities.invokeLater(CenteredUiPlugin.this::enforceMinimumSize);
		}
	};

	@Provides
	CenteredUiConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(CenteredUiConfig.class);
	}

	@Override
	protected void startUp()
	{
		overlayManager.add(overlay);
		SwingUtilities.invokeLater(this::applyMinimumSize);
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(overlay);
		clientThread.invoke(this::restore);
		SwingUtilities.invokeLater(this::detachWindow);
	}

	Rectangle getBox()
	{
		return box;
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!CenteredUiConfig.GROUP.equals(event.getGroup()))
		{
			return;
		}

		String key = event.getKey();
		if (CenteredUiConfig.WIDTH.equals(key) || CenteredUiConfig.HEIGHT.equals(key) || CenteredUiConfig.MINIMUM_SIZE.equals(key))
		{
			SwingUtilities.invokeLater(this::applyMinimumSize);
		}

		// Any click on the checkbox, tick or untick, records the size. (Unticking it in code
		// doesn't refresh the settings panel, so it's not used as a one-shot.)
		if (CenteredUiConfig.CAPTURE.equals(key))
		{
			JFrame f = frame;
			if (f != null && (f.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH)
			{
				log.debug("Not capturing the UI box size while maximized");
				return;
			}
			clientThread.invoke(this::captureWindowSize);
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		// In case the window wasn't ready when the plugin started.
		if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.LOGGED_IN)
		{
			SwingUtilities.invokeLater(this::applyMinimumSize);
		}
	}

	@Subscribe
	public void onBeforeRender(BeforeRender event)
	{
		apply();
	}

	private Widget findGameframe()
	{
		if (!client.isResized())
		{
			return null;
		}

		for (int id : GAMEFRAMES)
		{
			Widget w = client.getWidget(id);
			if (w != null && w.getWidth() > 0 && w.getHeight() > 0)
			{
				return w;
			}
		}
		return null;
	}

	private void captureWindowSize()
	{
		Widget gameframe = findGameframe();
		int w = gameframe != null ? gameframe.getWidth() : client.getCanvasWidth();
		int h = gameframe != null ? gameframe.getHeight() : client.getCanvasHeight();
		if (w <= 0 || h <= 0)
		{
			return;
		}

		log.debug("Capturing UI box size {}x{}", w, h);
		configManager.setConfiguration(CenteredUiConfig.GROUP, CenteredUiConfig.WIDTH, w);
		configManager.setConfiguration(CenteredUiConfig.GROUP, CenteredUiConfig.HEIGHT, h);
	}

	private void apply()
	{
		Widget gameframe = findGameframe();
		if (gameframe == null || gameframe.getId() != activeGameframe)
		{
			// Fixed mode, logged out, or the layout was switched: the old widgets are
			// gone or rebuilt, so only our bookkeeping needs clearing.
			restore();
			if (gameframe == null)
			{
				return;
			}
			activeGameframe = gameframe.getId();
		}

		final int canvasW = gameframe.getWidth();
		final int canvasH = gameframe.getHeight();

		if (config.width() <= 0 || config.height() <= 0)
		{
			// First run: remember the current (windowed) size as the UI box.
			captureWindowSize();
			return;
		}

		final int boxW = Math.min(config.width(), canvasW);
		final int boxH = Math.min(config.height(), canvasH);
		if (boxW == canvasW && boxH == canvasH)
		{
			restore();
			activeGameframe = gameframe.getId();
			return;
		}

		final int dx = (canvasW - boxW) / 2;
		final int dy = (canvasH - boxH) / 2;
		box.setBounds(dx, dy, boxW, boxH);

		Widget[] children = gameframe.getStaticChildren();
		if (children == null)
		{
			return;
		}

		boolean relayoutAll = false;
		for (Widget child : children)
		{
			if (child == null || child.getContentType() == VIEWPORT_CONTENT_TYPE)
			{
				continue;
			}

			int id = child.getId();
			boolean tracker = TRACKERS.contains(id);
			SizeState st = sizeStates.computeIfAbsent(id, k -> new SizeState());

			// Size: make anything that depends on the parent's size depend on the box instead.
			st.syncBase(child.getOriginalWidth(), child.getOriginalHeight());
			int wantOrigW = virtualOriginalSize(child.getWidthMode(), st.baseW, canvasW, boxW, tracker);
			int wantOrigH = virtualOriginalSize(child.getHeightMode(), st.baseH, canvasH, boxH, tracker);
			if (wantOrigW == Integer.MIN_VALUE || wantOrigH == Integer.MIN_VALUE)
			{
				continue; // a layout mode we don't understand; leave it alone
			}

			boolean sizeChanged = false;
			if (child.getOriginalWidth() != wantOrigW)
			{
				child.setOriginalWidth(wantOrigW);
				sizeChanged = true;
			}
			if (child.getOriginalHeight() != wantOrigH)
			{
				child.setOriginalHeight(wantOrigH);
				sizeChanged = true;
			}
			st.writtenW = wantOrigW;
			st.writtenH = wantOrigH;

			// Position: where it would be inside a parent the size of the box, shifted into the box.
			int w = layoutSize(child.getWidthMode(), wantOrigW, canvasW);
			int h = layoutSize(child.getHeightMode(), wantOrigH, canvasH);
			int x = layoutPos(child.getXPositionMode(), child.getOriginalX(), boxW, w);
			int y = layoutPos(child.getYPositionMode(), child.getOriginalY(), boxH, h);
			if (x == Integer.MIN_VALUE || y == Integer.MIN_VALUE)
			{
				continue;
			}
			x += dx;
			y += dy;

			boolean moved = child.getRelativeX() != x || child.getRelativeY() != y;
			if (moved)
			{
				child.setForcedPosition(x, y);
				forced.add(id);
			}

			if (sizeChanged)
			{
				relayoutAll = true;
			}
			else if (moved)
			{
				child.revalidate();
			}
		}

		if (relayoutAll)
		{
			// Sizes changed: lay out this group and everything nested in it again.
			gameframe.revalidateScroll();
		}
	}

	/** Puts every component we touched back the way the game had it. */
	private void restore()
	{
		box.setBounds(0, 0, 0, 0);
		if (sizeStates.isEmpty() && forced.isEmpty())
		{
			activeGameframe = -1;
			return;
		}

		Widget gameframe = activeGameframe != -1 ? client.getWidget(activeGameframe) : null;
		for (Map.Entry<Integer, SizeState> e : sizeStates.entrySet())
		{
			Widget w = client.getWidget(e.getKey());
			SizeState st = e.getValue();
			if (w == null || !st.valid)
			{
				continue;
			}
			if (w.getOriginalWidth() == st.writtenW)
			{
				w.setOriginalWidth(st.baseW);
			}
			if (w.getOriginalHeight() == st.writtenH)
			{
				w.setOriginalHeight(st.baseH);
			}
		}
		for (int id : forced)
		{
			Widget w = client.getWidget(id);
			if (w != null)
			{
				w.setForcedPosition(-1, -1);
				w.revalidate();
			}
		}

		if (gameframe != null)
		{
			gameframe.revalidateScroll();
		}

		sizeStates.clear();
		forced.clear();
		activeGameframe = -1;
	}

	/** Finds the RuneLite window and the panel the game sits in. Swing thread only. */
	private boolean attachWindow()
	{
		if (gamePanel != null)
		{
			return true;
		}

		Canvas canvas = client.getCanvas();
		Window window = canvas == null ? null : SwingUtilities.getWindowAncestor(canvas);
		if (!(window instanceof JFrame))
		{
			return false;
		}

		// The game panel is the canvas's ancestor that sits directly in the window's content pane.
		Container contentPane = ((JFrame) window).getContentPane();
		Component c = canvas;
		while (c != null && c.getParent() != contentPane)
		{
			c = c.getParent();
		}
		if (c == null)
		{
			return false;
		}

		frame = (JFrame) window;
		gamePanel = c;
		gamePanelOriginalMinimum = new Dimension(c.getMinimumSize());
		frame.addWindowStateListener(windowStateListener);
		frame.addComponentListener(windowResizeListener);
		return true;
	}

	private void detachWindow()
	{
		if (gamePanel == null)
		{
			return;
		}

		frame.removeWindowStateListener(windowStateListener);
		frame.removeComponentListener(windowResizeListener);
		setGamePanelMinimum(gamePanelOriginalMinimum);
		frame = null;
		gamePanel = null;
	}

	/** Sets or clears the "box is minimum window size" limit. Swing thread only. */
	private void applyMinimumSize()
	{
		if (!attachWindow())
		{
			return;
		}

		Dimension min = gamePanelOriginalMinimum;
		if (config.minimumSize() && config.width() > 0 && config.height() > 0)
		{
			min = new Dimension(Math.max(min.width, config.width()), Math.max(min.height, config.height()));
		}
		setGamePanelMinimum(min);
	}

	private void setGamePanelMinimum(Dimension min)
	{
		if (min.equals(gamePanel.getMinimumSize()))
		{
			return;
		}

		gamePanel.setMinimumSize(min);
		if (frame instanceof ContainableFrame)
		{
			// Recomputes the window's minimum from the panels, growing the window if it's now too small.
			((ContainableFrame) frame).revalidateMinimumSize();
		}
		frame.revalidate();
	}

	private void enforceMinimumSize()
	{
		if (frame == null || !config.minimumSize() || (frame.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0)
		{
			return;
		}

		Dimension min = frame.getMinimumSize();
		int w = Math.max(frame.getWidth(), min.width);
		int h = Math.max(frame.getHeight(), min.height);
		if (w != frame.getWidth() || h != frame.getHeight())
		{
			log.debug("Window was below its minimum size, resizing to {}x{}", w, h);
			frame.setSize(w, h);
		}
	}

	private void onWindowStateChanged(WindowEvent e)
	{
		boolean wasMaximized = (e.getOldState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
		boolean isMaximized = (e.getNewState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
		if (wasMaximized && !isMaximized && config.restoreToBox())
		{
			// Let the window finish restoring first, then size it so the game area is the box.
			SwingUtilities.invokeLater(this::resizeWindowToBox);
		}
	}

	private void resizeWindowToBox()
	{
		int w = config.width();
		int h = config.height();
		if (gamePanel == null || w <= 0 || h <= 0 || (frame.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0)
		{
			return;
		}

		// The window's extra size (title bar, borders, sidebar) stays the same; only the game area changes.
		int dw = w - gamePanel.getWidth();
		int dh = h - gamePanel.getHeight();
		if (dw != 0 || dh != 0)
		{
			log.debug("Resizing window so the game area is {}x{}", w, h);
			frame.setSize(frame.getWidth() + dw, frame.getHeight() + dh);
		}
	}

	/**
	 * The original width/height to give a component so that, laid out in the real
	 * (canvas-sized) parent, it gets the size it would have in a box-sized parent.
	 */
	private static int virtualOriginalSize(int mode, int base, int parent, int boxSize, boolean tracker)
	{
		switch (mode)
		{
			case WidgetSizeMode.ABSOLUTE:
				// The game sets the trackers to the full viewport size; keep them inside the box.
				return tracker ? Math.min(base, boxSize) : base;
			case WidgetSizeMode.MINUS:
				return base + (parent - boxSize);
			case WidgetSizeMode.ABSOLUTE_16384THS:
				return parent == 0 ? base : (int) ((long) base * boxSize / parent);
			default:
				return Integer.MIN_VALUE;
		}
	}

	/** Same size calculation the client does for a component. */
	private static int layoutSize(int mode, int orig, int parent)
	{
		switch (mode)
		{
			case WidgetSizeMode.ABSOLUTE:
				return orig;
			case WidgetSizeMode.MINUS:
				return parent - orig;
			case WidgetSizeMode.ABSOLUTE_16384THS:
				return orig * parent >> 14;
			default:
				return orig;
		}
	}

	/** Same position calculation the client does for a component. */
	private static int layoutPos(int mode, int orig, int parent, int size)
	{
		switch (mode)
		{
			case WidgetPositionMode.ABSOLUTE_LEFT:
				return orig;
			case WidgetPositionMode.ABSOLUTE_CENTER:
				return orig + (parent - size) / 2;
			case WidgetPositionMode.ABSOLUTE_RIGHT:
				return parent - size - orig;
			case WidgetPositionMode.LEFT_16384THS:
				return orig * parent >> 14;
			case WidgetPositionMode.CENTER_16384THS:
				return (orig * parent >> 14) + (parent - size) / 2;
			case WidgetPositionMode.RIGHT_16384THS:
				return parent - size - (orig * parent >> 14);
			default:
				return Integer.MIN_VALUE;
		}
	}

	/**
	 * Tells the game's own size values apart from the ones we wrote: if the current
	 * value isn't what we last wrote, the game (a client script) changed it.
	 */
	private static final class SizeState
	{
		boolean valid;
		int baseW, baseH;
		int writtenW, writtenH;

		void syncBase(int curW, int curH)
		{
			if (!valid || curW != writtenW)
			{
				baseW = curW;
			}
			if (!valid || curH != writtenH)
			{
				baseH = curH;
			}
			valid = true;
		}
	}
}
