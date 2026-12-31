# Implementation Plan

## Overview

This plan implements fixes for two mini-player animation issues: abrupt minimize transitions and pinch-resize jitter. The fixes involve adjusting spring physics parameters for smoother animations and replacing coroutine-based scale updates with frame-synchronized direct state updates.

**Estimated effort**: 1-2 hours (straightforward parameter tuning + gesture refactoring)

---

## Tasks

- [x] 1. Update `AnchoredDraggableState` spring configuration for smoother minimize transition
  - Locate the `anchoredDraggableState` initialization in `MainScreen.kt`
  - Change `snapAnimationSpec` from `spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)` to `spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow)`
  - _Requirements: 2.1_

- [x] 2. Replace `pinchScale` Animatable with direct mutable state
  - Replace `val pinchScale = remember { Animatable(1f) }` with `var pinchScale by remember { mutableFloatStateOf(1f) }`
  - Update all references to `pinchScale.value` to just `pinchScale`
  - _Requirements: 2.2_

- [x] 3. Refactor pinch gesture loop to use frame-synchronized updates
  - Remove `scope.launch { pinchScale.snapTo(liveScale) }` from the zoom calculation block
  - Directly assign accumulated scale to `pinchScale` state variable
  - Ensure updates happen once per pointer event (no coroutine launches)
  - _Requirements: 2.2_

- [x] 4. Update pinch settlement to animate `pinchScale` back to 1.0
  - After pinch gesture ends (`didPinch == true`), create a temporary `Animatable` from current `pinchScale`
  - Animate it back to `1f` with `settleSpec`
  - Update `pinchScale` state when animation completes
  - _Requirements: 2.2, 3.5_

- [x] 5. Manual testing: Verify smooth minimize transition
  - Swipe down from expanded player at slow, medium, and fast speeds
  - Confirm animation feels smooth and completes in ~500-650ms
  - Verify no abrupt snapping or rigid movement
  - _Requirements: 2.1_

- [x] 6. Manual testing: Verify pinch gesture stability
  - Perform slow, medium, and rapid pinch gestures on minimized player
  - Confirm no visible jitter, flicker, or frame drops
  - Verify scale tracks fingers smoothly throughout gesture
  - _Requirements: 2.2_

- [x] 7. Regression testing: Velocity and positional thresholds
  - Test fast swipe (>400dp/s) minimizes even before 35% threshold
  - Test slow swipe (<400dp/s) at 30% springs back to expanded
  - Confirm thresholds still work as expected
  - _Requirements: 3.1_

- [ ] 8. Regression testing: Position memory across minimize-expand cycles
  - Minimize player, drag to top-left, expand, minimize again
  - Confirm player returns to top-left (not default bottom-right)
  - Verify within 1dp tolerance
  - _Requirements: 3.2_

- [ ] 9. Regression testing: Interaction preservation
  - Test Play/Pause tap (should toggle without expanding)
  - Test Close button (should dismiss player)
  - Test surface tap (should expand)
  - Test drag gesture (should move without expanding)
  - _Requirements: 3.3, 3.4_

- [ ]* 10. Regression testing: Pinch overscroll spring-back
  - Pinch beyond max width (screen width), release
  - Confirm smooth spring-back to max allowed width with no jitter
  - _Requirements: 3.5_

- [ ]* 11. Edge case testing: Multi-touch pinch interruption
  - Start pinch, lift one finger mid-gesture, continue/release
  - Confirm graceful handling with no crash or orphaned scale state
  - _Requirements: 2.2_

- [ ]* 12. Optional: Fine-tune spring parameters based on device testing
  - If 0.78/200f feels too slow, try 0.85/250f (faster) or 0.80/220f (balanced)
  - Document final chosen values in code comments
  - _Requirements: 2.1_

---

## Notes

- **Testing approach**: These are visual/perceptual bugs requiring manual testing on physical devices. Property-based tests are not applicable since animation smoothness cannot be asserted programmatically.
- **Spring parameter alternatives**: If the initial `dampingRatio = 0.78f, stiffness = 200f` configuration feels too slow during testing, the design document provides alternative values (`0.85/250f` or `0.80/220f`).
- **Pinch state approach**: Using direct `mutableFloatStateOf` instead of `Animatable` is recommended for pinch gestures because it eliminates coroutine coordination overhead and guarantees frame-synchronized updates.
- **Build requirement**: Test on Windows with `JAVA_HOME=C:\jdk17` per the project's build guidelines.
