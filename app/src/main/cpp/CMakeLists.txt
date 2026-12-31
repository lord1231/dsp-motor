cmake_minimum_required(VERSION 3.22.1)
project(dsp_motor_spatial LANGUAGES C CXX)

include(FetchContent)

# libmysofa reads AES69 SOFA files and performs spherical-neighbour
# interpolation and sample-rate conversion. Tests in the dependency are
# disabled; only its small static reader is linked into the app.
set(BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(BUILD_STATIC_LIBS ON CACHE BOOL "" FORCE)

FetchContent_Declare(
    libmysofa
    GIT_REPOSITORY https://github.com/hoene/libmysofa.git
    GIT_TAG v1.3.5
    GIT_SHALLOW TRUE
)
FetchContent_MakeAvailable(libmysofa)

if(TARGET mysofa-static)
    set_target_properties(mysofa-static PROPERTIES POSITION_INDEPENDENT_CODE ON)
endif()

set(HRTF_ENGINE_SOURCES
    spatial/hrtf_engine.cpp
)

if(ANDROID)
    add_library(dsp_motor_spatial SHARED
        ${HRTF_ENGINE_SOURCES}
        spatial/jni_spatial.cpp
    )
    target_include_directories(dsp_motor_spatial PRIVATE
        ${libmysofa_SOURCE_DIR}/src/hrtf
        ${libmysofa_BINARY_DIR}/src/hrtf
        ${libmysofa_BINARY_DIR}/src
    )
    target_compile_features(dsp_motor_spatial PRIVATE cxx_std_17)
    target_compile_options(dsp_motor_spatial PRIVATE -O3 -Wall -Wextra)
    target_link_libraries(dsp_motor_spatial PRIVATE mysofa-static z log)
    # 16 KB bellek sayfalı cihazlar için hizalama
    target_link_options(dsp_motor_spatial PRIVATE "-Wl,-z,max-page-size=16384")

    # Oynatıcının DSP zinciri
    add_library(dsp_motor_chain SHARED jni_chain.cpp)
    target_compile_features(dsp_motor_chain PRIVATE cxx_std_17)
    target_compile_options(dsp_motor_chain PRIVATE -O3 -Wall -Wextra)
    target_link_options(dsp_motor_chain PRIVATE "-Wl,-z,max-page-size=16384")
else()
    option(DSP_MOTOR_BUILD_TESTS "Build host-side HRTF tests" OFF)
    if(DSP_MOTOR_BUILD_TESTS)
        enable_testing()
        add_executable(hrtf_engine_test
            ${HRTF_ENGINE_SOURCES}
            ../../test/cpp/test_hrtf_engine.cpp
        )
        target_include_directories(hrtf_engine_test PRIVATE
            ${CMAKE_CURRENT_SOURCE_DIR}
            ${libmysofa_SOURCE_DIR}/src/hrtf
            ${libmysofa_BINARY_DIR}/src/hrtf
            ${libmysofa_BINARY_DIR}/src
        )
        target_compile_features(hrtf_engine_test PRIVATE cxx_std_17)
        target_compile_options(hrtf_engine_test PRIVATE -O2 -Wall -Wextra -Werror)
        target_link_libraries(hrtf_engine_test PRIVATE mysofa-static)
        add_test(
            NAME hrtf_engine_test
            COMMAND hrtf_engine_test
                ${CMAKE_CURRENT_SOURCE_DIR}/../assets/hrtf/mit_kemar_normal_pinna.sofa
        )
    endif()
endif()
