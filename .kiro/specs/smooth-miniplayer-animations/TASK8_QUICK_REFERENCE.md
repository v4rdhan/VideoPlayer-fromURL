# Task 8 Quick Reference: Position Memory Testing

**Goal**: Verify mini-player returns to user-set position after expand/minimize cycles (not default corner).

---

## 🎯 Core Test (2 minutes)

### Setup
1. Load video → Minimize player (appears in bottom-right corner)

### Test
1. **Drag mini-player to TOP-LEFT corner**
2. **Tap to expand** (full player)
3. **Swipe down to minimize** again

### Expected Result
✅ Player returns to **top-left corner** (remembered position)  
❌ FAIL if returns to bottom-right (default position)

### Tolerance
Position must be within **±1dp** (±2-4 pixels on most devices)

---

## 📋 Full Test Suite (5-10 minutes)

### Test 1: Basic Position Memory
- Drag to top-left → Expand → Minimize
- ✅ Returns to top-left

### Test 2: All Screen Edges
Test these 6 positions (drag → expand → minimize for each):
- Top-left corner
- Top-right corner  
- Bottom-left corner
- Bottom-right corner
- Top-center edge
- Left-center edge

✅ All 6 positions remembered correctly

### Test 3: Multiple Cycles
- Drag to top-left
- Do 5x: Expand → Minimize
- ✅ No position drift across 5 cycles

### Test 4: After Pinch Resize
- Drag to center → Pinch to resize → Expand → Minimize
- ✅ Returns to center (pinch doesn't affect position)

### Test 5: Drag During Pinch
- Start pinch → Drag while pinching → Release → Expand → Minimize
- ✅ Returns to final dragged position

---

## 🐛 Common Failure Modes

| Symptom | Likely Cause |
|---------|--------------|
| Always returns to bottom-right | Position state not persisting |
| Slight drift each cycle (+2-3px) | Rounding errors or offset bugs |
| Breaks after pinch gesture | Pinch code mutating position variables |
| Appears partially off-screen | Bounds clamping broken |

---

## 🔍 Verification Tips

### Visual Check
- Use status bar icons as reference points
- Compare mini-player alignment before/after cycle

### Developer Options
Enable these for precise measurement:
- "Show layout bounds" → See grid overlay
- "Show pointer location" → See X/Y coordinates

### Screenshot Method
1. Take screenshot before expand
2. Expand and minimize
3. Take screenshot after minimize
4. Compare visually or use image diff

---

## ✅ Pass Criteria

**Test PASSES if**:
- All test cases return to correct position
- Position accurate within 1dp (2-4 pixels)
- No cumulative drift across cycles
- Pinch gesture doesn't break position memory

**Test FAILS if**:
- Any position not remembered (returns to default)
- Position drift > 1dp tolerance
- Crashes or visual corruption

---

## 📝 Quick Checklist

```
[ ] Test 1: Top-left position remembered
[ ] Test 2: All 6 edge positions remembered
[ ] Test 3: No drift across 5 cycles
[ ] Test 4: Position stable after pinch
[ ] Test 5: Drag-during-pinch updates position
[ ] Overall: All within 1dp tolerance
```

---

## 📚 Related Documents

- **Full Test Specification**: `REGRESSION_TEST_POSITION_MEMORY.md`
- **Task List**: `tasks.md` (Task 8)
- **Design Document**: `design.md` (Property 4: Preserved Position Memory)
- **Requirements**: Requirement 3.2

---

## 🎬 Expected User Flow

```
Video Playing (Expanded)
         ↓ [Swipe down]
Mini-Player (Bottom-Right) ← Default position
         ↓ [Drag to top-left]
Mini-Player (Top-Left) ← User-set position
         ↓ [Tap to expand]
Video Playing (Expanded)
         ↓ [Swipe down]
Mini-Player (Top-Left) ← ✅ MUST return here (not bottom-right)
```

---

## 💡 Why This Matters

Position memory is essential for:
- **Multitasking**: Users position player to avoid UI overlap
- **Consistency**: Industry standard (YouTube, Netflix, PiP)
- **User trust**: Unexpected resets feel buggy

Failure = UX regression that breaks user workflows.
