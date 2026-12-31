# Bugfix Document

## Introduction

The VideoPlayer-fromURL Android app features a floating mini-player that users can minimize from the full-screen player by swiping down, then drag around the screen and resize via pinch gestures. Currently, two animation issues affect the user experience:

1. **Rapid/abrupt transition**: When the user swipes down from the normal (expanded) player, the mini-player appears at the destination corner too quickly, creating a jarring visual experience.
2. **Jitter/flicker during resize**: When the user performs a two-finger pinch gesture to resize the mini-player, visual jitter or flicker occurs, making the interaction feel unstable.

These issues degrade the polish and smoothness expected in modern Android applications with floating UI elements.

**Affected Component**: `MainScreen.kt` — specifically the `AnchoredDraggableState` transition from `EXPANDED` to `MINIMIZED` and the pinch-to-resize `graphicsLayer` scaling implementation.

---

## Bug Analysis

### Current Behavior (Defect)

1.1 WHEN the user swipes down from the expanded player to minimize it THEN the mini-player snaps rapidly to the bottom-right corner with insufficient easing

1.2 WHEN the user performs a two-finger pinch gesture on the minimized player THEN visual jitter or flicker occurs during the scaling transformation

### Expected Behavior (Correct)

2.1 WHEN the user swipes down from the expanded player to minimize it THEN the system SHALL smoothly animate the transition with a gentle easing curve that feels natural and controlled

2.2 WHEN the user performs a two-finger pinch gesture on the minimized player THEN the system SHALL scale the player smoothly without visible jitter or flicker throughout the gesture

### Unchanged Behavior (Regression Prevention)

3.1 WHEN the user releases a swipe-down gesture with sufficient velocity THEN the system SHALL CONTINUE TO snap to the `MINIMIZED` state according to the configured `velocityThreshold` (400dp/s) and `positionalThreshold` (35%)

3.2 WHEN the mini-player completes the transition to minimized state THEN the system SHALL CONTINUE TO remember the last user position (`miniPosXPx`, `miniPosYPx`) and size (`miniPlayerWidthDp`)

3.3 WHEN the user taps the minimized player THEN the system SHALL CONTINUE TO expand it back to full player mode

3.4 WHEN the mini-player is dragged or pinched THEN the system SHALL CONTINUE TO show the compact corner controls (Play/Pause, Close) with their translucent backdrop

3.5 WHEN the pinch gesture ends THEN the system SHALL CONTINUE TO spring the player back within screen bounds if it temporarily overscrolled

3.6 WHEN the user drags the minimized player and releases with momentum THEN the system SHALL CONTINUE TO apply velocity-based glide using the current spring configuration
