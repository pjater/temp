CoolMenu v1.5.0
============
1. Upload the folders "src" and "tools" and the files "gradle.properties" and "README.txt" to your GitHub
   repository (Add file > Upload files), and commit.
2. Wait for the green build under Actions, download "coolmenu-jar", replace the old jar in your mods folder.

New in 1.5.0
- Background: a full miniature village (no floating island), smoother textures, soft shadows, tilt-shift,
  smoke, campfire, lamp flicker and snow. The same world is behind every menu outside a world.
- Your skin stands in that world: it breathes, looks at the cursor and waves. Click = jump, drag = turn.
- Singleplayer/Multiplayer switch and the line under the top bar can be held and dragged.
- Media card: shows and controls what is playing or paused on your PC (Windows; Linux needs playerctl),
  with a volume slider. On Windows this runs a small PowerShell helper (config/coolmenu/media-bridge.ps1).
  macOS is not supported: there the card controls the menu music.
- "Add server" opens the add server screen directly.
- Settings, world list, server list, tabs, fields and buttons use the glass style of the main menu.

New in v11
- Step 2: your own skin as a 3D player in the middle of the menu. Drag with the mouse to rotate 360 degrees,
  the player and the nametag sway gently with the cursor.
- Custom main menu (step 1 of 3): glass HUD with top navigation, music / FPS / social / user widgets and a play card.
  Toggle: "Custom main menu" in the CoolMenu settings (right-click the gear in the menu, or the CoolMenu button in the pause menu).
  The toggle applies the next time the title screen opens.

New in v10
- Animations everywhere (toggle: "Animations"): buttons/sliders slide in staggered when a screen opens,
  smooth time-based hover glow, press effect, growing underline, sliders glide, checkmarks draw themselves,
  slot hover glow that zooms in and fades out, creative tabs that lift on hover, background fade-in,
  title logo intro, moving light on separators and the top line, floating particles ("Particles").
- Tooltips, menu list backgrounds and header/footer separators are drawn in code and follow the accent colour.
- Every inventory screen gets the themed panel: anvil, enchanting table, creative (tabs, scrollbar, search),
  brewing stand, grindstone, smithing, villagers, horses, beacon... (toggle: "Inventory panels").
- Fixed: v9 called drawMisc / drawLoadingBar / drawHoverTile which did not exist (build error). They are now implemented.

Tweaking: pixel positions of the book window, creative search box etc. are constants near
"Posities in de vanilla-achtergronden" in CoolRender.java.

Fonts: Poppins (SIL Open Font License, see assets/coolmenu/font/OFL-Poppins.txt).
The build downloads the official Minecraft client jar to recolor the grey GUI textures
(inventory, crafting, furnace...). Keep the resulting jar private; do not publish it.
