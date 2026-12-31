# Visual Guide: Understanding Velocity & Positional Thresholds

This guide helps visualize the 35% positional threshold and 400dp/s velocity threshold for regression testing.

---

## Screen Layout Reference

```
┌─────────────────────────────────────┐  ← Top of screen (Y = 0)
│      STATUS BAR                     │
├─────────────────────────────────────┤  ← Expanded player top
│                                     │
│    EXPANDED VIDEO PLAYER            │
│         (16:9 aspect)               │  ← Player animates from here...
│                                     │
├─────────────────────────────────────┤  ← Expanded player bottom
│                                     │
│                                     │
│    SCROLLABLE FEED                  │
│    - URL Input Card                 │
│    - Recent URLs                    │
│                                     │
│                                     │
│                                     │
│                                     │
│                                     │
│                                     │
└─────────────────────────────────────┘  ← Bottom of screen
```

---

## Positional Threshold Visualization

The 35% threshold is calculated based on the **total draggable distance** from expanded top (Y=0) to minimized position (Y=minimizedTopOffsetPx).

```
┌─────────────────────────────────────┐
│ EXPANDED PLAYER (Y = 0)             │  ← Start position
├─────────────────────────────────────┤
│                                     │
│         ↓ Drag down                 │
│                                     │
├ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─┤  ← 20% (Test Case 1: Fast swipe here)
│                                     │
│         ↓ Drag down                 │
│                                     │
├ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─┤  ← 30% (Test Case 2: Slow swipe here)
│                                     │
│         ↓ Drag down                 │
│                                     │
├═════════════════════════════════════┤  ← 35% THRESHOLD (Test Case 5)
│                                     │    Above this line + low velocity = MINIMIZE
│         ↓ Drag down                 │    Below this line + low velocity = SPRING BACK
│                                     │
├ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─┤  ← 40% (Test Case 3: Slow swipe here)
│                                     │
│         ↓ Drag down                 │
│                                     │
│                                     │
│                                     │
│                       ┌───────────┐ │
│                       │  MINI     │ │  ← Minimized position (Y = minimizedTopOffsetPx)
│                       │  PLAYER   │ │     Target when minimize decision is made
│                       └───────────┘ │
└─────────────────────────────────────┘
```

---

## Velocity Threshold Visualization

Velocity = 400dp/s means completing the swipe gesture at a certain speed.

### Fast Swipe (>400dp/s) - **VELOCITY WINS**

```
Time: 0.0s                              Time: 0.2s                              Time: 0.3s
┌────────────────┐                      ┌────────────────┐                      ┌────────────────┐
│ [FINGER DOWN]  │  ───────────────>    │                │  ───────────────>    │                │
│ EXPANDED       │   Quick flick        │  ↓             │   [FINGER UP]        │                │
│ PLAYER         │                      │  ↓ 20%         │                      │   Decision:    │
│                │                      │  ↓             │                      │   MINIMIZE     │
└────────────────┘                      └────────────────┘                      └────────────────┘
                                        
Result: HIGH VELOCITY detected → Commits to MINIMIZED even though position is only 20%
```

### Slow Swipe (<400dp/s) - **POSITION WINS**

```
Time: 0.0s                              Time: 1.0s                              Time: 2.0s
┌────────────────┐                      ┌────────────────┐                      ┌────────────────┐
│ [FINGER DOWN]  │  ───────────────>    │                │  ───────────────>    │                │
│ EXPANDED       │   Slow drag          │  ↓             │   [FINGER UP]        │                │
│ PLAYER         │                      │  ↓ 30%         │                      │   Decision:    │
│                │                      │  ↓             │                      │   SPRING BACK  │
└────────────────┘                      └────────────────┘                      └────────────────┘

Result: LOW VELOCITY + Below 35% threshold → Springs back to EXPANDED
```

---

## Decision Flow Diagram

```
┌─────────────────────────────────────────┐
│   User performs swipe-down gesture      │
│   and lifts finger                      │
└─────────────┬───────────────────────────┘
              │
              ▼
┌─────────────────────────────────────────┐
│   AnchoredDraggableState analyzes:      │
│   - Release velocity (pixels/second)    │
│   - Current position (% of total dist)  │
└─────────────┬───────────────────────────┘
              │
              ▼
        ┌──────────────┐
        │  Velocity >  │
        │   400dp/s?   │
        └──────┬───────┘
               │
        ┌──────┴──────┐
        │             │
       YES           NO
        │             │
        ▼             ▼
┌──────────────┐  ┌──────────────┐
│ Commit to    │  │  Position >  │
│ velocity     │  │    35%?      │
│ direction    │  └──────┬───────┘
└──────┬───────┘         │
       │          ┌──────┴──────┐
       │          │             │
       │         YES           NO
       │          │             │
       └──────────┼─────────┐   │
                  │         │   │
                  ▼         ▼   ▼
            ┌───────────┐  ┌──────────┐
            │ MINIMIZE  │  │ SPRING   │
            │           │  │ BACK TO  │
            │ Animate   │  │ EXPANDED │
            │ to mini-  │  │          │
            │ player    │  │ Animate  │
            │ position  │  │ to top   │
            └───────────┘  └──────────┘
```

---

## Practical Examples

### Example 1: Fast Swipe at 20% → Minimizes

```
Starting State: EXPANDED
Gesture: Quick downward flick
Distance traveled: 20% of total
Velocity at release: ~600dp/s (estimated)

Decision Logic:
  velocity (600dp/s) > velocityThreshold (400dp/s)? → YES
  → Commit to downward direction
  → Target = MINIMIZED

Result: Player smoothly animates to bottom-right mini-player
Animation: spring(dampingRatio=0.78f, stiffness=200f) → ~500-650ms
```

### Example 2: Slow Swipe at 30% → Springs Back

```
Starting State: EXPANDED
Gesture: Slow controlled drag
Distance traveled: 30% of total
Velocity at release: ~100dp/s (estimated)

Decision Logic:
  velocity (100dp/s) > velocityThreshold (400dp/s)? → NO
  position (30%) > positionalThreshold (35%)? → NO
  → Below threshold
  → Target = EXPANDED

Result: Player springs back upward to expanded position
Animation: spring(dampingRatio=0.78f, stiffness=200f) → ~400-500ms
```

### Example 3: Slow Swipe at 40% → Minimizes

```
Starting State: EXPANDED
Gesture: Slow controlled drag
Distance traveled: 40% of total
Velocity at release: ~120dp/s (estimated)

Decision Logic:
  velocity (120dp/s) > velocityThreshold (400dp/s)? → NO
  position (40%) > positionalThreshold (35%)? → YES
  → Above threshold
  → Target = MINIMIZED

Result: Player smoothly animates to bottom-right mini-player
Animation: spring(dampingRatio=0.78f, stiffness=200f) → ~500-650ms
```

### Example 4: Direction Change (Flick Upward After Slow Down)

```
Starting State: EXPANDED
Gesture: 
  1. Slow drag downward to 25% (velocity ~80dp/s)
  2. Quick upward flick (velocity ~500dp/s)
Velocity at release: ~500dp/s UPWARD (estimated)

Decision Logic:
  velocity (500dp/s) > velocityThreshold (400dp/s)? → YES
  velocity direction? → UPWARD
  → Commit to upward direction
  → Target = EXPANDED

Result: Player springs back upward to expanded position (velocity overrides position)
Animation: spring(dampingRatio=0.78f, stiffness=200f) → ~300-400ms (shorter distance)
```

---

## Measuring Distance on Your Device

### Method 1: Screen Ruler App

1. Install a screen ruler app from Play Store (e.g., "Ruler App", "Screen Ruler")
2. Measure your screen height in pixels or dp
3. Calculate 35% of that height
4. Use ruler overlay during testing to verify swipe distances

### Method 2: Developer Options

1. Go to Settings → Developer Options
2. Enable "Show pointer location"
3. At the top of the screen, you'll see real-time coordinates:
   - `X:` and `Y:` show current position
   - `Prs:` shows pressure
   - `Size:` shows touch size
4. Note the Y-coordinate at the start of your swipe
5. Note the Y-coordinate when you lift your finger
6. Calculate: `distance_percent = (end_Y - start_Y) / total_draggable_distance`

### Method 3: Visual Markers

**For a typical 6-inch phone screen (~2200px height in portrait):**

Approximate expanded player height: ~1000px (16:9 aspect of full width)
Approximate minimized position: ~1800px from top

Total draggable distance: ~800px

- 20% = ~160px below expanded player bottom
- 30% = ~240px below expanded player bottom
- 35% = ~280px below expanded player bottom (THE THRESHOLD)
- 40% = ~320px below expanded player bottom

**Use UI elements as reference points:**
- Status bar height: ~24-30dp (~72-90px)
- Keyboard height: ~300dp (~900px)
- System navigation bar: ~48dp (~144px)

---

## Velocity Estimation Guide

Since you can't see velocity in real-time, estimate based on gesture duration:

### Fast Swipe (>400dp/s)

**Characteristics:**
- Quick "flick" motion
- Duration: <0.3 seconds
- Feels like: Swiping to dismiss a notification

**Hand motion**: Sharp, decisive downward snap

---

### Medium Swipe (~200-400dp/s)

**Characteristics:**
- Normal swipe speed
- Duration: 0.5-0.8 seconds
- Feels like: Scrolling through a list

**Hand motion**: Comfortable, natural swipe

---

### Slow Swipe (<200dp/s)

**Characteristics:**
- Deliberate, controlled drag
- Duration: >1.5 seconds
- Feels like: Carefully positioning a slider

**Hand motion**: Slow, steady pull

---

## Tips for Accurate Testing

### Consistency

- Use the same finger for all tests (index finger recommended)
- Hold the device in the same orientation
- Rest your hand/elbow on a table for stability during slow swipes
- Use the same starting touch point (center of player)

### Precision

- For positional tests: Use on-screen ruler or Developer Options pointer location
- For velocity tests: Use a stopwatch or count "one-mississippi" to time gestures
- Repeat each test 2-3 times to verify consistency

### Device Considerations

- Larger screens have longer pixel distances for the same percentage
- Higher refresh rate displays (90Hz, 120Hz) show smoother animations
- Older devices may show slightly different velocity calculations due to touch sampling rates

---

## Expected vs Actual Results Table

| Velocity | Position | Expected State | Your Device Result | Pass/Fail |
|----------|----------|----------------|-------------------|-----------|
| >400dp/s | 20%      | MINIMIZED      |                   | ⬜        |
| <400dp/s | 30%      | EXPANDED       |                   | ⬜        |
| <400dp/s | 40%      | MINIMIZED      |                   | ⬜        |
| >400dp/s | 15% up   | EXPANDED       |                   | ⬜        |
| <100dp/s | 35%      | Either (consistent) |           | ⬜        |
| >400dp/s up | 25% down | EXPANDED    |                   | ⬜        |

---

## Regression Risk Assessment

### Low Risk ✅

- Animation feels slightly different (slower/faster) but thresholds work correctly
- Minor visual differences in spring bounce behavior

### Medium Risk ⚠️

- One test case fails but others pass (may be test execution error)
- Non-deterministic behavior at exactly 35% boundary (acceptable edge case)

### High Risk 🚨

- Multiple test cases fail with opposite results (velocity/position logic broken)
- Player gets stuck in intermediate states
- Crashes or ANR errors during gestures
- Thresholds appear to have changed values significantly

---

## Questions or Issues?

If test results are ambiguous or unexpected:

1. **Verify code configuration**: Check `MainScreen.kt` lines 183-193 for correct values
2. **Re-run tests**: Try each test case 2-3 times to rule out execution errors
3. **Record video**: Use Android screen recording to analyze frame-by-frame
4. **Check device specs**: Very old or low-end devices may show timing differences
5. **Compare with pre-Task-1 build**: Side-by-side comparison with the old spring configuration

**Expected outcome**: Thresholds should be IDENTICAL to pre-Task-1 behavior. Only animation smoothness should differ.
