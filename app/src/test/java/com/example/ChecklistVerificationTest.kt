package com.example

import android.media.AudioDeviceInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.example.audio.AudioRouteClassifier
import com.example.audio.AudioRouteInfo
import com.example.audio.AudioRouteType
import com.example.audio.MidiFileParser
import com.example.audio.OutputDeviceDescriptor
import com.example.ui.theme.PadSamplerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ChecklistVerificationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun routeClassifier_detectsBluetoothHeadphones() {
        val info = AudioRouteClassifier.classify(
            outputs = listOf(
                OutputDeviceDescriptor(1, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "Speaker"),
                OutputDeviceDescriptor(2, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, "WH-1000XM5")
            ),
            sampleRate = 48000,
            framesPerBurst = 192
        )
        assertEquals(AudioRouteType.BLUETOOTH, info.routeType)
        assertTrue(info.isBluetooth)
        assertEquals("WH-1000XM5", info.deviceName)
    }

    @Test
    fun routeClassifier_prefersWiredOverBluetoothWhenBothPresent() {
        val info = AudioRouteClassifier.classify(
            outputs = listOf(
                OutputDeviceDescriptor(1, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, "BT Buds"),
                OutputDeviceDescriptor(2, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, "Sony MDR-7506")
            ),
            sampleRate = 48000,
            framesPerBurst = 192
        )
        assertEquals(AudioRouteType.WIRED, info.routeType)
        assertFalse(info.isBluetooth)
        assertEquals("Sony MDR-7506", info.deviceName)
    }

    @Test
    fun routeClassifier_defaultsToSpeaker() {
        val info = AudioRouteClassifier.classify(
            outputs = listOf(
                OutputDeviceDescriptor(1, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "Phone Speaker")
            ),
            sampleRate = 44100,
            framesPerBurst = 256
        )
        assertEquals(AudioRouteType.SPEAKER, info.routeType)
        assertFalse(info.isBluetooth)
    }

    @Test
    fun fixedVelocity_clampsSafelyBetweenPointOneAndOne() {
        NativeEngine.setFixedVelocity(0.0f)
        assertEquals(0.1f, NativeEngine.getFixedVelocity(), 0.0001f)

        NativeEngine.setFixedVelocity(1.5f)
        assertEquals(1.0f, NativeEngine.getFixedVelocity(), 0.0001f)

        NativeEngine.setFixedVelocity(0.75f)
        assertEquals(0.75f, NativeEngine.getFixedVelocity(), 0.0001f)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp-mdpi")
    fun portraitLayout_320dp_mdpi_fitsSquareGridAndMinTouchTargets() {
        verifyScreenLayout(
            maxExpectedWidthDp = 320f,
            routeInfo = AudioRouteInfo(AudioRouteType.SPEAKER, "Speaker")
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
    fun portraitLayout_411dp_xxhdpi_fitsSquareGridAndMinTouchTargets() {
        verifyScreenLayout(
            maxExpectedWidthDp = 411f,
            routeInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Headphones")
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w600dp-h960dp-xhdpi")
    fun portraitLayout_600dp_xhdpi_fitsSquareGridAndMinTouchTargets() {
        verifyScreenLayout(
            maxExpectedWidthDp = 600f,
            routeInfo = AudioRouteInfo(AudioRouteType.USB, "USB Audio DAC")
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w840dp-h480dp-xxxhdpi")
    fun landscapeLayout_840dp_xxxhdpi_fitsSplitPaneAndMinTouchTargets() {
        verifyScreenLayout(
            maxExpectedWidthDp = 840f,
            routeInfo = AudioRouteInfo(AudioRouteType.WIRED, "Studio Monitors")
        )
    }

    @Test
    fun bluetoothRoute_displaysLatencyWarningRecommendingWired() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.BLUETOOTH, "Pixel Buds Pro"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("bluetooth_latency_warning").assertIsDisplayed()
        composeTestRule.onNodeWithText("100+ ms", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("wired", substring = true, ignoreCase = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_route_badge").assertIsDisplayed()
    }

    @Test
    fun wiredRoute_hidesBluetoothLatencyWarning() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Headphones"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("bluetooth_latency_warning").assertDoesNotExist()
        composeTestRule.onNodeWithTag("audio_route_badge").assertIsDisplayed()
    }

    private fun verifyScreenLayout(
        maxExpectedWidthDp: Float,
        routeInfo: AudioRouteInfo
    ) {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = routeInfo,
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("top_bar")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        composeTestRule.onNodeWithTag("top_bar_play_btn")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("settings_btn")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        val gridNode = composeTestRule.onNodeWithTag("pad_grid_4x4").assertIsDisplayed()
        val gridBounds = gridNode.getUnclippedBoundsInRoot()
        val gridWidth = (gridBounds.right - gridBounds.left).value
        val gridHeight = (gridBounds.bottom - gridBounds.top).value
        assertTrue("4x4 pad grid should be square (w=$gridWidth, h=$gridHeight)", abs(gridWidth - gridHeight) <= 1.5f)
        assertTrue("4x4 pad grid width ($gridWidth) must fit within $maxExpectedWidthDp", gridWidth <= maxExpectedWidthDp + 1f)

        composeTestRule.onNodeWithTag("pad_0")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pad_15")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun inlinePadEditor_switchesSampleAndMixEqViews_andShowsStretchAndBusControls() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Headphones"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Inline editor is visible above 4x4 grid by default on SAMPLE tab
        composeTestRule.onNodeWithTag("pad_inline_editor").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inline_stretch_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("inline_stretch_bars_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inline_mode_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("inline_tools_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        // Switch inline editor vertical tab to MIX (3-Band Parametric EQ + Bus Selector)
        composeTestRule.onNodeWithTag("inline_tab_mix")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("inline_eq_graph").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inline_eq_q_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inline_eq_enabled_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("inline_eq_reset_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("inline_bus_selector")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun mixerTab_displaysKoala10ChannelsAnd10Slots_andOpensFloatingSidechainPopup() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Headphones"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Switch to MIXER tab
        composeTestRule.onNodeWithTag("tab_mixer_mode")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("mixer_view").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mixer_cpu_label").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mixer_channel_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mixer_ch_header_0")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("mixer_mute_0")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("mixer_solo_0")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        // Check slot 1 (0) and scroll down to slot 10 (9) inside channel 1 strip
        composeTestRule.onNodeWithTag("mixer_slot_0_0")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("mixer_slot_0_9")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        // Scroll horizontally to verify rightmost MAIN master strip has LUFS, Phase meter & 10 mastering slots
        composeTestRule.onNodeWithTag("mixer_main_strip")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("mixer_main_lufs").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mixer_main_phase").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mixer_slot_10_0")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("mixer_slot_10_9")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("mixer_main_mute")
            .assertHeightIsAtLeast(48.dp)

        // Scroll horizontally back to CH 1, then vertically to slot 0 and pick SIDECHAIN plugin (id=11)
        composeTestRule.onNodeWithTag("mixer_channel_0")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("mixer_slot_0_0")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("plugin_pick_11").performClick()
        composeTestRule.waitForIdle()

        // Floating Koala-style Sidechain pop-up window opens automatically
        composeTestRule.onNodeWithTag("mixer_plugin_popup").assertIsDisplayed()
        composeTestRule.onNodeWithTag("popup_sidechain_body").assertIsDisplayed()
        composeTestRule.onNodeWithTag("popup_sc_visualizer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("popup_sc_mode_duck")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.onNodeWithTag("popup_sc_mode_mask")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.onNodeWithTag("popup_sc_mode_dual")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("popup_sc_source_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("popup_bypass_btn")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("popup_expand_btn")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.onNodeWithTag("popup_close_btn")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()

        // Pop-up closed; tapping loaded slot re-opens it, then Swap to Stereo Delay (id=6)
        composeTestRule.onNodeWithTag("mixer_plugin_popup").assertDoesNotExist()
        composeTestRule.onNodeWithTag("mixer_slot_0_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mixer_plugin_popup").assertIsDisplayed()
        composeTestRule.onNodeWithTag("popup_swap_btn")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("plugin_picker_list")
            .performScrollToNode(hasTestTag("plugin_pick_6"))
        composeTestRule.onNodeWithTag("plugin_pick_6").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("popup_generic_body").assertIsDisplayed()
    }

    @Test
    fun projectManager_roundTripsPadEqStretchAnd10x10MixerConfig() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val tempDir = java.io.File(context.cacheDir, "test_proj_${System.currentTimeMillis()}")
        try {
            val pad0 = com.example.project.PadProjectConfig(
                padIndex = 0,
                name = "BASS LOOP",
                isLoaded = true,
                mixerChannel = 2,
                stretchEnabled = true,
                stretchBeats = 8.0f,
                eq = com.example.project.PadEqConfig(
                    enabled = true,
                    lowFreq = 90f,
                    lowGainDb = 4.5f,
                    midFreq = 750f,
                    midGainDb = -3.0f,
                    midQ = 3.0f,
                    highFreq = 8200f,
                    highGainDb = 2.0f
                )
            )
            val ch2 = com.example.project.MixerChannelConfig(
                channelIndex = 2,
                volume = 0.72f,
                pan = -0.25f,
                mute = false,
                solo = true,
                slots = listOf(
                    com.example.project.MixerSlotConfig(
                        slotIndex = 4,
                        pluginType = 11, // SIDECHAIN (6 params: sens, depth, att, rel, mode, source)
                        bypassed = false,
                        params = listOf(0.6f, 0.8f, 0.2f, 0.45f, 1.0f, 11f / 26f)
                    )
                )
            )
            val saveRes = com.example.project.ProjectManager.saveProject(
                context = context,
                projectDir = tempDir,
                metadata = com.example.project.ProjectMetadata(name = "Mixer Test", bpm = 126f),
                pads = listOf(pad0),
                fxParams = emptyMap(),
                patterns = emptyMap(),
                mixerChannels = listOf(ch2)
            )
            assertTrue("Save project must succeed", saveRes.isSuccess)

            val loadRes = com.example.project.ProjectManager.loadProject(
                context = context,
                projectDir = tempDir,
                targetSampleRate = 48000,
                onProgress = { _, _ -> }
            )
            assertTrue("Load project must succeed", loadRes.isSuccess)
            val data = loadRes.getOrThrow()
            assertEquals(126f, data.metadata.bpm, 0.01f)
            val restoredPad = data.pads.first()
            assertEquals(2, restoredPad.mixerChannel)
            assertTrue(restoredPad.stretchEnabled)
            assertEquals(8.0f, restoredPad.stretchBeats, 0.01f)
            assertEquals(4.5f, restoredPad.eq.lowGainDb, 0.01f)
            assertEquals(3.0f, restoredPad.eq.midQ, 0.01f)

            val restoredCh = data.mixerChannels.first()
            assertEquals(2, restoredCh.channelIndex)
            assertEquals(0.72f, restoredCh.volume, 0.01f)
            assertEquals(-0.25f, restoredCh.pan, 0.01f)
            assertTrue(restoredCh.solo)
            assertEquals(1, restoredCh.slots.size)
            assertEquals(4, restoredCh.slots[0].slotIndex)
            assertEquals(11, restoredCh.slots[0].pluginType)
            assertEquals(6, restoredCh.slots[0].params.size)
            assertEquals(1.0f, restoredCh.slots[0].params[4], 0.01f)
            assertEquals(11f / 26f, restoredCh.slots[0].params[5], 0.01f)
        } finally {
            tempDir.deleteRecursively()
        }
        Unit
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h640dp-mdpi")
    fun sequenceTab_320dp_displaysCasinhaBlocks_andSquarePadGrid_with48dpTargets() {
        verifySequenceTabLayout()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
    fun sequenceTab_411dp_displaysCasinhaBlocks_andSquarePadGrid_with48dpTargets() {
        verifySequenceTabLayout()
    }

    private fun verifySequenceTabLayout() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Headphones"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Switch to SEQUENCE tab
        composeTestRule.onNodeWithTag("tab_sequencer")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sequencer_view").assertIsDisplayed()
        composeTestRule.onNodeWithTag("seq_btn_play").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("seq_btn_record").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("seq_btn_bpm").assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("seq_btn_metronome").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)

        // Verify "Casinha" Pattern Blocks bank shows blocks 0..7 with >= 48dp touch targets
        composeTestRule.onNodeWithTag("seq_pattern_bank").assertIsDisplayed()
        composeTestRule.onNodeWithTag("seq_pattern_block_0")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("seq_pattern_block_7")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        // Page right to blocks 8..15 and back
        composeTestRule.onNodeWithTag("seq_bank_next")
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("seq_pattern_block_8").assertIsDisplayed()
        composeTestRule.onNodeWithTag("seq_pattern_block_15").assertIsDisplayed()

        composeTestRule.onNodeWithTag("seq_bank_prev")
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("seq_pattern_block_0").assertIsDisplayed()

        // Koala quick bar & 4x4 square Pad Grid below
        composeTestRule.onNodeWithTag("seq_btn_piano_roll").assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("seq_btn_undo").assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("seq_btn_clear").assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("seq_btn_length").assertHeightIsAtLeast(48.dp)

        val gridNode = composeTestRule.onNodeWithTag("pad_grid_4x4").assertIsDisplayed()
        val gridBounds = gridNode.getUnclippedBoundsInRoot()
        val w = (gridBounds.right - gridBounds.left).value
        val h = (gridBounds.bottom - gridBounds.top).value
        assertTrue("Sequence PadGrid4x4 should be square (w=$w, h=$h)", abs(w - h) <= 1.5f)
    }

    @Test
    fun pianoRoll_contextBubble_flShift70_andUndoRedo_work() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Headphones"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Switch to SEQUENCE -> open Piano Roll
        composeTestRule.onNodeWithTag("tab_sequencer").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("seq_btn_piano_roll").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("piano_roll_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pr_track_label_0")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_btn_snap").assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_btn_undo").assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_btn_redo").assertHeightIsAtLeast(48.dp)

        // Tap existing default note at track 0, step 0 (center of (step 0..1, row 0))
        val density = composeTestRule.density
        val tapX = with(density) { 17.dp.toPx() }
        val tapY = with(density) { 24.dp.toPx() }
        composeTestRule.onNodeWithTag("pr_grid_canvas").performTouchInput {
            down(androidx.compose.ui.geometry.Offset(tapX, tapY))
            up()
        }
        composeTestRule.waitForIdle()

        // White Koala context bubble is removed; single tap must NOT auto-spawn floating menu
        composeTestRule.onNodeWithTag("pr_note_context_bubble").assertDoesNotExist()
        composeTestRule.onNodeWithTag("pr_floating_sel_menu").assertDoesNotExist()
        composeTestRule.onNodeWithTag("pr_btn_sel_menu").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pr_floating_sel_menu").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pr_sel_copy").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_ctx_legato").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_ctx_reverse").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_ctx_200").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_ctx_50").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_ctx_repeat").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)

        composeTestRule.onNodeWithTag("pr_tool_vel").assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pr_shift_velocity_strip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pr_shift_knob").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pr_shift_70_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("SHIFT +70%", substring = true).assertIsDisplayed()

        // Undo restores SHIFT 0%, Redo brings SHIFT +70% back
        composeTestRule.onNodeWithTag("pr_btn_undo").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("SHIFT 0%", substring = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("pr_btn_redo").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("SHIFT +70%", substring = true).assertIsDisplayed()

        // Repeat duplicates selected note cleanly
        composeTestRule.onNodeWithTag("pr_ctx_repeat").performClick()
        composeTestRule.waitForIdle()

        // Close Piano Roll
        composeTestRule.onNodeWithTag("pr_btn_close")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("piano_roll_dialog").assertDoesNotExist()
    }

    @Test
    fun projectManager_roundTripsPatternBank_withFlShift70_andDurationTicks() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val tempDir = java.io.File(context.cacheDir, "test_patbank_${System.currentTimeMillis()}")
        try {
            val bankSlot3 = com.example.project.PatternSlotConfig(
                index = 3,
                lengthSteps = 32,
                notes = listOf(
                    com.example.project.SequenceNote(
                        padIndex = 2,
                        tick = 4,
                        velocity = 0.82f,
                        shift = 0.70f,
                        durationTicks = 3
                    )
                )
            )
            val saveRes = com.example.project.ProjectManager.saveProject(
                context = context,
                projectDir = tempDir,
                metadata = com.example.project.ProjectMetadata(name = "Seq Bank Test", bpm = 110f),
                pads = emptyList(),
                fxParams = emptyMap(),
                patterns = emptyMap(),
                mixerChannels = emptyList(),
                patternBank = listOf(bankSlot3),
                activePatternIndex = 3
            )
            assertTrue("Save project must succeed", saveRes.isSuccess)

            val loadRes = com.example.project.ProjectManager.loadProject(
                context = context,
                projectDir = tempDir,
                targetSampleRate = 48000,
                onProgress = { _, _ -> }
            )
            assertTrue("Load project must succeed", loadRes.isSuccess)
            val data = loadRes.getOrThrow()
            assertEquals(3, data.activePatternIndex)
            assertEquals(1, data.patternBank.size)
            val restoredSlot = data.patternBank.first()
            assertEquals(3, restoredSlot.index)
            assertEquals(32, restoredSlot.lengthSteps)
            assertEquals(1, restoredSlot.notes.size)
            val n = restoredSlot.notes.first()
            assertEquals(2, n.padIndex)
            assertEquals(4, n.tick)
            assertEquals(0.82f, n.velocity, 0.01f)
            assertEquals(0.70f, n.shift, 0.01f)
            assertEquals(3, n.durationTicks)
        } finally {
            tempDir.deleteRecursively()
        }
        Unit
    }

    @Test
    fun firstStart_beginsWithEmptyPadsAndNoDemoNotes() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        com.example.project.ProjectManager.getDefaultProjectDir(context).deleteRecursively()

        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Headphones"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // No preloaded 808 demo kit on first start
        composeTestRule.onNodeWithText("808 KICK", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("PAD 01 EMPTY", substring = true).assertIsDisplayed()
    }

    @Test
    fun layoutEditMenu_swapsSampleLayoutOrder_andPersistsAcrossReopen() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = context.getSharedPreferences("padforge_layout", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        try {
            composeTestRule.setContent {
                PadSamplerTheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PadSamplerApp(
                            activity = null,
                            overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Headphones"),
                            autoStartEngine = false
                        )
                    }
                }
            }
            composeTestRule.waitForIdle()

            // Default order: editor above pads (pads_on_top == false)
            val editorBefore = composeTestRule.onNodeWithTag("pad_inline_editor").getUnclippedBoundsInRoot()
            val gridBefore = composeTestRule.onNodeWithTag("pad_grid_4x4").getUnclippedBoundsInRoot()
            assertTrue(
                "Editor (${editorBefore.top}) must initially be above PadGrid (${gridBefore.top})",
                editorBefore.top < gridBefore.top
            )

            // Open ⋮ menu -> "Edit Layout"
            composeTestRule.onNodeWithTag("top_bar_more_btn")
                .assertIsDisplayed()
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
                .performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Edit Layout").assertIsDisplayed()
            composeTestRule.onNodeWithTag("menu_edit_layout").performClick()
            composeTestRule.waitForIdle()

            // Verify menu item updates to "Done editing layout" and TROCAR button displays "EDITOR EM CIMA"
            composeTestRule.onNodeWithTag("btn_swap_sample_layout")
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
            composeTestRule.onNodeWithText("EDITOR EM CIMA").assertIsDisplayed()

            composeTestRule.onNodeWithTag("top_bar_more_btn").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Done editing layout").assertIsDisplayed()
            composeTestRule.onNodeWithTag("menu_edit_layout").performClick()
            composeTestRule.waitForIdle()
            // Re-enable layout edit mode to tap swap
            composeTestRule.onNodeWithTag("top_bar_more_btn").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_edit_layout").performClick()
            composeTestRule.waitForIdle()

            // Tap TROCAR -> label becomes "PADS EM CIMA", PadGrid moves above Editor, persisted to SharedPreferences
            composeTestRule.onNodeWithTag("btn_swap_sample_layout").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("PADS EM CIMA").assertIsDisplayed()
            val editorAfter = composeTestRule.onNodeWithTag("pad_inline_editor").getUnclippedBoundsInRoot()
            val gridAfter = composeTestRule.onNodeWithTag("pad_grid_4x4").getUnclippedBoundsInRoot()
            assertTrue(
                "PadGrid (${gridAfter.top}) must be above Editor (${editorAfter.top}) after swap",
                gridAfter.top < editorAfter.top
            )
            assertTrue("SharedPreferences pads_on_top should persist true", prefs.getBoolean("pads_on_top", false))
        } finally {
            prefs.edit().clear().commit()
        }
    }

    @Test
    fun pianoRoll_marqueeAndSelectAll_groupBar_freeSnap_dragAndMelodicScales_work() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Headphones"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tab_sequencer").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("seq_btn_piano_roll").performClick()
        composeTestRule.waitForIdle()

        val density = composeTestRule.density
        val stepPx = with(density) { 34.dp.toPx() }
        val rowPx = with(density) { 48.dp.toPx() }

        // Place note 1 at (row 0, col 1) and note 2 at (row 1, col 2)
        composeTestRule.onNodeWithTag("pr_grid_canvas").performTouchInput {
            down(androidx.compose.ui.geometry.Offset(stepPx * 1.5f, rowPx * 0.5f))
            up()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pr_grid_canvas").performTouchInput {
            down(androidx.compose.ui.geometry.Offset(stepPx * 2.5f, rowPx * 1.5f))
            up()
        }
        composeTestRule.waitForIdle()

        // Drag Note 1 from (row 0, col 1) -> (row 0, col 2) horizontally, then verify it can still be marquee-selected
        composeTestRule.onNodeWithTag("pr_grid_canvas").performTouchInput {
            down(androidx.compose.ui.geometry.Offset(stepPx * 1.5f, rowPx * 0.5f))
            moveTo(androidx.compose.ui.geometry.Offset(stepPx * 2.5f, rowPx * 0.5f))
            up()
        }
        composeTestRule.waitForIdle()

        // Press-and-hold + drag marquee from empty (row 0, col 0) across (0..stepPx*3.5, 0..rowPx*2) to select both notes
        composeTestRule.onNodeWithTag("pr_grid_canvas").performTouchInput {
            down(androidx.compose.ui.geometry.Offset(4f, 4f))
            advanceEventTime(550L)
            moveTo(androidx.compose.ui.geometry.Offset(stepPx * 3.5f, rowPx * 1.9f))
            up()
        }
        composeTestRule.waitForIdle()

        // Group Action Bar must appear with VOL-, VOL+, <<, >>, ENCAIXAR, X (>= 48dp touch targets)
        composeTestRule.onNodeWithTag("pr_group_action_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pr_grp_vol_down").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_grp_vol_up").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_grp_shift_left").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_grp_shift_right").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_grp_snap_fit").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_grp_clear_sel").assertIsDisplayed().assertHeightIsAtLeast(48.dp)

        // Open VEL strip then apply collective +70% ("2 NOTAS • SHIFT +70%")
        composeTestRule.onNodeWithTag("pr_tool_vel").assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pr_shift_70_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2 NOTAS • SHIFT +70%", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("pr_tool_vel").performClick()
        composeTestRule.waitForIdle()

        // Group clear & SEL ALL restores Group Bar
        composeTestRule.onNodeWithTag("pr_grp_clear_sel").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pr_group_action_bar").assertDoesNotExist()
        composeTestRule.onNodeWithTag("pr_btn_sel_all").assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pr_group_action_bar").assertIsDisplayed()

        // Trigger ENCAIXAR & VOL- then clear selection
        composeTestRule.onNodeWithTag("pr_grp_vol_down").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pr_grp_snap_fit").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pr_grp_clear_sel").performClick()
        composeTestRule.waitForIdle()

        // Switch SNAP to NONE and verify label
        composeTestRule.onNodeWithTag("pr_btn_snap").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pr_snap_opt_NONE").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("SNAP: NONE").assertIsDisplayed()

        // Toggle [🎹] Keyboard Mode -> Melodic Piano Roll with Scales (PENTATONIC MINOR)
        composeTestRule.onNodeWithTag("pr_btn_keyboard_mode")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pr_melodic_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pr_btn_scale").assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithText("PENT MIN", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("pr_piano_key_0").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun playStationBanks_andTimelineBeta_renderCleanlyAt320dp() {
        verifyPlayStationBanksAndTimeline()
    }

    @Test
    fun playStationBanks_andTimelineBeta_renderCleanlyAt411dp() {
        verifyPlayStationBanksAndTimeline()
    }

    private fun verifyPlayStationBanksAndTimeline() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Headphones"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // 4 PlayStation Bank Bar buttons (□, ×, ○, △) switch 4 x 16 = 64 pads cleanly
        composeTestRule.onNodeWithTag("pad_bank_bar").assertIsDisplayed()
        for (b in 0..3) {
            composeTestRule.onNodeWithTag("pad_bank_$b")
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
                .assertWidthIsAtLeast(48.dp)
        }
        composeTestRule.onNodeWithTag("pad_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pad_bank_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pad_16").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pad_31").assertIsDisplayed()

        // Switch to TIMELINE tab (replacing removed FX tab)
        composeTestRule.onNodeWithTag("tab_timeline")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("timeline_view").assertIsDisplayed()
        composeTestRule.onNodeWithTag("timeline_add_btn")
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("timeline_play_btn")
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun midiFileParser_parsesNotesAndSynthesizesPreview() {
        // Minimal SMF Format 0: MThd (ticks=480) + MTrk (Tempo 120 BPM + Kick C2 note on/off)
        val smf = byteArrayOf(
            // MThd
            0x4D, 0x54, 0x68, 0x64,
            0x00, 0x00, 0x00, 0x06,
            0x00, 0x00, 0x00, 0x01, 0x01, 0xE0.toByte(),
            // MTrk
            0x4D, 0x54, 0x72, 0x6B,
            0x00, 0x00, 0x00, 0x17,
            // Delta 0: Meta Tempo 500000 us/beat (0x07A120 = 120 BPM)
            0x00, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20,
            // Delta 0: Note On Ch 10 (0x99), Note 36 (Kick), Vel 100
            0x00, 0x99.toByte(), 36, 100,
            // Delta 240 (0x81 0x70): Note Off Ch 10
            0x81.toByte(), 0x70, 0x89.toByte(), 36, 0,
            // Delta 0: End of Track
            0x00, 0xFF.toByte(), 0x2F, 0x00
        )
        val parsed = MidiFileParser.parse(smf, "test_beat.mid").getOrThrow()
        assertEquals(120f, parsed.detectedBpm, 0.5f)
        assertTrue(parsed.notes.isNotEmpty())
        assertTrue(parsed.suggestedLengthSteps >= 16)
        assertEquals(0, parsed.notes.first().padIndex)
        val previewAudio = MidiFileParser.synthesizeMidiPreview(parsed, 48000)
        assertTrue(previewAudio.frames > 0)
        assertTrue(previewAudio.directBuffer.capacity() > 0)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun wp8ThemeSettings_browser_flTimeline_andRenderDialog_workAt320dp() {
        verifyNewWorkflows()
    }

    @Test
    fun wp8ThemeSettings_browser_flTimeline_andRenderDialog_workAt411dp() {
        verifyNewWorkflows()
    }

    private fun verifyNewWorkflows() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Studio"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // 1. Open Theme Settings (Windows Phone 8 Metro #1 + Retro Koala + Accent swatches)
        composeTestRule.onNodeWithTag("settings_btn")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("theme_option_wp8").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wp8_accent_magenta").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.onNodeWithTag("live_tiles_toggle").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("theme_option_bitwig").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("theme_option_retro").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("theme_option_wp8").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("settings_close_btn").assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()

        // 2. Navigate to Koala Local Media Browser Tab
        composeTestRule.onNodeWithTag("tab_browser")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_browser_view").assertIsDisplayed()
        composeTestRule.onNodeWithTag("browser_add_folder_btn").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("browser_preview_deck").assertIsDisplayed()
        composeTestRule.onNodeWithTag("browser_filter_midi").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()

        // 3. Navigate to FL Studio Timeline and open Koala Render/Export Dialog
        composeTestRule.onNodeWithTag("tab_timeline").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("timeline_view").assertIsDisplayed()
        composeTestRule.onNodeWithTag("timeline_snap_btn").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("timeline_add_pat_btn").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("timeline_render_btn").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("render_export_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("render_mode_timeline").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("render_mode_pattern").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("render_fmt_2").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.onNodeWithTag("render_start_btn").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("render_close_btn").assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()

        // 4. Navigate to final 6th Tab (DAW / MIXDOWN)
        composeTestRule.onNodeWithTag("tab_mixdown")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("studio_mixdown_tab").assertIsDisplayed()

        // FL Master Mixdown options (32f WAV, 512pt Sinc, 96kHz)
        composeTestRule.onNodeWithTag("daw_section_render").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mixdown_fmt_wav32f").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.onNodeWithTag("mixdown_sr_96000").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.onNodeWithTag("mixdown_interp_3").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.onNodeWithTag("mixdown_render_btn").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)

        // DAW Audio Engine / Buffer / Latency / Oversampling section
        composeTestRule.onNodeWithTag("daw_section_audio").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daw_buf_128").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.onNodeWithTag("daw_live_os_2").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()

        // Theme & Edit Layout controls moved into DAW / Mixdown tab
        composeTestRule.onNodeWithTag("daw_section_layout").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daw_edit_layout_toggle").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.onNodeWithTag("daw_swap_sample_order_btn").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.onNodeWithTag("daw_reset_layout_btn").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
    }

    @Test
    fun bitwigTheme_squareSliders_sliceTool_andTimelineAutomationEditor_work() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Studio"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Switch to Bitwig theme in Settings
        composeTestRule.onNodeWithTag("settings_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("theme_option_bitwig").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("settings_close_btn").performClick()
        composeTestRule.waitForIdle()

        // Verify square pad sliders in inline editor + 4 PlayStation symbol banks
        composeTestRule.onNodeWithTag("pad_inline_editor").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inline_knob_vol").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("inline_knob_pitch").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("inline_knob_pan").assertIsDisplayed().assertHeightIsAtLeast(48.dp)

        // Open Timeline -> activate Razor Slice tool -> add Automation Clip -> verify GRID/FREE curve editor
        composeTestRule.onNodeWithTag("tab_timeline").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("timeline_slice_tool_btn")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.onNodeWithTag("timeline_add_auto_btn")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Auto: MASTER VOLUME").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("timeline_automation_editor").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auto_editor_free_btn").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("auto_editor_grid_btn").assertIsDisplayed().performClick()
    }

    @Test
    fun projectManager_roundTripsTimelineAutomationClips() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val tempDir = java.io.File(context.cacheDir, "test_auto_${System.currentTimeMillis()}")
        try {
            val autoClip = com.example.project.TimelineAutomationClip(
                clipId = "auto-master-1",
                name = "MASTER VOL",
                laneIndex = 4,
                startBeat = 2.0f,
                lengthBeats = 8.0f,
                targetType = com.example.project.AutomationTargetType.GLOBAL_PARAM,
                targetParamId = NativeEngine.PARAM_MASTER_GAIN,
                minValue = 0f,
                maxValue = 1.5f,
                points = listOf(
                    com.example.project.AutomationPoint(0f, 0.2f),
                    com.example.project.AutomationPoint(4.0f, 0.9f),
                    com.example.project.AutomationPoint(8.0f, 0.4f)
                )
            )
            val saveRes = com.example.project.ProjectManager.saveProject(
                context = context,
                projectDir = tempDir,
                metadata = com.example.project.ProjectMetadata(name = "Auto Test", bpm = 128f),
                pads = emptyList(),
                fxParams = emptyMap(),
                patterns = emptyMap(),
                mixerChannels = emptyList(),
                timelineAutomationClips = listOf(autoClip)
            )
            assertTrue("Save project must succeed", saveRes.isSuccess)

            val loadRes = com.example.project.ProjectManager.loadProject(
                context = context,
                projectDir = tempDir,
                targetSampleRate = 48000,
                onProgress = { _, _ -> }
            )
            assertTrue("Load project must succeed", loadRes.isSuccess)
            val restored = loadRes.getOrThrow().timelineAutomationClips
            assertEquals(1, restored.size)
            assertEquals("auto-master-1", restored[0].clipId)
            assertEquals("MASTER VOL", restored[0].name)
            assertEquals(1.5f, restored[0].maxValue, 0.01f)
            assertEquals(3, restored[0].points.size)
            assertEquals(0.9f, restored[0].points[1].valueNorm, 0.01f)
        } finally {
            tempDir.deleteRecursively()
        }
        Unit
    }

    @Test
    fun darkHardwareSynthGlassTheme_projectsBank_andOfflineHq_work() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val slotsDir = java.io.File(context.filesDir, "projects/slots")
        slotsDir.deleteRecursively()
        try {
            composeTestRule.setContent {
                PadSamplerTheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PadSamplerApp(
                            activity = null,
                            overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Studio"),
                            autoStartEngine = false
                        )
                    }
                }
            }
            composeTestRule.waitForIdle()

            // Select DARK_HARDWARE_SYNTH glass theme in Settings
            composeTestRule.onNodeWithTag("settings_btn").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("theme_option_hardware_synth").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.onNodeWithTag("settings_close_btn").performClick()
            composeTestRule.waitForIdle()

            // Open Mixdown / Projects Tab
            composeTestRule.onNodeWithTag("tab_mixdown").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("projects_name_input").performScrollTo().performTextReplacement("GlassSynthBeat")
            composeTestRule.onNodeWithTag("projects_save_btn").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                composeTestRule.onAllNodes(hasTestTag("projects_list")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("projects_list").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("project_load_GlassSynthBeat").performScrollTo().assertIsDisplayed()

            // Toggle Max Plugins & High Quality Offline preset
            composeTestRule.onNodeWithTag("mixdown_quality_high_btn").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
            composeTestRule.onNodeWithTag("mixdown_max_plugins_toggle").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        } finally {
            slotsDir.deleteRecursively()
        }
    }

    @Test
    fun pianoRoll_floatingGlassMenu_andArpeggiatorUndoRedo_work() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Studio"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tab_sequencer").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("seq_btn_piano_roll").performClick()
        composeTestRule.waitForIdle()

        val density = composeTestRule.density
        val stepPx = with(density) { 34.dp.toPx() }
        val rowPx = with(density) { 48.dp.toPx() }

        // Place 2 notes and select all -> Floating dark glass menu appears
        composeTestRule.onNodeWithTag("pr_grid_canvas").performTouchInput {
            down(androidx.compose.ui.geometry.Offset(stepPx * 0.5f, rowPx * 0.5f))
            up()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pr_grid_canvas").performTouchInput {
            down(androidx.compose.ui.geometry.Offset(stepPx * 2.5f, rowPx * 1.5f))
            up()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("pr_btn_sel_all").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("pr_floating_sel_menu").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pr_sel_copy").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pr_sel_arp").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()

        // Configure Arp and commit, then Undo
        composeTestRule.onNodeWithTag("pr_arp_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pr_arp_dir_up_down").performClick()
        composeTestRule.onNodeWithTag("pr_arp_oct_2").performClick()
        composeTestRule.onNodeWithTag("pr_arp_commit_btn").assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("pr_arp_panel").assertDoesNotExist()
        composeTestRule.onNodeWithTag("pr_btn_undo").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pr_btn_redo").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun padCornerGearPopup_andMidiKeyboardGridMode_work() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Studio"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Tap Corner Gear icon on Pad 0 -> opens dark glass popup with Clone / Piano / Remove / Delete
        composeTestRule.onNodeWithTag("pad_gear_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pad_gear_menu").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pad_gear_clone").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pad_gear_remove_audio").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pad_gear_delete").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pad_gear_piano").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()

        // 4x4 Pad Grid transforms into 16-pad scale-mapped MIDI Keyboard
        composeTestRule.onNodeWithTag("pad_midi_kbd_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pad_kbd_root_btn").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pad_kbd_scale_btn").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pad_kbd_key_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pad_kbd_key_15").assertIsDisplayed()

        // Exit MIDI Keyboard mode back to standard 4x4 pads
        composeTestRule.onNodeWithTag("pad_kbd_exit_btn").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pad_midi_kbd_bar").assertDoesNotExist()
        composeTestRule.onNodeWithTag("pad_0").assertIsDisplayed()
    }

    @Test
    fun masterRecorder_buttonOpensConfigDialog_startsAndExports() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Studio"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tab_sequencer").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("seq_btn_master_rec").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("master_rec_config_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("master_rec_cfg_bus").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("master_rec_cfg_pads").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("master_rec_cfg_midi").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("master_rec_cfg_auto").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("master_rec_cfg_quantize").assertIsDisplayed().assertHeightIsAtLeast(48.dp)

        composeTestRule.onNodeWithTag("master_rec_start_btn").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("master_rec_config_dialog").assertDoesNotExist()
        composeTestRule.onNodeWithText("EXPORT").assertIsDisplayed()

        composeTestRule.onNodeWithTag("seq_btn_master_rec").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("M-REC").assertIsDisplayed()
    }

    @Test
    fun patternLongPress_showsRawWithFxAndConsolidatePopup() {
        composeTestRule.setContent {
            PadSamplerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PadSamplerApp(
                        activity = null,
                        overrideRouteInfo = AudioRouteInfo(AudioRouteType.WIRED, "Wired Studio"),
                        autoStartEngine = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tab_sequencer").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("seq_pattern_block_0").performTouchInput {
            down(center)
            advanceEventTime(600L)
            up()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("seq_ctx_render_raw").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("seq_ctx_render_fx").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("seq_ctx_consolidate_pad").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("pat_consolidate_popup").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pat_consolidate_raw").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("pat_consolidate_fx").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("pat_consolidate_popup").assertDoesNotExist()
    }
}
