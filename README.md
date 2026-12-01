# OLED Burn-in Preventer

A RuneLite plugin that reduces OLED burn-in from UI elements that sit in the same place for hours
(chatbox, inventory, minimap, Timers & Buffs, XP tracker, other plugin overlays).

## Features

- **Layouts.** Arrange your interfaces and overlays (hold <kbd>Alt</kbd> and drag), then save them to one of
  three slots from the side panel. With two or more saved, the plugin cycles through them on a timer
  (default every 60 minutes). You can also apply a layout by hand.
- **Drift.** Optionally orbits every element a few pixels around its position (default 4px, one step per
  minute) so hard edges don't stay on the same pixels. Elements in their default or snapped position are
  pinned while drifting and released when drift is turned off. The inventory is kept still by default so
  items don't move under the mouse (layout cycling still moves it). Drift is never saved to your profile.
- **Dimming.** Darkens every UI element by a set percentage (default 25%), optionally at full brightness
  while hovered. Game interfaces are dimmed following their actual shape (sprite transparency, text,
  items, the round minimap) rather than their bounding box. Tooltips and the right-click menu are never dimmed.
- **Idle dimming.** Darkens the whole game screen after a period with no mouse or keyboard input
  (default 60% after 5 minutes).

Game interfaces can only be moved in the resizable modes (Classic or Modern), which is a RuneLite limitation.

## Notes

- **Excluded elements** (settings) lists overlay names the plugin leaves alone entirely. It defaults to
  `GammaCalibrationOverlay`, 117 HD's brightness calibration box, which reports a size while it draws nothing
  this plugin can see.
- Layouts match elements by overlay name. Elements that didn't exist when a layout was saved (for example,
  a plugin enabled afterwards) are left where they are.
- Layouts saved at one window size are adjusted when applied at another: elements on the right or bottom
  half keep their distance from that edge.
