# Manual Testing Guide: Smooth Minimize Transition

## Overview

This guide provides a comprehensive checklist for manually validating that the minimize transition animation has been successfully improved from the abrupt/rapid behavior to a smooth, natural glide.

**Task**: Task 5 - Manual testing: Verify smooth minimize transition  
**Requirement**: 2.1 - Smooth minimize transition with gentle easing curve  
**Code Changes**: Spring configuration updated to `dampingRatio = 0.78f, stiffness = Spring.StiffnessLow` in Task 1

---

## Prerequisites

### Build and Deploy
1. Ensure the app is built with the latest code changes (Tasks 1-4 completed)
2. Deploy to a physical Android device (emulator may not accurately represent animation performance)
3. Ensure the device is running at 60fps with no background processes causing lag

### Setup
1. Launch the VideoPlayer-fromURL app
2. Load a video URL to enable the player
3. Ensure the player is in the EXPANDED state (full-width at top of screen)

---

## Test Cases

### Test 1: Slow Swipe-Down Minimize

**Objective**: Verify smooth animation with controlled, gentle deceleration at slow swipe speeds

**Steps**:
1. With the player in EXPANDED state, place your finger on the video surface
2. Slowly swipe down at approximately 50-100dp/s (about 1-2 inches in 1 second)
3. Release when you've crossed approximately 50% of the screen height

**Expected Behavior**:
- ✅ The mini-player should glide smoothly from the expanded position to the bottom-right corner
- ✅ The animation should have a gentle, continuous deceleration curve (no sudden speed changes)
- ✅ The movement should feel "soft" and "floaty", not rigid or mechanical
- ✅ Total animation duration should be approximately 500-650ms after release

**What to Look For** (Defects):
- ❌ Abrupt snapping or "teleporting" to the corner
- ❌ Sudden speed jumps during the animation
- ❌ Animation feels too fast (< 400ms) or too slow (> 800ms)
- ❌ Player appears to "stick" or pause mid-transition

**Result**: [ ] PASS  [ ] FAIL  
**Notes**: ___________________________________________

---

### Test 2: Medium Swipe-Down Minimize

**Objective**: Verify smooth animation at typical user swipe speeds

**Steps**:
1. With the player in EXPANDED state, place your finger on the video surface
2. Swipe down at a moderate speed (200-300dp/s, approximately 3-4 inches in 1 second)
3. Release when you've crossed approximately 40% of the screen height

**Expected Behavior**:
- ✅ The mini-player should smoothly continue the gesture velocity and gradually decelerate
- ✅ The transition should feel like a natural continuation of your finger movement
- ✅ The deceleration curve should be smooth and predictable
- ✅ No abrupt "snap" when the animation takes over from the gesture

**What to Look For** (Defects):
- ❌ Jarring transition between gesture tracking and animation
- ❌ Sudden change in velocity when you release your finger
- ❌ Player appears to "jerk" or change direction unexpectedly
- ❌ Animation doesn't respect the momentum from your swipe

**Result**: [ ] PASS  [ ] FAIL  
**Notes**: ___________________________________________

---

### Test 3: Fast Swipe-Down Minimize (Fling)

**Objective**: Verify smooth animation with high initial velocity and proper momentum decay

**Steps**:
1. With the player in EXPANDED state, place your finger on the video surface
2. Quickly swipe down (> 400dp/s, approximately 6+ inches in 1 second)
3. Release after just a small distance (around 20-30% of screen height)

**Expected Behavior**:
- ✅ The velocity threshold should trigger minimization even with short swipe distance
- ✅ The animation should carry the momentum smoothly and decelerate gradually
- ✅ The player should still reach the corner in approximately 500-650ms despite high initial velocity
- ✅ No overshoot beyond the target corner position (damping prevents bounce)

**What to Look For** (Defects):
- ❌ Player "shoots" past the corner and snaps back
- ❌ Animation feels too slow given the high velocity (momentum not respected)
- ❌ Sudden deceleration that feels unnatural
- ❌ Frame drops or stuttering during the high-speed animation

**Result**: [ ] PASS  [ ] FAIL  
**Notes**: ___________________________________________

---

### Test 4: Timing Validation (Stopwatch Test)

**Objective**: Objectively measure animation duration to confirm it's within specification

**Steps**:
1. Enable Developer Options > Show Surface Updates or use external high-speed camera
2. Perform a standard minimize gesture (medium speed, ~40% swipe distance)
3. Measure the time from finger release to when the mini-player settles at the corner
4. Repeat 3 times and calculate average duration

**Expected Behavior**:
- ✅ Average animation duration: 500-650ms (target range per design spec)
- ✅ Acceptable range: 450-800ms (minimum to maximum bounds)
- ✅ Consistent timing across multiple trials (variance < 100ms)

**Measurement Results**:
- Trial 1: _______ ms
- Trial 2: _______ ms
- Trial 3: _______ ms
- Average: _______ ms

**Result**: [ ] PASS (450-800ms)  [ ] FAIL (outside range)  
**Notes**: ___________________________________________

---

### Test 5: Visual Smoothness (Frame-by-Frame)

**Objective**: Verify no visible jank, judder, or dropped frames during the animation

**Steps**:
1. If possible, record the screen at 120fps or 240fps using a high-speed camera
2. Perform a minimize gesture
3. Play back the recording in slow motion to inspect frame-by-frame

**Expected Behavior**:
- ✅ Smooth, consistent frame progression with no visible jumps
- ✅ Constant or smoothly decreasing velocity (no sudden acceleration)
- ✅ No duplicate frames or frame drops
- ✅ Smooth rendering throughout the transition path

**What to Look For** (Defects):
- ❌ Frame skipping or stuttering
- ❌ Sudden position jumps between frames
- ❌ Inconsistent frame times
- ❌ Visual "judder" or "microstutters"

**Result**: [ ] PASS  [ ] FAIL  [ ] UNABLE TO TEST (no high-speed camera)  
**Notes**: ___________________________________________

---

### Test 6: Comparison to Original Behavior (Regression Check)

**Objective**: Confirm the new animation is noticeably improved over the original

**Steps**:
1. If possible, build the app with the original spring config:
   ```kotlin
   spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
   ```
2. Perform minimize gestures with the old configuration
3. Rebuild with the new configuration (dampingRatio = 0.78f, stiffness = Spring.StiffnessLow)
4. Perform identical minimize gestures
5. Compare the subjective feel

**Expected Behavior**:
- ✅ New animation is noticeably smoother and more controlled
- ✅ New animation feels less "snappy" and more "floaty"
- ✅ New animation has visible deceleration curve (not linear/sudden stop)
- ✅ New animation feels more polished and professional

**Result**: [ ] PASS (clear improvement)  [ ] FAIL (no difference or worse)  [ ] UNABLE TO TEST  
**Notes**: ___________________________________________

---

## Edge Cases & Additional Validation

### Edge Case 1: Very Short Swipe (Just Below Threshold)

**Steps**:
1. Swipe down slowly to approximately 30% (below the 35% threshold)
2. Ensure velocity is < 400dp/s
3. Release

**Expected**: Player should spring back to EXPANDED state smoothly (not minimize)

**Result**: [ ] PASS  [ ] FAIL  
**Notes**: ___________________________________________

---

### Edge Case 2: Extremely Fast Fling

**Steps**:
1. Perform an extremely rapid flick gesture (> 1000dp/s)
2. Release after minimal distance

**Expected**: Player should minimize smoothly without overshoot or crash

**Result**: [ ] PASS  [ ] FAIL  
**Notes**: ___________________________________________

---

### Edge Case 3: Minimize During Video Buffering

**Steps**:
1. Load a video that has some buffering/loading time
2. While video is buffering, perform minimize gesture

**Expected**: Animation should be smooth regardless of video loading state

**Result**: [ ] PASS  [ ] FAIL  
**Notes**: ___________________________________________

---

## Acceptance Criteria Summary

✅ **PASS Criteria** (all must be satisfied):
1. All swipe speeds (slow/medium/fast) produce smooth, continuous animations
2. Animation duration is consistently between 450-800ms
3. No abrupt snapping, jerking, or sudden velocity changes
4. Animation has visible gentle deceleration curve
5. Subjectively feels "smooth" and "polished" compared to original behavior

❌ **FAIL Criteria** (any one triggers failure):
1. Any test case shows abrupt snapping or teleporting
2. Animation duration consistently < 450ms or > 800ms
3. Visible jank, stuttering, or frame drops
4. Animation feels too fast, too mechanical, or unpolished
5. Regression: original behavior was equally smooth or smoother

---

## Results Summary

**Date Tested**: ___________  
**Tester**: ___________  
**Device**: ___________ (Model, Android Version)  
**Build**: ___________ (Git commit hash or build timestamp)

**Overall Result**: [ ] PASS  [ ] FAIL

**Tests Passed**: ___ / 9  
**Critical Issues Found**: ___________  
**Minor Issues Found**: ___________

---

## Alternative Spring Configurations (If Test Fails)

If the animation feels too slow or too floaty during testing, the design document provides alternative configurations to try:

### Configuration Option A: Faster but Still Smooth
```kotlin
snapAnimationSpec = spring(
    dampingRatio = 0.85f,  // More damping = less float
    stiffness = 250f,      // Higher stiffness = faster
)
```
**Expected feel**: Faster settlement (~400-500ms) but still smoother than original

### Configuration Option B: Balanced Middle Ground
```kotlin
snapAnimationSpec = spring(
    dampingRatio = 0.80f,
    stiffness = 220f,
)
```
**Expected feel**: Middle ground between current fix and Option A

### How to Test Alternatives
1. Update the spring config in `MainScreen.kt`
2. Rebuild and redeploy to device
3. Re-run Test Cases 1-6 above
4. Document which configuration feels best in the final implementation

---

## Notes for Fine-Tuning

**Too Slow**: If animation consistently feels sluggish or takes > 700ms, increase stiffness in increments of 25f (e.g., 200f → 225f → 250f)

**Too Bouncy**: If you notice any overshoot (player goes past corner and bounces back), increase dampingRatio in increments of 0.05 (e.g., 0.78f → 0.83f → 0.88f)

**Too Fast**: If animation still feels snappy, decrease stiffness by 25f or decrease dampingRatio by 0.05

**Optimal Range**:
- dampingRatio: 0.75 - 0.90 (below 0.75 = visible bounce, above 0.90 = too rigid)
- stiffness: 175 - 275 (below 175 = too slow, above 275 = too fast)

---

## Reporting Results

After completing all tests, report results back with:
1. Overall PASS/FAIL status
2. Specific test cases that failed (if any)
3. Measured animation durations from Test 4
4. Subjective feel notes (smooth/floaty/bouncy/rigid)
5. Device information (model, Android version, screen size)
6. Recommendation on whether alternative spring configs should be tested

**Task Status**: Manual validation complete - report to orchestrator with findings

