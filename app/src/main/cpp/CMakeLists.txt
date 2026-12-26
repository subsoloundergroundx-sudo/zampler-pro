cmake_minimum_required(VERSION 3.22.1)
project(padengine)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

find_package(oboe REQUIRED CONFIG)

add_library(padengine SHARED
    engine.cpp
    jni_bridge.cpp
)

target_include_directories(padengine PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

target_compile_options(padengine PRIVATE
    -O3
    -ffast-math
)

option(ENABLE_RUST_BRIDGE "Link prebuilt Rust libzampler_ffi.a" OFF)
if(ENABLE_RUST_BRIDGE)
    set(RUST_LIB_PATH "${CMAKE_CURRENT_SOURCE_DIR}/../../../../rust/target/aarch64-linux-android/release/libzampler_ffi.a")
    if(EXISTS "${RUST_LIB_PATH}")
        target_compile_definitions(padengine PRIVATE ZAMPLER_USE_RUST_CORE=1)
        target_link_libraries(padengine PRIVATE "${RUST_LIB_PATH}")
    else()
        message(FATAL_ERROR "ENABLE_RUST_BRIDGE=ON but ${RUST_LIB_PATH} was not found. Build with cargo-ndk first.")
    endif()
endif()

target_link_libraries(padengine PRIVATE
    oboe::oboe
    log
    android
)
