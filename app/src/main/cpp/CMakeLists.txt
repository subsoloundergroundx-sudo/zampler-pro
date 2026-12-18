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

target_link_libraries(padengine PRIVATE
    oboe::oboe
    log
    android
)
