//! Unified C ABI & Android JNI bridge crate for Zampler's Rust layers.
//!
//! All `#[no_mangle] pub extern "C"` symbols from `zampler-control`,
//! `zampler-sampler`, and `zampler-dsp` are linked into this artifact
//! (`libzampler_ffi.a` / `libzampler_ffi.so`).

pub use zampler_control::ffi::*;
pub use zampler_dsp::ffi::*;
pub use zampler_recorder::ffi::*;
pub use zampler_sampler::ffi::*;

/// ABI compatibility version checked by C++ `RustEngineAdapter` on startup.
pub const ZAMPLER_RUST_ABI_VERSION: u32 = 3;

#[no_mangle]
pub extern "C" fn zampler_rust_abi_version() -> u32 {
    ZAMPLER_RUST_ABI_VERSION
}

// Optional minimal Android JNI entry points (mirroring `NativeEngine.kt` package `com.example`).
// Kept dependency-free (no `jni` crate required) so offline builds never need crates.io.
#[cfg(target_os = "android")]
#[no_mangle]
pub extern "C" fn Java_com_example_NativeEngine_nativeRustAbiVersion(
    _env: *mut core::ffi::c_void,
    _thiz: *mut core::ffi::c_void,
) -> i32 {
    ZAMPLER_RUST_ABI_VERSION as i32
}
