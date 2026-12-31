# Regression Test: Position Memory Across Minimize-Expand Cycles

**Validates: Requirements 3.2 - Preserved position memory across cycles**

## Overview

This regression test verifies that the pinch gesture refactoring (Tasks 2-4) did NOT break the mini-player's position memory system. The app must remember the last user-set position (`miniPosXPx`, `miniPosYPx`) when the player cycles through minimize → expand → minimize transitions.

This is a critical UX feature: when users position their mini-player in a specific screen location (e.g., top-left for multitasking), the player should return to that exact position when minimized again, not reset to the default bottom-right corner.

---

## Background

### How Position Memory Works

The `MainScreen.kt` component maintains persistent state variables that track the mini-player's last position:

```kotlin
var miniPosXPx by remember { mutableFloatStateOf(initialXPx) }
var miniPosYPx by remember { mutableFloatStateOf(initialYPx) }
```

#### Position Update Flow

1. **User drags mini-player**: The drag gesture modifier updates `miniPosXPx` and `miniPosYPx` in real-time
2. **User expands player**: Position values remain in memory (not reset)
3. **User minimizes again**: The `offset` modifier applies the remembered `(miniPosXPx, miniPosYPx)` position

#### Initial Position Calculation

On first minimize, the default position is calculated as:
```kotlin
val screenWidth = configuration.screenWidthDp.dp
val screenHeight = configuration.screenHeightDp.dp
val padding = 16.dp

// Default: bottom-right corner
val initialXPx = with(density) { (screenWidth - miniPlayerWidthDp - padding).toPx() }
val initialYPx = with(density) { (screenHeight - miniPlayerHeightDp - padding).toPx() }
```

This creates the classic floating-player behavior seen in YouTube, Picture-in-Picture, and other video apps.

---

### What Changed in Tasks 2-4

Tasks 2-4 refactored the pinch gesture implementation:

- **Task 2**: Replaced `Animatable(1f)` with `mutableFloatStateOf(1f)` for pinch scale
- **Task 3**: Removed coroutine-based scale updates, using direct state assignment
- **Task 4**: Updated pinch settlement to animate scale back to 1.0

**Expected impact**: Smoother pinch scaling with no jitter.

**Risk**: If the gesture refactoring accidentally affected the drag gesture state, modified the offset calculation, or caused race conditions with position updates, the position memory could be broken.

---

## Test Environment

### Required Setup

- Physical Android device or emulator
- VideoPlayer-fromURL app installed with Tasks 2-4 changes applied
- Video loaded and playing
- Screen with visible boundaries to verify position visually

### Screen Configuration

- Recommended: Medium-sized phone screen (5-6.5 inches)
- Orientation: Portrait mode (primary test) and Landscape mode (secondary)
- System bars: Visible for position reference points
- Developer options: "Show pointer location" (optional, helps verify exact coordinates)

### Pre-Test Verification

Before starting position memory tests, verify basic functionality:

1. ✅ Video loads and plays correctly
2. ✅ Swipe-down minimizes the player
3. ✅ Mini-player can be dragged around the screen
4. ✅ Tapping mini-player expands back to full player
5. ✅ Pinch gesture resizes mini-player smoothly (Tasks 2-4 working)

---

## Test Cases

### Test Case 1: Basic Position Memory (Bottom-Right to Top-Left)

**Objective**: Verify that moving the mini-player from default position to opposite corner is remembered after expand/minimize cycle.

#### Steps

1. Load a video and ensure player is in `EXPANDED` state (full player at top)
2. Swipe down to minimize the player
3. **Verify initial position**: Player appears in **bottom-right corner** (default)
4. **Drag mini-player to top-left corner** of the screen
   - Leave approximately 16dp padding from screen edges
   - Position should be visually centered in the top-left quadrant
5. Tap the mini-player surface to expand back to full player
6. Wait for expand animation to complete (~300-400ms)
7. Swipe down again to minimize

#### Expected Result

- Mini-player animates directly to the **top-left corner** (the remembered position)
- Player does NOT return to bottom-right (default position)
- Position is accurate within 1dp tolerance

#### Pass Criteria

- ✅ Player returns to top-left corner (remembered position)
- ✅ Position matches the dragged location within visual tolerance (~1-2dp)
- ✅ No visible "jump" or position correction after animation completes
- ✅ Animation is smooth (passes Task 5 smoothness criteria)

#### Failure Indicators

- ❌ Player returns to bottom-right corner (default)
- ❌ Player appears at an arbitrary intermediate position
- ❌ Player position shifts after animation completes
- ❌ Player appears partially off-screen

---

### Test Case 2: Position Memory with Screen Edge Positions

**Objective**: Verify position memory at all four screen edges (corners + midpoints).

#### Steps

For each of the following positions, repeat this cycle:

1. Minimize player (starts at previous position or default)
2. Drag mini-player to target position
3. Expand player (tap surface)
4. Minimize player again (swipe down)
5. Verify player returns to target position

**Target Positions**:
- **A. Top-left corner** (16dp from top and left edges)
- **B. Top-right corner** (16dp from top and right edges)
- **C. Bottom-left corner** (16dp from bottom and left edges)
- **D. Bottom-right corner** (16dp from bottom and right edges, default)
- **E. Top-center** (centered horizontally, 16dp from top edge)
- **F. Left-center** (centered vertically, 16dp from left edge)

#### Expected Result

For each position:
- Player returns to the exact dragged position after expand/minimize cycle
- No drift toward default corner
- Smooth animation to remembered position

#### Pass Criteria

- ✅ All 6 positions are remembered correctly
- ✅ No position drift across multiple cycles
- ✅ Animations are smooth and direct (no hesitation)

#### Failure Indicators

- ❌ Any position fails to be remembered
- ❌ Position drifts slightly toward default on each cycle
- ❌ Specific edges/corners behave differently (e.g., top positions work, bottom positions fail)

---

### Test Case 3: Position Memory Across Multiple Cycles

**Objective**: Verify position memory persists across 5+ expand/minimize cycles without degradation.

#### Steps

1. Minimize player to default bottom-right position
2. Drag mini-player to **top-left corner**
3. Perform **5 expand/minimize cycles**:
   - Cycle 1: Expand → Minimize → Verify position
   - Cycle 2: Expand → Minimize → Verify position
   - Cycle 3: Expand → Minimize → Verify position
   - Cycle 4: Expand → Minimize → Verify position
   - Cycle 5: Expand → Minimize → Verify position
4. After each minimize, visually confirm the player is still in the top-left corner

#### Expected Result

- Player returns to top-left corner after **every** minimize
- No cumulative drift or position degradation
- Position accuracy remains within 1dp tolerance across all cycles

#### Pass Criteria

- ✅ All 5 cycles return to correct position
- ✅ No visible position shift between cycles
- ✅ Final position (cycle 5) matches initial dragged position within 1dp

#### Failure Indicators

- ❌ Position drifts slightly on each cycle (cumulative error)
- ❌ Position suddenly resets to default after N cycles
- ❌ Position becomes inconsistent (alternates between two locations)

---

### Test Case 4: Position Memory After Pinch Resize

**Objective**: Verify that pinch resizing does NOT affect stored position coordinates.

#### Steps

1. Minimize player to default position
2. Drag mini-player to **center of screen**
3. Perform a **pinch gesture** to resize the player (scale to ~1.5x)
4. Wait for pinch settlement animation to complete
5. Note the mini-player's center position visually
6. Expand player (tap surface)
7. Minimize player again (swipe down)

#### Expected Result

- Player returns to the **center position** (remembered location)
- Player size is reset to the base mini-player width (pinch scale is NOT remembered)
- Position is accurate despite the size change during pinch

#### Pass Criteria

- ✅ Player returns to center position (not affected by pinch gesture)
- ✅ Player size is reset to default mini-player width
- ✅ Position accuracy within 1dp tolerance

#### Failure Indicators

- ❌ Player position shifts after pinch resize
- ❌ Player remembers the pinch scale (stays enlarged)
- ❌ Player position calculations are offset by the pinch scale factor

---

### Test Case 5: Position Memory with Drag During Pinch

**Objective**: Verify position memory when user drags while actively pinching.

#### Steps

1. Minimize player to default position
2. Drag mini-player to **top-right corner**
3. Perform a **simultaneous pinch + drag**:
   - Start two-finger pinch gesture
   - While pinching, move both fingers to drag the player toward the **left side** of the screen
   - End pinch gesture
4. Note final position after pinch settlement
5. Expand player (tap surface)
6. Minimize player again (swipe down)

#### Expected Result

- Player returns to the **final dragged position** (left side, modified during pinch)
- Position updates from the pinch-drag are correctly stored
- No conflict between pinch gesture and drag gesture state

#### Pass Criteria

- ✅ Player returns to the position where pinch ended (not pre-pinch position)
- ✅ Drag during pinch correctly updates `miniPosXPx` and `miniPosYPx`
- ✅ No visual jump or position correction

#### Failure Indicators

- ❌ Player returns to pre-pinch position (drag during pinch was ignored)
- ❌ Player appears at an arbitrary location
- ❌ Position calculation conflicts with pinch scale state

---

### Test Case 6: Position Memory with Screen Rotation (Optional)

**Objective**: Verify position memory behavior when screen orientation changes.

**Note**: This test is OPTIONAL because screen rotation behavior depends on the app's configuration change handling, which may not be related to the Tasks 2-4 refactoring.

#### Steps

1. Minimize player to default position in **portrait mode**
2. Drag mini-player to **top-left corner**
3. **Rotate device to landscape mode**
4. Observe mini-player position in landscape orientation
5. Drag mini-player to a **new position** in landscape (e.g., top-right corner)
6. **Rotate back to portrait mode**
7. Observe mini-player position in portrait orientation

#### Expected Result (If Rotation is Supported)

- Player position is **recalculated** for new screen dimensions (may not preserve absolute coordinates)
- Player stays within screen bounds after rotation
- Position memory works correctly within each orientation

#### Expected Result (If Rotation Resets State)

- Player may return to default position after rotation (acceptable if activity recreates)
- Position memory works correctly after rotation completes

#### Pass Criteria

- ✅ Player stays within screen bounds after rotation
- ✅ No crash or visual corruption during rotation
- ✅ Position memory works within each orientation mode

#### Failure Indicators

- ❌ Player appears partially off-screen after rotation
- ❌ Crash or ANR during rotation
- ❌ Position memory stops working after rotation (returns to default every time)

---

## Measurement and Verification

### Visual Position Verification

Since the test requires 1dp tolerance, use these techniques to verify position accuracy:

#### Method 1: Visual Grid Overlay (Recommended)

1. Enable "Show layout bounds" in Developer Options
2. Use the grid lines to estimate position relative to screen edges
3. Take screenshots before expand and after re-minimize
4. Compare screenshots pixel-by-pixel (optional: use image diff tools)

#### Method 2: Pointer Location Coordinates

1. Enable "Show pointer location" in Developer Options
2. Tap the mini-player center and note the X/Y coordinates
3. After expand/minimize cycle, tap the center again
4. Compare coordinate values (should differ by ≤1dp converted to pixels)

#### Method 3: Reference Markers

1. Use on-screen elements (status bar icons, navigation buttons) as visual reference points
2. Mentally note mini-player alignment with these markers
3. After expand/minimize cycle, verify alignment is unchanged

### Tolerance Calculation

The requirement specifies **1dp tolerance**. Convert to pixels based on device density:

| Density | Conversion | 1dp in Pixels |
|---------|------------|---------------|
| mdpi (1x) | 1dp = 1px | ±1px |
| hdpi (1.5x) | 1dp = 1.5px | ±1-2px |
| xhdpi (2x) | 1dp = 2px | ±2px |
| xxhdpi (3x) | 1dp = 3px | ±3px |
| xxxhdpi (4x) | 1dp = 4px | ±4px |

**Example**: On an xxhdpi device (3x density), 1dp tolerance = ±3 pixels. If the mini-player center was at (500px, 800px) before expand, it should return to (497-503px, 797-803px) after re-minimize.

---

## Expected Results Summary

| Test Case | Action | Expected Behavior | Key Validation |
|-----------|--------|-------------------|----------------|
| TC1 | Drag to top-left, expand, minimize | Returns to top-left | Position memory works |
| TC2 | Test 6 screen positions | All remembered correctly | No edge-specific bugs |
| TC3 | 5 expand/minimize cycles | No position drift | Persistent memory |
| TC4 | Pinch resize, expand, minimize | Returns to pre-pinch position | Pinch doesn't affect position |
| TC5 | Drag during pinch | Returns to post-drag position | Pinch + drag coordination |
| TC6 (optional) | Screen rotation | Stays in bounds, memory works | Rotation handling |

---

## Code Reference

### Position State Variables (MainScreen.kt)

```kotlin
// Lines ~184-185 (approximate)
var miniPosXPx by remember { mutableFloatStateOf(initialXPx) }
var miniPosYPx by remember { mutableFloatStateOf(initialYPx) }
```

### Drag Gesture Position Updates (MainScreen.kt)

```kotlin
// Lines ~710-730 (approximate, inside draggable gesture)
.pointerInput(currentIsMinimized) {
    detectDragGestures(
        onDrag = { change, dragAmount ->
            change.consume()
            miniPosXPx = (miniPosXPx + dragAmount.x).coerceIn(0f, maxXPx)
            miniPosYPx = (miniPosYPx + dragAmount.y).coerceIn(0f, maxYPx)
        }
    )
}
```

### Position Application (MainScreen.kt)

```kotlin
// Lines ~650-660 (approximate, offset modifier)
.offset {
    if (currentIsMinimized) {
        IntOffset(
            x = miniPosXPx.roundToInt(),
            y = miniPosYPx.roundToInt()
        )
    } else {
        IntOffset.Zero
    }
}
```

### Initial Position Calculation (MainScreen.kt)

```kotlin
// Lines ~175-183 (approximate)
val configuration = LocalConfiguration.current
val screenWidth = configuration.screenWidthDp.dp
val screenHeight = configuration.screenHeightDp.dp
val padding = 16.dp

val initialXPx = with(density) { (screenWidth - miniPlayerWidthDp - padding).toPx() }
val initialYPx = with(density) { (screenHeight - miniPlayerHeightDp - padding).toPx() }
```

---

## Troubleshooting

### Player Always Returns to Default Position

**Symptom**: Mini-player always returns to bottom-right corner, ignoring user-set position.

**Possible Causes**:
- `miniPosXPx` / `miniPosYPx` are being reset on expand
- Drag gesture is not updating position state
- Position state is not surviving recomposition

**Verification**:
1. Add debug logging: `Log.d("PositionMemory", "miniPosX=$miniPosXPx, miniPosY=$miniPosYPx")`
2. Check logs after drag, expand, and minimize
3. Verify values persist across state transitions

### Position Drifts Slightly on Each Cycle

**Symptom**: Position shifts by a few pixels on each expand/minimize cycle.

**Possible Causes**:
- Rounding errors in position calculations
- Offset calculation includes unintended padding/margin
- Animation spring-back modifying position state

**Verification**:
1. Check if drift is consistent (e.g., always +2px Y)
2. Review offset modifier for unintended transformations
3. Verify drag gesture clamps positions correctly

### Position Breaks After Pinch Gesture

**Symptom**: Position memory works until user performs a pinch gesture, then breaks.

**Possible Causes**:
- Pinch gesture modifying position state variables
- Pinch scale affecting offset calculations
- State corruption during simultaneous gestures

**Verification**:
1. Test position memory WITHOUT pinch gesture (should work)
2. Test position memory AFTER pinch gesture (fails)
3. Review pinch gesture code for unintended position state mutations

### Player Appears Partially Off-Screen

**Symptom**: After expand/minimize cycle, mini-player is clipped by screen edges.

**Possible Causes**:
- Bounds clamping not working correctly
- Position calculations using stale screen dimensions
- Offset modifier applying incorrect transformations

**Verification**:
1. Check drag gesture clamping: `.coerceIn(0f, maxXPx)` and `.coerceIn(0f, maxYPx)`
2. Verify `maxXPx` and `maxYPx` calculations include player dimensions
3. Test with different screen sizes/orientations

---

## Regression Pass Criteria

### Overall Test Pass

The regression test PASSES if:

✅ All mandatory test cases (TC1-TC5) produce expected results  
✅ Position is remembered within 1dp tolerance  
✅ No position drift across multiple cycles  
✅ Pinch gesture does NOT affect position memory  
✅ No crashes, visual corruption, or off-screen clipping  

### Overall Test Fail

The regression test FAILS if:

❌ Any test case shows position NOT being remembered (returns to default)  
❌ Position drift exceeds 1dp tolerance  
❌ Specific screen edges/corners behave inconsistently  
❌ Pinch gesture breaks position memory  
❌ Player appears partially off-screen or at invalid coordinates  

---

## Related Tasks

- **Task 2**: Replaced `Animatable` with `mutableFloatStateOf` for pinch scale
- **Task 3**: Refactored pinch gesture to use direct state updates
- **Task 4**: Updated pinch settlement animation
- **Task 7**: Velocity and positional thresholds regression test
- **Task 9**: Interaction preservation regression test

---

## Notes

### Why Manual Testing?

Position memory is a visual and behavioral feature that requires human observation to verify correctly. Automated tests would need:
- Screenshot comparison with pixel-perfect matching
- Gesture simulation with exact coordinate tracking
- Complex assertion logic for 1dp tolerance

Manual testing is more efficient and reliable for this type of regression test.

### Relationship to Pinch Gesture Refactoring

The pinch gesture refactoring (Tasks 2-4) changed how scale state is managed:
- **Old approach**: `Animatable` with coroutine-based `snapTo()` updates
- **New approach**: `mutableFloatStateOf` with direct state assignment

If the refactoring accidentally affected other state variables (`miniPosXPx`, `miniPosYPx`) or introduced race conditions, position memory could break. This test validates that the refactoring was safely isolated to pinch scale state only.

### Design Decision: Why Position Is NOT Reset

The design intentionally preserves position across cycles because:
1. **User intent**: Users position mini-players for specific workflows (e.g., multitasking, reference viewing)
2. **Industry standard**: YouTube, Netflix, Twitch all preserve mini-player positions
3. **Reduced friction**: Users don't have to re-position the player every time they minimize

Resetting to default would be a UX regression.

---

## Test Execution Log

### Test Session 1: [Date]

| Test Case | Result | Position Accuracy | Notes |
|-----------|--------|-------------------|-------|
| TC1: Bottom-Right → Top-Left | ⬜ Not Run / ✅ Pass / ❌ Fail | ±__ dp | |
| TC2: All Screen Edges | ⬜ Not Run / ✅ Pass / ❌ Fail | ±__ dp | |
| TC3: Multiple Cycles (5x) | ⬜ Not Run / ✅ Pass / ❌ Fail | ±__ dp | |
| TC4: After Pinch Resize | ⬜ Not Run / ✅ Pass / ❌ Fail | ±__ dp | |
| TC5: Drag During Pinch | ⬜ Not Run / ✅ Pass / ❌ Fail | ±__ dp | |
| TC6: Screen Rotation (optional) | ⬜ Not Run / ✅ Pass / ❌ Fail | N/A | |

**Overall Result**: ⬜ Not Run / ✅ Pass / ❌ Fail

**Tester**: [Name]  
**Device**: [Model, Android Version, Screen Density]  
**Build**: [Commit SHA or APK version]  

**Position Measurement Method**: [Visual Grid / Pointer Location / Reference Markers]

**Additional Observations**:
- Animation smoothness: [Smooth / Minor jitter / Noticeable lag]
- Edge case discoveries: [Any unexpected behaviors]
- Performance notes: [Frame rate, responsiveness]
- Suggested improvements: [If any issues found]

---

## Quick Reference Checklist

Use this checklist during manual testing:

```
Pre-Test Setup:
[ ] Video loaded and playing
[ ] Can minimize player (swipe down works)
[ ] Can drag mini-player around screen
[ ] Can expand player (tap surface works)
[ ] Pinch gesture works smoothly (Tasks 2-4 validated)

Test Case 1: Basic Position Memory
[ ] Minimize to default bottom-right
[ ] Drag to top-left corner
[ ] Expand (tap surface)
[ ] Minimize again (swipe down)
[ ] ✓ Player returns to top-left (not bottom-right)

Test Case 2: All Screen Edges
[ ] Top-left corner remembered
[ ] Top-right corner remembered
[ ] Bottom-left corner remembered
[ ] Bottom-right corner remembered
[ ] Top-center remembered
[ ] Left-center remembered

Test Case 3: Multiple Cycles
[ ] Cycle 1: Position correct
[ ] Cycle 2: Position correct
[ ] Cycle 3: Position correct
[ ] Cycle 4: Position correct
[ ] Cycle 5: Position correct
[ ] ✓ No cumulative drift observed

Test Case 4: After Pinch Resize
[ ] Drag to center position
[ ] Pinch to resize
[ ] Expand and minimize
[ ] ✓ Returns to center (pinch didn't affect position)

Test Case 5: Drag During Pinch
[ ] Start pinch gesture
[ ] Drag while pinching
[ ] Release pinch
[ ] Expand and minimize
[ ] ✓ Returns to final dragged position

Test Case 6 (Optional): Screen Rotation
[ ] Set position in portrait mode
[ ] Rotate to landscape
[ ] Player stays in bounds
[ ] Rotate back to portrait
[ ] Position memory still works

Overall Validation:
[ ] All positions within 1dp tolerance
[ ] No crashes or visual corruption
[ ] No off-screen clipping
[ ] Animations smooth throughout testing
[ ] ✓ REGRESSION TEST PASSED
```
