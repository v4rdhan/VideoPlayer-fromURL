# Task 8 Documentation Index

## Task 8: Regression Testing - Position Memory Across Minimize-Expand Cycles

**Validates**: Requirements 3.2 - Preserved position memory across cycles

---

## 📄 Documentation Files

### Quick Start
- **[TASK8_QUICK_REFERENCE.md](TASK8_QUICK_REFERENCE.md)**
  - 2-minute core test procedure
  - Quick pass/fail checklist
  - Common failure modes
  - **Start here for rapid testing**

### Complete Specification
- **[REGRESSION_TEST_POSITION_MEMORY.md](REGRESSION_TEST_POSITION_MEMORY.md)**
  - Comprehensive test case definitions (TC1-TC6)
  - Background on position memory system
  - Code references and troubleshooting
  - Detailed measurement techniques
  - Test execution log template
  - **Use for thorough validation and debugging**

---

## 🎯 Test Overview

### What We're Testing
The mini-player must remember its last user-set position (`miniPosXPx`, `miniPosYPx`) across minimize → expand → minimize cycles.

### Why This Matters
Tasks 2-4 refactored the pinch gesture state management. This test ensures those changes didn't accidentally break the drag/position state handling.

### Core Validation
1. Minimize player (default: bottom-right)
2. Drag to new position (e.g., top-left)
3. Expand player
4. Minimize again
5. **Verify**: Returns to top-left (NOT bottom-right)

---

## 📊 Test Cases Summary

| Test Case | Focus | Duration | Priority |
|-----------|-------|----------|----------|
| TC1: Basic Position Memory | Top-left drag cycle | 1 min | ⭐⭐⭐ Critical |
| TC2: All Screen Edges | 6 edge positions | 3-4 min | ⭐⭐ High |
| TC3: Multiple Cycles | 5x expand/minimize | 2-3 min | ⭐⭐ High |
| TC4: After Pinch Resize | Pinch interaction | 1 min | ⭐⭐ High |
| TC5: Drag During Pinch | Simultaneous gestures | 1 min | ⭐ Medium |
| TC6: Screen Rotation (Optional) | Orientation change | 2 min | ⭐ Optional |

**Total Time**: 5-10 minutes for full suite, 2 minutes for core test

---

## ✅ Pass/Fail Criteria

### Pass ✅
- All positions remembered within **±1dp tolerance**
- No position drift across multiple cycles
- Pinch gesture doesn't affect position memory
- No crashes or visual corruption

### Fail ❌
- Player returns to default position (bottom-right)
- Position drift exceeds 1dp per cycle
- Position breaks after pinch gesture
- Player appears partially off-screen

---

## 🔧 Troubleshooting Guide

### "Always returns to default position"
→ Check `REGRESSION_TEST_POSITION_MEMORY.md` → Troubleshooting → "Player Always Returns to Default Position"

### "Position drifts slightly each cycle"
→ Check `REGRESSION_TEST_POSITION_MEMORY.md` → Troubleshooting → "Position Drifts Slightly on Each Cycle"

### "Breaks after pinch gesture"
→ Check `REGRESSION_TEST_POSITION_MEMORY.md` → Troubleshooting → "Position Breaks After Pinch Gesture"

---

## 📚 Related Documentation

### Other Regression Tests
- `REGRESSION_TEST_VELOCITY_THRESHOLDS.md` (Task 7) - Swipe threshold validation
- Task 9 documentation (pending) - Interaction preservation

### Implementation References
- `design.md` - Property 4: Preserved Position Memory
- `bugfix.md` - Requirement 3.2: Position memory across cycles
- `MainScreen.kt` - Position state variables (`miniPosXPx`, `miniPosYPx`)

### Related Tasks
- Task 2: Replaced pinch `Animatable` with `mutableFloatStateOf`
- Task 3: Refactored pinch gesture loop
- Task 4: Updated pinch settlement animation

---

## 🎓 Background Context

### How Position Memory Works

```kotlin
// Position state variables (MainScreen.kt)
var miniPosXPx by remember { mutableFloatStateOf(initialXPx) }
var miniPosYPx by remember { mutableFloatStateOf(initialYPy) }

// Updated by drag gesture
detectDragGestures(
    onDrag = { change, dragAmount ->
        miniPosXPx = (miniPosXPx + dragAmount.x).coerceIn(0f, maxXPx)
        miniPosYPx = (miniPosYPx + dragAmount.y).coerceIn(0f, maxYPx)
    }
)

// Applied when minimized
.offset {
    if (currentIsMinimized) {
        IntOffset(x = miniPosXPx.roundToInt(), y = miniPosYPx.roundToInt())
    } else IntOffset.Zero
}
```

### What Could Break Position Memory

1. **State reset on expand**: Position variables accidentally cleared
2. **Gesture conflicts**: Pinch gesture mutating position state
3. **Recomposition issues**: State not surviving compose lifecycle
4. **Bounds clamping bugs**: Off-screen positions not handled correctly

---

## 📋 Quick Execution Checklist

For rapid testing, use this checklist from `TASK8_QUICK_REFERENCE.md`:

```
Pre-Test:
[ ] Video loaded and playing
[ ] Can minimize (swipe down)
[ ] Can drag mini-player
[ ] Can expand (tap surface)

Core Test (2 min):
[ ] Minimize to default bottom-right
[ ] Drag to top-left corner
[ ] Expand player
[ ] Minimize again
[ ] ✓ Returns to top-left (PASS)

Full Suite (optional, 10 min):
[ ] Test 1: Basic position memory ✓
[ ] Test 2: All 6 edge positions ✓
[ ] Test 3: No drift across 5 cycles ✓
[ ] Test 4: Position stable after pinch ✓
[ ] Test 5: Drag-during-pinch updates position ✓
```

---

## 🚀 Recommended Testing Flow

### For Quick Validation (2 minutes)
1. Read `TASK8_QUICK_REFERENCE.md`
2. Run Core Test (drag to top-left cycle)
3. If PASS → Done
4. If FAIL → Check troubleshooting section

### For Comprehensive Validation (10 minutes)
1. Read `REGRESSION_TEST_POSITION_MEMORY.md` (Background section)
2. Execute all 6 test cases in order
3. Document results in Test Execution Log
4. If any failures → Follow troubleshooting guide

### For Debugging Failures
1. Review "Troubleshooting" section in `REGRESSION_TEST_POSITION_MEMORY.md`
2. Enable Developer Options ("Show pointer location")
3. Add debug logging to `MainScreen.kt` position variables
4. Use screenshot comparison for precise measurement

---

## 📝 Test Execution Tracking

Use the Test Execution Log in `REGRESSION_TEST_POSITION_MEMORY.md` to record results:

```
Test Session 1: [Date]
Tester: [Name]
Device: [Model, Android Version]
Build: [Commit SHA]

Results:
- TC1: ✅ Pass (±1dp)
- TC2: ✅ Pass (±1dp)
- TC3: ✅ Pass (±1dp)
- TC4: ✅ Pass (±1dp)
- TC5: ✅ Pass (±1dp)
- TC6: ⬜ Not Run (optional)

Overall: ✅ PASS
```

---

## 🎯 Success Definition

**Task 8 is complete when**:
- Both documentation files created ✅
- Core test validated (TC1) on at least one device
- Results documented in Test Execution Log
- Any failures investigated and root cause identified

**Regression test passes when**:
- All mandatory test cases (TC1-TC5) pass
- Position accuracy within ±1dp tolerance
- No crashes or visual corruption
- Pinch gesture refactoring (Tasks 2-4) confirmed safe

---

## 💡 Tips for Manual Testers

### Visual Verification
- Use status bar icons as position landmarks
- Note mini-player alignment before expand
- Verify alignment after minimize matches exactly

### Precision Measurement
- Enable "Show layout bounds" for grid overlay
- Enable "Show pointer location" for X/Y coordinates
- Take screenshots for before/after comparison

### Edge Cases to Watch
- Positions near screen edges (clipping potential)
- Multiple rapid cycles (cumulative drift)
- Pinch + drag combinations (gesture conflicts)
- Screen rotation (optional, dimension changes)

---

## 📚 Additional Resources

### Design Documentation
- **Property 4** (design.md): Preserved Position Memory specification
- **Requirement 3.2** (bugfix.md): Position memory across cycles

### Code References
- `MainScreen.kt` lines ~184-185: Position state variables
- `MainScreen.kt` lines ~710-730: Drag gesture position updates
- `MainScreen.kt` lines ~650-660: Position application (offset modifier)

### Related Test Documentation
- Task 5: Minimize transition smoothness (animation feel)
- Task 6: Pinch gesture stability (no jitter)
- Task 7: Velocity thresholds (swipe decision logic)
- Task 9: Interaction preservation (button/tap behaviors)

---

**Last Updated**: [Auto-generated during Task 8 execution]  
**Status**: ✅ Documentation Complete, Awaiting Manual Test Execution
