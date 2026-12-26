# Zampler Rust Migration Guide

This workspace migrates control/transport/state, sampler/waveform analysis, and offline/modular DSP processing to Rust while keeping the C++ Oboe core audio engine (`padengine`) intact.

## Status in This Build Environment
`rustc` / `cargo` / `rustup` are **not installed** in the cloud Android build container, so:
- All Rust crates compile-target standard Rust 2021 with zero external crates.io dependencies.
- `ENABLE_RUST_BRIDGE` defaults to `OFF` in `app/src/main/cpp/CMakeLists.txt` so Gradle builds continue to pass without a prebuilt `libzampler_ffi.a`.

## Missing / Unmatched C++ Structs Identified Before Migration
Before assuming field names, the audit of `engine.h`, `dsp_modules.h`, and `ProjectModel.kt` found:
1. **No dedicated `TransportSnapshot` or `TimingConfig` C++ struct** — fields are currently scattered atomics (`bpm_`, `swing_`, `patternLength_`, `timelineSongMode_`, `timelineLoopEnabled_`, `timelineLoopEndBeat_`, `liveOversampling_`) inside `AudioEngine`.
2. **No C++ `LayoutEditorState` / `ModularPanelSpec` struct** — layout editor state exists only in Kotlin (`ModularLayoutEditor.kt`).
3. **No C++ `SamplerZone` / `SliceMarker` struct** — `PadConfig` in `engine.h:199` stores only a single flat `startFrame` / `endFrame` pair.
4. **No C++ `StretchPlan` / `SmartStretchMode` enum** — stretch modes exist only in Kotlin (`PadInlineEditor.kt:99`).
5. **No C++ `RenderExportConfig` / `RenderError` struct** — `AudioEngine::renderOfflineToFileEx` takes 12 raw scalar arguments and returns `bool`.
6. **Legacy duplicate headers exist** (`AudioEngine.h` vs `engine.h`, `DspEffects.h` vs `dsp_modules.h`); this migration targets the active `engine.h` / `dsp_modules.h` ABI.
7. **MP3 encoding (`mp3_encoder.h`)** remains in C++ for now; `zampler-dsp` validates and exports WAV 16/24/32f with TPDF dither and explicitly returns `DspError::InvalidFormat` for MP3 IDs.

## Build & Run Tests Locally (when Rust toolchain is installed)
```bash
cd rust
cargo test --workspace
rustup target add aarch64-linux-android
cargo install cargo-ndk
cargo ndk -t arm64-v8a build --release -p zampler-ffi
```

Then enable the bridge in `app/build.gradle.kts`:
```kotlin
arguments.add("-DENABLE_RUST_BRIDGE=ON")
```

## C++ Wiring Checklist
1. Hold a `zampler::RustEngineAdapter rustAdapter_;` member inside `AudioEngine` (behind `#if defined(ZAMPLER_USE_RUST_CORE)`).
2. In `AudioEngine::initEngine()`, assert `rustAdapter_.isAbiCompatible()`.
3. At the top of `AudioEngine::onAudioReady()`, read `ZTransportSnapshot` via `rustAdapter_.readTransportSnapshotRt(snap)` and drain `ZRtCommand` via `rustAdapter_.popCommandRt(cmd)` capped at `MAX_COMMANDS_PER_BLOCK` (zero locks, zero heap alloc).
4. Route `getWaveformPeaks` and `findZeroCrossing` / `normalize` / `reverse` / `fade` to `zsamp_*` using existing reusable `SampleData` buffers.
5. Route `renderOfflineToFileEx` WAV outputs through `rustAdapter_.mixdownAndExportWav(...)`, wire `cancelOfflineRender()` to `rustAdapter_.cancelExport()`, and poll `rustAdapter_.exportProgress()` for UI progress bars.
6. Verify `compile_applet` / `./gradlew assembleDebug` and confirm zero mutexes or `malloc`/`new` calls on the audio thread.

## B0–B8 Clean-Room Engine Crates (Step 1 of 4)
Added alongside the Zampler Android crates (without altering C++ Oboe or Kotlin UI):
- `crates/engine-abi`: pure `#![no_std]` `#[repr(C)]` layouts (`Cmd` 64 B aligned, `Handle`, `PadParams`, `SeqEvent`, `PatternBankHeader`, `Snapshot` 456 B, `SpscRingHeader` 128 B), constants (`ABI_VERSION = 1`, `MAX_VOICES = 64`, `TAIL_VOICES = 8`, `MAX_PADS = 128`, `MAX_BUFFERS = 512`, `MAX_PENDING = 1024`, `RING_SLOTS = 1024`, `CHUNK_FRAMES = 16_384`), compile-time size/align assertions, and `core::mem::offset_of!` TypeScript offset table (`ts_offsets.rs`).
- `crates/engine-core`: `#![no_std]` + `alloc` real-time core (`ring`, `buffer`, `voice`, `sequencer`, `capture`, `dsp`, `engine`) allocating strictly inside `Engine::new()`, with zero locks/I/O/alloc in `render()` and native B8 unit tests (`clean_slate_renders_exact_zero`, `block_size_invariance_32_128_511_2048`, `hostile_inputs_and_stale_handles_never_trap`, `choke_and_voice_steal_stay_finite_and_use_tail_slots`, `skipback_counter_signal_has_no_gap_or_repeat`, `sequencer_timing_and_tempo_rebase_do_not_jump`).

### Explicitly Labeled Stubs & Not Yet Built
- **Toolchain gap:** `rustc` / `cargo` / `rustup` are not installed in this container, so native `cargo test -p engine-abi -p engine-core` and `.wasm` builds have **not** been executed here yet.
- **Step 2 (pending):** `crates/engine-wasm` (raw `extern "C"` exports, no `wasm-bindgen`), `web/public/engine.worklet.js`, and shared-memory `op::BULK_COPY` staging handler (currently a labeled `STUB` in `engine.rs`).
- **Step 3 (pending):** Worker streaming span emission for `REC_ARM` / `RECORDING` (state machine & preroll implemented; labeled `STUB` in `capture.rs`), plus Tier 2 `SharedArrayBuffer` transport.
- **Step 4 (pending):** `crates/worker-dsp` (decode/resample/peaks/WSOLA/PhaseVocoder/WAV), offline export, OPFS autosave, and render Worker.

### Run Step 1 Tests Locally / in CI
```bash
cd app/rust
cargo test -p engine-abi -p engine-core
```

