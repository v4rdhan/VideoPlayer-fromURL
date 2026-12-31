# Quick Test Checklist: Velocity & Positional Thresholds (Task 7)

**Validates: Requirements 3.1**

---

## Quick Reference

### Configuration Values (Expected)
- **Velocity Threshold**: 400dp/s
- **Positional Threshold**: 35% of total distance
- **Spring Damping**: 0.78f (Task 1 change)
- **Spring Stiffness**: Spring.StiffnessLow (200f) (Task 1 change)

---

## 6-Point Test Checklist

### ✅ Test 1: Fast Swipe at 20-30% Distance

**Setup**: Player in EXPANDED state  
**Action**: Fast downward flick (~20-30% of screen height)  
**Expected**: Player minimizes smoothly (velocity wins)  
**Result**: ⬜ Pass / ⬜ Fail

---

### ✅ Test 2: Slow Swipe at 30% Distance  

**Setup**: Player in EXPANDED state  
**Action**: Slow drag to ~30% over 1-2 seconds  
**Expected**: Player springs back to EXPANDED (below threshold)  
**Result**: ⬜ Pass / ⬜ Fail

---

### ✅ Test 3: Slow Swipe at 40% Distance

**Setup**: Player in EXPANDED state  
**Action**: Slow drag to ~40% over 1-2 seconds  
**Expected**: Player minimizes smoothly (above threshold)  
**Result**: ⬜ Pass / ⬜ Fail

---

### ✅ Test 4: Fast Upward Swipe from Mini

**Setup**: Player in MINIMIZED state  
**Action**: Fast upward flick (~15-20% of travel distance)  
**Expected**: Player expands to top (velocity wins)  
**Result**: ⬜ Pass / ⬜ Fail

---

### ✅ Test 5: Exactly 35% Distance (Slow)

**Setup**: Player in EXPANDED state  
**Action**: Very slow drag to exactly 35% over 2-3 seconds  
**Expected**: Consistent behavior (always minimize OR always spring back)  
**Result**: ⬜ Pass / ⬜ Fail  
**Behavior**: ⬜ Minimizes / ⬜ Springs Back

---

### ✅ Test 6: Direction Change (Flick Upward After Slow Down)

**Setup**: Player in EXPANDED state  
**Action**: Slow drag down 25%, then quick upward flick  
**Expected**: Player springs back to EXPANDED (velocity direction wins)  
**Result**: ⬜ Pass / ⬜ Fail

---

## Overall Test Result

**All Tests Passed**: ⬜ Yes / ⬜ No  
**Critical Failures**: [List any test that failed]  
**Regression Risk**: ⬜ None / ⬜ Low / ⬜ High

---

## Quick Troubleshooting

### Player Minimizes Too Easily
→ Check velocity threshold (should be 400dp/s, line 203 in MainScreen.kt)

### Player Won't Minimize  
→ Check positional threshold (should be 0.35f, line 202 in MainScreen.kt)

### Animation Too Slow/Fast
→ This is a Task 12 issue (spring parameter tuning), NOT a Task 7 regression

### Non-Deterministic Behavior
→ CRITICAL: Thresholds may be broken or conflicting logic introduced

---

## Code Verification

Before testing, verify these lines in `MainScreen.kt`:

```kotlin
// Around line 198-207
val anchoredDraggableState = remember(density) {
    AnchoredDraggableState(
        initialValue = PlayerDockState.EXPANDED,
        positionalThreshold = { totalDistance -> totalDistance * 0.35f },  // ✓ Check: 0.35f
        velocityThreshold = { with(density) { 400.dp.toPx() } },           // ✓ Check: 400.dp
        snapAnimationSpec = spring(
            dampingRatio = 0.78f,                                           // ✓ From Task 1
            stiffness = Spring.StiffnessLow,                                // ✓ From Task 1
        ),
        decayAnimationSpec = splineBasedDecay(density),
    )
}
```

---

## Device Info

**Date**: [YYYY-MM-DD]  
**Tester**: [Name]  
**Device Model**: [e.g., Pixel 6, Samsung Galaxy S21]  
**Android Version**: [e.g., Android 13]  
**Build/Commit**: [e.g., abc123f or v1.2.0]  
**Screen Size**: [e.g., 6.1 inches, 1080x2340]

---

## Notes

[Any additional observations, edge cases, or anomalies discovered during testing]
