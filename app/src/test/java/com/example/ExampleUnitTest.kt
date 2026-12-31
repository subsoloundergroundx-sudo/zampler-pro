package com.example

import com.example.ui.components.noteKey
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.exp
import kotlin.math.pow

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun testMasterEffectParamConstants() {
    // Filter
    assertEquals(10, NativeEngine.PARAM_FILTER_BYPASS)
    assertEquals(11, NativeEngine.PARAM_FILTER_TYPE)
    assertEquals(12, NativeEngine.PARAM_FILTER_WET)
    assertEquals(1, NativeEngine.PARAM_FILTER_CUTOFF)
    assertEquals(2, NativeEngine.PARAM_FILTER_RES)

    // Bitcrush
    assertEquals(13, NativeEngine.PARAM_CRUSH_BYPASS)
    assertEquals(14, NativeEngine.PARAM_CRUSH_RATE)
    assertEquals(15, NativeEngine.PARAM_CRUSH_WET)
    assertEquals(4, NativeEngine.PARAM_BITCRUSH)

    // Delay
    assertEquals(16, NativeEngine.PARAM_DELAY_BYPASS)
    assertEquals(17, NativeEngine.PARAM_DELAY_FEEDBACK)
    assertEquals(18, NativeEngine.PARAM_DELAY_WET)
    assertEquals(7, NativeEngine.PARAM_DELAY)

    // Reverb
    assertEquals(19, NativeEngine.PARAM_REVERB_BYPASS)
    assertEquals(20, NativeEngine.PARAM_REVERB_DAMP)
    assertEquals(21, NativeEngine.PARAM_REVERB_WET)
    assertEquals(6, NativeEngine.PARAM_REVERB)

    // Compressor
    assertEquals(22, NativeEngine.PARAM_COMP_BYPASS)
    assertEquals(23, NativeEngine.PARAM_COMP_THRESH)
    assertEquals(24, NativeEngine.PARAM_COMP_RATIO)
    assertEquals(25, NativeEngine.PARAM_COMP_ATTACK)
    assertEquals(26, NativeEngine.PARAM_COMP_RELEASE)
    assertEquals(27, NativeEngine.PARAM_COMP_MAKEUP)
    assertEquals(28, NativeEngine.PARAM_COMP_WET)
  }

  @Test
  fun testOnePoleSmoothingAlpha() {
    val sampleRate = 48000.0
    val tauSeconds = 0.010 // 10ms smoothing
    val alpha = 1.0 - exp(-1.0 / (tauSeconds * sampleRate))
    assertTrue("Alpha should be between 0.001 and 0.005", alpha in 0.001..0.005)
  }

  @Test
  fun testCompressorMakeupDbToLinear() {
    val makeupDb = 6.0f
    val linearGain = 10.0f.pow(makeupDb * 0.05f)
    assertTrue("6dB makeup should roughly equal ~1.995x voltage gain", linearGain in 1.99f..2.01f)
  }

  @Test
  fun testSequencerSamplesPerStepCalculation() {
    val sampleRate = 48000.0
    // samplesPerStep = sampleRate * 60 / (bpm * 4)
    val stepFrames120 = (sampleRate * 60.0) / (120.0 * 4.0)
    assertEquals(6000.0, stepFrames120, 0.001)

    val stepFrames60 = (sampleRate * 60.0) / (60.0 * 4.0)
    assertEquals(12000.0, stepFrames60, 0.001)

    val stepFrames200 = (sampleRate * 60.0) / (200.0 * 4.0)
    assertEquals(3600.0, stepFrames200, 0.001)
  }

  @Test
  fun testSwingDurationsSumToNominal() {
    val sampleRate = 48000.0
    val bpm = 120.0
    val baseStep = (sampleRate * 60.0) / (bpm * 4.0) // 6000 frames
    val swing = 0.50f // 50% swing (triplet feel)

    val evenStep = baseStep * (1.0 + swing) // 9000 frames
    val oddStep = baseStep * (1.0 - swing)  // 3000 frames

    assertEquals(9000.0, evenStep, 0.001)
    assertEquals(3000.0, oddStep, 0.001)
    assertEquals(2.0 * baseStep, evenStep + oddStep, 0.001)
  }

  @Test
  fun testLiveRecordingQuantizationLogic() {
    // If progress in step < 0.5, quantize to current step
    // If progress >= 0.5, quantize to next step
    val curStep = 3
    val patLen = 16

    val progressEarly = 0.2
    val targetEarly = if (progressEarly >= 0.5) (curStep + 1) % patLen else curStep
    assertEquals(3, targetEarly)

    val progressLate = 0.7
    val targetLate = if (progressLate >= 0.5) (curStep + 1) % patLen else curStep
    assertEquals(4, targetLate)

    // Wrap-around at step 15
    val lastStep = 15
    val targetWrap = if (progressLate >= 0.5) (lastStep + 1) % patLen else lastStep
    assertEquals(0, targetWrap)
  }

  @Test
  fun testPatternJsonStructure() {
    val root = org.json.JSONObject()
    root.put("version", 1)
    root.put("bpm", 128.0)
    root.put("swing", 0.25)
    root.put("patternLength", 16)

    val tracksArray = org.json.JSONArray()
    val padObj = org.json.JSONObject()
    padObj.put("padIndex", 0)
    val stepsArray = org.json.JSONArray()
    val stepObj = org.json.JSONObject()
    stepObj.put("step", 0)
    stepObj.put("velocity", 0.95)
    stepsArray.put(stepObj)
    padObj.put("steps", stepsArray)
    tracksArray.put(padObj)
    root.put("tracks", tracksArray)

    val jsonStr = root.toString()
    assertTrue(jsonStr.contains("\"bpm\":128"))
    assertTrue(jsonStr.contains("\"patternLength\":16"))

    // Parse back
    val parsed = org.json.JSONObject(jsonStr)
    assertEquals(128.0, parsed.getDouble("bpm"), 0.01)
    assertEquals(0.25, parsed.getDouble("swing"), 0.01)
    val parsedTracks = parsed.getJSONArray("tracks")
    assertEquals(1, parsedTracks.length())
    val parsedPad = parsedTracks.getJSONObject(0)
    assertEquals(0, parsedPad.getInt("padIndex"))
    val parsedSteps = parsedPad.getJSONArray("steps")
    assertEquals(1, parsedSteps.length())
    val parsedStep = parsedSteps.getJSONObject(0)
    assertEquals(0, parsedStep.getInt("step"))
    assertEquals(0.95, parsedStep.getDouble("velocity"), 0.01)
  }

  @Test
  fun testProjectJsonStructure() {
    val meta = com.example.project.ProjectMetadata(
        version = 1,
        name = "My Synthwave Beat",
        bpm = 135.0f,
        swing = 0.15f,
        patternLength = 16,
        masterVolume = 0.90f
    )
    val root = org.json.JSONObject()
    val metaObj = org.json.JSONObject().apply {
      put("version", meta.version)
      put("name", meta.name)
      put("bpm", meta.bpm.toDouble())
      put("swing", meta.swing.toDouble())
      put("patternLength", meta.patternLength)
      put("masterVolume", meta.masterVolume.toDouble())
    }
    root.put("metadata", metaObj)

    val padsArray = org.json.JSONArray()
    val padObj = org.json.JSONObject().apply {
      put("padIndex", 0)
      put("name", "808 KICK")
      put("isLoaded", true)
      put("sampleFileName", "pad_0.wav")
      put("mode", 0)
      put("pitchSemitones", 0.0)
      put("gain", 0.95)
      put("pan", 0.0)
      put("attackMs", 2.0)
      put("releaseMs", 80.0)
      put("chokeGroup", -1)
      put("durationSec", 1.2)
    }
    padsArray.put(padObj)
    root.put("pads", padsArray)

    val fxObj = org.json.JSONObject()
    fxObj.put("1", 2400.0) // filter cutoff
    fxObj.put("7", 0.35)   // delay time
    root.put("fx", fxObj)

    val jsonStr = root.toString(2)
    assertTrue(jsonStr.contains("My Synthwave Beat"))
    assertTrue(jsonStr.contains("808 KICK"))

    val parsed = org.json.JSONObject(jsonStr)
    val parsedMeta = parsed.getJSONObject("metadata")
    assertEquals("My Synthwave Beat", parsedMeta.getString("name"))
    assertEquals(135.0, parsedMeta.getDouble("bpm"), 0.001)

    val parsedPads = parsed.getJSONArray("pads")
    assertEquals(1, parsedPads.length())
    val parsedPad0 = parsedPads.getJSONObject(0)
    assertEquals(0, parsedPad0.getInt("padIndex"))
    assertEquals("808 KICK", parsedPad0.getString("name"))
    assertTrue(parsedPad0.getBoolean("isLoaded"))

    val parsedFx = parsed.getJSONObject("fx")
    assertEquals(2400.0, parsedFx.getDouble("1"), 0.001)
  }

  @Test
  fun testKitZipExportAndImportRoundTrip() = kotlinx.coroutines.runBlocking {
    val tempDir = java.io.File(System.getProperty("java.io.tmpdir"), "padforge_test_src_${System.currentTimeMillis()}")
    val destDir = java.io.File(System.getProperty("java.io.tmpdir"), "padforge_test_dest_${System.currentTimeMillis()}")
    val zipFile = java.io.File(System.getProperty("java.io.tmpdir"), "padforge_test_${System.currentTimeMillis()}.zip")

    try {
      tempDir.mkdirs()
      java.io.File(tempDir, "project.json").writeText("{\"metadata\":{\"name\":\"TestKit\"}}")
      java.io.File(tempDir, "pad_0.wav").writeBytes(byteArrayOf(0x52, 0x49, 0x46, 0x46, 0x00, 0x00, 0x00, 0x00))

      // Export
      val exportResult = com.example.project.ProjectManager.exportKitZip(tempDir, zipFile)
      assertTrue("ZIP export should succeed", exportResult.isSuccess)
      assertTrue("ZIP file should exist and have content", zipFile.exists() && zipFile.length() > 0)

      // Import
      val importResult = com.example.project.ProjectManager.importKitZip(zipFile, destDir)
      assertTrue("ZIP import should succeed", importResult.isSuccess)

      val restoredProjectFile = java.io.File(destDir, "project.json")
      assertTrue("Restored project.json must exist", restoredProjectFile.exists())
      assertTrue("Restored project.json content must match", restoredProjectFile.readText().contains("TestKit"))

      val restoredWavFile = java.io.File(destDir, "pad_0.wav")
      assertTrue("Restored pad_0.wav must exist", restoredWavFile.exists())
      assertEquals(8, restoredWavFile.length())
    } finally {
      tempDir.deleteRecursively()
      destDir.deleteRecursively()
      zipFile.delete()
    }
  }

  @Test
  fun testZipSlipProtection() = kotlinx.coroutines.runBlocking {
    val destDir = java.io.File(System.getProperty("java.io.tmpdir"), "padforge_zipslip_${System.currentTimeMillis()}")
    destDir.mkdirs()

    val memStream = java.io.ByteArrayOutputStream()
    java.util.zip.ZipOutputStream(memStream).use { zos ->
      val entry = java.util.zip.ZipEntry("../malicious.txt")
      zos.putNextEntry(entry)
      zos.write("malicious payload".toByteArray())
      zos.closeEntry()
    }

    val inStream = java.io.ByteArrayInputStream(memStream.toByteArray())
    val result = com.example.project.ProjectManager.importKitZip(inStream, destDir)
    assertTrue("Malicious Zip Slip entry must fail", result.isFailure)
    assertTrue(
        "Exception should be SecurityException",
        result.exceptionOrNull() is SecurityException
    )
    destDir.deleteRecursively()
    Unit
  }

  @Test
  fun testFlMicroShiftPlus70SampleDelayMath() {
    val sampleRate = 48000.0
    val bpm = 120.0
    val stepFrames16 = (sampleRate * 60.0) / (bpm * 4.0) // 6000 frames per 16th note
    val shift70 = 0.70
    val delayedFrames = kotlin.math.round(shift70 * stepFrames16).toLong()
    assertEquals(4200L, delayedFrames)
    assertTrue("Delayed frames must be less than one full 16th step", delayedFrames < stepFrames16.toLong())

    val stepFramesTick = stepFrames16 * 0.5 // 3000 frames per 32nd tick
    val earlyNeg30 = -0.30
    // Negative shift triggers 30% of a 16th note early (= 1800 frames ahead from next tick)
    val earlyDelay = kotlin.math.round(stepFramesTick + earlyNeg30 * stepFrames16).toLong()
    assertEquals(1200L, earlyDelay)
  }

  @Test
  fun testPatternBankUtilsTransformsPreserveShiftAndDuration() {
    val base = listOf(
        com.example.project.SequenceNote(padIndex = 2, tick = 0, velocity = 0.8f, shift = 0.70f, durationTicks = 2),
        com.example.project.SequenceNote(padIndex = 2, tick = 8, velocity = 0.9f, shift = 0.0f, durationTicks = 2)
    )
    val sel0 = setOf(2 to 0)

    // LEGATO extends note (2, 0) up to tick 8 -> durationTicks = 8
    val legato = com.example.ui.components.PatternBankUtils.applyLegato(base, sel0, 16)
    assertEquals(8, legato.first { it.tick == 0 }.durationTicks)
    assertEquals(0.70f, legato.first { it.tick == 0 }.shift, 0.001f)

    // REPEAT duplicates selected note at tick + durationTicks (= 2) with shift preserved
    val (repeated, newSel) = com.example.ui.components.PatternBankUtils.applyRepeat(base, sel0, 16)
    assertTrue(repeated.any { it.padIndex == 2 && it.tick == 2 && kotlin.math.abs(it.shift - 0.70f) < 0.001f })
    assertEquals(setOf(2 to 2), newSel)

    // 200% doubles duration (single selected note keeps tick & doubles durationTicks 2 -> 4)
    val doubled = com.example.ui.components.PatternBankUtils.applyScale200(base, sel0, 16)
    assertEquals(4, doubled.first { it.tick == 0 }.durationTicks)

    // 50% halves duration (durationTicks 2 -> 1)
    val halved = com.example.ui.components.PatternBankUtils.applyScale50(base, sel0, 16)
    assertEquals(1, halved.first { it.tick == 0 }.durationTicks)

    // REVERSE mirrors multiple notes cleanly inside pattern span
    val reversed = com.example.ui.components.PatternBankUtils.applyReverse(base, setOf(2 to 0, 2 to 8), 16)
    assertEquals(2, reversed.size)

    // HUMANIZE preserves bounds
    val humanized = com.example.ui.components.PatternBankUtils.applyHumanize(base, seed = 42L)
    humanized.forEach { n ->
      assertTrue(n.velocity in 0.25f..1.0f)
      assertTrue(n.shift in -0.50f..0.75f)
    }

    // floatStepToTickAndShift converts fractional steps accurately
    val (tick, sh) = com.example.ui.components.PatternBankUtils.floatStepToTickAndShift(1.70f, 16)
    assertEquals(3, tick) // 1.70 * 2 = 3.4 -> nearest tick 3 (step 1.5), shift = +0.20 steps
    assertEquals(0.20f, sh, 0.01f)
  }

  @Test
  fun testEmptyPatternBankStartsWithNoDemoNotes() {
    val emptyBank = com.example.ui.components.PatternBankUtils.emptyPatternBank()
    assertEquals(24, emptyBank.size)
    assertTrue("All 24 pattern slots must start empty", emptyBank.all { it.notes.isEmpty() && it.lengthSteps == 16 })
  }

  @Test
  fun testPatternDoubleAndMultiMergeUpTo8Bars() {
    val utils = com.example.ui.components.PatternBankUtils
    val p0 = com.example.project.PatternSlotConfig(
      index = 0,
      lengthSteps = 16,
      notes = listOf(
        com.example.project.SequenceNote(padIndex = 0, tick = 0, velocity = 0.9f),
        com.example.project.SequenceNote(padIndex = 1, tick = 8, velocity = 0.85f)
      )
    )
    val doubled = utils.doublePatternSlot(p0)
    assertEquals(32, doubled.lengthSteps)
    assertEquals(4, doubled.notes.size)
    assertTrue(doubled.notes.any { it.padIndex == 0 && it.tick == 32 })
    assertTrue(doubled.notes.any { it.padIndex == 1 && it.tick == 40 })

    // Doubling 64 -> 128 steps (8 BARS) works cleanly without exceeding MAX_STEPS
    val doubled64 = utils.doublePatternSlot(p0.copy(lengthSteps = 64))
    assertEquals(128, doubled64.lengthSteps)
    assertEquals("8 BARS", utils.barLabelForLength(128))

    // Merging multiple patterns concatenates sequentially along lengthSteps
    val p1 = com.example.project.PatternSlotConfig(
      index = 1,
      lengthSteps = 16,
      notes = listOf(com.example.project.SequenceNote(padIndex = 18, tick = 4, velocity = 0.95f))
    )
    val merged = utils.mergePatternSlots(listOf(p0, p1), listOf(0, 1), targetIndex = 0)
    assertEquals(32, merged.lengthSteps)
    assertEquals(3, merged.notes.size)
    assertTrue(merged.notes.any { it.padIndex == 18 && it.tick == 36 })
  }

  @Test
  fun testSmartBpmAnalyzerDetects120Bpm() {
    val sampleRate = 48000
    val durationSec = 8
    val mono = FloatArray(sampleRate * durationSec)
    val beatPeriodSamples = sampleRate / 2 // 120 BPM = 2 beats per second = 24000 samples
    for (beatStart in 0 until mono.size step beatPeriodSamples) {
      val burstLen = minOf(1200, mono.size - beatStart)
      for (i in 0 until burstLen) {
        val env = exp(-i / 260.0).toFloat()
        mono[beatStart + i] = env * kotlin.math.sin(2.0 * kotlin.math.PI * 110.0 * i / sampleRate).toFloat()
      }
    }
    val res = com.example.audio.SmartBpmAnalyzer.analyzeMonoSamples(mono, sampleRate)
    assertTrue("Expected ~120 BPM, got ${res.bpm}", res.bpm in 118.5f..121.5f)
    assertTrue("Expected meaningful confidence, got ${res.confidence}", res.confidence > 0.25f)
    assertEquals(60.0f, com.example.audio.SmartBpmAnalyzer.halfTime(120.0f), 0.1f)
    assertEquals(180.0f, com.example.audio.SmartBpmAnalyzer.doubleTime(90.0f), 0.1f)
  }

  @Test
  fun testMarqueeGroupActionsBatchAndFreeModeDrag() {
    val utils = com.example.ui.components.PatternBankUtils
    val n1 = com.example.project.SequenceNote(padIndex = 0, tick = 2, velocity = 0.80f, shift = 0.35f, durationTicks = 2)
    val n2 = com.example.project.SequenceNote(padIndex = 1, tick = 4, velocity = 0.50f, shift = -0.20f, durationTicks = 2)
    val n3 = com.example.project.SequenceNote(padIndex = 5, tick = 10, velocity = 0.90f, shift = 0f, durationTicks = 2)
    val notes = listOf(n1, n2, n3)

    // [1] Marquee intersection selects n1 (row 0, x ~ 1.35 * 100) and n2 (row 1, x ~ 1.80 * 100), excludes n3 (row 5)
    val intersected = utils.findNotesIntersectingRect(
      notes = notes,
      isMelodicMode = false,
      activeEditPad = 0,
      scaleRows = emptyList(),
      startX = 90f,
      startY = 10f,
      endX = 240f,
      endY = 90f,
      stepWidthPx = 100f,
      trackHeightPx = 48f
    )
    assertEquals(2, intersected.size)
    assertTrue(com.example.ui.components.NoteKey(0, 2, 0) in intersected)
    assertTrue(com.example.ui.components.NoteKey(1, 4, 0) in intersected)

    // [2] VOL- (* 0.8) and VOL+ (* 1.25) clamped to 0.10..1.00
    val volDown = utils.applyGroupVelocity(notes, intersected, 0.8f)
    assertEquals(0.64f, volDown.first { it.padIndex == 0 }.velocity, 0.001f)
    assertEquals(0.40f, volDown.first { it.padIndex == 1 }.velocity, 0.001f)
    assertEquals(0.90f, volDown.first { it.padIndex == 5 }.velocity, 0.001f)

    // [2] << / >> nudges ticks by max(1, round(increment * 2)) = 2 ticks for STEP grid
    val (nudged, nudgedKeys) = utils.applyGroupNudgeTicks(notes, intersected, com.example.ui.components.SnapGrid.STEP, +1, 16)
    assertTrue(nudged.any { it.padIndex == 0 && it.tick == 4 })
    assertTrue(nudged.any { it.padIndex == 1 && it.tick == 6 })
    assertEquals(2, nudgedKeys.size)

    // [2] ENCAIXAR snaps pos = tick*0.5 + shift onto snap increment and clears micro-shift to 0
    val (fitted, _) = utils.applyGroupSnapFit(notes, intersected, com.example.ui.components.SnapGrid.STEP, 16)
    val fitN1 = fitted.first { it.padIndex == 0 }
    // n1 pos = 1.0 + 0.35 = 1.35 -> round(1.35/1)*1 = 1.0 step -> tick 2, shift 0
    assertEquals(2, fitN1.tick)
    assertEquals(0f, fitN1.shift, 0.001f)

    // [3] Batch Shift (+70%) modifies all selected when > 1
    val shifted = utils.applyBatchShift(notes, intersected, 0.70f)
    assertEquals(0.70f, shifted.first { it.padIndex == 0 }.shift, 0.001f)
    assertEquals(0.70f, shifted.first { it.padIndex == 1 }.shift, 0.001f)
    assertEquals(0.0f, shifted.first { it.padIndex == 5 }.shift, 0.001f)

    // Drag-Move in NONE mode preserves fractional non-quantized placement
    val (freeMoved, _) = utils.applyMoveNotes(
      allNotes = notes,
      movingKeys = setOf(com.example.ui.components.NoteKey(5, 10, 0)),
      deltaSteps = 0.37f,
      deltaRows = 2,
      snapGrid = com.example.ui.components.SnapGrid.NONE,
      lengthSteps = 16,
      isMelodicMode = false,
      scaleRows = emptyList()
    )
    val movedN3 = freeMoved.first { it.padIndex == 7 }
    // 5.0 + 0.37 = 5.37 steps -> tick 11 (5.5 steps) + shift -0.13
    assertEquals(11, movedN3.tick)
    assertEquals(-0.13f, movedN3.shift, 0.02f)

    // Pentatonic Minor Scale rows build expected semitone degrees
    val pentRows = utils.buildScaleRows(com.example.ui.components.MusicalScale.PENTATONIC_MINOR, rootSemitone = 0, minSemitone = 0, maxSemitone = 12)
    assertEquals(listOf(12, 10, 7, 5, 3, 0), pentRows.map { it.pitchOffset })
  }

  @Test
  fun testFlStudioSnapHierarchyAndZoomQuantize() {
    val codes = com.example.ui.components.SnapGrid.SNAP_MODES.map { it.code }
    assertEquals(
      listOf(
        "LINE", "CELL", "NONE",
        "1/6_STEP", "1/4_STEP", "1/3_STEP", "1/2_STEP", "STEP",
        "1/6_BEAT", "1/4_BEAT", "1/3_BEAT", "1/2_BEAT", "BEAT", "BAR"
      ),
      codes
    )
    val utils = com.example.ui.components.PatternBankUtils
    // NONE returns exact unquantized float position
    assertEquals(2.37f, utils.quantizeStep(2.37f, com.example.ui.components.SnapGrid.NONE, 1f), 0.0001f)
    // LINE adapts to zoomX (<0.7 -> 4 steps/beat; 1.0 -> 1 step; >1.6 -> 0.5 step)
    assertEquals(4.0f, utils.quantizeStep(2.6f, com.example.ui.components.SnapGrid.LINE, zoomX = 0.5f), 0.001f)
    assertEquals(3.0f, utils.quantizeStep(2.6f, com.example.ui.components.SnapGrid.LINE, zoomX = 1.0f), 0.001f)
    assertEquals(2.5f, utils.quantizeStep(2.6f, com.example.ui.components.SnapGrid.LINE, zoomX = 2.0f), 0.001f)
    // Timeline beat quantize also supports NONE vs BEAT
    assertEquals(1.33f, com.example.ui.components.quantizeTimelineBeat(1.33f, com.example.ui.components.TimelineSnap.NONE, 36f), 0.001f)
    assertEquals(2.0f, com.example.ui.components.quantizeTimelineBeat(1.6f, com.example.ui.components.TimelineSnap.BEAT, 36f), 0.001f)
  }

  @Test
  fun testExtended16ScalesAndPadMidiKeyboardMap() {
    assertEquals(30, com.example.ui.components.MusicalScale.entries.size)
    val keyMap = com.example.ui.components.PatternBankUtils.buildPadMidiKeyboardMap(
      rootSemitone = 0, // C
      scale = com.example.ui.components.MusicalScale.PENTATONIC_MINOR,
      baseOctaveShift = 0
    )
    assertEquals(16, keyMap.size)
    // Bottom-left (gridSlot = 12) is scaleStep 0 (C4, offset 0, root)
    val bottomLeft = keyMap.first { it.gridSlot == 12 }
    assertEquals(0, bottomLeft.scaleStep)
    assertEquals(0, bottomLeft.pitchOffset)
    assertTrue(bottomLeft.isRoot)
    // Top-right (gridSlot = 3) is scaleStep 15 (highest pitch in 16-pad map)
    val topRight = keyMap.first { it.gridSlot == 3 }
    assertEquals(15, topRight.scaleStep)
    assertTrue(topRight.pitchOffset > bottomLeft.pitchOffset)
  }

  @Test
  fun testVelocityBrightnessAndFloatingMenuAutoFlip() {
    val utils = com.example.ui.components.PatternBankUtils
    assertEquals(0.25f, utils.velocityToBrightness(0f), 0.001f)
    assertEquals(1.0f, utils.velocityToBrightness(1.0f), 0.001f)
    assertTrue(utils.velocityToBrightness(0.5f) in 0.60f..0.65f)

    // Near top edge (selectionMinY = 10f) -> flips to BELOW
    val flippedBelow = utils.computeAnchorWithAutoFlip(
      selectionMinX = 120f, selectionMinY = 10f,
      selectionMaxX = 180f, selectionMaxY = 60f,
      viewportWidth = 400f, viewportHeight = 600f,
      menuWidth = 200f, menuHeight = 48f
    )
    assertEquals(com.example.ui.components.FloatingMenuPlacement.BELOW, flippedBelow.placement)
    assertTrue(flippedBelow.yPx >= 60f)

    // Center of viewport -> stays ABOVE
    val normalAbove = utils.computeAnchorWithAutoFlip(
      selectionMinX = 120f, selectionMinY = 260f,
      selectionMaxX = 180f, selectionMaxY = 300f,
      viewportWidth = 400f, viewportHeight = 600f,
      menuWidth = 200f, menuHeight = 48f
    )
    assertEquals(com.example.ui.components.FloatingMenuPlacement.ABOVE, normalAbove.placement)
    assertTrue(normalAbove.yPx < 260f)
  }

  @Test
  fun testArpeggiatorModesOctavesAndScope() {
    val utils = com.example.ui.components.PatternBankUtils
    val selectedNote = com.example.project.SequenceNote(padIndex = 0, tick = 0, velocity = 0.9f, durationTicks = 8, pitchOffset = 0)
    val chordNote2 = com.example.project.SequenceNote(padIndex = 0, tick = 0, velocity = 0.9f, durationTicks = 8, pitchOffset = 7)
    val untouched = com.example.project.SequenceNote(padIndex = 3, tick = 24, velocity = 0.8f, durationTicks = 2, pitchOffset = 0)
    val allNotes = listOf(selectedNote, chordNote2, untouched)
    val selKeys = setOf(selectedNote.noteKey(), chordNote2.noteKey())

    val cfg = com.example.ui.components.ArpConfig(
      scope = com.example.ui.components.ArpScope.SELECTED,
      direction = com.example.ui.components.ArpDirection.UP_DOWN,
      timeDiv = com.example.ui.components.ArpTimeDiv.DIV_1_16,
      octaveRange = 2,
      gate = 0.6f,
      swing = 0.25f
    )
    val (afterArp, newSel) = utils.applyArp(allNotes, selKeys, cfg, lengthSteps = 16, seed = 99L)
    assertTrue("Untouched pad 3 note must remain outside SELECTED scope", afterArp.any { it.padIndex == 3 && it.tick == 24 })
    assertTrue("Arp must generate multiple steps across 2 octaves", newSel.size >= 4)
    assertTrue("Arp 2 octaves should include +12/+19 pitch offsets", afterArp.any { it.pitchOffset >= 12 })

    val (downArp, _) = utils.applyArp(allNotes, selKeys, cfg.copy(direction = com.example.ui.components.ArpDirection.DOWN, octaveRange = 1), 16, 99L)
    assertEquals(7, downArp.filter { it.padIndex == 0 }.minBy { it.tick }.pitchOffset)
  }

  @Test
  fun testMasterPerformanceConsolidationAndNaming() {
    val rawOpts = com.example.audio.MasterTimelineCommitter.resolveConsolidationOptions(
      com.example.audio.ConsolidationMode.RAW
    )
    assertFalse(rawOpts.includeInserts)
    assertFalse(rawOpts.includeSends)
    assertFalse(rawOpts.includeMasterFx)

    val fxOpts = com.example.audio.MasterTimelineCommitter.resolveConsolidationOptions(
      com.example.audio.ConsolidationMode.WITH_FX
    )
    assertTrue(fxOpts.includeInserts)
    assertTrue(fxOpts.includeSends)
    assertFalse(fxOpts.includeMasterFx)

    assertEquals(
      "Beat_1_raw",
      com.example.audio.MasterTimelineCommitter.patternExportBaseName("Beat 1", com.example.audio.ConsolidationMode.RAW)
    )
    assertEquals(
      "Beat_1_with_fx",
      com.example.audio.MasterTimelineCommitter.patternExportBaseName("Beat 1", com.example.audio.ConsolidationMode.WITH_FX)
    )
    assertEquals(
      "zampler_master_performance.wav",
      com.example.audio.MasterTimelineCommitter.masterExportFileName("WAV")
    )
  }

  @Test
  fun testMasterPerformanceCaptureSessionAndTimelineCommit() {
    val session = com.example.audio.MasterPerformanceCaptureSession()
    session.start(
      cfg = com.example.audio.MasterRecorderConfig(
        recordMasterBus = true,
        recordPadTriggers = true,
        recordMidiEvents = false,
        recordAutomationLanes = true,
        autoQuantizeEvents = true
      ),
      projectBpm = 120f
    )
    // Pad trigger (allowed) at 0.27 beats -> step 1.08 -> quantized step 1 -> tick 2, shift 0f
    session.recordTrigger(padIndex = 0, velocity = 0.85f, pitchOffset = 0f, isMidiSource = false, beatOverride = 0.27f)
    // MIDI trigger (filtered out)
    session.recordTrigger(padIndex = 2, velocity = 0.9f, pitchOffset = 5f, isMidiSource = true, beatOverride = 0.5f)
    // Automation event (allowed) at 0.52 beats -> quantized to 0.5f
    session.recordAutomation(
      spec = com.example.ui.components.AutomationTargetSpec(
        label = "FILTER",
        targetType = com.example.project.AutomationTargetType.GLOBAL_PARAM,
        targetParamId = 1,
        minValue = 0f,
        maxValue = 1f,
        currentValue = 0.7f
      ),
      beatOverride = 0.52f
    )
    val log = session.stop(durationBeatsOverride = 2.0f)
    assertEquals(1, log.noteEvents.size)
    assertEquals(0, log.noteEvents.first().padIndex)
    assertEquals(1, log.automationEvents.size)

    val emptyBank = List(4) { idx -> com.example.project.PatternSlotConfig(index = idx, lengthSteps = 16, notes = emptyList()) }
    val lanes = listOf(com.example.project.TimelineLaneConfig(laneIndex = 0))
    val committed = com.example.audio.MasterTimelineCommitter.commitEventsToTimeline(
      patternBank = emptyBank,
      preferredPatternIndex = 0,
      timelinePatternClips = emptyList(),
      timelineAutomationClips = emptyList(),
      timelineLanes = lanes,
      log = log,
      autoQuantize = true
    )
    assertEquals(0, committed.committedPatternIndex)
    val committedNote = committed.updatedPatternBank[0].notes.single()
    assertEquals(2, committedNote.tick)
    assertEquals(0f, committedNote.shift, 0.0001f)
    assertEquals(1, committed.updatedPatternClips.size)
    val committedAuto = committed.updatedAutomationClips.single()
    assertEquals("FILTER", committedAuto.name)
    assertEquals(0.5f, committedAuto.points.single().beatOffset, 0.0001f)
  }

  @Test
  fun testEvaluateAutomationClipsMapForVisualMirroring() {
    val activeClip = com.example.project.TimelineAutomationClip(
      clipId = "a1",
      name = "PAD 1 VOL",
      laneIndex = 4,
      startBeat = 2.0f,
      lengthBeats = 4.0f,
      targetType = com.example.project.AutomationTargetType.PAD_GAIN,
      targetId = 0,
      minValue = 0.0f,
      maxValue = 1.5f,
      mute = false,
      points = listOf(
        com.example.project.AutomationPoint(0.0f, 0.0f),
        com.example.project.AutomationPoint(4.0f, 1.0f)
      )
    )
    val mutedClip = activeClip.copy(
      clipId = "a2",
      targetType = com.example.project.AutomationTargetType.PAD_PAN,
      mute = true
    )
    val keyGain = com.example.ui.components.AutomationParamKey(
      targetType = com.example.project.AutomationTargetType.PAD_GAIN,
      targetId = 0
    )
    val keyPan = com.example.ui.components.AutomationParamKey(
      targetType = com.example.project.AutomationTargetType.PAD_PAN,
      targetId = 0
    )
    // Before clip range -> empty
    assertTrue(com.example.ui.components.evaluateAutomationClipsMap(listOf(activeClip, mutedClip), 1.0f).isEmpty())
    // Midpoint (beat 4.0 -> localBeat 2.0 -> norm 0.5 -> 0.75)
    val midMap = com.example.ui.components.evaluateAutomationClipsMap(listOf(activeClip, mutedClip), 4.0f)
    assertEquals(0.75f, midMap[keyGain] ?: -1f, 0.0001f)
    assertFalse(midMap.containsKey(keyPan))
  }

  @Test
  fun testPianoRollNoteResizeDuration() {
    // 1 step = 2 ticks; initial duration 2 ticks, drag +3 steps with STEP snap -> 8 ticks
    val stretched = com.example.ui.components.computeResizedNoteDurationTicks(
      startTick = 4,
      initialDurationTicks = 2,
      rawDeltaSteps = 3.0f,
      snapGrid = com.example.ui.components.SnapGrid.STEP,
      lengthSteps = 16
    )
    assertEquals(8, stretched)

    // Shrinking past 0 clamps safely to 1 tick
    val clampedMin = com.example.ui.components.computeResizedNoteDurationTicks(
      startTick = 4,
      initialDurationTicks = 2,
      rawDeltaSteps = -5.0f,
      snapGrid = com.example.ui.components.SnapGrid.NONE,
      lengthSteps = 16
    )
    assertEquals(1, clampedMin)

    // Stretching beyond pattern end clamps to remaining ticks
    val clampedMax = com.example.ui.components.computeResizedNoteDurationTicks(
      startTick = 28,
      initialDurationTicks = 2,
      rawDeltaSteps = 10.0f,
      snapGrid = com.example.ui.components.SnapGrid.STEP,
      lengthSteps = 16
    )
    assertEquals(4, clampedMax)
  }

  @Test
  fun testTimelineStretchSourceBpmPresets() {
    val track = com.example.project.TimelineTrackConfig(
      trackIndex = 0,
      name = "loop",
      isLoaded = true,
      durationSec = 2.0f,
      trimStartNorm = 0f,
      trimEndNorm = 1f,
      detectedBpm = 120f,
      stretchEnabled = true
    )
    // 2.0s clip stretched to 1 bar (4 beats) -> sourceBpm = 4 * 60 / 2 = 120
    val bpm1B = com.example.ui.components.computeStretchedSourceBpm(track, 4f)
    assertEquals(120f, bpm1B, 0.01f)
    // 2.0s clip stretched to 2 grid beats -> sourceBpm = 2 * 60 / 2 = 60
    val bpm2G = com.example.ui.components.computeStretchedSourceBpm(track, 2f)
    assertEquals(60f, bpm2G, 0.01f)
    // Round-trip check with computeClipNaturalBeats
    val natural = com.example.ui.components.computeClipNaturalBeats(track.copy(sourceBpm = bpm2G), 140f)
    assertEquals(2f, natural, 0.01f)
  }

  @Test
  fun testMixerSmallSizeFitsTenChannels() {
    val sm = com.example.ui.components.MixerStripSize.SMALL
    val md = com.example.ui.components.MixerStripSize.MEDIUM
    val lg = com.example.ui.components.MixerStripSize.BIG
    val total10SmallDp = sm.stripWidthDp * 10 + sm.gapDp * 9
    assertTrue("All 10 SMALL strips should fit inside 400dp phone screen (was ${total10SmallDp}dp)", total10SmallDp <= 400)
    assertTrue(sm.stripWidthDp < md.stripWidthDp && md.stripWidthDp < lg.stripWidthDp)
  }

  @Test
  fun testLightweightFftSpectrumAndDefaults() {
    val emptySpec = com.example.ui.components.computeLightweightFftSpectrum(FloatArray(0), numBins = 64)
    assertEquals(64, emptySpec.size)
    assertTrue(emptySpec.all { it in 0f..1f })

    val sineWave = FloatArray(256) { i ->
      kotlin.math.sin(2.0 * kotlin.math.PI * 16.0 * i / 256.0).toFloat()
    }
    val spec = com.example.ui.components.computeLightweightFftSpectrum(sineWave, numBins = 64)
    assertEquals(64, spec.size)
    assertTrue(spec.all { it in 0.04f..1f })
    assertTrue("Peak bin should exceed floor", spec.maxOrNull()!! > 0.5f)

    val eq = com.example.project.PadEqConfig()
    assertFalse(eq.lowDynamic)
    assertFalse(eq.midMask)
    assertEquals(-18f, eq.highDynThresholdDb, 0.001f)

    val tr = com.example.project.TimelineTrackConfig(trackIndex = 0)
    assertEquals("Resample", tr.stretchMode)
    assertEquals(1.0f, tr.stretchMul, 0.001f)
    assertFalse(tr.reverse)
    assertFalse(tr.normalize)
    assertEquals(2, tr.pitchRangeSemitones)
  }

  @Test
  fun testSpectrumBallisticsAndDynamicEqParamIds() {
    val current = FloatArray(4) { 0f }
    val target = FloatArray(6) { 0f }
    target[2] = 1.0f
    target[3] = 1.5f // clamped to 1.0f
    target[4] = -0.3f // clamped to 0.0f
    com.example.ui.components.applySpectrumBallistics(current, target, targetOffset = 2, dtSec = 0.016f)
    assertTrue("Attack should rise quickly toward 1.0", current[0] > 0.4f && current[0] < 1.0f)
    assertEquals(current[0], current[1], 0.0001f)
    assertEquals(0f, current[2], 0.0001f)

    // Decay step should fall slower than attack rose
    val peak = current[0]
    target[2] = 0f
    com.example.ui.components.applySpectrumBallistics(current, target, targetOffset = 2, dtSec = 0.016f)
    val drop = peak - current[0]
    assertTrue("Release should decay smoothly slower than attack", drop > 0f && drop < peak * 0.25f)

    // Zero-floor snap
    val tiny = FloatArray(1) { 0.0015f }
    com.example.ui.components.applySpectrumBallistics(tiny, FloatArray(1) { 0f }, 0, 0.016f)
    assertEquals(0f, tiny[0], 0.00001f)

    // Dynamic & Mask EQ param IDs match C++ enum (30..44)
    assertEquals(30, NativeEngine.PAD_PARAM_EQ_LOW_DYN)
    assertEquals(34, NativeEngine.PAD_PARAM_EQ_LOW_MASK_SENS)
    assertEquals(35, NativeEngine.PAD_PARAM_EQ_MID_DYN)
    assertEquals(39, NativeEngine.PAD_PARAM_EQ_MID_MASK_SENS)
    assertEquals(40, NativeEngine.PAD_PARAM_EQ_HIGH_DYN)
    assertEquals(44, NativeEngine.PAD_PARAM_EQ_HIGH_MASK_SENS)
  }

  @Test
  fun testWaveformMipmapLruHandlesAndRangeHelpers() {
    val engine = com.example.audio.WaveformMipmapEngine
    engine.clearAll()

    val frames = 16384
    val stereo = FloatArray(frames * 2) { i ->
      kotlin.math.sin(2.0 * kotlin.math.PI * 100.0 * (i / 2) / 48000.0).toFloat() * 0.8f
    }
    val pyramid = engine.buildPyramidFromStereoPcm("smp_a", stereo)
    assertEquals(4, pyramid.levels.size)
    assertArrayEquals(intArrayOf(64, 256, 1024, 4096), pyramid.levels.map { it.samplesPerBlock }.toIntArray())
    assertEquals(64, pyramid.selectLevel(12f).samplesPerBlock)
    assertEquals(4096, pyramid.selectLevel(5000f).samplesPerBlock)
    engine.storeMipmap(pyramid)

    val baseTrack = com.example.project.TimelineTrackConfig(
      trackIndex = 0,
      sampleId = "smp_a",
      isLoaded = true,
      startBeat = 0f,
      lengthBeats = 4f,
      durationSec = 2f,
      sourceBpm = 120f,
      detectedBpm = 120f,
      pitchSemitones = 0f
    )
    // Non-visual parameters must produce the same hash so moving/panning/muting reuses cached tiles
    val hBase = engine.computeVisualParamsHash(baseTrack, 12)
    val hMoved = engine.computeVisualParamsHash(baseTrack.copy(startBeat = 8f, laneIndex = 3, gain = 0.4f, pan = -0.5f, mute = true), 12)
    assertEquals(hBase, hMoved)
    // Visual parameters must change the hash
    assertNotEquals(hBase, engine.computeVisualParamsHash(baseTrack.copy(reverse = true), 12))
    assertNotEquals(hBase, engine.computeVisualParamsHash(baseTrack.copy(normalize = true), 12))
    assertNotEquals(hBase, engine.computeVisualParamsHash(baseTrack.copy(trimStartNorm = 0.25f), 12))

    // Make Unique clones mipmap independently & invalidating one sample leaves the other untouched
    val cloned = engine.cloneMipmapForUnique("smp_a", "smp_b")
    assertNotNull(cloned)
    assertEquals(4, cloned!!.levels.size)
    val level0 = pyramid.levels.first()
    engine.getOrBuildTile("smp_a", pyramid, level0, 0, 2, 128f, 48f, baseTrack)
    engine.getOrBuildTile("smp_b", cloned, cloned.levels.first(), 0, 2, 128f, 48f, baseTrack.copy(sampleId = "smp_b"))
    assertEquals(2, engine.getCachedTileCount())
    engine.invalidateSample("smp_a")
    assertEquals(1, engine.getCachedTileCount())

    // Smart Loop keeps original tempo/pitch and enables loopClip
    val looped = com.example.ui.components.computeSmartLoopUpdate(baseTrack.copy(pitchSemitones = 3f), 8f)
    assertTrue(looped.loopClip)
    assertEquals(8f, looped.lengthBeats, 0.001f)
    assertEquals(120f, looped.sourceBpm, 0.001f)
    assertEquals(3f, looped.pitchSemitones, 0.001f)

    // Time Stretch updates sourceBpm smoothly
    val stretched = com.example.ui.components.computeSmartStretchUpdate(baseTrack, 8f)
    assertTrue(stretched.stretchEnabled)
    assertEquals(8f, stretched.lengthBeats, 0.001f)
    assertEquals(240f, stretched.sourceBpm, 0.01f)

    // Range overlap helpers
    val pat = com.example.project.TimelinePatternClip(clipId = "p1", laneIndex = 0, patternIndex = 0, startBeat = 2f, lengthBeats = 4f)
    val auto = com.example.project.TimelineAutomationClip(
      clipId = "a1", name = "FILT", laneIndex = 1, startBeat = 6f, lengthBeats = 2f,
      targetType = com.example.project.AutomationTargetType.GLOBAL_PARAM, targetId = 1, minValue = 0f, maxValue = 1f
    )
    assertTrue(com.example.ui.components.patternOverlapsRange(pat, 0f, 3f))
    assertFalse(com.example.ui.components.patternOverlapsRange(pat, 6f, 8f))
    assertTrue(com.example.ui.components.automationOverlapsRange(auto, 7f, 9f))
    assertFalse(com.example.ui.components.automationOverlapsRange(auto, 0f, 6f))
    assertTrue(com.example.ui.components.audioOverlapsRange(baseTrack, 120f, 3f, 5f))
    assertFalse(com.example.ui.components.audioOverlapsRange(baseTrack, 120f, 4f, 6f))
    engine.clearAll()
  }

  @Test
  fun testAnchoredMiniPopupPlacement() {
    val win = androidx.compose.ui.unit.IntSize(1080, 2400)
    val pop = androidx.compose.ui.unit.IntSize(220, 200)

    // Trigger on left side -> opens immediately to its RIGHT
    val leftAnchor = androidx.compose.ui.unit.IntRect(100, 300, 140, 340)
    val posRight = com.example.ui.components.computeAnchoredPopupOffset(leftAnchor, pop, win, gapPx = 8, marginPx = 8)
    assertEquals(148, posRight.x)
    assertEquals(300, posRight.y)

    // Trigger near right edge -> auto-flips to its LEFT
    val rightAnchor = androidx.compose.ui.unit.IntRect(980, 300, 1020, 340)
    val posLeft = com.example.ui.components.computeAnchoredPopupOffset(rightAnchor, pop, win, gapPx = 8, marginPx = 8)
    assertEquals(980 - 220 - 8, posLeft.x)
    assertEquals(300, posLeft.y)

    // Trigger near bottom edge -> clamps vertically inside viewport
    val bottomAnchor = androidx.compose.ui.unit.IntRect(100, 2320, 140, 2360)
    val posUp = com.example.ui.components.computeAnchoredPopupOffset(bottomAnchor, pop, win, gapPx = 8, marginPx = 8)
    assertEquals(2360 - 200, posUp.y)
    assertTrue(posUp.x in 8..(win.width - pop.width - 8))
  }

  @Test
  fun testPersistentGhostNotesAndLogicProTheme() {
    val p0 = com.example.project.PatternSlotConfig(
      index = 0,
      lengthSteps = 16,
      notes = listOf(
        com.example.project.SequenceNote(padIndex = 0, tick = 0, velocity = 0.9f, durationTicks = 2, pitchOffset = 0),
        com.example.project.SequenceNote(padIndex = 1, tick = 8, velocity = 0.8f, durationTicks = 2, pitchOffset = 7)
      )
    )
    // User switches to PAT 2 and adds a new note following PAT 1's ghost note
    val p1WithNewNote = com.example.project.PatternSlotConfig(
      index = 1,
      lengthSteps = 16,
      notes = listOf(
        com.example.project.SequenceNote(padIndex = 0, tick = 0, velocity = 0.9f, durationTicks = 2, pitchOffset = 0),
        com.example.project.SequenceNote(padIndex = 2, tick = 4, velocity = 0.85f, durationTicks = 2, pitchOffset = 3)
      )
    )
    val bank = listOf(p0, p1WithNewNote)
    val ghostsPadMode = com.example.ui.components.resolveGhostNoteSpecs(
      patternBank = bank,
      currentPatternIndex = 1,
      lockedRefPatternIndex = 0,
      isMelodicMode = false,
      activeEditPad = 0,
      pitchToRowMap = emptyMap(),
      rowCount = 16
    )
    assertEquals("Both PAT 1 ghost notes must remain locked in background after adding notes to PAT 2", 2, ghostsPadMode.size)
    assertTrue(ghostsPadMode.all { it.isPrimaryRef })

    // Melodic mode also includes other pads from current pattern as ghost guides
    val pitchMap = mapOf(0 to 0, 3 to 1, 7 to 2)
    val ghostsMelodic = com.example.ui.components.resolveGhostNoteSpecs(
      patternBank = bank,
      currentPatternIndex = 1,
      lockedRefPatternIndex = 0,
      isMelodicMode = true,
      activeEditPad = 0,
      pitchToRowMap = pitchMap,
      rowCount = 3
    )
    assertEquals(3, ghostsMelodic.size) // 2 from PAT 1 + 1 from PAT 2 pad 2

    // Logic Pro theme tokens check
    val logic = com.example.ui.theme.resolveVisualTokens(
      com.example.ui.theme.AppThemeStyle.LOGIC_PRO,
      com.example.ui.theme.Wp8Accent.COBALT,
      false
    )
    assertEquals(com.example.ui.theme.AppThemeStyle.LOGIC_PRO, logic.style)
    assertTrue(logic.accentPrimary.blue > logic.accentPrimary.red)
    assertTrue(logic.accentSecondary.green > logic.accentSecondary.blue)
  }

  @Test
  fun testFreeClipCatalogAndWaveshapers() {
    val fc = com.example.ui.components.MixerPluginId.FREE_CLIP
    assertEquals(12, fc.id)
    assertEquals("Free Clip", fc.title)
    assertTrue(com.example.ui.components.MixerPluginId.selectablePlugins.contains(fc))
    assertEquals(6, fc.params.size)
    assertEquals(
      listOf("HARD", "QUINTIC", "CUBIC", "TANH", "ARCTAN", "SIN"),
      (0..5).map { com.example.ui.components.freeClipTypeLabel(it / 5f) }
    )
    for (type in 0..5) {
      assertEquals("Zero input must map to zero for type $type", 0f, com.example.ui.components.freeClipShapeSample(0f, type), 0.0001f)
      val yMid = com.example.ui.components.freeClipShapeSample(0.5f, type)
      val yHigh = com.example.ui.components.freeClipShapeSample(2.0f, type)
      val yNeg = com.example.ui.components.freeClipShapeSample(-0.5f, type)
      assertEquals("Odd symmetry required for type $type", -yMid, yNeg, 0.001f)
      assertTrue("Curve $type must be monotonic positive", yHigh >= yMid && yMid > 0f)
      assertTrue("Curve $type must saturate within [-1.01, 1.01] (got $yHigh)", yHigh <= 1.01f)
    }
  }

  @Test
  fun testProEq4vAndAppDispatchers() {
    val eq = com.example.ui.components.MixerPluginId.PRO_EQ_4V
    assertEquals(13, eq.id)
    assertEquals("Pro EQ 4V", eq.title)
    assertEquals(24, eq.params.size)
    assertTrue(com.example.ui.components.MixerPluginId.selectablePlugins.contains(eq))

    // Log frequency round-trip
    val f = 1000f
    assertEquals(f, com.example.ui.components.proEqFreqFromNorm(com.example.ui.components.proEqNormFromFreq(f)), 1.0f)
    // M/S and Shape labels
    assertEquals(listOf("ST", "MID", "SIDE"), listOf(0f, 0.5f, 1f).map { com.example.ui.components.proEqMsLabel(it) })
    assertEquals("L-SHF", com.example.ui.components.proEqShapeLabel(0.33f, 0))
    assertEquals("H-CUT", com.example.ui.components.proEqShapeLabel(1.0f, 0))
    assertEquals("L-CUT", com.example.ui.components.proEqShapeLabel(1.0f, 3))

    // RBJ Bell filter at 0dB must be flat (~0dB), and +6dB at center must be ~+6dB
    val flat = com.example.ui.components.evaluateProEqBandDb(1000f, 1000f, 0f, 1.4f, shapeIdx = 0, bandIdx = 1)
    assertEquals(0f, flat, 0.05f)
    val boosted = com.example.ui.components.evaluateProEqBandDb(1000f, 1000f, 6f, 1.4f, shapeIdx = 0, bandIdx = 1)
    assertEquals(6f, boosted, 0.15f)

    // Resonance suppression dip at 900Hz (index 2) must be negative when active
    val cuts = floatArrayOf(0f, 0f, -6f, 0f, 0f, 0f)
    val dip = com.example.ui.components.evaluateProEqResSuppressionDb(900f, cuts)
    assertTrue("Expected ~-6dB dip at 900Hz, got $dip", dip in -6.5f..-5.5f)
    assertEquals(0f, com.example.ui.components.evaluateProEqResSuppressionDb(12000f, cuts), 0.1f)

    // Dedicated thread dispatchers exist and are distinct from Main
    assertNotNull(com.example.core.AppDispatchers.Media)
    assertNotNull(com.example.core.AppDispatchers.EngineSync)
    assertNotNull(com.example.core.AppDispatchers.Telemetry)
  }

  @Test
  fun testOttCatalogAndTimeMath() {
    val ott = com.example.ui.components.MixerPluginId.OTT
    assertEquals(14, ott.id)
    assertEquals("OTT Multiband", ott.title)
    assertEquals(15, ott.params.size)
    assertTrue(com.example.ui.components.MixerPluginId.selectablePlugins.contains(ott))
    assertEquals(10f, com.example.ui.components.ottTimePercent(0f), 0.01f)
    assertEquals(100f, com.example.ui.components.ottTimePercent(0.5f), 0.1f)
    assertEquals(1000f, com.example.ui.components.ottTimePercent(1f), 0.5f)
  }

  @Test
  fun testExactHitTestingGroupMoveTrackShiftAnd16Bars() {
    val utils = com.example.ui.components.PatternBankUtils
    assertEquals(256, utils.MAX_STEPS)
    assertEquals(512, utils.MAX_TICKS)
    assertEquals(listOf(4, 8, 16, 32, 64, 128, 256), utils.PATTERN_LENGTH_OPTIONS.map { it.first })
    assertEquals("1/4 BAR", utils.barLabelForLength(4))
    assertEquals("16 BARS", utils.barLabelForLength(256))

    // Exact hit-test never bleeds across rows
    val nLower = com.example.project.SequenceNote(padIndex = 1, tick = 4, velocity = 0.9f, durationTicks = 2)
    val nUpper = com.example.project.SequenceNote(padIndex = 0, tick = 4, velocity = 0.9f, durationTicks = 2)
    val vis = listOf(nUpper, nLower)
    val hit1 = utils.hitTestNoteExact(vis, posX = 2.1f * 40f, posY = 1.5f * 48f, isMelodicMode = false, scaleRows = emptyList(), stepWidthPx = 40f, trackHeightPx = 48f)
    assertEquals(nLower, hit1)
    val miss = utils.hitTestNoteExact(vis, posX = 2.1f * 40f, posY = 2.2f * 48f, isMelodicMode = false, scaleRows = emptyList(), stepWidthPx = 40f, trackHeightPx = 48f)
    assertNull(miss)

    // Group move shifts ONLY selected notes and shares vertical/horizontal clamp
    val (moved, _) = utils.applyMoveNotes(
      allNotes = listOf(nUpper, nLower),
      movingKeys = setOf(nLower.noteKey()),
      deltaSteps = 2.0f,
      deltaRows = 0,
      snapGrid = com.example.ui.components.SnapGrid.STEP,
      lengthSteps = 16,
      isMelodicMode = false,
      scaleRows = emptyList()
    )
    assertTrue("Unselected upper note must remain untouched", moved.any { it.padIndex == 0 && it.tick == 4 })
    assertTrue("Selected lower note must move to tick 8", moved.any { it.padIndex == 1 && it.tick == 8 })

    // Per-track Shift (-100%..+100%)
    val shifted70 = utils.applyTrackShift(listOf(nUpper, nLower), padIndex = 1, shiftNorm = 0.70f, lengthSteps = 16)
    assertEquals(0, utils.trackShiftPercent(shifted70, padIndex = 0))
    assertEquals(70, utils.trackShiftPercent(shifted70, padIndex = 1))
    val shifted100 = utils.applyTrackShift(listOf(nLower), padIndex = 1, shiftNorm = 1.0f, lengthSteps = 16)
    assertEquals(5, shifted100.single().tick) // tick bias +1 for > +0.75
    assertEquals(0.75f, shifted100.single().shift, 0.001f)
  }

  @Test
  fun testSaturatorModesMsRoutingReorderCloneAndScheduler() {
    assertEquals(listOf("TAPE", "TUBE", "VCA", "TURBO"), com.example.ui.components.SATURATOR_MODE_LABELS)
    for (m in 0..3) {
      val label = com.example.ui.components.saturatorModeLabel(m / 3f)
      assertEquals(com.example.ui.components.SATURATOR_MODE_LABELS[m], label)
      val y = com.example.ui.components.saturatorShapeSample(1.2f, m)
      assertTrue("Saturator mode $m output out of range: $y", y in -1.2f..1.2f)
    }

    assertEquals(listOf("STEREO", "MID", "SIDE"), listOf(0f, 0.5f, 1f).map { com.example.ui.components.slotMsModeLabel(it) })
    assertEquals(23, com.example.ui.components.MIXER_SLOT_MS_PARAM_INDEX)

    // Reorder & deep clone mixer slots
    val slots = listOf(
      com.example.project.MixerSlotConfig(slotIndex = 0, pluginType = 4, params = listOf(0.8f)),
      com.example.project.MixerSlotConfig(slotIndex = 1, pluginType = 7, params = listOf(0.3f))
    )
    val reordered = com.example.ui.components.reorderMixerSlots(slots, 0, 1)
    assertEquals(7, reordered[0].pluginType)
    assertEquals(4, reordered[1].pluginType)
    assertEquals(0, reordered[0].slotIndex)
    assertEquals(1, reordered[1].slotIndex)

    val cloned = com.example.ui.components.cloneMixerPluginChain(slots)
    assertEquals(10, cloned.size)
    assertEquals(4, cloned[0].pluginType)
    assertEquals(7, cloned[1].pluginType)
    assertEquals(0.8f, cloned[0].params[0], 0.001f)

    // PerformanceScheduler throttles heavy editors and low-power mode
    val ps = com.example.core.PerformanceScheduler
    assertTrue(ps.shouldPauseAnimatedBackground(com.example.core.ActiveWorkspace.PIANO_ROLL, lowPower = false))
    assertTrue(ps.shouldPauseAnimatedBackground(com.example.core.ActiveWorkspace.PADS, lowPower = true))
    assertFalse(ps.shouldPauseAnimatedBackground(com.example.core.ActiveWorkspace.PADS, lowPower = false))
    assertTrue(
      ps.telemetryIntervalMs(com.example.core.ActiveWorkspace.PIANO_ROLL, isPlaying = true, lowPower = false) >
        ps.telemetryIntervalMs(com.example.core.ActiveWorkspace.MIXER, isPlaying = true, lowPower = false)
    )
  }

  @Test
  fun testMixerSlotDragSwapCopyAndTrashZone() {
    val srcSlots = listOf(
      com.example.project.MixerSlotConfig(slotIndex = 0, pluginType = 14, bypassed = false, params = listOf(0.75f, 0.5f)),
      com.example.project.MixerSlotConfig(slotIndex = 1, pluginType = 12, bypassed = true, params = listOf(0.4f))
    )
    val dstSlots = listOf(
      com.example.project.MixerSlotConfig(slotIndex = 0, pluginType = 0)
    )

    // Single-slot deep clone preserves pluginType, bypass & params with new slot index
    val clonedSlot = com.example.ui.components.cloneMixerSlot(srcSlots[0], targetSlotIndex = 3)
    assertEquals(3, clonedSlot.slotIndex)
    assertEquals(14, clonedSlot.pluginType)
    assertEquals(0.75f, clonedSlot.params[0], 0.001f)

    // Cross-channel drag-out/drag-in onto empty slot moves plugin cleanly
    val (afterSrc, afterDst) = com.example.ui.components.swapSlotsAcrossChannels(srcSlots, 0, dstSlots, 0)
    assertEquals(0, afterSrc[0].pluginType)
    assertEquals(14, afterDst[0].pluginType)
    assertEquals(0.75f, afterDst[0].params[0], 0.001f)

    // Cross-channel drag onto occupied slot swaps both plugins
    val (swappedA, swappedB) = com.example.ui.components.swapSlotsAcrossChannels(afterSrc, 1, afterDst, 0)
    assertEquals(14, swappedA[1].pluginType)
    assertEquals(12, swappedB[0].pluginType)
    assertTrue(swappedB[0].bypassed)

    // Drop target hit-testing gives trash zone priority over underlying slots
    val slotBounds = mapOf(
      (0 to 0) to androidx.compose.ui.geometry.Rect(0f, 0f, 100f, 50f),
      (1 to 0) to androidx.compose.ui.geometry.Rect(110f, 0f, 210f, 50f)
    )
    val trashBounds = androidx.compose.ui.geometry.Rect(80f, 40f, 220f, 100f)
    assertEquals(
      com.example.ui.components.SlotDropResult.None,
      com.example.ui.components.resolveSlotDropTarget(slotBounds, trashBounds, androidx.compose.ui.geometry.Offset(50f, 20f), 0 to 0)
    )
    assertEquals(
      com.example.ui.components.SlotDropResult.MoveToSlot(1, 0),
      com.example.ui.components.resolveSlotDropTarget(slotBounds, trashBounds, androidx.compose.ui.geometry.Offset(150f, 10f), 0 to 0)
    )
    assertEquals(
      com.example.ui.components.SlotDropResult.DeleteToTrash,
      com.example.ui.components.resolveSlotDropTarget(slotBounds, trashBounds, androidx.compose.ui.geometry.Offset(150f, 45f), 0 to 0)
    )
  }

  @Test
  fun testChannelGlobalFxBypassHelpers() {
    val emptySlots = List(10) { idx -> com.example.project.MixerSlotConfig(slotIndex = idx) }
    assertFalse(com.example.ui.components.hasLoadedSlots(emptySlots))
    assertFalse(com.example.ui.components.allLoadedSlotsBypassed(emptySlots))

    val mixed = emptySlots.toMutableList()
    mixed[0] = com.example.project.MixerSlotConfig(slotIndex = 0, pluginType = 1, bypassed = false)
    mixed[2] = com.example.project.MixerSlotConfig(slotIndex = 2, pluginType = 12, bypassed = true)
    assertTrue(com.example.ui.components.hasLoadedSlots(mixed))
    assertFalse(com.example.ui.components.allLoadedSlotsBypassed(mixed))

    val allByp = com.example.ui.components.setAllSlotsBypass(mixed, true)
    assertTrue(com.example.ui.components.allLoadedSlotsBypassed(allByp))
    assertFalse(allByp[1].bypassed) // empty slots stay untouched

    val allOn = com.example.ui.components.setAllSlotsBypass(allByp, false)
    assertFalse(com.example.ui.components.allLoadedSlotsBypassed(allOn))
    assertFalse(allOn[0].bypassed)
    assertFalse(allOn[2].bypassed)
  }

  @Test
  fun testFocalZoomScrollAnchorsCentroid() {
    // Centroid at content x=500, screen x=300 (scroll=200). Zoom 1.0 -> 2.0 => scaled centroid=1000, new scroll=700
    val centered = com.example.ui.components.computeFocalZoomScroll(
      oldScrollPx = 200,
      centroidContentPx = 500f,
      oldZoom = 1.0f,
      newZoom = 2.0f,
      maxScrollPx = 2000
    )
    assertEquals(700, centered)

    // Zooming at top-left corner (centroid=0, scroll=0) stays anchored at 0
    val corner = com.example.ui.components.computeFocalZoomScroll(
      oldScrollPx = 0,
      centroidContentPx = 0f,
      oldZoom = 1.0f,
      newZoom = 2.5f,
      maxScrollPx = 2000
    )
    assertEquals(0, corner)

    // Zooming out clamps cleanly to >= 0
    val clampedLow = com.example.ui.components.computeFocalZoomScroll(
      oldScrollPx = 100,
      centroidContentPx = 120f,
      oldZoom = 2.0f,
      newZoom = 0.5f,
      maxScrollPx = 1000
    )
    assertEquals(10, clampedLow)
  }

  @Test
  fun testModularLayoutSnapPresetsAndDpiClamp() {
    assertEquals(16f, com.example.ui.components.snapDpToGrid(13f, gridDp = 8f, enabled = true), 0.001f)
    assertEquals(13f, com.example.ui.components.snapDpToGrid(13f, gridDp = 8f, enabled = false), 0.001f)

    val initial = com.example.ui.components.ModularLayoutState()
    assertFalse(initial.padsOnTop)
    val swapped = com.example.ui.components.toggleModularPanelOrder(initial)
    assertTrue(swapped.padsOnTop)

    val grown = com.example.ui.components.adjustModularPanelHeightWeight(
      swapped,
      com.example.ui.components.ModularPanelId.PADS,
      +0.15f
    )
    assertEquals(1.15f, grown.specFor(com.example.ui.components.ModularPanelId.PADS).heightWeight, 0.001f)

    val nudged = com.example.ui.components.nudgeModularPanelOffset(
      grown,
      com.example.ui.components.ModularPanelId.EDITOR,
      dxDp = 11f,
      dyDp = -5f
    )
    assertEquals(8f, nudged.specFor(com.example.ui.components.ModularPanelId.EDITOR).offsetX, 0.001f)
    assertEquals(-8f, nudged.specFor(com.example.ui.components.ModularPanelId.EDITOR).offsetY, 0.001f)

    val livePreset = com.example.ui.components.applyModularLayoutPreset(
      com.example.ui.components.ModularLayoutPreset.LIVE_PADS
    )
    assertTrue(livePreset.padsOnTop)
    assertEquals(1.25f, livePreset.specFor(com.example.ui.components.ModularPanelId.PADS).heightWeight, 0.001f)

    assertEquals(0.80f, com.example.ui.theme.clampUiScaleDpi(0.4f), 0.001f)
    assertEquals(1.15f, com.example.ui.theme.clampUiScaleDpi(1.15f), 0.001f)
    assertEquals(1.35f, com.example.ui.theme.clampUiScaleDpi(2.0f), 0.001f)
  }

  @Test
  fun testSmartStretchAutoBeatSuggestion() {
    // At 120 BPM, 2.0 sec = 4 beats (1 bar)
    assertEquals(4f, com.example.ui.components.suggestSmartStretchBeats(2.0f, 120f), 0.001f)
    // At 120 BPM, 4.1 sec ~ 8 beats (2 bars)
    assertEquals(8f, com.example.ui.components.suggestSmartStretchBeats(4.1f, 120f), 0.001f)
    assertEquals(4, com.example.ui.components.SmartStretchMode.entries.size)
  }

  @Test
  fun testSidechainProModesGoodhertzPluginsAndAdsrMath() {
    // Sidechain Pro modes: DUCK, SOOTHE, GULLFOSS
    assertEquals("DUCK", com.example.ui.components.sidechainModeLabel(0.0f))
    assertEquals("SOOTHE", com.example.ui.components.sidechainModeLabel(0.5f))
    assertEquals("GULLFOSS", com.example.ui.components.sidechainModeLabel(1.0f))
    assertTrue(com.example.ui.components.sidechainModeSubtitle(0.5f).contains("Soothe", ignoreCase = true))
    assertTrue(com.example.ui.components.sidechainModeSubtitle(1.0f).contains("Adaptive EQ", ignoreCase = true))

    // Pro EQ 4V defaults RES to 0% (flat on Master/inserts)
    assertEquals(0.0f, com.example.ui.components.MixerPluginId.PRO_EQ_4V.params[20].defaultNorm, 0.001f)

    // New Goodhertz-inspired plugins registered in catalog
    val vulf = com.example.ui.components.MixerPluginId.VULF_COMP
    val tape = com.example.ui.components.MixerPluginId.GHZ_TAPE
    val tupe = com.example.ui.components.MixerPluginId.GHZ_TUPE
    assertEquals(15, vulf.id)
    assertEquals(16, tape.id)
    assertEquals(17, tupe.id)
    val selectable = com.example.ui.components.MixerPluginId.selectablePlugins
    assertTrue(selectable.contains(vulf))
    assertTrue(selectable.contains(tape))
    assertTrue(selectable.contains(tupe))

    // Tape speed labels
    assertEquals("7.5 IPS", com.example.ui.components.ghzSpeedLabel(0.0f))
    assertEquals("15 IPS", com.example.ui.components.ghzSpeedLabel(0.5f))
    assertEquals("30 IPS", com.example.ui.components.ghzSpeedLabel(1.0f))

    // Tupe mode labels & transfer curve sanity
    assertEquals("OPTO", com.example.ui.components.ghzTupeModeLabel(0.0f))
    assertEquals("TRIODE", com.example.ui.components.ghzTupeModeLabel(1f / 3f))
    assertEquals("TAPE", com.example.ui.components.ghzTupeModeLabel(2f / 3f))
    assertEquals("BOTH", com.example.ui.components.ghzTupeModeLabel(1.0f))
    val yPos = com.example.ui.components.evaluateGhzTupeCurve(0.8f, 0.5f, 0.6f, 0.4f, 0.52f, 3)
    val yNeg = com.example.ui.components.evaluateGhzTupeCurve(-0.8f, 0.5f, 0.6f, 0.4f, 0.52f, 3)
    assertTrue(yPos > 0f && yNeg < 0f && kotlin.math.abs(yPos) <= 1.25f)

    // Vulf compressor compresses louder signals more than quiet ones
    val quietOut = com.example.ui.components.evaluateVulfCompGainDb(-36f, 0.7f)
    val loudOut = com.example.ui.components.evaluateVulfCompGainDb(-4f, 0.7f)
    assertEquals(-36f, quietOut, 1.0f)
    assertTrue("Expected heavy GR at -4dB, got $loudOut", loudOut < -8f)

    // Retro ADSR & Filter math round-trips
    val msIn = 250f
    val msOut = com.example.ui.components.adsrNormToMs(
      com.example.ui.components.adsrMsToNorm(msIn, 3000f),
      3000f
    )
    assertEquals(msIn, msOut, 1.0f)
    val fIn = 1200f
    val fOut = com.example.ui.components.filterNormToCutoff(
      com.example.ui.components.filterCutoffToNorm(fIn)
    )
    assertEquals(fIn, fOut, 5.0f)
    val passBand = com.example.ui.components.evaluateRetroLpDb(100f, 1000f, 0.0f)
    val stopBand = com.example.ui.components.evaluateRetroLpDb(8000f, 1000f, 0.0f)
    assertEquals(0f, passBand, 0.5f)
    assertTrue("Expected strong LP attenuation at 8kHz (cut=1kHz), got $stopBand", stopBand < -18f)
  }

  @Test
  fun testStudioLightThemeAndAutoClipRouting() {
    val light = com.example.ui.theme.resolveVisualTokens(
      style = com.example.ui.theme.AppThemeStyle.STUDIO_LIGHT,
      wp8Accent = com.example.ui.theme.Wp8Accent.COBALT,
      liveTilesEnabled = false
    )
    assertTrue(light.isLight)
    assertTrue("Studio Light background should have high luminance", light.bgPrimary.red > 0.85f && light.bgPrimary.green > 0.85f)
    assertTrue("Studio Light text should be dark", light.textPrimary.red < 0.25f)
    assertTrue("Popup should differ from background for subtle contrast", light.bgPopup != light.bgPrimary)

    val dark = com.example.ui.theme.resolveVisualTokens(
      style = com.example.ui.theme.AppThemeStyle.LOGIC_PRO,
      wp8Accent = com.example.ui.theme.Wp8Accent.COBALT,
      liveTilesEnabled = false
    )
    assertTrue(!dark.isLight)

    // Auto clip snapping
    assertEquals(1.37f, com.example.ui.components.snapAutoClipBeat(1.37f, 0f, 4f), 0.001f)
    assertEquals(1.25f, com.example.ui.components.snapAutoClipBeat(1.33f, 0.25f, 4f), 0.001f)
    assertEquals(1.50f, com.example.ui.components.snapAutoClipBeat(1.33f, 0.5f, 4f), 0.001f)
    assertEquals(1.00f, com.example.ui.components.snapAutoClipBeat(1.33f, 1.0f, 4f), 0.001f)
    assertEquals(4.00f, com.example.ui.components.snapAutoClipBeat(5.5f, 0.5f, 4f), 0.001f)

    // Pattern-Exclusive vs Global Auto Clip evaluation
    val globalClip = com.example.project.TimelineAutomationClip(
      clipId = "g1",
      name = "GLOBAL VOL",
      laneIndex = 0,
      startBeat = 0f,
      lengthBeats = 4f,
      targetType = com.example.project.AutomationTargetType.GLOBAL_PARAM,
      targetParamId = 0,
      minValue = 0f,
      maxValue = 1f,
      patternIndex = null,
      points = listOf(
        com.example.project.AutomationPoint(0f, 0f),
        com.example.project.AutomationPoint(4f, 1f)
      )
    )
    val patClip = com.example.project.TimelineAutomationClip(
      clipId = "p2",
      name = "PAT2 FILTER",
      laneIndex = 0,
      startBeat = 0f,
      lengthBeats = 4f,
      targetType = com.example.project.AutomationTargetType.MIXER_SLOT_PARAM,
      targetId = 0,
      targetSubId = 0,
      targetParamId = 1,
      minValue = 0f,
      maxValue = 100f,
      patternIndex = 1,
      points = listOf(
        com.example.project.AutomationPoint(0f, 0.2f),
        com.example.project.AutomationPoint(4f, 0.8f)
      )
    )
    val clips = listOf(globalClip, patClip)

    // Song mode: only global clip evaluates
    val songMap = com.example.ui.components.evaluateAutomationClipsMap(clips, beat = 2f, activePatternIndex = 1, isSongMode = true, patternLengthBeats = 4f)
    assertEquals(1, songMap.size)
    assertEquals(0.5f, songMap.values.first(), 0.01f)

    // Pattern mode on wrong pattern (0 != 1): only global clip evaluates
    val pat0Map = com.example.ui.components.evaluateAutomationClipsMap(clips, beat = 2f, activePatternIndex = 0, isSongMode = false, patternLengthBeats = 4f)
    assertEquals(1, pat0Map.size)

    // Pattern mode on matching pattern (1 == 1): both evaluate with wrapped beat
    val pat1Map = com.example.ui.components.evaluateAutomationClipsMap(clips, beat = 2f, activePatternIndex = 1, isSongMode = false, patternLengthBeats = 4f)
    assertEquals(2, pat1Map.size)
    val patKey = com.example.ui.components.AutomationParamKey(com.example.project.AutomationTargetType.MIXER_SLOT_PARAM, 0, 0, 1)
    assertEquals(50f, pat1Map[patKey] ?: -1f, 0.5f)
  }

  @Test
  fun testSmartBpmVocalAndLiveTimelineRecording() {
    // 1. Vocal filename heuristic + octave match for acapellas
    assertTrue(com.example.audio.SmartBpmAnalyzer.isVocalFileName("MC_Acapella_130bpm.wav"))
    assertTrue(com.example.audio.SmartBpmAnalyzer.isVocalFileName("voz_principal_final.mp3"))
    assertTrue(!com.example.audio.SmartBpmAnalyzer.isVocalFileName("808_kick_heavy.wav"))
    assertEquals(140.0f, com.example.audio.SmartBpmAnalyzer.bestOctaveMatch(70.0f, 140.0f), 0.1f)
    assertEquals(70.0f, com.example.audio.SmartBpmAnalyzer.bestOctaveMatch(140.0f, 72.0f), 0.1f)

    // 2. Synthetic vocal-band (650 Hz formant) acapella at 96 BPM with silence gaps
    val sr = 16000
    val durSec = 8
    val mono = FloatArray(sr * durSec)
    val beatSamples = (sr * 60.0 / 96.0).toInt()
    for (i in mono.indices) {
      val posInBeat = i % beatSamples
      val beatNum = i / beatSamples
      // Gentle syllable pulse inside mid-band (~650 Hz), skip beat 7 to mimic phrase pause
      if (beatNum % 8 != 7 && posInBeat < (beatSamples * 0.48f).toInt()) {
        val t = posInBeat.toDouble() / sr
        val env = kotlin.math.sin(kotlin.math.PI * posInBeat / (beatSamples * 0.48f)).toFloat()
        mono[i] = env * (0.6f * kotlin.math.sin(2.0 * kotlin.math.PI * 650.0 * t).toFloat())
      }
    }
    val vocalRes = com.example.audio.SmartBpmAnalyzer.analyzeMonoSamples(mono, sr, hintIsVocal = true)
    assertTrue("Expected vocal classification", vocalRes.isVocalLike)
    assertEquals(96.0f, vocalRes.bpm, 4.0f)

    // 3. Live Timeline recording session captures notes + automations synced to playhead & commits at originBeat
    var fakePlayhead = 8.0f
    val session = com.example.audio.MasterPerformanceCaptureSession()
    session.start(
      cfg = com.example.audio.MasterRecorderConfig(
        recordMasterBus = false,
        recordPadTriggers = true,
        recordMidiEvents = true,
        recordAutomationLanes = true,
        autoQuantizeEvents = true
      ),
      projectBpm = 120f,
      startBeat = 8.0f,
      playheadBeatSupplier = { fakePlayhead }
    )
    session.recordTrigger(padIndex = 0, velocity = 0.9f, pitchOffset = 0f, isMidiSource = false)
    fakePlayhead = 8.5f
    session.recordTrigger(padIndex = 3, velocity = 0.8f, pitchOffset = 5f, isMidiSource = true)
    val spec = com.example.ui.components.AutomationTargetSpec(
      label = "CH1 VOL",
      targetType = com.example.project.AutomationTargetType.MIXER_CH_VOL,
      targetId = 0,
      minValue = 0f,
      maxValue = 1.25f,
      currentValue = 0.5f,
      colorHex = 0xFF26C6DAL
    )
    session.recordAutomation(spec.copy(currentValue = 0.25f))
    fakePlayhead = 9.0f
    session.recordAutomation(spec.copy(currentValue = 1.0f))

    val live = session.liveSnapshot()
    assertEquals(2, live.noteEvents.size)
    assertEquals(2, live.automationEvents.size)
    assertEquals(8.0f, live.noteEvents[0].beatPos, 0.01f)
    assertEquals(8.5f, live.noteEvents[1].beatPos, 0.01f)

    val stopped = session.stop()
    val committed = com.example.audio.MasterTimelineCommitter.commitEventsToTimeline(
      patternBank = com.example.ui.components.PatternBankUtils.emptyPatternBank(),
      preferredPatternIndex = 0,
      timelinePatternClips = emptyList(),
      timelineAutomationClips = emptyList(),
      timelineLanes = com.example.project.defaultTimelineLanes(),
      log = stopped,
      autoQuantize = true,
      originBeat = 8.0f
    )
    assertEquals(1, committed.updatedPatternClips.size)
    assertEquals(8.0f, committed.updatedPatternClips.first().startBeat, 0.01f)
    assertEquals(1, committed.updatedAutomationClips.size)
    assertEquals(8.0f, committed.updatedAutomationClips.first().startBeat, 0.01f)
    assertEquals(0.5f, committed.updatedAutomationClips.first().points.first().beatOffset, 0.01f)
    assertEquals(1.0f, committed.updatedAutomationClips.first().points.last().beatOffset, 0.01f)

    // 4. Browser Recents-first & persistence (no reset to built-in "Kits"!)
    val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val fakeUri1 = android.net.Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AKitAlpha")
    val fakeUri2 = android.net.Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AKitBeta")
    val added1 = com.example.browser.MediaFolderStore.addUserFolderRoot(ctx, fakeUri1)
    val added2 = com.example.browser.MediaFolderStore.addUserFolderRoot(ctx, fakeUri2)
    val rootsAfterAdd = com.example.browser.MediaFolderStore.loadAllRoots(ctx)
    assertEquals("Most recently added folder must appear FIRST", added2.id, rootsAfterAdd.first().id)
    assertEquals("Second recent folder must appear SECOND", added1.id, rootsAfterAdd[1].id)
    assertEquals("Initial root must restore last added folder", added2.id, com.example.browser.MediaFolderStore.resolveInitialRootId(ctx, rootsAfterAdd))
    assertEquals("ALL", com.example.browser.MediaFolderStore.loadLastBrowserState(ctx).filterName)

    // Opening KitAlpha promotes it back to Recents #1 and remembers it
    com.example.browser.MediaFolderStore.touchUserFolderRoot(ctx, added1.id)
    com.example.browser.MediaFolderStore.saveLastBrowserState(ctx, added1.id, "AUDIO", emptyList(), listOf("doc_drums" to "Drums"))
    val reordered = com.example.browser.MediaFolderStore.loadAllRoots(ctx)
    assertEquals(added1.id, reordered.first().id)
    val persisted = com.example.browser.MediaFolderStore.loadLastBrowserState(ctx)
    assertEquals(added1.id, persisted.selectedRootId)
    assertEquals("AUDIO", persisted.filterName)
    assertEquals(1, persisted.safStack.size)
  }

  @Test
  fun testSmartBpmCacheAndZeroBoxAutomationDecimation() {
    val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    com.example.audio.SmartBpmCache.clear(ctx)

    // 1. Deterministic SHA-256 asset key + disk-backed cache hit/miss
    val bufA = java.nio.ByteBuffer.allocateDirect(48000 * 2 * 4).order(java.nio.ByteOrder.nativeOrder())
    val bufB = java.nio.ByteBuffer.allocateDirect(48000 * 2 * 4).order(java.nio.ByteOrder.nativeOrder())
    for (i in 0 until 48000 * 2) {
      val sample = kotlin.math.sin(i * 0.025).toFloat() * 0.5f
      bufA.putFloat(sample)
      bufB.putFloat(sample)
    }
    bufA.rewind()
    bufB.rewind()

    val keyA = com.example.audio.SmartBpmCache.computeKeyFromBuffer(bufA, 48000, 48000, hintIsVocal = true)
    val keyB = com.example.audio.SmartBpmCache.computeKeyFromBuffer(bufB, 48000, 48000, hintIsVocal = true)
    val keyBeat = com.example.audio.SmartBpmCache.computeKeyFromBuffer(bufA, 48000, 48000, hintIsVocal = false)
    assertEquals("Identical buffers must hash identically", keyA, keyB)
    assertNotEquals("Hint flag must differentiate hash keys", keyA, keyBeat)
    assertNull(com.example.audio.SmartBpmCache.get(keyA, ctx))

    val res = com.example.audio.BpmAnalysisResult(
      bpm = 96.0f,
      confidence = 0.88f,
      isVocalLike = true,
      halfTimeBpm = 48.0f,
      doubleTimeBpm = 192.0f,
      modeLabel = "VOCAL / ACAPELLA"
    )
    com.example.audio.SmartBpmCache.put(keyA, res, ctx)
    val cached = com.example.audio.SmartBpmCache.get(keyB, ctx)
    assertNotNull("Cache hit must return stored vocal BPM result", cached)
    assertEquals(96.0f, cached!!.bpm, 0.01f)
    assertTrue(cached.isVocalLike)
    assertEquals(1, com.example.audio.SmartBpmCache.size())

    // 2. Primitive decimation table filters duplicate knob jitter while tracking distinct params independently
    val session = com.example.audio.MasterPerformanceCaptureSession()
    session.start(
      cfg = com.example.audio.MasterRecorderConfig(recordAutomationLanes = true),
      projectBpm = 120f,
      startBeat = 0f,
      playheadBeatSupplier = { 1.0f }
    )
    val specGain = com.example.ui.components.AutomationTargetSpec(
      label = "CH 1 Gain",
      targetType = com.example.project.AutomationTargetType.MIXER_CH_VOL,
      targetId = 0,
      targetSubId = 0,
      targetParamId = 0,
      minValue = 0f,
      maxValue = 1f,
      currentValue = 0.50f,
      colorHex = 0xFFE95A42L
    )
    val specPan = specGain.copy(label = "CH 1 Pan", targetParamId = 1, currentValue = 0.50f)

    // Initial write + tiny duplicate jitter on same beat -> should keep only 1 event for Gain
    session.recordAutomation(specGain, beatOverride = 1.0f)
    session.recordAutomation(specGain.copy(currentValue = 0.501f), beatOverride = 1.005f)
    // Distinct param at same beat -> must NOT be dropped
    session.recordAutomation(specPan, beatOverride = 1.0f)
    // Meaningful move -> recorded
    session.recordAutomation(specGain.copy(currentValue = 0.80f), beatOverride = 1.05f)

    val out = session.stop()
    assertEquals("Expected 3 decimated automation points (2 gain + 1 pan)", 3, out.automationEvents.size)
  }

  @Test
  fun testEditModeLayoutHelpersAndFlatMipmapStore() {
    val initial = com.example.ui.components.ModularLayoutState()

    // 1. Clamp grid size bounds
    assertEquals(com.example.ui.components.MIN_PAD_SIZE_SCALE, com.example.ui.components.clampGridSize(0.2f), 0.001f)
    assertEquals(com.example.ui.components.MAX_PAD_SIZE_SCALE, com.example.ui.components.clampGridSize(3.0f), 0.001f)
    val resized = com.example.ui.components.resizePadInLayout(initial, padIndex = 2, newScale = 1.32f)
    assertEquals(1.32f, resized.padSizeFor(2), 0.001f)
    val resetOne = com.example.ui.components.resizePadInLayout(resized, padIndex = 2, newScale = 1.0f)
    assertEquals(1.0f, resetOne.padSizeFor(2), 0.001f)

    // 2. Magnetic non-overlapping pad reorder within a bank
    val padMoved = com.example.ui.components.reorderPadMagneticSlot(resized, bankOffset = 0, srcPadIndex = 0, targetVisualSlotInBank = 3)
    assertEquals(3, padMoved.padSlotOrder.indexOf(0))
    assertEquals(16, padMoved.padSlotOrder.subList(0, 16).toSet().size)
    // Other banks untouched
    assertEquals(16, padMoved.padSlotOrder[16])

    // 3. Magnetic sequencer block reorder & tab reorder
    val seqMoved = com.example.ui.components.reorderSequencerBlock(padMoved, srcBlockIndex = 1, targetVisualPos = 5)
    assertEquals(5, seqMoved.sequencerBlockOrder.indexOf(1))
    assertEquals(24, seqMoved.sequencerBlockOrder.toSet().size)

    val tabMoved = com.example.ui.components.reorderTabBar(seqMoved, tabId = 4, targetVisualIndex = 0)
    assertEquals(4, tabMoved.tabOrder.first())
    assertEquals(com.example.ui.components.DEFAULT_TAB_ORDER.size, tabMoved.tabOrder.toSet().size)

    // 4. Persistence round-trip via ModularLayoutStore
    val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val store = com.example.ui.components.ModularLayoutStore(ctx)
    store.save(tabMoved)
    val loaded = store.load()
    assertEquals(tabMoved.tabOrder, loaded.tabOrder)
    assertEquals(tabMoved.padSlotOrder, loaded.padSlotOrder)
    assertEquals(tabMoved.sequencerBlockOrder, loaded.sequencerBlockOrder)
    assertEquals(1.32f, loaded.padSizeFor(2), 0.001f)

    // 4b. Direct module pinch/corner sizing clamps, snaps to 5%, and clears legacy overlap offsets
    val sized = com.example.ui.components.setModularPanelSize(
      state = loaded.copy(snapEnabled = true),
      id = com.example.ui.components.ModularPanelId.MIX_STRIPS,
      widthScale = 0.77f,
      heightWeight = 2.40f
    )
    val mixSpec = sized.specFor(com.example.ui.components.ModularPanelId.MIX_STRIPS)
    assertEquals(0.75f, mixSpec.widthScale, 0.001f)
    assertEquals(com.example.ui.components.MAX_PANEL_HEIGHT_WEIGHT, mixSpec.heightWeight, 0.001f)
    assertEquals(0f, mixSpec.offsetX, 0.001f)
    assertEquals(0f, mixSpec.offsetY, 0.001f)
    val minSized = com.example.ui.components.setModularPanelSize(
      state = sized.copy(snapEnabled = true),
      id = com.example.ui.components.ModularPanelId.EDITOR,
      widthScale = 0.10f,
      heightWeight = 0.10f
    )
    val edSpec = minSized.specFor(com.example.ui.components.ModularPanelId.EDITOR)
    assertEquals(com.example.ui.components.MIN_PANEL_WIDTH_SCALE, edSpec.widthScale, 0.001f)
    assertEquals(com.example.ui.components.MIN_PANEL_HEIGHT_WEIGHT, edSpec.heightWeight, 0.001f)

    // 4c. TopBar item reorder (PLAY to left corner index 0, STOP to right corner) & TOP/BOTTOM dock persistence
    val playLeft = com.example.ui.components.reorderTopBarItem(
      minSized,
      itemId = com.example.ui.components.TopBarItemId.PLAY.id,
      targetVisualIndex = 0
    )
    assertEquals(com.example.ui.components.TopBarItemId.PLAY.id, playLeft.topBarOrder.first())
    assertEquals(com.example.ui.components.DEFAULT_TOP_BAR_ORDER.size, playLeft.topBarOrder.toSet().size)
    val dockedBottom = com.example.ui.components.setTopBarOnBottom(playLeft, onBottom = true)
    assertTrue(dockedBottom.topBarOnBottom)
    store.save(dockedBottom)
    val reloadedBar = store.load()
    assertEquals(dockedBottom.topBarOrder, reloadedBar.topBarOrder)
    assertTrue(reloadedBar.topBarOnBottom)

    // 4d. Free-floating 2D corner placement, pinch-shrink clamping, magnetic edge snap & reset
    val floated = com.example.ui.components.setTopBarFreePlacement(
      state = reloadedBar.copy(snapEnabled = true),
      floating = true,
      xFrac = 0.98f, // snaps cleanly to right edge 1.0f
      yFrac = 0.97f, // snaps cleanly to bottom edge 1.0f
      widthFrac = 0.12f, // clamps to MIN_TOP_BAR_WIDTH_FRAC
      scale = 0.30f      // clamps to MIN_TOP_BAR_SCALE
    )
    assertTrue(floated.topBarFloating)
    assertEquals(1.0f, floated.topBarPosXFrac, 0.001f)
    assertEquals(1.0f, floated.topBarPosYFrac, 0.001f)
    assertEquals(com.example.ui.components.MIN_TOP_BAR_WIDTH_FRAC, floated.topBarWidthFrac, 0.001f)
    assertEquals(com.example.ui.components.MIN_TOP_BAR_SCALE, floated.topBarScale, 0.001f)
    store.save(floated)
    val reloadedFloat = store.load()
    assertTrue(reloadedFloat.topBarFloating)
    assertEquals(1.0f, reloadedFloat.topBarPosXFrac, 0.001f)
    assertEquals(com.example.ui.components.MIN_TOP_BAR_WIDTH_FRAC, reloadedFloat.topBarWidthFrac, 0.001f)
    assertEquals(com.example.ui.components.MIN_TOP_BAR_SCALE, reloadedFloat.topBarScale, 0.001f)

    val resetBar = com.example.ui.components.resetTopBarFreePlacement(reloadedFloat)
    assertFalse(resetBar.topBarFloating)
    assertFalse(resetBar.topBarOnBottom)
    assertEquals(1.0f, resetBar.topBarWidthFrac, 0.001f)
    assertEquals(1.0f, resetBar.topBarScale, 0.001f)
    assertEquals(com.example.ui.components.DEFAULT_TOP_BAR_ORDER, resetBar.topBarOrder)

    // 4e. Magnetic TopBar dock zones + persistent 2D SAMPLE workspace X/Y drops
    assertEquals(
      com.example.ui.components.TopBarDropZone.DOCK_BOTTOM,
      com.example.ui.components.resolveTopBarDropZone(0.05f, 0.92f, 0.95f, 1.0f, snapEnabled = true)
    )
    assertEquals(
      com.example.ui.components.TopBarDropZone.DOCK_TOP,
      com.example.ui.components.resolveTopBarDropZone(0.02f, 0.05f, 0.85f, 1.0f, snapEnabled = true)
    )
    assertEquals(
      com.example.ui.components.TopBarDropZone.FLOATING,
      com.example.ui.components.resolveTopBarDropZone(0.85f, 0.92f, 0.45f, 0.65f, snapEnabled = true)
    )
    val sampleRight = com.example.ui.components.applySampleModuleDrop(
      state = resetBar,
      draggedPanel = com.example.ui.components.ModularPanelId.PADS,
      dxPx = 120f,
      dyPx = 12f,
      thresholdPx = 40f
    )
    assertTrue(sampleRight.sampleSideBySide)
    assertEquals(1, sampleRight.specFor(com.example.ui.components.ModularPanelId.PADS).order)
    assertEquals(0, sampleRight.specFor(com.example.ui.components.ModularPanelId.EDITOR).order)
    store.save(sampleRight)
    val reloadedSample = store.load()
    assertTrue(reloadedSample.sampleSideBySide)
    val sampleStacked = com.example.ui.components.applySampleModuleDrop(
      state = reloadedSample,
      draggedPanel = com.example.ui.components.ModularPanelId.PADS,
      dxPx = 4f,
      dyPx = -120f,
      thresholdPx = 40f
    )
    assertFalse(sampleStacked.sampleSideBySide)
    assertTrue(sampleStacked.padsOnTop)

    // 4f. FREE mode exact X/Y offset persistence + SNAP clears offsets + Global/Pattern automation priority
    val freeState = sampleStacked.copy(snapEnabled = false)
    val movedFree = com.example.ui.components.setModularPanelFreeOffset(
      state = freeState,
      id = com.example.ui.components.ModularPanelId.EDITOR,
      offsetXDp = 42.5f,
      offsetYDp = -88.25f
    )
    val resizedFree = com.example.ui.components.setModularPanelSize(
      state = movedFree,
      id = com.example.ui.components.ModularPanelId.EDITOR,
      widthScale = 0.78f,
      heightWeight = 1.12f
    )
    assertEquals(42.5f, resizedFree.specFor(com.example.ui.components.ModularPanelId.EDITOR).offsetX, 0.001f)
    assertEquals(-88.25f, resizedFree.specFor(com.example.ui.components.ModularPanelId.EDITOR).offsetY, 0.001f)
    store.save(resizedFree)
    val reloadedFree = store.load()
    assertEquals(42.5f, reloadedFree.specFor(com.example.ui.components.ModularPanelId.EDITOR).offsetX, 0.001f)
    assertEquals(-88.25f, reloadedFree.specFor(com.example.ui.components.ModularPanelId.EDITOR).offsetY, 0.001f)
    val snappedAgain = com.example.ui.components.setModularPanelFreeOffset(
      state = reloadedFree.copy(snapEnabled = true),
      id = com.example.ui.components.ModularPanelId.EDITOR,
      offsetXDp = 42.5f,
      offsetYDp = -88.25f
    )
    assertEquals(0f, snappedAgain.specFor(com.example.ui.components.ModularPanelId.EDITOR).offsetX, 0.001f)
    assertEquals(0f, snappedAgain.specFor(com.example.ui.components.ModularPanelId.EDITOR).offsetY, 0.001f)

    // Verify Global automation evaluates in both Song & Pattern modes, and Pattern-Exclusive overrides Global in Pattern mode
    val globalAuto = com.example.project.TimelineAutomationClip(
      clipId = "g1",
      name = "Global Vol",
      laneIndex = 0,
      startBeat = 0f,
      lengthBeats = 4f,
      targetType = com.example.project.AutomationTargetType.MIXER_CH_VOL,
      targetId = 0,
      minValue = 0f,
      maxValue = 1f,
      patternIndex = null,
      points = listOf(com.example.project.AutomationPoint(0f, 0.25f), com.example.project.AutomationPoint(4f, 0.25f))
    )
    val patAuto = globalAuto.copy(
      clipId = "p1",
      name = "Pat Vol",
      patternIndex = 2,
      points = listOf(com.example.project.AutomationPoint(0f, 0.80f), com.example.project.AutomationPoint(4f, 0.80f))
    )
    val autoKey = com.example.ui.components.AutomationParamKey(
      targetType = com.example.project.AutomationTargetType.MIXER_CH_VOL,
      targetId = 0
    )
    // Pass pattern clip first to verify global-first / pattern-second pass ordering
    val patModeMap = com.example.ui.components.evaluateAutomationClipsMap(
      clips = listOf(patAuto, globalAuto),
      beat = 1.0f,
      activePatternIndex = 2,
      isSongMode = false,
      patternLengthBeats = 4f
    )
    assertEquals(0.80f, patModeMap[autoKey] ?: -1f, 0.001f)
    val otherPatMap = com.example.ui.components.evaluateAutomationClipsMap(
      clips = listOf(patAuto, globalAuto),
      beat = 1.0f,
      activePatternIndex = 0,
      isSongMode = false,
      patternLengthBeats = 4f
    )
    assertEquals(0.25f, otherPatMap[autoKey] ?: -1f, 0.001f)
    val songModeMap = com.example.ui.components.evaluateAutomationClipsMap(
      clips = listOf(patAuto, globalAuto),
      beat = 1.0f,
      activePatternIndex = 2,
      isSongMode = true,
      patternLengthBeats = 4f
    )
    assertEquals(0.25f, songModeMap[autoKey] ?: -1f, 0.001f)

    // 5. Synchronous flat mipmap bucket commit [64, 256, 1024]
    val p64 = FloatArray(64) { if (it == 10) 0.85f else 0.1f }
    val p256 = FloatArray(256) { if (it == 40) 0.90f else 0.1f }
    val p1024 = FloatArray(1024) { if (it == 160) 0.95f else 0.1f }
    val mip = com.example.audio.WaveformMipmapEngine.storeMipmapFromFlatBuckets(
      sampleId = "pad_0",
      totalFrames = 65536,
      peaks64 = p64,
      peaks256 = p256,
      peaks1024 = p1024
    )
    assertEquals(3, mip.levels.size)
    assertEquals(65536, mip.totalFrames)
    assertEquals(0.95f, mip.levels.first().maxPeaks[160], 0.001f)
    assertEquals(-0.85f, mip.levels.last().minPeaks[10], 0.001f)
  }

  @Test
  fun testPadActionsPositionPersistence() {
    val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val store = com.example.ui.components.ModularLayoutStore(ctx)
    val initial = com.example.ui.components.ModularLayoutState()
    assertEquals(0.50f, initial.padActionsPosXFrac, 0.001f)
    assertEquals(0.08f, initial.padActionsPosYFrac, 0.001f)

    // Clamping bounds
    val clamped = com.example.ui.components.setPadActionsPosition(initial, -0.4f, 1.9f)
    assertEquals(0f, clamped.padActionsPosXFrac, 0.001f)
    assertEquals(1f, clamped.padActionsPosYFrac, 0.001f)

    // Round-trip persistence
    val moved = com.example.ui.components.setPadActionsPosition(initial, 0.18f, 0.72f)
    store.save(moved)
    val reloaded = store.load()
    assertEquals(0.18f, reloaded.padActionsPosXFrac, 0.001f)
    assertEquals(0.72f, reloaded.padActionsPosYFrac, 0.001f)
  }

  @Test
  fun testExciterXCatalogSaturationAndHeavyProjectCheck() {
    val ex = com.example.ui.components.MixerPluginId.EXCITER_X
    assertEquals(21, ex.id)
    assertEquals("Exciter X", ex.title)
    assertEquals(24, ex.params.size)
    assertTrue(com.example.ui.components.MixerPluginId.selectablePlugins.contains(ex))
    val allIds = com.example.ui.components.MixerPluginId.entries.map { it.id }
    assertEquals("Plugin IDs must be unique", allIds.size, allIds.toSet().size)

    // 7 saturation modes & 4 routing modes
    assertEquals(7, com.example.ui.components.EXCITER_X_SAT_LABELS.size)
    assertEquals(listOf("ST", "MID", "SIDE", "M/S"), com.example.ui.components.EXCITER_X_ROUTE_LABELS)
    for (mode in 0..6) {
      val zeroOut = com.example.ui.components.exciterXSaturateSample(0f, mode, 0.65f)
      assertTrue("Mode $mode zero output must be finite & near zero (got $zeroOut)", zeroOut.isFinite() && kotlin.math.abs(zeroOut) < 0.15f)
      val yPos = com.example.ui.components.exciterXSaturateSample(0.6f, mode, 0.65f)
      val yNeg = com.example.ui.components.exciterXSaturateSample(-0.6f, mode, 0.65f)
      val yHigh = com.example.ui.components.exciterXSaturateSample(2.0f, mode, 0.85f)
      assertTrue("Mode $mode must stay bounded & finite", yPos.isFinite() && yNeg.isFinite() && yHigh.isFinite())
      assertTrue("Mode $mode output must saturate in [-1.5, 1.5]", yHigh in -1.5f..1.5f && yPos > 0f && yNeg < 0f)
    }

    // Crossover log-frequency round-trip
    assertEquals(220f, com.example.ui.components.exciterXLoFreqFromNorm(com.example.ui.components.exciterXLoNormFromFreq(220f)), 1.5f)
    assertEquals(4200f, com.example.ui.components.exciterXHiFreqFromNorm(com.example.ui.components.exciterXHiNormFromFreq(4200f)), 10f)

    // Reactive band color intensity grows with drive & live harmonic energy
    val gLow = com.example.ui.components.exciterXBandGlowIntensity(driveNorm = 0.1f, liveExcite = 0.0f, isActive = false)
    val gHigh = com.example.ui.components.exciterXBandGlowIntensity(driveNorm = 0.9f, liveExcite = 0.8f, isActive = true)
    assertTrue("Higher drive/energy must strengthen band color glow ($gLow -> $gHigh)", gHigh > gLow)

    // Koala-style heavy project threshold detection
    val tmpDir = java.io.File(System.getProperty("java.io.tmpdir"), "exciter_heavy_${System.currentTimeMillis()}")
    try {
      tmpDir.mkdirs()
      assertFalse("Empty project must not be heavy", com.example.project.ProjectManager.isHeavyProject(tmpDir))
      for (i in 0 until 4) {
        java.io.File(tmpDir, "pad_$i.wav").writeBytes(ByteArray(1024))
      }
      assertFalse("4 small WAVs must stay instant (light)", com.example.project.ProjectManager.isHeavyProject(tmpDir))
      for (i in 4 until 13) {
        java.io.File(tmpDir, "pad_$i.wav").writeBytes(ByteArray(1024))
      }
      assertTrue("13 audio files must trigger heavy loading overlay", com.example.project.ProjectManager.isHeavyProject(tmpDir))
    } finally {
      tmpDir.deleteRecursively()
    }
  }

  @Test
  fun testSuperCompTransientShapeBpmSyncAndSidechainPhaseMask() {
    // Catalog IDs & uniqueness
    val scmp = com.example.ui.components.MixerPluginId.SUPER_COMP
    val trn = com.example.ui.components.MixerPluginId.TRANSIENT_SHAPE
    assertEquals(22, scmp.id)
    assertEquals(23, trn.id)
    assertEquals(10, scmp.params.size)
    assertEquals(7, trn.params.size)
    assertTrue(com.example.ui.components.MixerPluginId.selectablePlugins.contains(scmp))
    assertTrue(com.example.ui.components.MixerPluginId.selectablePlugins.contains(trn))
    val allIds = com.example.ui.components.MixerPluginId.entries.map { it.id }
    assertEquals("All plugin IDs must be unique", allIds.size, allIds.toSet().size)

    // RCompressor transfer curve math: unity below knee, compression >1:1, expansion <1:1, soft knee smooth
    val thresh = -20f
    assertEquals(-40f, com.example.ui.components.evaluateSuperCompCurveDb(-40f, thresh, 4f, 6f), 0.01f)
    assertEquals(-15f, com.example.ui.components.evaluateSuperCompCurveDb(0f, thresh, 4f, 0f), 0.01f)
    val kneeAtThresh = com.example.ui.components.evaluateSuperCompCurveDb(thresh, thresh, 4f, 6f)
    assertTrue("Soft knee must already gently compress at threshold ($kneeAtThresh)", kneeAtThresh < thresh && kneeAtThresh > thresh - 3f)
    val expanded = com.example.ui.components.evaluateSuperCompCurveDb(-10f, thresh, 0.5f, 0f)
    assertTrue("Ratio 0.5:1 must expand above threshold ($expanded)", expanded > -10f)
    assertTrue("Ratio mapping supports <1:1 expansion", com.example.ui.components.superCompRatioFromNorm(0f) == 0.5f)
    assertEquals(1f, com.example.ui.components.superCompRatioFromNorm(0.20f), 0.01f)
    assertEquals(50f, com.example.ui.components.superCompRatioFromNorm(1.0f), 0.1f)

    // Sidechain PHASE & MASK params
    val sc = com.example.ui.components.MixerPluginId.SIDECHAIN
    assertEquals(8, sc.params.size)
    assertEquals("PHASE", sc.params[6].name)
    assertEquals("MASK", sc.params[7].name)
    assertEquals(listOf("OFF", "ALIGN", "INV"), listOf(0f, 0.5f, 1f).map { com.example.ui.components.sidechainPhaseLabel(it) })

    // Delay & Reverb BPM sync params & exact musical ms at 120 BPM
    val dly = com.example.ui.components.MixerPluginId.DELAY
    val rev = com.example.ui.components.MixerPluginId.REVERB
    assertEquals(6, dly.params.size)
    assertEquals(6, rev.params.size)
    assertEquals(14, com.example.ui.components.BPM_SYNC_DIV_LABELS.size)
    assertEquals(500f, com.example.ui.components.bpmSyncDivMs(4, 120f), 0.5f) // 1/4 @ 120 BPM
    assertEquals(250f, com.example.ui.components.bpmSyncDivMs(7, 120f), 0.5f) // 1/8 @ 120 BPM
    assertEquals(375f, com.example.ui.components.bpmSyncDivMs(8, 120f), 0.5f) // 1/8D @ 120 BPM
    assertEquals(125f, com.example.ui.components.bpmSyncDivMs(10, 120f), 0.5f) // 1/16 @ 120 BPM

    // Upgraded SmartBpmAnalyzer: 120 BPM kick pulse starting at +0.20s -> checks BPM, phaseOffsetSec, stability
    val sr = 16000
    val len = sr * 6 // 6 seconds
    val mono = FloatArray(len)
    val startOffset = (0.20f * sr).toInt()
    val beatSamps = (0.50f * sr).toInt() // 120 BPM
    var pos = startOffset
    while (pos < len) {
      for (i in 0 until minOf(1200, len - pos)) {
        val env = kotlin.math.exp(-i / 220f)
        mono[pos + i] += env * kotlin.math.sin(2.0 * kotlin.math.PI * 75.0 * i / sr).toFloat()
      }
      pos += beatSamps
    }
    val res = com.example.audio.SmartBpmAnalyzer.analyzeMonoSamples(mono, sr)
    assertTrue("Expected ~120 BPM (or octave), got ${res.bpm}", res.bpm in 117f..123f || res.bpm in 58f..62f)
    assertTrue("Stability must be positive & bounded (got ${res.stability})", res.stability in 0.25f..1.0f)
    assertTrue("Phase offset must be finite non-negative (got ${res.phaseOffsetSec})", res.phaseOffsetSec >= 0f && res.phaseOffsetSec < 1.1f)
  }

  @Test
  fun testKoalaSongRecordingUsbDacAndXperiaX8Theme() {
    // 1. USB-C DAC detection priority & Bit-Perfect sample-rate selection
    val outputs = listOf(
      com.example.audio.OutputDeviceDescriptor(id = 1, type = android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES, name = "Wired"),
      com.example.audio.OutputDeviceDescriptor(id = 2, type = android.media.AudioDeviceInfo.TYPE_USB_DEVICE, name = "FiiO KA11 DAC", supportedSampleRates = listOf(44100, 48000, 96000, 192000))
    )
    val route = com.example.audio.AudioRouteClassifier.classify(outputs, sampleRate = 48000, framesPerBurst = 192)
    assertEquals(com.example.audio.AudioRouteType.USB, route.routeType)
    assertTrue(route.isUsbDac)
    assertEquals("FiiO KA11 DAC", route.deviceName)
    assertEquals(48000, com.example.audio.AudioRouteClassifier.selectBitPerfectSampleRate(listOf(44100, 48000, 96000), fallbackRate = 48000))
    assertEquals(96000, com.example.audio.AudioRouteClassifier.selectBitPerfectSampleRate(listOf(96000, 192000), fallbackRate = 48000))
    assertEquals(44100, com.example.audio.AudioRouteClassifier.selectBitPerfectSampleRate(listOf(44100), fallbackRate = 48000))
    assertEquals(48000, com.example.audio.AudioRouteClassifier.selectBitPerfectSampleRate(emptyList(), fallbackRate = 48000))

    // 2. Authentic skeuomorphic 2010 Sony Ericsson Xperia X8 theme tokens check
    val x8 = com.example.ui.theme.resolveVisualTokens(
      com.example.ui.theme.AppThemeStyle.XPERIA_X8,
      com.example.ui.theme.Wp8Accent.COBALT,
      true
    )
    assertEquals(com.example.ui.theme.AppThemeStyle.XPERIA_X8, x8.style)
    assertTrue("Xperia X8 theme should use glossy glass panels", x8.isGlass)
    assertTrue("Xperia X8 theme should use skeuomorphic bevels", x8.isSkeuomorphic)
    assertTrue("Xperia X8 primary background should be dark charcoal-indigo", x8.bgPrimary.blue > x8.bgPrimary.red && x8.bgPrimary.red < 0.15f)
    assertTrue("Xperia X8 accent should be restrained Timescape sky-blue", x8.accentPrimary.blue > 0.8f && x8.accentPrimary.red < 0.30f)
    assertTrue("Xperia X8 secondary should be subtle emerald LED", x8.accentSecondary.green > x8.accentSecondary.blue)

    // 3. MasterTimelineCommitter: FREE vs 1/16 vs 1/32 + Pattern loop (commitNotes = false)
    val baseBank = listOf(com.example.project.PatternSlotConfig(index = 0, lengthSteps = 16, notes = emptyList()))
    val dummySpec = com.example.ui.components.AutomationTargetSpec(
      label = "Filter",
      targetType = com.example.project.AutomationTargetType.GLOBAL_PARAM,
      targetId = 0,
      targetSubId = 0,
      targetParamId = 0,
      minValue = 0f,
      maxValue = 1f,
      currentValue = 0.5f,
      colorHex = 0xFF00C4FFL
    )
    val log = com.example.audio.MasterEventLog(
      noteEvents = listOf(
        com.example.audio.CapturedPadEvent(padIndex = 0, velocity = 0.9f, pitchOffset = 0f, beatPos = 0.31f, isMidiEvent = false)
      ),
      automationEvents = listOf(
        com.example.audio.CapturedAutomationEvent(spec = dummySpec, beatPos = 0.5f, valueNorm = 0.72f)
      ),
      durationBeats = 2.0f
    )

    // Pattern loop mode: does not duplicate notes into a new timeline clip, still commits automation
    val patRes = com.example.audio.MasterTimelineCommitter.commitEventsToTimeline(
      patternBank = baseBank, preferredPatternIndex = 0, timelinePatternClips = emptyList(),
      timelineAutomationClips = emptyList(), timelineLanes = emptyList(), log = log,
      autoQuantize = false, originBeat = 0f, quantizeMode = 0, commitNotes = false
    )
    assertNull(patRes.committedPatternIndex)
    assertTrue(patRes.updatedPatternClips.isEmpty())
    assertEquals(1, patRes.updatedAutomationClips.size)

    // Song mode FREE (0): preserves non-zero micro-shift offset (0.31 * 4 = 1.24 steps -> tick 2 + non-zero shift)
    val freeRes = com.example.audio.MasterTimelineCommitter.commitEventsToTimeline(
      patternBank = baseBank, preferredPatternIndex = 0, timelinePatternClips = emptyList(),
      timelineAutomationClips = emptyList(), timelineLanes = emptyList(), log = log,
      autoQuantize = false, originBeat = 0f, quantizeMode = 0, commitNotes = true
    )
    val freeNote = freeRes.updatedPatternBank[0].notes.single()
    assertTrue("FREE mode must preserve exact micro-shift (got ${freeNote.shift})", freeNote.shift != 0f)

    // Song mode 1/16 (1): snaps cleanly with shift == 0
    val q16Res = com.example.audio.MasterTimelineCommitter.commitEventsToTimeline(
      patternBank = baseBank, preferredPatternIndex = 0, timelinePatternClips = emptyList(),
      timelineAutomationClips = emptyList(), timelineLanes = emptyList(), log = log,
      autoQuantize = true, originBeat = 0f, quantizeMode = 1, commitNotes = true
    )
    val q16Note = q16Res.updatedPatternBank[0].notes.single()
    assertEquals(2, q16Note.tick)
    assertEquals(0f, q16Note.shift, 0.0001f)

    // Song mode 1/32 (2): snaps cleanly to nearest 32nd tick (0.31*4*2 = 2.48 -> tick 2, shift == 0)
    val q32Res = com.example.audio.MasterTimelineCommitter.commitEventsToTimeline(
      patternBank = baseBank, preferredPatternIndex = 0, timelinePatternClips = emptyList(),
      timelineAutomationClips = emptyList(), timelineLanes = emptyList(), log = log,
      autoQuantize = true, originBeat = 0f, quantizeMode = 2, commitNotes = true
    )
    val q32Note = q32Res.updatedPatternBank[0].notes.single()
    assertEquals(2, q32Note.tick)
    assertEquals(0f, q32Note.shift, 0.0001f)
  }

  @Test
  fun testSmartDisableAndTimelineDirectConsolidation() {
    // 1. ConsolidationMode options: RAW vs WITH_FX (channel only) vs WITH_MASTER_FX (channel + master)
    val rawOpts = com.example.audio.MasterTimelineCommitter.resolveConsolidationOptions(com.example.audio.ConsolidationMode.RAW)
    assertFalse(rawOpts.includeInserts)
    assertFalse(rawOpts.includeSends)
    assertFalse(rawOpts.includeMasterFx)

    val chOpts = com.example.audio.MasterTimelineCommitter.resolveConsolidationOptions(com.example.audio.ConsolidationMode.WITH_FX)
    assertTrue(chOpts.includeInserts)
    assertTrue(chOpts.includeSends)
    assertFalse(chOpts.includeMasterFx)

    val masterOpts = com.example.audio.MasterTimelineCommitter.resolveConsolidationOptions(com.example.audio.ConsolidationMode.WITH_MASTER_FX)
    assertTrue(masterOpts.includeInserts)
    assertTrue(masterOpts.includeSends)
    assertTrue(masterOpts.includeMasterFx)

    // 2. TimelineTrackConfig defaults stay backward-compatible and support unrouted direct waveforms
    val normalTrack = com.example.project.TimelineTrackConfig(trackIndex = 0)
    assertFalse(normalTrack.unrouted)
    assertFalse(normalTrack.bypassMasterFx)
    val directTrack = normalTrack.copy(unrouted = true, bypassMasterFx = true)
    assertTrue(directTrack.unrouted)
    assertTrue(directTrack.bypassMasterFx)
    assertEquals(12, com.example.NativeEngine.TIMELINE_PARAM_BYPASS_MASTER_FX)

    // 3. Smart Disable defaults to enabled with clean zero counts in JVM test environment
    val sdStatus = com.example.NativeEngine.SmartDisableStatus()
    assertTrue(sdStatus.enabled)
    assertEquals(0, sdStatus.sleepingPlugins)
    assertEquals(0, sdStatus.activePlugins)
  }

  @Test
  fun testIndependentSampleSequenceLayoutAndVisualizerWidgets() {
    val base = com.example.ui.components.ModularLayoutState()

    // 1. Sample vs Sequence pad order, pad sizes, panel specs, and snap mode are fully isolated
    val editedSample = com.example.ui.components.reorderPadMagneticSlotForTab(
      com.example.ui.components.resizePadInLayoutForTab(
        com.example.ui.components.toggleSnapForTab(base, com.example.ui.components.WorkspaceLayoutTab.SAMPLE),
        com.example.ui.components.WorkspaceLayoutTab.SAMPLE,
        padIndex = 0,
        newScale = 1.30f
      ),
      com.example.ui.components.WorkspaceLayoutTab.SAMPLE,
      bankOffset = 0,
      srcPadIndex = 0,
      targetVisualSlotInBank = 3
    )
    assertFalse(editedSample.snapEnabledFor(com.example.ui.components.WorkspaceLayoutTab.SAMPLE))
    assertTrue("Sequence snap must stay unaffected by Sample edits", editedSample.snapEnabledFor(com.example.ui.components.WorkspaceLayoutTab.SEQUENCE))
    assertEquals(1.30f, editedSample.padSizesFor(com.example.ui.components.WorkspaceLayoutTab.SAMPLE)[0] ?: 0f, 0.001f)
    assertTrue("Sequence pad sizes must stay unaffected", editedSample.padSizesFor(com.example.ui.components.WorkspaceLayoutTab.SEQUENCE).isEmpty())
    assertEquals(0, editedSample.padSlotOrderFor(com.example.ui.components.WorkspaceLayoutTab.SAMPLE)[3])
    assertEquals(0, editedSample.padSlotOrderFor(com.example.ui.components.WorkspaceLayoutTab.SEQUENCE)[0])

    // Editing Sequence SEQ_PADS & seqSnapEnabled does not affect Sample PADS
    val editedSeq = com.example.ui.components.setModularPanelSize(
      com.example.ui.components.toggleSnapForTab(editedSample, com.example.ui.components.WorkspaceLayoutTab.SEQUENCE),
      com.example.ui.components.ModularPanelId.SEQ_PADS,
      widthScale = 0.82f,
      heightWeight = 1.24f
    )
    assertEquals(1.0f, editedSeq.specFor(com.example.ui.components.ModularPanelId.PADS).heightWeight, 0.001f)
    assertEquals(1.24f, editedSeq.specFor(com.example.ui.components.ModularPanelId.SEQ_PADS).heightWeight, 0.001f)

    // Resetting Sequence keeps Sample custom layout intact
    val afterSeqReset = com.example.ui.components.resetWorkspaceLayout(editedSeq, com.example.ui.components.WorkspaceLayoutTab.SEQUENCE)
    assertEquals(1.0f, afterSeqReset.specFor(com.example.ui.components.ModularPanelId.SEQ_PADS).heightWeight, 0.001f)
    assertEquals(1.30f, afterSeqReset.padSizesFor(com.example.ui.components.WorkspaceLayoutTab.SAMPLE)[0] ?: 0f, 0.001f)
    assertFalse(afterSeqReset.snapEnabledFor(com.example.ui.components.WorkspaceLayoutTab.SAMPLE))

    // 2. Visualizer widget clamping & speed/fps constraints
    val w1 = com.example.ui.components.toggleVectorscopeWidget(base)
    val w2 = com.example.ui.components.setVectorscopeOpacity(w1, 0.02f)
    assertTrue(w2.visualizerWidgets.vectorscopeEnabled)
    assertEquals(0.10f, w2.visualizerWidgets.vectorscopeOpacity, 0.001f)

    val w3 = com.example.ui.components.toggleOscilloscopeWidget(w2)
    val w4 = com.example.ui.components.setOscilloscopeSpeed(w3, 5)
    val w5 = com.example.ui.components.setOscilloscopeFps(w4, 60)
    assertTrue(w5.visualizerWidgets.oscilloscopeEnabled)
    assertEquals(5, w5.visualizerWidgets.oscilloscopeSpeedX)
    assertEquals(60, w5.visualizerWidgets.oscilloscopeFps)

    val w6 = com.example.ui.components.setOscilloscopeSpeed(w5, 6)
    assertEquals(6, w6.visualizerWidgets.oscilloscopeSpeedX)
    val sanitized = com.example.ui.components.sanitizeVisualizerWidgetConfig(
      w6.visualizerWidgets.copy(oscilloscopeSpeedX = 99, oscilloscopeFps = 144, vectorscopeOpacity = 5f)
    )
    assertEquals(6, sanitized.oscilloscopeSpeedX)
    assertEquals(60, sanitized.oscilloscopeFps)
    assertEquals(1.0f, sanitized.vectorscopeOpacity, 0.001f)
  }

  @Test
  fun testMaterialYouExtractionAndHarmonization() {
    // Dominant vibrant teal-cyan + secondary warm coral pixels
    val pixels = IntArray(100) { idx ->
      when {
        idx < 70 -> android.graphics.Color.argb(255, 16, 200, 190)
        idx < 90 -> android.graphics.Color.argb(255, 240, 100, 80)
        else -> android.graphics.Color.argb(255, 18, 22, 28)
      }
    }
    val seed = com.example.ui.theme.extractMaterialYouSeedFromPixels(pixels)
    assertTrue("Primary extracted color should be greenish-blue", seed.primary.green > seed.primary.red && seed.primary.blue > seed.primary.red)
    assertTrue("Secondary color should be distinct from primary", seed.secondary != seed.primary)

    val base = com.example.ui.theme.resolveVisualTokens(
      com.example.ui.theme.AppThemeStyle.BITWIG,
      com.example.ui.theme.Wp8Accent.COBALT,
      false
    )
    val harmonized = com.example.ui.theme.harmonizeTokensWithMaterialYou(base, seed)
    assertEquals(seed.primary, harmonized.accentPrimary)
    assertEquals(seed.secondary, harmonized.accentSecondary)
    // Sample Editor tokens MUST also harmonize with the wallpaper seed
    assertEquals(seed.primary, harmonized.editorAccent)
    assertEquals(seed.secondary, harmonized.editorSecondaryAccent)
    assertNotEquals(base.editorBg, harmonized.editorBg)
    assertNotEquals(base.editorWaveformBg, harmonized.editorWaveformBg)
    assertNotEquals(base.editorBorder, harmonized.editorBorder)
  }

  @Test
  fun testFreeVsSnapQuantizationAndCountIn() {
    val committer = com.example.audio.MasterTimelineCommitter
    // Default countIn3s is false (opt-in)
    assertFalse(com.example.audio.MasterRecorderConfig().countIn3s)

    // TimelineSnap.NONE maps strictly to REC_QUANT_FREE
    assertEquals(
      NativeEngine.REC_QUANT_FREE,
      committer.timelineSnapToRecQuantMode(com.example.ui.components.TimelineSnap.NONE, 36f)
    )
    assertEquals(0f, committer.recQuantModeToSnapBeats(NativeEngine.REC_QUANT_FREE), 0.0001f)
    assertEquals(2.0f, committer.recQuantModeToSnapBeats(NativeEngine.REC_QUANT_1_2), 0.0001f)
    assertEquals(1.0f, committer.recQuantModeToSnapBeats(NativeEngine.REC_QUANT_1_4), 0.0001f)
    assertEquals(0.5f, committer.recQuantModeToSnapBeats(NativeEngine.REC_QUANT_1_8), 0.0001f)
    assertEquals(0.25f, committer.recQuantModeToSnapBeats(NativeEngine.REC_QUANT_1_16), 0.0001f)
    assertEquals(0.125f, committer.recQuantModeToSnapBeats(NativeEngine.REC_QUANT_1_32), 0.0001f)

    // Unquantized FREE mode preserves exact micro-timing for BOTH MIDI notes and automation points
    val cutoffSpec = com.example.ui.components.AutomationTargetSpec(
      label = "CUTOFF",
      targetType = com.example.project.AutomationTargetType.GLOBAL_PARAM,
      targetId = -1,
      targetParamId = 1,
      minValue = 0f,
      maxValue = 1f,
      currentValue = 0.5f
    )
    val freeLog = com.example.audio.MasterEventLog(
      durationBeats = 4.0f,
      noteEvents = listOf(
        com.example.audio.CapturedPadEvent(padIndex = 1, velocity = 0.9f, pitchOffset = 0f, beatPos = 0.37f, isMidiEvent = false)
      ),
      automationEvents = listOf(
        com.example.audio.CapturedAutomationEvent(
          spec = cutoffSpec,
          beatPos = 0.31f,
          valueNorm = 0.25f
        ),
        com.example.audio.CapturedAutomationEvent(
          spec = cutoffSpec,
          beatPos = 0.34f, // closer than old 0.05f threshold — must NOT be lost in FREE mode!
          valueNorm = 0.75f
        )
      )
    )
    val lanes = listOf(com.example.project.TimelineLaneConfig(laneIndex = 0))
    val emptyBank = List(4) { idx -> com.example.project.PatternSlotConfig(index = idx, lengthSteps = 16, notes = emptyList()) }

    val freeCommit = committer.commitEventsToTimeline(
      patternBank = emptyBank,
      preferredPatternIndex = 0,
      timelinePatternClips = emptyList(),
      timelineAutomationClips = emptyList(),
      timelineLanes = lanes,
      log = freeLog,
      autoQuantize = false,
      quantizeMode = NativeEngine.REC_QUANT_FREE,
      snapBeatsOverride = 0f
    )
    val freeNote = freeCommit.updatedPatternBank[0].notes.single()
    // 0.37 beats * 4 steps/beat = 1.48 steps -> NOT quantized to 1.0 or 2.0 (tick*0.5 + shift ~= 1.48)
    val actualStep = freeNote.tick * 0.5f + freeNote.shift
    assertEquals(1.48f, actualStep, 0.02f)
    val freeAutoPts = freeCommit.updatedAutomationClips.single().points
    assertEquals("Close automation points must be preserved in FREE mode", 2, freeAutoPts.size)
    assertEquals(0.31f, freeAutoPts[0].beatOffset, 0.005f)
    assertEquals(0.34f, freeAutoPts[1].beatOffset, 0.005f)

    // Quantized 1/4 mode (1.0 beat) snaps BOTH MIDI notes and automation points identically to 1.0 beat grid
    val snapLog = freeLog.copy(
      noteEvents = listOf(
        com.example.audio.CapturedPadEvent(padIndex = 1, velocity = 0.9f, pitchOffset = 0f, beatPos = 1.38f, isMidiEvent = false)
      ),
      automationEvents = listOf(
        com.example.audio.CapturedAutomationEvent(
          spec = cutoffSpec,
          beatPos = 1.38f,
          valueNorm = 0.6f
        )
      )
    )
    val snapCommit = committer.commitEventsToTimeline(
      patternBank = emptyBank,
      preferredPatternIndex = 0,
      timelinePatternClips = emptyList(),
      timelineAutomationClips = emptyList(),
      timelineLanes = lanes,
      log = snapLog,
      autoQuantize = true,
      quantizeMode = NativeEngine.REC_QUANT_1_4,
      snapBeatsOverride = 1.0f
    )
    val snappedNote = snapCommit.updatedPatternBank[0].notes.single()
    assertEquals(1.0f, (snappedNote.tick * 0.5f + snappedNote.shift) / 4f, 0.001f)
    assertEquals(0f, snappedNote.shift, 0.001f)
    assertEquals(1.0f, snapCommit.updatedAutomationClips.single().points.single().beatOffset, 0.001f)
  }

  @Test
  fun testKoalaLaunchQuantizeAndLfoGenerator() {
    // All 5 KoalaLaunchQuantize modes round-trip by id and quantize properly
    assertEquals(5, com.example.audio.KoalaLaunchQuantize.entries.size)
    com.example.audio.KoalaLaunchQuantize.entries.forEach { mode ->
      assertEquals(mode, com.example.audio.KoalaLaunchQuantize.fromId(mode.id))
    }
    assertEquals(1.3f, com.example.audio.computeQuantizedLaunchBeat(1.3f, com.example.audio.KoalaLaunchQuantize.OFF, 4f), 0.001f)
    assertEquals(1.3f, com.example.audio.computeQuantizedLaunchBeat(1.3f, com.example.audio.KoalaLaunchQuantize.AUTO_PLAY, 4f), 0.001f)
    assertEquals(2.0f, com.example.audio.computeQuantizedLaunchBeat(1.3f, com.example.audio.KoalaLaunchQuantize.BEAT_1, 4f), 0.001f)
    assertEquals(4.0f, com.example.audio.computeQuantizedLaunchBeat(1.3f, com.example.audio.KoalaLaunchQuantize.BAR_1, 4f), 0.001f)
    assertEquals(8.0f, com.example.audio.computeQuantizedLaunchBeat(4.1f, com.example.audio.KoalaLaunchQuantize.SEQ_END, 8f), 0.001f)

    // LFO generator — TEMPO_SYNC & HERTZ modes stay strictly inside [0, 1] and oscillate
    val syncPts = com.example.ui.components.generateLfoAutomationPoints(
      clipLengthBeats = 4f,
      bpm = 120f,
      config = com.example.ui.components.AutomationLfoConfig(
        wave = com.example.ui.components.AutomationLfoWave.SIN,
        rateMode = com.example.ui.components.AutomationLfoRateMode.TEMPO_SYNC,
        syncBeats = 1f,
        depth = 0.8f,
        center = 0.5f
      )
    )
    assertTrue("Expected multiple sync LFO points", syncPts.size >= 16)
    assertTrue(syncPts.all { it.valueNorm in 0f..1f })
    assertTrue((syncPts.maxOf { it.valueNorm } - syncPts.minOf { it.valueNorm }) > 0.7f)

    val hzPts = com.example.ui.components.generateLfoAutomationPoints(
      clipLengthBeats = 4f,
      bpm = 120f,
      config = com.example.ui.components.AutomationLfoConfig(
        wave = com.example.ui.components.AutomationLfoWave.SQR,
        rateMode = com.example.ui.components.AutomationLfoRateMode.HERTZ,
        rateHz = 2.0f,
        depth = 1.0f,
        center = 0.5f
      )
    )
    assertTrue("Expected multiple Hz LFO points", hzPts.size >= 16)
    assertTrue(hzPts.all { it.valueNorm in 0f..1f })
    assertEquals(0f, hzPts.first().beatOffset, 0.001f)
    assertEquals(4f, hzPts.last().beatOffset, 0.001f)
  }

  @Test
  fun testImportUrlClassifierAndSampleBadgeParser() {
    assertEquals(
      com.example.media.ImportLinkKind.DIRECT_MEDIA,
      com.example.media.classifyImportUrl("https://cdn.example.com/drums/kick.wav")
    )
    assertEquals(
      com.example.media.ImportLinkKind.DIRECT_MEDIA,
      com.example.media.classifyImportUrl("https://cdn.example.com/loop.mp3?token=123")
    )
    assertEquals(
      com.example.media.ImportLinkKind.SOUNDCLOUD_PAGE,
      com.example.media.classifyImportUrl("https://soundcloud.com/artist/track")
    )
    assertEquals(
      com.example.media.ImportLinkKind.YOUTUBE_PAGE,
      com.example.media.classifyImportUrl("https://youtu.be/abc123")
    )
    assertEquals(
      com.example.media.ImportLinkKind.BANDCAMP_PAGE,
      com.example.media.classifyImportUrl("https://artist.bandcamp.com/track/demo")
    )
    assertEquals(
      com.example.media.ImportLinkKind.INVALID,
      com.example.media.classifyImportUrl("not-a-url")
    )

    // Filename Key / BPM badge parser
    val loopBadge = com.example.browser.SampleInfoAnalyzer.parseFilenameBadge("Amen_Break_174BPM_Fm.wav")
    assertNotNull(loopBadge)
    assertFalse(loopBadge!!.isOneShot)
    assertEquals("174 BPM", loopBadge.bpmLabel)
    assertEquals("Fm", loopBadge.keyLabel)

    val oneShotBadge = com.example.browser.SampleInfoAnalyzer.parseFilenameBadge("808_Sub_C#.wav")
    assertNotNull(oneShotBadge)
    assertTrue(oneShotBadge!!.isOneShot)
    assertEquals("C#", oneShotBadge.keyLabel)

    // Pure-Kotlin Goertzel musical key detector on a 440Hz sine -> "A"
    val sr = 44100
    val sineA4 = FloatArray(8192) { i ->
      kotlin.math.sin(2.0 * kotlin.math.PI * 440.0 * i / sr).toFloat() * 0.8f
    }
    assertEquals("A", com.example.browser.SampleInfoAnalyzer.detectMusicalKeyLabel(sineA4, sr))
  }

  @Test
  fun testCutGroupAndChordCheatPacks() {
    val defaultNote = com.example.project.SequenceNote(padIndex = 0, tick = 0)
    assertFalse("SequenceNote.isSlide must default to false", defaultNote.isSlide)
    assertTrue("SequenceNote.isSlide copy true", defaultNote.copy(isSlide = true).isSlide)

    assertEquals(com.example.ui.components.MusicalScale.DEEP_HOUSE, com.example.ui.components.MusicalScale.fromName("DEEP HOUSE"))
    assertEquals(com.example.ui.components.MusicalScale.DRUM_AND_BASS, com.example.ui.components.MusicalScale.fromName("DNB"))

    val packs = com.example.ui.components.CHORD_CHEAT_PACKS
    assertTrue("Expected at least 5 chord cheat packs", packs.size >= 5)
    assertTrue(packs.any { it.label == "DEEP HOUSE" })
    assertTrue(packs.any { it.label == "DRUM & BASS" })
    packs.forEach { pack ->
      assertTrue("Pack ${pack.label} must not be empty", pack.chords.isNotEmpty())
      pack.chords.forEach { chord ->
        assertTrue("Chord ${chord.name} must contain intervals", chord.intervals.isNotEmpty())
      }
    }
  }

  @Test
  fun testGraphicsSettingsDefaultsAndHelpers() {
    val defaults = com.example.ui.graphics.GraphicsSettings()
    assertFalse("Developer graphics mode must default to OFF", defaults.devModeEnabled)
    assertEquals(
      com.example.ui.graphics.GraphicsBackend.SYSTEM_DEFAULT,
      defaults.preferredBackend
    )
    assertEquals(0, defaults.targetRefreshRateHz)
    assertEquals(com.example.ui.graphics.VisualQualityTier.FULL, defaults.qualityTier)
    assertFalse(defaults.showFpsOverlay)

    com.example.ui.graphics.GraphicsBackend.entries.forEach { b ->
      assertEquals(b, com.example.ui.graphics.GraphicsBackend.fromId(b.id))
    }
    com.example.ui.graphics.VisualQualityTier.entries.forEach { t ->
      assertEquals(t, com.example.ui.graphics.VisualQualityTier.fromId(t.id))
    }

    val modeId = com.example.ui.graphics.pickBestDisplayModeId(
      listOf(1 to 60f, 2 to 90f, 3 to 120f),
      targetHz = 120
    )
    assertEquals(3, modeId)
    assertEquals(0, com.example.ui.graphics.pickBestDisplayModeId(listOf(1 to 60f), targetHz = 0))

    val caps = com.example.ui.graphics.GraphicsCapabilities(
      androidSdk = 34,
      androidRelease = "14",
      isHardwareAccelerated = true,
      glEsVersion = "3.2",
      hasVulkan = true,
      vulkanHardwareLevel = 1,
      vulkanVersionLabel = "1.3.0",
      currentRefreshRateHz = 120f,
      supportedRefreshRatesHz = listOf(60, 90, 120),
      hwuiRendererProp = "skiavk",
      packageName = "com.aistudio.padsampler.zsrhxm"
    )
    assertEquals("Vulkan (SkiaVK)", caps.activePipelineSummary)
    assertTrue(caps.checkPipelineCommand().contains("dumpsys gfxinfo com.aistudio.padsampler.zsrhxm"))
    assertTrue(caps.setRendererCommand(com.example.ui.graphics.GraphicsBackend.OPENGL_ES).contains("skiagl"))
    assertTrue(caps.setRendererCommand(com.example.ui.graphics.GraphicsBackend.VULKAN).contains("skiavk"))
  }

  @Test
  fun testKoalaPatternMixAndAppend() {
    val src = com.example.project.PatternSlotConfig(
      index = 0,
      lengthSteps = 16,
      notes = listOf(
        com.example.project.SequenceNote(padIndex = 0, tick = 0, velocity = 0.9f, durationTicks = 2),
        com.example.project.SequenceNote(padIndex = 1, tick = 8, velocity = 0.8f, durationTicks = 2)
      )
    )
    val dst = com.example.project.PatternSlotConfig(
      index = 1,
      lengthSteps = 16,
      notes = listOf(
        com.example.project.SequenceNote(padIndex = 0, tick = 0, velocity = 1.0f, durationTicks = 2),
        com.example.project.SequenceNote(padIndex = 2, tick = 16, velocity = 0.7f, durationTicks = 2)
      )
    )

    // Mix: overlays notes in place, preserves max length, deduplicates identical pad+tick hits
    val mixed = com.example.ui.components.PatternBankUtils.mixPatternSlots(src, dst)
    assertEquals(1, mixed.index)
    assertEquals(16, mixed.lengthSteps)
    assertEquals(3, mixed.notes.size)
    assertTrue(mixed.notes.any { it.padIndex == 1 && it.tick == 8 })
    assertTrue(mixed.notes.any { it.padIndex == 2 && it.tick == 16 })

    // Add to end: appends source immediately after dst (16 steps = 32 ticks offset)
    val appended = com.example.ui.components.PatternBankUtils.appendPatternSlot(src, dst)
    assertEquals(1, appended.index)
    assertEquals(32, appended.lengthSteps)
    assertEquals(4, appended.notes.size)
    assertTrue(appended.notes.any { it.padIndex == 0 && it.tick == 32 })
    assertTrue(appended.notes.any { it.padIndex == 1 && it.tick == 40 })
  }

  @Test
  fun testPerformanceSchedulerHyperFocusFreezer() {
    val scheduler = com.example.core.PerformanceScheduler
    try {
      scheduler.setPopupBoostActive(false)
      scheduler.setHeavyGestureActive(false)
      scheduler.setLowPowerTheme(false)
      scheduler.setWorkspace(com.example.core.ActiveWorkspace.PIANO_ROLL)

      // OFF state: nothing frozen, balanced label, normal background intervals
      scheduler.setHyperFocusEnabled(false)
      assertFalse(scheduler.shouldFreezeWorkspace(com.example.core.ActiveWorkspace.MIXER))
      assertEquals("PIANO ROLL • balanceado", scheduler.focusStatusLabel())
      assertEquals(280L, scheduler.subsystemIntervalMs(com.example.core.ActiveWorkspace.MIXER, isPlaying = true))
      assertTrue(scheduler.shouldPollAutomation(isPlaying = true, hasAutoClips = true))
      assertTrue(scheduler.allowAmbientEffects(com.example.core.ActiveWorkspace.PADS, lowPower = false))

      // ON state: inactive workspaces frozen, deep sleep intervals, animated bg & ambient effects off
      scheduler.setHyperFocusEnabled(true)
      assertFalse(scheduler.shouldFreezeWorkspace(com.example.core.ActiveWorkspace.PIANO_ROLL))
      assertTrue(scheduler.shouldFreezeWorkspace(com.example.core.ActiveWorkspace.MIXER))
      assertTrue(scheduler.shouldFreezeWorkspace(com.example.core.ActiveWorkspace.BROWSER))
      assertEquals("PIANO ROLL • resto em freezer", scheduler.focusStatusLabel())
      assertEquals(900L, scheduler.subsystemIntervalMs(com.example.core.ActiveWorkspace.MIXER, isPlaying = true))
      assertEquals(1500L, scheduler.subsystemIntervalMs(com.example.core.ActiveWorkspace.MIXER, isPlaying = false))
      assertEquals(400L, scheduler.telemetryIntervalMs(com.example.core.ActiveWorkspace.BROWSER, isPlaying = true))
      assertEquals(280L, scheduler.telemetryIntervalMs(com.example.core.ActiveWorkspace.PADS, isPlaying = false))
      assertTrue(scheduler.shouldPauseAnimatedBackground(com.example.core.ActiveWorkspace.PADS, lowPower = false))
      assertFalse(scheduler.allowAmbientEffects(com.example.core.ActiveWorkspace.PADS, lowPower = false))
      assertFalse(scheduler.shouldPollAutomation(isPlaying = true, hasAutoClips = true))

      // Heavy gesture under Hyperfocus stretches telemetry interval
      scheduler.setHeavyGestureActive(true)
      assertEquals(220L, scheduler.telemetryIntervalMs(com.example.core.ActiveWorkspace.PADS, isPlaying = true))
      scheduler.setHeavyGestureActive(false)

      // Focused Pads still polls automation
      scheduler.setWorkspace(com.example.core.ActiveWorkspace.PADS)
      assertEquals("PADS • resto em freezer", scheduler.focusStatusLabel())
      assertTrue(scheduler.shouldPollAutomation(isPlaying = true, hasAutoClips = true))

      // Popup boost unfreezes target workspace temporarily
      scheduler.setPopupBoostActive(true)
      assertFalse(scheduler.shouldFreezeWorkspace(com.example.core.ActiveWorkspace.MIXER))
      assertTrue(scheduler.shouldPollAutomation(isPlaying = true, hasAutoClips = true))
    } finally {
      scheduler.setPopupBoostActive(false)
      scheduler.setHeavyGestureActive(false)
      scheduler.setLowPowerTheme(false)
      scheduler.setHyperFocusEnabled(false)
      scheduler.setWorkspace(com.example.core.ActiveWorkspace.PADS)
    }
  }

  @Test
  fun testPresentationTimeNormalizerRebasesUptime() {
    val normalizer = com.example.media.PresentationTimeNormalizer(
      nominalStepUs = 16_667L,
      maxStepJumpUs = 5_000_000L
    )
    // Simulate a device booted for 55 hours (CLOCK_MONOTONIC raw timestamp)
    val fiftyFiveHoursUs = 55L * 3600L * 1_000_000L
    assertEquals(0L, normalizer.normalize(fiftyFiveHoursUs))
    assertEquals(16_667L, normalizer.normalize(fiftyFiveHoursUs + 16_667L))
    assertEquals(33_334L, normalizer.normalize(fiftyFiveHoursUs + 33_334L))

    // Backwards timestamp re-anchors smoothly by nominalStepUs (33_334 + 16_667 = 50_001)
    assertEquals(50_001L, normalizer.normalize(fiftyFiveHoursUs + 10_000L))

    // Huge clock jump (+2 hours) must re-anchor and advance by nominal step instead of inflating duration
    val twoHoursUs = 2L * 3600L * 1_000_000L
    assertEquals(50_001L + 16_667L, normalizer.normalize(fiftyFiveHoursUs + twoHoursUs))

    // Reset allows next session to start cleanly at 0 us
    normalizer.reset()
    assertEquals(0L, normalizer.normalize(999_999_999_999L))
  }

  @Test
  fun testAdaptiveUiScaleDpiAndIconOnlyTheme() {
    // 1080px phone at 3.0 density (= 360dp wide): max scale for >= 320dp is 360 / 320 = 1.125f
    val phoneScale = com.example.ui.theme.computeAdaptiveUiScaleDpi(
      requestedScale = 1.35f,
      screenWidthPx = 1080,
      baseDensity = 3.0f,
      minLogicalWidthDp = 320f
    )
    assertEquals(1.125f, phoneScale, 0.001f)

    // Wide tablet (1600px at 2.0 density = 800dp): allows full 1.35f scale
    val tabletScale = com.example.ui.theme.computeAdaptiveUiScaleDpi(
      requestedScale = 1.35f,
      screenWidthPx = 1600,
      baseDensity = 2.0f,
      minLogicalWidthDp = 320f
    )
    assertEquals(1.35f, tabletScale, 0.001f)

    // Invalid dimensions fall back safely to standard clamp
    assertEquals(1.20f, com.example.ui.theme.computeAdaptiveUiScaleDpi(1.20f, 0, 0f), 0.001f)

    // iconOnlyUi defaults to false and propagates when enabled
    val defaultTokens = com.example.ui.theme.resolveVisualTokens(
      com.example.ui.theme.AppThemeStyle.WINDOWS_PHONE_8,
      com.example.ui.theme.Wp8Accent.COBALT,
      liveTilesEnabled = true
    )
    assertFalse(defaultTokens.iconOnlyUi)
    val iconTokens = com.example.ui.theme.resolveVisualTokens(
      com.example.ui.theme.AppThemeStyle.WINDOWS_PHONE_8,
      com.example.ui.theme.Wp8Accent.COBALT,
      liveTilesEnabled = true,
      iconOnlyUi = true
    )
    assertTrue(iconTokens.iconOnlyUi)
  }

  @Test
  fun testSmoothPlayheadPllAndWrap() {
    // Smooth extrapolation + gentle pull toward audio engine position
    val p1 = com.example.ui.components.advanceSmoothPlayhead(
      current = 4.00f,
      enginePos = 4.10f,
      dtSec = 1f / 60f,
      ratePerSec = 8f,
      wrapLength = 16f,
      snapThreshold = 1.5f,
      pullGain = 0.30f
    )
    assertTrue(p1 > 4.10f && p1 < 4.15f)

    // Large seek jump snaps cleanly instead of drifting slowly
    val jumped = com.example.ui.components.advanceSmoothPlayhead(
      current = 2.0f,
      enginePos = 12.0f,
      dtSec = 1f / 60f,
      ratePerSec = 8f,
      wrapLength = 16f,
      snapThreshold = 1.5f
    )
    assertEquals(12.0f, jumped, 0.0001f)

    // Seamless wrap across pattern loop boundary (15.95 -> ~0.08)
    val wrapped = com.example.ui.components.advanceSmoothPlayhead(
      current = 15.95f,
      enginePos = 0.08f,
      dtSec = 1f / 60f,
      ratePerSec = 8f,
      wrapLength = 16f,
      snapThreshold = 1.5f,
      pullGain = 0.30f
    )
    assertTrue(wrapped in 0f..0.2f)
  }
}



