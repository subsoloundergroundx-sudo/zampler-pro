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
    assertEquals(28, com.example.ui.components.MusicalScale.entries.size)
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
}
