# Design Document

## Overview

This design addresses two animation quality issues in the mini-player: the abrupt snap-to-corner transition during minimize, and visual jitter during pinch-to-resize. The root causes are:

1. **Minimize transition**: The current `spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)` configuration causes the player to settle too quickly, creating a rigid feel.
2. **Pinch jitter**: The pinch gesture updates `pinchScale.snapTo()` synchronously on every pointer event, potentially causing frame drops or visual inconsistencies when combined with the `graphicsLayer` transformation.

The fix introduces smoother spring physics for the minimize transition and stabilizes the pinch scaling with frame-synchronized updates.

---

## Glossary

- **Mini-player**: The floating 16:9 video card that appears when the user swipes down from the expanded player
- **Expanded player**: The full-width 16:9 player docked at the top of the screen
- **AnchoredDraggableState**: Jetpack Compose Foundation API managing the vertical swipe transition between `EXPANDED` and `MINIMIZED` states
- **Spring animation**: Physics-based animation with configurable damping and stiffness parameters
- **Pinch gesture**: Two-finger scaling gesture using `calculateZoom()` from Compose pointer input APIs
- **graphicsLayer**: Compose modifier applying GPU-accelerated transformations (scale, rotation, translation)
- **Damping ratio**: Spring physics parameter controlling oscillation (0 = undamped, 1 = critically damped, >1 = overdamped)
- **Stiffness**: Spring physics parameter controlling animation speed (higher = faster settlement)

---

## Bug Details

### Issue 1: Rapid Minimize Transition

**Current Implementation**:
```kotlin
snapAnimationSpec = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,  // 1.0f
    stiffness = Spring.StiffnessMediumLow,       // 400f
)
```

`Spring.DampingRatioNoBouncy` (1.0f) is critically damped, meaning the spring reaches its target in the minimum time without overshooting. Combined with `Spring.StiffnessMediumLow` (400f), this creates a fast, rigid animation that feels mechanical rather than organic.

**User Impact**: The mini-player appears to "teleport" to the corner rather than gracefully gliding there.

### Issue 2: Pinch Gesture Jitter

**Current Implementation**:
```kotlin
val zoom = event.calculateZoom()
if (zoom != 1f) {
    liveScale = (liveScale * zoom).coerceIn(minScale * 0.85f, maxOverscrollScale)
    scope.launch { pinchScale.snapTo(liveScale) }
}
```

Each pointer event immediately calls `snapTo()` via a coroutine launch. This can cause:
- **Frame-time inconsistencies**: Multiple rapid `snapTo()` calls may not align with Compose's frame dispatch
- **Recomposition thrashing**: Launching coroutines on every zoom update can saturate the composition pipeline
- **Layer sync issues**: `graphicsLayer` reads `pinchScale.value`, which may update mid-frame

**User Impact**: The mini-player appears to stutter or flicker during the pinch gesture, especially during rapid scaling.

---

## Expected Behavior

### Smooth Minimize Transition

The player should glide smoothly from its expanded position to the bottom corner with a gentle deceleration curve. The animation should feel fluid and natural, similar to iOS's spring animations or Material Design's emphasized easing.

**Target feel**: Soft landing with slight momentum, taking approximately 500-700ms to settle.

### Stable Pinch Scaling

The pinch gesture should provide immediate visual feedback with no visible jitter. The scale transformation should track the user's fingers precisely and smoothly throughout the gesture.

**Target feel**: 1:1 finger tracking with buttery-smooth rendering at 60+ fps.

---

## Hypothesized Root Cause

### Root Cause 1: Overly Aggressive Spring Damping

The critically damped spring (`DampingRatioNoBouncy = 1.0`) optimizes for speed over smoothness. Human perception favors slightly underdamped animations (damping ratio ~0.75-0.85) with gentle overshoots or smooth decelerations.

### Root Cause 2: Uncoordinated Pinch Updates

The current implementation launches a coroutine for every zoom calculation, which:
1. Doesn't guarantee frame-aligned updates
2. May cause backpressure if gestures arrive faster than coroutines complete
3. Breaks the synchronization contract between `Animatable` state and `graphicsLayer` rendering

---

## Correctness Properties

### Property 1: Smooth Minimize Duration

**Statement**: For all swipe-down gestures that trigger minimization, the animation duration from `EXPANDED` to `MINIMIZED` SHALL be between 450ms and 800ms, and the velocity SHALL smoothly approach zero at the target position.

**Validates: Requirements 2.1**

### Property 2: Frame-Synchronized Pinch Updates

**Statement**: For all pinch gestures, every scale update SHALL be applied within a single composition frame, and no visible frame drops or stuttering SHALL occur during continuous scaling.

**Validates: Requirements 2.2**

### Property 3: Preserved Minimize Velocity Threshold

**Statement**: For all swipe gestures, when the release velocity exceeds 400dp/s or the positional threshold of 35%, the player SHALL animate to `MINIMIZED`; otherwise it SHALL animate back to `EXPANDED`.

**Validates: Requirements 3.1**

### Property 4: Preserved Position Memory

**Statement**: For all minimize-expand cycles, when the player transitions back to `MINIMIZED` state, it SHALL animate to the last user-set position (`miniPosXPx`, `miniPosYPx`) within a tolerance of 1dp.

**Validates: Requirements 3.2**

### Property 5: Preserved Interaction Triggers

**Statement**: For all user interactions on the minimized player:
- Single tap SHALL expand to `EXPANDED` state
- Play/Pause button tap SHALL toggle playback without expanding
- Close button tap SHALL dismiss the player
- Drag gesture SHALL move the player without expanding

**Validates: Requirements 3.3, 3.4**

---

## Fix Implementation

### Fix 1: Gentler Spring Configuration

**Change**: Reduce stiffness and introduce slight underdamping to create a smoother, more natural animation curve.

**Recommended Configuration**:
```kotlin
snapAnimationSpec = spring(
    dampingRatio = 0.78f,  // Slightly underdamped for smooth deceleration
    stiffness = Spring.StiffnessLow,  // 200f - half the current stiffness
)
```

**Rationale**:
- **Damping ratio 0.78**: Provides gentle momentum with minimal overshoot (approximately 5% overshoot that settles quickly)
- **StiffnessLow (200f)**: Doubles the settlement time compared to `StiffnessMediumLow`, creating a more leisurely, controlled transition
- Combined effect: Animation completes in ~500-650ms with a smooth deceleration curve

**Alternative configurations** (if 0.78/200f feels too slow):
- Conservative: `dampingRatio = 0.85f, stiffness = 250f` (faster but still smooth)
- Balanced: `dampingRatio = 0.80f, stiffness = 220f` (middle ground)

### Fix 2: Frame-Synchronized Pinch Scaling

**Change**: Replace per-event `snapTo()` launches with direct state mutation and ensure updates happen once per frame.

**Implementation**:
```kotlin
// Option A: Direct state mutation (safest, requires Animatable.updateBounds or manual tracking)
var liveScale by remember { mutableFloatStateOf(1f) }

awaitEachGesture {
    var didPinch = false
    var accumulatedScale = 1f
    do {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val pressedCount = event.changes.count { it.pressed }
        if (pressedCount >= 2) {
            if (!didPinch) {
                didPinch = true
                isMiniPinching = true
                miniBackdropVisible = true
                accumulatedScale = liveScale
            }
            val zoom = event.calculateZoom()
            if (zoom != 1f) {
                val minScale = MIN_MINI_PLAYER_WIDTH.value / currentMiniWidth.value
                val maxOverscrollScale = (currentMaxMiniWidth.value / currentMiniWidth.value) * 1.35f
                accumulatedScale = (accumulatedScale * zoom)
                    .coerceIn(minScale * 0.85f, maxOverscrollScale.coerceAtLeast(1.35f))
                liveScale = accumulatedScale  // Direct assignment, reads in graphicsLayer
            }
            event.changes.forEach { it.consume() }
        }
    } while (event.changes.any { it.pressed })
    
    if (didPinch) {
        // Spring back to bounds and commit final size
        // ... existing settlement logic
    }
}

// In graphicsLayer:
.graphicsLayer {
    val s = if (currentIsMinimized) liveScale else 1f
    scaleX = s
    scaleY = s
}
```

**OR Option B: Throttled Animatable updates** (if `Animatable` must be retained for consistency):
```kotlin
// Update pinchScale at most once per frame using LaunchedEffect + snapshotFlow
var pendingScale by remember { mutableFloatStateOf(1f) }

LaunchedEffect(isMiniPinching) {
    if (isMiniPinching) {
        snapshotFlow { pendingScale }
            .collect { scale ->
                pinchScale.snapTo(scale)
            }
    }
}

// In gesture loop:
pendingScale = accumulatedScale  // Write to state, LaunchedEffect reads and applies
```

**Recommendation**: Use **Option A** (direct mutable state) for pinch scaling, as it eliminates the coroutine coordination overhead and guarantees single-frame synchronization.

### Implementation Steps

1. **In `MainScreen.kt`, locate the `remember` block creating `anchoredDraggableState`**
2. **Modify the `snapAnimationSpec` parameter**:
   ```kotlin
   snapAnimationSpec = spring(
       dampingRatio = 0.78f,
       stiffness = Spring.StiffnessLow,
   ),
   ```
3. **Replace the `pinchScale` Animatable with direct state**:
   ```kotlin
   // OLD: val pinchScale = remember { Animatable(1f) }
   var pinchScale by remember { mutableFloatStateOf(1f) }
   ```
4. **Update the pinch gesture loop** to directly assign `pinchScale` instead of `scope.launch { pinchScale.snapTo(liveScale) }`
5. **Update the settlement block** to animate `pinchScale` back to `1f`:
   ```kotlin
   // After didPinch settlement:
   val animatable = remember { Animatable(pinchScale) }
   scope.launch {
       animatable.animateTo(1f, settleSpec)
       pinchScale = 1f
   }
   ```
   Or use `androidx.compose.animation.core.animateFloatAsState` for declarative animation.

---

## Testing Strategy

### Manual Testing

1. **Minimize Transition Smoothness**
   - **Test**: Swipe down from expanded player at various speeds (slow, medium, fast)
   - **Expected**: Player glides smoothly to corner with gentle deceleration; no abrupt snapping
   - **Metric**: Visual inspection; animation should feel "soft" and complete in ~500-650ms

2. **Pinch Gesture Stability**
   - **Test**: Perform slow, medium, and rapid two-finger pinch gestures on the minimized player
   - **Expected**: Scale transformation is smooth with no visible stutter, flicker, or frame drops
   - **Metric**: Visual inspection at 60fps; scale should track fingers 1:1

3. **Velocity Threshold Preservation**
   - **Test**: Swipe down quickly (>400dp/s) and release before crossing 35% positional threshold
   - **Expected**: Player minimizes due to velocity
   - **Test**: Swipe down slowly (<400dp/s) and release at 30% threshold
   - **Expected**: Player springs back to expanded

4. **Position Memory**
   - **Test**: Minimize player, drag to top-left corner, tap to expand, minimize again
   - **Expected**: Player returns to top-left corner (not default bottom-right)

5. **Interaction Preservation**
   - **Test**: While minimized, tap Play/Pause, tap Close, tap the player surface, drag the player
   - **Expected**: 
     - Play/Pause: Toggles playback without expanding
     - Close: Dismisses player
     - Surface tap: Expands player
     - Drag: Moves player without expanding

### Regression Tests

6. **Overscroll Spring-Back**
   - **Test**: Pinch beyond max width (screen width), then release
   - **Expected**: Player smoothly springs back to max allowed width with no jitter

7. **Multi-Touch Edge Cases**
   - **Test**: Start pinch gesture, lift one finger mid-gesture, continue with one finger
   - **Expected**: Gesture ends gracefully; no crash or orphaned scale state

### Property-Based Test Considerations

**Note**: Property-based testing is **not** directly applicable to these animation bugs, as:
- Animation smoothness is a **perceptual quality** requiring human visual inspection
- Frame timing is non-deterministic and hardware-dependent
- The bugs manifest as **visual artifacts** (jitter, rapid snapping) that cannot be captured by logical assertions

**Recommended approach**: Manual device testing combined with **high-speed camera recording** (240fps) to objectively verify frame-by-frame smoothness if needed for release validation.

**Unit test coverage**:
- Verify spring parameter values: `dampingRatio == 0.78f`, `stiffness == Spring.StiffnessLow` (200f)
- Verify anchor positions remain unchanged
- Verify gesture thresholds: `positionalThreshold == 0.35f`, `velocityThreshold == 400dp`

These unit tests protect against accidental configuration changes but do not validate the animation quality itself.
