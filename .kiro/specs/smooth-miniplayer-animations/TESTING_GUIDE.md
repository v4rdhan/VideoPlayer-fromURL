# Manual Testing Guide: Smooth Mini-Player Animations

This guide provides quick reference instructions for all manual testing tasks in the smooth-miniplayer-animations spec.

---

## Quick Setup

1. **Build the app**:
   ```bash
   # On Windows (ensure JAVA_HOME=C:\jdk17)
   .\gradlew.bat assembleDebug
   ```

2. **Install on device**:
   ```bash
   adb install -r app\build\outputs\apk\debug\app-debug.apk
   ```

3. **Prepare test environment**:
   - Launch app
   - Enter any video URL
   - Swipe down to minimize player
   - Device should NOT be in power-saving mode

---

## Task 5: Minimize Transition Smoothness ✅

**What to test**: Swipe-down animation from expanded to minimized player

**How to test**:
1. Expand player (tap minimized player or start fresh)
2. Swipe down slowly → Should glide smoothly to corner (~500-650ms)
3. Expand again, swipe down at medium speed → Should still feel smooth
4. Expand again, swipe down quickly → Should animate smoothly (not snap)

**Success criteria**:
- No abrupt snapping or "teleporting" to corner
- Animation feels natural and fluid
- Deceleration curve is smooth (not rigid/mechanical)

**Status**: COMPLETED ✅

---

## Task 6: Pinch Gesture Stability ⬅️ CURRENT TASK

**What to test**: Two-finger pinch-to-resize on minimized player

**How to test**:
1. **Slow pinch**: Slowly pinch in/out over 2 seconds → Should be perfectly smooth
2. **Medium pinch**: Normal-speed pinch in/out → Should track fingers 1:1
3. **Rapid pinch**: Very fast repeated pinches → Should have no jitter/flicker

**Success criteria**:
- Zero visible jitter or frame drops
- Scale tracks fingers smoothly throughout gesture
- No flickering of video content
- Immediate response to finger movement

**Detailed checklist**: See `MANUAL_TEST_TASK_6.md`

**Status**: PENDING ⏳

---

## Task 7: Velocity and Positional Thresholds

**What to test**: Minimize trigger logic based on velocity and position

**How to test**:
1. **Fast swipe test**:
   - Swipe down VERY quickly (flick gesture)
   - Release at ~25% of swipe distance
   - → Should minimize (velocity >400dp/s overrides position)

2. **Slow swipe below threshold**:
   - Swipe down slowly to ~30% of distance
   - Release
   - → Should spring back to expanded (below 35% threshold)

3. **Slow swipe above threshold**:
   - Swipe down slowly to ~40% of distance
   - Release
   - → Should minimize (above 35% threshold)

**Success criteria**:
- Fast swipes minimize regardless of position
- Slow swipes respect 35% positional threshold
- Spring-back to expanded is smooth when below threshold

**Status**: PENDING ⏳

---

## Task 8: Position Memory

**What to test**: Mini-player returns to last position after expand/minimize cycle

**How to test**:
1. Minimize player (should go to default bottom-right)
2. Drag mini-player to TOP-LEFT corner of screen
3. Tap to expand player
4. Swipe down to minimize again
5. → Player should return to TOP-LEFT (not bottom-right)

**Measure**:
- Take screenshot at step 2 (note position)
- Take screenshot at step 5
- Compare positions visually (should be within ~1-2 pixels)

**Success criteria**:
- Player returns to last user-set position
- Tolerance: within 1-2 device pixels

**Status**: PENDING ⏳

---

## Task 9: Interaction Preservation

**What to test**: Button taps and gestures on minimized player

**How to test**:
1. **Play/Pause button**:
   - Tap Play/Pause → Should toggle playback WITHOUT expanding
   - Verify by tapping multiple times

2. **Close button**:
   - Tap X/Close button → Should dismiss player entirely

3. **Surface tap** (after relaunching if closed):
   - Tap the video surface → Should EXPAND player

4. **Drag gesture**:
   - Drag player around screen → Should move WITHOUT expanding
   - Verify player stays minimized after drag

**Success criteria**:
- Each interaction triggers correct behavior
- No accidental expansions during button taps or drags
- Close button fully dismisses player

**Status**: PENDING ⏳

---

## Task 10: Pinch Overscroll Spring-Back

**What to test**: Behavior when pinching beyond maximum width

**How to test**:
1. Pinch mini-player outward to maximum size (screen width)
2. Continue pinching beyond maximum (overscroll)
3. Release fingers
4. → Player should smoothly spring back to max allowed width

**Success criteria**:
- Spring-back animation is smooth with no jitter
- No flickering during spring-back
- Final size equals maximum allowed width (screen width)

**Status**: PENDING ⏳

---

## Task 11: Multi-Touch Pinch Interruption

**What to test**: Edge case handling during pinch gesture

**How to test**:
1. Start two-finger pinch gesture
2. Mid-gesture, lift ONE finger (keep other finger down)
3. Continue moving remaining finger
4. Release remaining finger
5. → Should handle gracefully (no crash, no orphaned scale state)

**Edge cases to test**:
- Lift first finger, keep second
- Lift second finger, keep first  
- Lift both fingers simultaneously mid-gesture
- Add third finger during pinch (some devices allow this)

**Success criteria**:
- No crash or ANR
- Scale state resets cleanly
- Next pinch gesture works normally

**Status**: PENDING ⏳

---

## Task 12: Fine-Tune Spring Parameters (Optional)

**What to test**: Subjective feel of minimize animation timing

**Current values**:
```kotlin
dampingRatio = 0.78f
stiffness = Spring.StiffnessLow  // 200f
```

**If animation feels too slow**:
- Try `dampingRatio = 0.85f, stiffness = 250f` (faster)
- Try `dampingRatio = 0.80f, stiffness = 220f` (balanced)

**If animation feels too bouncy**:
- Increase damping ratio toward 1.0f
- Keep stiffness low

**How to test**:
1. Modify `MainScreen.kt` spring parameters
2. Rebuild and install
3. Perform Task 5 tests again
4. Compare subjective feel

**Success criteria**:
- Animation feels natural and pleasant
- Timing is appropriate for the interaction
- No complaints from team/users during beta testing

**Status**: OPTIONAL ⏳

---

## Recording Test Results

For each task, record:
- **Date tested**
- **Device model and Android version**
- **Pass/Fail status**
- **Any issues observed**
- **Screenshots/videos if issues found**

Use the detailed checklists in `MANUAL_TEST_TASK_*.md` files for structured recording.

---

## Troubleshooting

### "I see jitter during pinch gestures"

**Check**:
1. Are you testing on a physical device? (Emulator may show false jitter)
2. Is device in power-saving mode? (Disable it)
3. Is background app consuming CPU? (Close other apps)
4. Run Test 6 frame rate verification with GPU profiling

**If jitter persists**:
- Verify Tasks 2-4 were implemented correctly
- Check `MainScreen.kt` for `mutableFloatStateOf` (not `Animatable`)
- Verify no `scope.launch { pinchScale.snapTo() }` remains

### "Minimize animation feels too slow/fast"

**Solution**: Adjust spring parameters in Task 12
- Too slow → Increase stiffness (try 250f or 300f)
- Too fast → Decrease stiffness (try 180f)
- Too bouncy → Increase damping ratio (try 0.85f or 0.90f)

### "Position memory not working"

**Check**:
1. Verify `miniPosXPx` and `miniPosYPx` are saved after drag
2. Verify `updateAnchorOffset()` is called on minimize
3. Check logs for anchor position values

### "Build fails on Windows"

**Solution**:
```bash
set JAVA_HOME=C:\jdk17
.\gradlew.bat clean assembleDebug
```

---

## Completion Checklist

- [ ] Task 5: Smooth minimize transition verified
- [ ] Task 6: Pinch gesture stability verified  ⬅️ **CURRENT**
- [ ] Task 7: Velocity/position thresholds verified
- [ ] Task 8: Position memory verified
- [ ] Task 9: Interactions preserved
- [ ] Task 10: Overscroll spring-back verified
- [ ] Task 11: Multi-touch edge cases verified
- [ ] Task 12: Spring parameters finalized (if needed)

---

## Sign-Off

Once all tasks pass, update `tasks.md` and document any parameter adjustments made in `MainScreen.kt` comments.
