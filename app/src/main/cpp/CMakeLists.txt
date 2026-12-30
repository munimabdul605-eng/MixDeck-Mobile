cmake_minimum_required(VERSION 3.22.1)

project("mixdeck_audio")

add_library(mixdeck_audio SHARED
    AudioEngine.cpp
    jni_bridge.cpp
)

find_package(oboe REQUIRED CONFIG)

target_include_directories(mixdeck_audio PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

target_compile_options(mixdeck_audio PRIVATE
    -std=c++17
    -O3
    -Wall
)

target_link_options(mixdeck_audio PRIVATE
    "-Wl,-z,max-page-size=16384"
)

target_link_libraries(mixdeck_audio
    oboe::oboe
    log
    android
)
