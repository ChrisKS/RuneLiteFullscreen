# Centered UI

A RuneLite plugin for resizable mode. The 3D game view fills a maximized or fullscreen window, and the interface (minimap, chatbox, inventory, HUD, bank and other pop-ups) stays laid out as if the window were still its smaller size, centered on the screen.

## What it looks like

**Windowed:** the layout you're used to.

![Windowed client](docs/windowed.jpg)

**Maximized without the plugin:** you see more of the world, but the interface is pushed out to the screen edges.

![Maximized, plugin off](docs/maximized-plugin-off.jpg)

**Maximized with Centered UI:** you see the same amount of the world, but the interface stays where it was in the windowed layout, centered on the screen. Here the area outside the box is dimmed slightly and the box has a faint border.

![Maximized, plugin on](docs/maximized-plugin-on.jpg)

## Use

1. Set the in-game layout to **Resizable – Classic** or **Resizable – Modern**.
2. With the window at the size you like the UI at, turn the plugin on. That size is stored as the UI box. To change it later, type a width and height, or set either to 0 and the current window size is taken again.
3. Maximize the window, or turn on RuneLite's fullscreen.

Other settings:
- **Box is minimum window size**: the window can't be made smaller than the UI box.
- **Un-maximize to box size** (on by default): leaving maximized sizes the window so the game area is exactly the UI box.
- **Dim outside box** / **Dim color**: shades the game view outside the UI box with a color of your choice; the color's alpha sets how dark.
- **Show border**: draws an outline around the UI box.

## Known limits

- If you've Alt-dragged the chatbox, inventory or minimap with RuneLite, reset them (Alt + right-click → Reset) or they will fight this plugin.
- RuneLite's own overlays (infoboxes, XP tracker, etc.) still anchor to the screen corners.
- Full-screen effects that live inside the HUD layers (some area tints, dimmed modal backgrounds) only cover the UI box.
- In Resizable – Modern, the game decides whether to stack the side panel above the tab bar using the real window width, not the box width.

## Run from source

```
./gradlew run
```
