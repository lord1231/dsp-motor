cmake_minimum_required(VERSION 3.22.1)
project(dsp_motor_spatial LANGUAGES CXX)
add_library(dsp_motor SHARED
    spatial/hrtf_engine.cpp
    spatial/jni_spatial.cpp
)
target_compile_features(dsp_motor PRIVATE cxx_std_17)
target_compile_options(dsp_motor PRIVATE -O3 -Wall -Wextra -Werror)
target_include_directories(dsp_motor PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
find_library(log-lib log)
target_link_libraries(dsp_motor PRIVATE ${log-lib})
