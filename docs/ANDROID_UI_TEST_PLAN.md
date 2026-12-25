# NEXUS Connect UI and Engine Integration Test Plan

## Device and navigation

- Install the debug build on Android 8.0+ and verify launch, dark surfaces, system bars, and the `NNXXSS / Connect / version` lockup.
- Open the gear menu; verify the full-screen destination cards navigate to Controller, Game library, Performance, Settings, and Connect, and that route changes fade cleanly.
- Rotate between portrait and landscape and repeat at a narrow phone size; confirm cards, controller controls, game art, and top actions remain reachable and do not overlap.
- Verify the three controller actions are ordered Settings/navigation, game menu, and Connect, have accessible labels, and respond to taps.

## Controller appearance and input

- For PlayStation, Xbox, and Nintendo layouts, inspect the D-pad silhouette, face-control shapes/cutouts, sticks, Start/Select labels, thin outlines, and per-element glow against a black background.
- With the layout editor enabled, drag each control group and verify its saved position is retained after leaving and reopening Controller.
- Exercise simultaneous D-pad, stick, shoulder, and face-button touches; confirm live presses and release behavior reach the paired Engine without stuck inputs.
- Check the controller in every supported system theme, custom themes, and RGB Off/Static/Cycle/Breathing/Reactive modes; verify RGB accents update across controls, navigation, settings, and status indicators.

## Library art and preferences

- Pair with a NEXUS Engine receiver containing games with and without artwork; verify cover art in library cards and the current-game controller view.
- Confirm authenticated artwork requests use receiver-hosted URLs only; verify unavailable or missing art falls back to the designed placeholder without blocking navigation.
- Toggle blurred ambient artwork and centered box art independently; confirm choices persist after app restart and the game title scrolls below centered art when enabled.
- Refresh the remote library and verify game metadata, queue actions, downloads, transfer progress, pause/resume, and completion/error states.

## Settings and themes

- Expand and collapse every settings section, including after scrolling; confirm animation does not lose edited values.
- Create, edit, apply, and delete a custom theme. Verify built-in NEXUS Engine themes can be selected and duplicated as a custom theme, but cannot be overwritten or deleted.
- Verify only NEXUS Engine system themes appear in the system theme list and that theme selection persists through app restart.

## Desktop receiver integration

- Pair by LAN discovery and manual address/PIN; verify connection status progresses to linked and controller input reaches a running game.
- Check reconnect behavior, current-game metadata/art, profile switching, performance telemetry, and game-library refresh against the desktop receiver.
- The current Connect API has no game-quit command. When Engine exposes a documented quit-menu route, add an integration check that the top menu action opens that menu and that cancel/confirm behavior matches the desktop.

## Completion criteria

- No crashes, inaccessible controls, overlapping UI, stuck input, or unhandled loading/error states across the scenarios above.
- Validate on at least one physical phone; additionally run an emulator matrix for the minimum supported API and a current Android API.
