cmake_minimum_required(VERSION 3.22.1)
project(endfield_fps LANGUAGES C CXX)

set(CMAKE_C_STANDARD 17)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(XDL_SOURCES
    third/xdl/xdl.c
    third/xdl/xdl_iterate.c
    third/xdl/xdl_linker.c
    third/xdl/xdl_lzma.c
    third/xdl/xdl_util.c
)

add_library(endfield_fps SHARED
    ${XDL_SOURCES}
    unity_engine.cpp
    fps_unlocker.cpp
    jni_entry.cpp
)

target_include_directories(endfield_fps PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/third/xdl
)

target_compile_options(endfield_fps PRIVATE
    -O2
    -fvisibility=hidden
    -ffunction-sections
    -fdata-sections
    $<$<COMPILE_LANGUAGE:CXX>:-fno-exceptions -fno-rtti>
)

target_link_options(endfield_fps PRIVATE
    -nostdlib++
    -Wl,--gc-sections
    -Wl,-z,max-page-size=16384
)

find_library(log-lib log)
target_link_libraries(endfield_fps PRIVATE ${log-lib} dl m)
