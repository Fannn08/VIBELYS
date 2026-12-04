# native halves of the Audio Lab (ported from the Zlys source): the Stage room and the mixer (buses, effects, loudness, liveprog via jamesdsp's eel2)
cmake_minimum_required(VERSION 3.22.1)
project(vibelysaudio LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(zlysstage SHARED stage/splitter.cpp stage/hrtf.cpp stage/tail.cpp stage/engine.cpp stage/stage_jni.cpp)
target_compile_options(zlysstage PRIVATE -O3 -ffp-contract=fast -Wall -fvisibility=hidden)
target_link_options(zlysstage PRIVATE "-Wl,-z,max-page-size=16384")

file(GLOB_RECURSE EEL2_SOURCES CONFIGURE_DEPENDS third_party/jamesdsp_eel2/*.c)
add_library(jamesdsp_eel2 STATIC ${EEL2_SOURCES})
target_include_directories(jamesdsp_eel2 PUBLIC third_party/jamesdsp_eel2)
# the sandbox leaves out eel's file, folder, thread and sleep builtins, so a downloaded script can only work on audio
target_compile_definitions(jamesdsp_eel2 PUBLIC CUSTOM_CMD ZLYS_EEL_SANDBOX)
target_compile_options(jamesdsp_eel2 PRIVATE -std=gnu11 -O2 -w -fPIC -fvisibility=hidden
    -Wno-error=implicit-function-declaration -Wno-error=int-conversion -Wno-error=incompatible-pointer-types -Wno-error=implicit-int)

add_library(zlysfx SHARED
    fx/engine.cpp fx/engine_build.cpp fx/model.cpp fx/liveprog.cpp fx/native_plugin.cpp fx/tail.cpp fx/fx_jni.cpp
    fx/plugins/builtin.cpp fx/reverb/progenitor.cpp)
target_include_directories(zlysfx PRIVATE fx native_api)
target_compile_options(zlysfx PRIVATE -O3 -ffp-contract=fast -Wall -fvisibility=hidden)
target_link_libraries(zlysfx jamesdsp_eel2 log dl)
target_link_options(zlysfx PRIVATE "-Wl,-z,max-page-size=16384")
