# Regression Test: Velocity and Positional Thresholds

**Validates: Requirements 3.1 - Preserved velocity and positional threshold behavior**

## Overview

This regression test verifies that the spring configuration change in Task 1 (dampingRatio = 0.78f, stiffness = Spring.StiffnessLow) did NOT affect the core minimize/expand decision logic. The `AnchoredDraggableState` must still respect:

- **Velocity threshold**: 400dp/s
- **Positional threshold**: 35% of total distance

These thresholds determine whether a swipe gesture minimizes the player or springs back to expanded state.

---

## Background

### How AnchoredDraggableState Works

The `AnchoredDraggableState` in `MainScreen.kt` is configured with:

```kotlin
AnchoredDraggableState(
    initialValue = PlayerDockState.EXPANDED,
    positionalThreshold = { totalDistance -> totalDistance * 0.35f },
    velocityThreshold = { with(density) { 400.dp.toPx() } },
    snapAnimationSpec = spring(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessLow,
    ),
    decayAnimationSpec = splineBasedDecay(density),
)
```

### Decision Logic

When a swipe gesture ends (user lifts finger), the state decides the target anchor based on:

1. **High velocity (>400dp/s)**: Commits to the direction of velocity, even if positional threshold not crossed
2. **Low velocity (<400dp/s)**: Uses positional threshold (35%) to decide target anchor
3. **Spring animation**: The `snapAnimationSpec` ONLY controls animation smoothness, NOT the decision logic

### What Changed in Task 1

Task 1 modified `snapAnimationSpec` from:
- Old: `spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)` (1.0f, 400f)
- New: `spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow)` (0.78f, 200f)

**Expected impact**: Slower, smoother animation AFTER the decision is made.

**Risk**: If thresholds were accidentally modified or if the spring change affects Compose's internal velocity calculations, the decision logic could be broken.

---

## Test Environment

### Required Setup

- Physical Android device or emulator (preferably physical for accurate velocity measurement)
- VideoPlayer-fromURL app installed with the Task 1 changes applied
- Video loaded and playing in expanded state
- Developer options enabled (optional: Show touch data for visual verification)

### Screen Configuration

- Recommended: Medium-sized phone screen (5-6.5 inches)
- Orientation: Portrait mode
- System bars: Visible (not in fullscreen mode)

---

## Test Cases

### Test Case 1: Fast Swipe Below Positional Threshold

**Objective**: Verify that high velocity (>400dp/s) causes minimize even before crossing 35% threshold.

#### Steps

1. Load a video and ensure player is in `EXPANDED` state (docked at top)
2. Place finger on the video player surface
3. Perform a **fast downward swipe** (flick gesture) for approximately **20-30% of screen height**
4. Lift finger to end the gesture

#### Expected Result

- Player animates to `MINIMIZED` state (floating mini-player in bottom-right corner)
- Animation is smooth with gentle deceleration (~500-650ms duration)
- No abrupt snapping or bouncing

#### Pass Criteria

- ✅ Player minimizes successfully
- ✅ Animation feels smooth (passes Task 5 smoothness criteria)
- ✅ Positional threshold was NOT reached (swipe stopped at ~20-30%)

#### Failure Indicators

- ❌ Player springs back to `EXPANDED` state
- ❌ Player minimizes but with jerky or abrupt animation
- ❌ Player freezes or gets stuck in intermediate state

---

### Test Case 2: Slow Swipe at 30% (Below Threshold)

**Objective**: Verify that low velocity (<400dp/s) at 30% position springs back to expanded.

#### Steps

1. Load a video and ensure player is in `EXPANDED` state
2. Place finger on the video player surface
3. Perform a **slow, controlled downward drag** for approximately **30% of screen height**
   - Move finger steadily over ~1-2 seconds (slow enough to avoid velocity trigger)
4. Lift finger to end the gesture

#### Expected Result

- Player animates back to `EXPANDED` state (springs upward to original position)
- Animation is smooth with spring-like deceleration
- No overshoot or excessive bouncing

#### Pass Criteria

- ✅ Player returns to `EXPANDED` state
- ✅ Spring-back animation feels smooth and natural
- ✅ Swipe stopped at ~30% (below 35% threshold)

#### Failure Indicators

- ❌ Player minimizes to bottom corner
- ❌ Spring-back animation is too slow or too fast
- ❌ Player shows visible bounce or oscillation

---

### Test Case 3: Slow Swipe at 40% (Above Threshold)

**Objective**: Verify that low velocity (<400dp/s) at 40% position commits to minimize.

#### Steps

1. Load a video and ensure player is in `EXPANDED` state
2. Place finger on the video player surface
3. Perform a **slow, controlled downward drag** for approximately **40% of screen height**
   - Move finger steadily over ~1-2 seconds (slow enough to avoid velocity trigger)
4. Lift finger to end the gesture

#### Expected Result

- Player animates to `MINIMIZED` state (floating mini-player in bottom-right corner)
- Animation is smooth with gentle deceleration (~500-650ms duration)
- No abrupt snapping

#### Pass Criteria

- ✅ Player minimizes successfully
- ✅ Animation feels smooth (passes Task 5 smoothness criteria)
- ✅ Swipe crossed the 35% threshold (stopped at ~40%)

#### Failure Indicators

- ❌ Player springs back to `EXPANDED` state
- ❌ Player minimizes but with jerky animation
- ❌ Animation duration is incorrect (<400ms or >1000ms)

---

### Test Case 4: Fast Upward Swipe from Mini-Player

**Objective**: Verify that velocity threshold also applies to expand gestures.

#### Steps

1. Minimize the player to floating mini-player state
2. Swipe down from the top of the screen to anchor the draggable state at expanded position
3. Begin a **fast upward swipe** on the mini-player for ~15-20% of travel distance
4. Lift finger to end the gesture

#### Expected Result

- Player animates to `EXPANDED` state (docked at top)
- Animation is smooth with spring deceleration
- Velocity-based decision overrides positional threshold

#### Pass Criteria

- ✅ Player expands to top position
- ✅ Animation is smooth and spring-like
- ✅ Upward velocity triggered expansion (swipe was <35% of total distance)

#### Failure Indicators

- ❌ Player stays minimized or springs back to minimized
- ❌ Animation is abrupt or too fast
- ❌ Player gets stuck in intermediate state

---

### Test Case 5: Exact Threshold Boundary (35%)

**Objective**: Verify behavior at the exact 35% positional threshold with minimal velocity.

#### Steps

1. Load a video and ensure player is in `EXPANDED` state
2. Place finger on the video player surface
3. Perform a **very slow, controlled drag** for exactly **35% of screen height**
   - Use ruler or visual markers if necessary for precision
   - Drag over ~2-3 seconds to minimize velocity
4. Lift finger to end the gesture

#### Expected Result

- Player should minimize (threshold met) OR spring back (threshold interpretation)
- Behavior must be **consistent across multiple attempts**
- Animation is smooth regardless of direction

#### Pass Criteria

- ✅ Behavior is deterministic (always minimizes OR always springs back)
- ✅ Animation is smooth in chosen direction
- ✅ No intermediate state or hanging

#### Failure Indicators

- ❌ Behavior is non-deterministic (randomly minimizes or springs back)
- ❌ Player freezes at 35% position
- ❌ Animation stutters or jitters

---

### Test Case 6: Velocity Direction vs Position Direction

**Objective**: Verify that velocity direction takes precedence over position when velocity threshold is met.

#### Steps

1. Load a video and ensure player is in `EXPANDED` state
2. Perform a downward drag for ~25% of screen height (slow)
3. Without lifting finger, **quickly flick upward** (creating upward velocity >400dp/s)
4. Lift finger immediately after the upward flick

#### Expected Result

- Player springs back to `EXPANDED` state
- Upward velocity overrides downward position progress
- Animation is smooth

#### Pass Criteria

- ✅ Player returns to `EXPANDED` state (velocity won)
- ✅ No hesitation or direction change mid-animation
- ✅ Animation feels responsive to the upward flick

#### Failure Indicators

- ❌ Player minimizes (position won over velocity)
- ❌ Player shows confusion (starts one direction, reverses)
- ❌ Animation is unresponsive or delayed

---

## Measurement Tips

### Estimating Velocity

Since Android doesn't expose real-time velocity in production builds, estimate velocity using:

- **Fast swipe**: Complete gesture in <0.3 seconds
- **Medium swipe**: Complete gesture in 0.5-1.0 seconds  
- **Slow swipe**: Complete gesture in >1.5 seconds

### Measuring Position Threshold

To estimate swipe distance as percentage:

1. Measure screen height with a ruler (physical or on-screen tool)
2. Calculate 35% mark: `screen_height × 0.35`
3. Use visual markers (status bar, keyboard, etc.) as references
4. For 30%: `screen_height × 0.30`
5. For 40%: `screen_height × 0.40`

**Alternative**: Enable "Show pointer location" in Developer Options to see Y-coordinate values.

---

## Expected Results Summary

| Test Case | Swipe Speed | Swipe Distance | Expected State | Key Validation |
|-----------|-------------|----------------|----------------|----------------|
| TC1 | Fast (>400dp/s) | 20-30% | MINIMIZED | Velocity overrides position |
| TC2 | Slow (<400dp/s) | 30% | EXPANDED | Below threshold → spring back |
| TC3 | Slow (<400dp/s) | 40% | MINIMIZED | Above threshold → minimize |
| TC4 | Fast upward | 15-20% | EXPANDED | Velocity works bidirectionally |
| TC5 | Very slow | Exactly 35% | Consistent | Deterministic boundary behavior |
| TC6 | Fast upward after slow down | 25% down, then flick up | EXPANDED | Velocity direction wins |

---

## Code Reference

### Relevant Configuration (MainScreen.kt)

```kotlin
// Lines ~198-207 in MainScreen.kt
val anchoredDraggableState = remember(density) {
    AnchoredDraggableState(
        initialValue = PlayerDockState.EXPANDED,
        positionalThreshold = { totalDistance -> totalDistance * 0.35f },  // 35% threshold
        velocityThreshold = { with(density) { 400.dp.toPx() } },           // 400dp/s threshold
        snapAnimationSpec = spring(
            dampingRatio = 0.78f,                                           // Task 1 change
            stiffness = Spring.StiffnessLow,                                // Task 1 change
        ),
        decayAnimationSpec = splineBasedDecay(density),
    )
}
```

### Anchor Configuration (MainScreen.kt)

```kotlin
// Lines ~263-268 in MainScreen.kt
SideEffect {
    anchoredDraggableState.updateAnchors(
        DraggableAnchors {
            PlayerDockState.EXPANDED at 0f
            PlayerDockState.MINIMIZED at minimizedTopOffsetPx
        }
    )
}
```

The `minimizedTopOffsetPx` is calculated from the user's last mini-player position, ensuring smooth return to the remembered position.

---

## Troubleshooting

### Player Minimizes Too Easily

**Symptom**: Player minimizes even with slow, short swipes.

**Possible Causes**:
- Velocity threshold accidentally reduced
- Positional threshold accidentally reduced
- Spring parameters affecting velocity calculation

**Verification**: Check `MainScreen.kt` lines 202-203 for correct values.

### Player Won't Minimize

**Symptom**: Player always springs back to expanded, even with fast swipes.

**Possible Causes**:
- Velocity threshold accidentally increased
- Positional threshold accidentally increased
- Gesture detection broken

**Verification**: Check `anchoredDraggableState` configuration and ensure `anchoredDraggable` modifier is applied.

### Animation Feels Wrong

**Symptom**: Thresholds work correctly, but animation is too slow/fast/jerky.

**Possible Causes**:
- Spring parameters need tuning (see Task 12)
- Hardware performance issues
- Unrelated visual artifacts

**Verification**: This is expected behavior if only spring parameters are incorrect. Use Task 12 to fine-tune values.

---

## Regression Pass Criteria

### Overall Test Pass

The regression test PASSES if:

✅ All 6 test cases produce expected results  
✅ Velocity threshold (400dp/s) is respected in both directions  
✅ Positional threshold (35%) is respected for slow gestures  
✅ Animations are smooth (Task 5 criteria met)  
✅ No crashes, freezes, or intermediate state hangs  

### Overall Test Fail

The regression test FAILS if:

❌ Any test case produces incorrect target state (minimize vs expand)  
❌ Thresholds appear to have changed values  
❌ Velocity and position decisions conflict or are non-deterministic  
❌ Player gets stuck in intermediate states  
❌ Crashes or ANR errors occur during gestures  

---

## Related Tasks

- **Task 1**: Spring configuration change that this test validates
- **Task 5**: Manual testing of minimize transition smoothness
- **Task 8**: Position memory regression test
- **Task 9**: Interaction preservation regression test

---

## Notes

### Why Manual Testing?

Velocity and positional thresholds require real-time gesture input that cannot be reliably simulated in automated tests. The Android Compose testing framework does not provide accurate velocity simulation for `AnchoredDraggableState`.

### Developer Options Enhancement

Enable "Show pointer location" in Developer Options to see:
- Real-time X/Y coordinates
- Velocity vectors
- Touch pressure

This can help verify exact swipe distances and velocities during testing.

### High-Speed Camera Validation (Optional)

For objective validation, record test sessions at 240fps and analyze:
- Frame-by-frame velocity consistency
- Exact animation duration measurements
- Smooth vs jerky motion detection

This level of validation is typically reserved for release candidates or when test results are ambiguous.

---

## Test Execution Log

### Test Session 1: [Date]

| Test Case | Result | Notes |
|-----------|--------|-------|
| TC1 | ⬜ Not Run / ✅ Pass / ❌ Fail | |
| TC2 | ⬜ Not Run / ✅ Pass / ❌ Fail | |
| TC3 | ⬜ Not Run / ✅ Pass / ❌ Fail | |
| TC4 | ⬜ Not Run / ✅ Pass / ❌ Fail | |
| TC5 | ⬜ Not Run / ✅ Pass / ❌ Fail | |
| TC6 | ⬜ Not Run / ✅ Pass / ❌ Fail | |

**Overall Result**: ⬜ Not Run / ✅ Pass / ❌ Fail

**Tester**: [Name]  
**Device**: [Model, Android Version]  
**Build**: [Commit SHA or APK version]  

**Additional Observations**:
[Notes about animation feel, edge cases discovered, performance issues, etc.]
