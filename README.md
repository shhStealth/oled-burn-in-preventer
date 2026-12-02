# OLED Burn-in Preventer

A RuneLite plugin that reduces OLED burn-in from UI elements that sit in the same place for hours
(chatbox, inventory, minimap, XP tracker).

It only moves and dims the game's own interfaces. Overlays drawn by plugins, including infoboxes such as
Timers & Buffs, are never touched.

## Features

- **Layouts.** Arrange your game interfaces (hold <kbd>Alt</kbd> and drag), then save them to one of
  three slots from the side panel. With two or more saved, the plugin cycles through them on a timer
  (default every 60 minutes). You can also apply a layout by hand.
- **Drift.** Optionally orbits every element a few pixels around its position (default 4px, one step per
  minute) so hard edges don't stay on the same pixels. Elements in their default or snapped position are
  pinned while drifting and released when drift is turned off. The inventory is kept still by default so
  items don't move under the mouse (layout cycling still moves it). Drift is never saved to your profile.
- **Dimming.** Darkens every UI element by a set percentage (default 25%), optionally at full brightness
  while hovered and for a few seconds after (default 10). Game interfaces are dimmed following their actual shape (sprite transparency, text,
  items, the round minimap) rather than their bounding box. Tooltips and the right-click menu are never dimmed.
- **Idle dimming.** Darkens the whole game screen after a period with no mouse or keyboard input
  (default 60% after 5 minutes).

Game interfaces can only be moved in the resizable modes (Classic or Modern), which is a RuneLite limitation.

## Notes

- **Excluded elements** (settings) lists overlay names the plugin should also leave alone, such as
  `RESIZABLE_VIEWPORT_CHATBOX_PARENT` to keep the chatbox where it is and undimmed.
- Layouts match elements by overlay name. Elements that didn't exist when a layout was saved (for example,
  an interface that wasn't open) are left where they are.
- Layouts saved at one window size are adjusted when applied at another: elements on the right or bottom
  half keep their distance from that edge.
