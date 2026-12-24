Pane v1.11.1 (was CoolMenu)
===========================
1. Upload the folders "src" and ".github" and the files "build.gradle", "gradle.properties" and "README.txt" to your GitHub
   repository (Add file > Upload files), and commit.
2. Wait for the green build under Actions, download "pane-jar". Delete the old coolmenu jar from your mods folder first
   (two copies stop the game from starting), then add the new one. Your settings and skins stay.

New in 1.11.1
- Animations for the right-click menu, Save menu, pop-ups, tooltips, skin buttons, mod cards and
  screenshots.

New in 1.11.0
- New name (Pane) and logo.
- Installed mods: icons fill their cards, new detail card, clear "Open settings" / "No settings" button.
- Wardrobe: add skins by file, URL or username; edit (name, classic/slim), download, delete (also by
  right-click). Essential import only adds skins that are not in the list yet.
- Sharper 3D layers in menu previews, reset button for the preview, fixed refresh icon.
- Notifications (bell) work; the Discord button is gone.
- Tabs slide; the box around them stays in place.
- Screenshot viewer and editor have margins. Save replaces the screenshot; the arrow offers a copy.

New in 1.10.0
- "Client mods" is now "Mods", with two tabs: Client mods and Installed (all your mods; "Settings" opens a
  mod's own settings screen when Mod Menu is installed).
- Client mod 3D Skin Layers: in game and in the menu, with settings. Also a switch under the skin preview.
- Full screen player: hover the cover and press the corner button. Videos play in CoolMenu's own player
  (muted, in step with the original sound). Needs once, in Terminal: winget install yt-dlp.yt-dlp
  The video is found on YouTube by title and length, so other sites and private videos show the cover.
- Screenshot viewer and editor use icons, with the name as a tooltip.
- Gliding tab switches, more room under the play card.

New in 1.9.0
- Screenshot viewer and editor in game (also a "Screenshots" button in the pause menu). Saving makes a copy.
- Wardrobe: 3D skins, large preview of your current skin (drag to turn, "Auto rotate" switch), Essential
  import that refreshes by itself, and launcher skins work again.
- Mod buttons show icons. New 3/4/5/6 switch in Screenshots.

New in 1.8.0
- Wardrobe (launcher skins and CoolMenu skins, Essential import), news, client mods tab.
- Mod buttons: working Essential buttons, smooth scrolling. Sharper screenshots.

New in 1.7.0
- New CoolMenu settings screen: categories, switches, accent colours and a live preview.
- Buttons other mods put on the main menu are behind the grid icon in the top bar.
- Marketplace, Social and Stats are gone; new Screenshots and Mods tabs.

New in 1.6.0
- Rounded album cover and player faces; saved accounts show their skin face instead of a letter.
- "Custom font" off and "CoolMenu" off now give the normal Minecraft font and textures.
- One "Pack-proof" setting for menus and in-game; "Buttons" covers all buttons; "In-game GUI" covers
  inventories, chests, the recipe book and container previews of other mods.
- "Background" off also shows the vanilla background on the main menu.
- Removed "Pause menu theme" and "Dim".
- CoolMenu settings is an icon button in Options, left of the bottom row.
- Fixed: buttons stayed blue after a click, fullscreen hover, play icon centring, mute button spacing.
- The campfire is the real Minecraft campfire with its own fire, ember and smoke animation.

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
