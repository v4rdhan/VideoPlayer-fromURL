# Task 5: Smooth Minimize Transition - Testing Checklist

## Quick Reference for Manual Validation

**Requirement**: 2.1 - Smooth minimize transition with gentle easing curve  
**Code Change**: Spring config updated to `dampingRatio = 0.78f, stiffness = Spring.StiffnessLow`

---

## ✅ Core Test Scenarios

### 1. Slow Swipe-Down (50-100dp/s)
- [ ] Animation is smooth and continuous
- [ ] Gentle deceleration curve (no sudden stops)
- [ ] Duration feels like ~500-650ms
- [ ] No abrupt snapping to corner

### 2. Medium Swipe-Down (200-300dp/s)
- [ ] Smooth continuation from gesture to animation
- [ ] Natural momentum decay
- [ ] No jarring transition when releasing finger
- [ ] Animation feels controlled and predictable

### 3. Fast Swipe-Down / Fling (>400dp/s)
- [ ] High velocity is handled smoothly
- [ ] Gradual deceleration despite fast start
- [ ] No overshoot beyond corner
- [ ] No frame drops or stuttering

### 4. Timing Check (Stopwatch)
- [ ] Animation duration: 450-800ms (target: 500-650ms)
- [ ] Consistent across multiple trials
- [ ] Measured: Trial 1: ___ms, Trial 2: ___ms, Trial 3: ___ms

### 5. Visual Smoothness
- [ ] No visible jank or judder
- [ ] Constant or smoothly decreasing velocity
- [ ] No frame skipping
- [ ] Smooth rendering throughout path

---

## ✅ Acceptance Criteria

**PASS if ALL are true:**
- ✅ All swipe speeds produce smooth animations
- ✅ Duration consistently 450-800ms
- ✅ No abrupt snapping or jerking
- ✅ Visible gentle deceleration curve
- ✅ Feels smooth and polished

**FAIL if ANY are true:**
- ❌ Abrupt snapping or teleporting observed
- ❌ Duration consistently outside 450-800ms range
- ❌ Visible jank, stuttering, or frame drops
- ❌ Animation feels too fast or mechanical
- ❌ Not noticeably improved from original

---

## 📱 Testing Setup

**Device**: _________________ (Model, Android version)  
**Build**: _________________ (Git commit/timestamp)  
**Date**: _________________

---

## 📊 Test Results

**Overall**: [ ] PASS  [ ] FAIL

**Tests Passed**: ___ / 5

**Issues Found**: _______________________________________________

---

## 🔧 Alternative Configs (If Needed)

If animation feels **too slow/floaty**:
```kotlin
// Option A: Faster
dampingRatio = 0.85f, stiffness = 250f

// Option B: Balanced
dampingRatio = 0.80f, stiffness = 220f
```

If animation feels **too bouncy**: Increase dampingRatio by 0.05  
If animation feels **too rigid**: Decrease stiffness by 25f

---

## 📝 Final Notes

**Subjective Feel**: _______________________________________________

**Recommendation**: _______________________________________________

**Next Steps**: _______________________________________________

