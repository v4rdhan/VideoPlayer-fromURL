# Task 6: Pinch Gesture Stability - Quick Reference Card

**Requirement**: 2.2 - Smooth pinch scaling without jitter or flicker  
**Testing Time**: ~10 minutes  
**Device**: Physical Android device (not emulator)

---

## ⚡ Quick Test Procedure

### Setup (30 seconds)
1. Install latest build on device
2. Launch app, load any video
3. Swipe down to minimize player
4. Disable power-saving mode

### Core Tests (5 minutes)

#### ✓ Test 1: SLOW PINCH
- Place fingers 2cm apart on player
- Slowly pinch out/in over 2 seconds
- **PASS**: Completely smooth, no stuttering

#### ✓ Test 2: NORMAL PINCH  
- Pinch out/in at normal speed (~1 second)
- Repeat 5 times rapidly
- **PASS**: Smooth throughout, tracks fingers 1:1

#### ✓ Test 3: RAPID PINCH
- Very fast pinch out/in (~0.3 seconds each)
- Repeat 10 times as fast as possible
- **PASS**: No jitter/flicker even during rapid input

#### ✓ Test 4: DIRECTION CHANGES
- Pinch out, then reverse mid-gesture (pinch in)
- Reverse again, complete gesture
- **PASS**: Direction changes are smooth, no glitches

#### ✓ Test 5: EXTREME SCALES
- Pinch to minimum size, observe
- Pinch to maximum size, observe  
- Try to pinch beyond max (overscroll)
- **PASS**: Smooth at all scales, no jitter at bounds

---

## ✅ Pass Criteria

**ALL must be true**:
- [ ] Zero visible jitter during any pinch speed
- [ ] No flickering of video content
- [ ] Scale immediately follows finger movement (no lag)
- [ ] Direction changes are handled smoothly
- [ ] No frame drops visible to eye

---

## ❌ Common Failure Signs

Watch for:
- **Jitter**: Player "jumps" or "stutters" during scaling
- **Flicker**: Video blinks or flashes during gesture
- **Lag**: Delay between finger movement and scale change
- **Frame drops**: Animation not smooth/fluid to eye

---

## 🔧 If Test Fails

1. **Verify implementation** (check MainScreen.kt line 173):
   ```kotlin
   var pinchScale by remember { mutableFloatStateOf(1f) }  // ✓ Correct
   // NOT: val pinchScale = remember { Animatable(1f) }     // ✗ Wrong
   ```

2. **Verify gesture update** (check line 507):
   ```kotlin
   pinchScale = accumulatedScale  // ✓ Direct assignment
   // NOT: scope.launch { pinchScale.snapTo(...) }  // ✗ Wrong
   ```

3. **Check device conditions**:
   - Physical device (not emulator)
   - Power-saving mode disabled
   - No heavy background apps running

---

## 📊 Optional: Frame Rate Check

**Enable GPU profiling**:
1. Settings → Developer Options → GPU Rendering Profile → "On screen as bars"
2. Perform pinch gestures while watching bars
3. Green bars = good (60fps), Red bars = frame drops

**PASS**: Mostly green bars during pinch

---

## 📝 Report Results

**Record**:
- Device model: __________________
- Android version: __________________
- Result: ☐ PASS  ☐ FAIL
- Notes: ______________________________________________________

**If FAIL**, describe what you saw:
________________________________________________________________
________________________________________________________________

---

## 🎯 Why This Matters

**What changed** (Tasks 2-4):
- Replaced `Animatable` with direct state (`mutableFloatStateOf`)  
- Removed coroutine-based updates (`scope.launch`)
- Enabled frame-synchronized updates (direct assignment)

**Expected improvement**:
- Before: Jitter/flicker during rapid pinches (coroutine overhead)
- After: Buttery-smooth scaling at all speeds (frame-sync updates)

**This test validates**: The refactoring successfully eliminated pinch gesture jitter/flicker

---

**Full details**: See `MANUAL_TEST_TASK_6.md` for comprehensive checklist
