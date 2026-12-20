CoolMenu v10
============
1. Upload the folders "src" and "tools" to your GitHub repository (Add file > Upload files).
2. Open .github/workflows/build.yml, replace everything with the build.yml from this zip, commit.
3. Wait for the green build under Actions, download "coolmenu-jar", replace the old jar in your mods folder.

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
