cmake_minimum_required(VERSION 3.22.1)
project(scribe_whisper LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(THIRD_PARTY ${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party)

if(NOT EXISTS "${THIRD_PARTY}/whisper.cpp/CMakeLists.txt")
    message(FATAL_ERROR "whisper.cpp submodule missing. Run: git submodule update --init third_party/whisper.cpp")
endif()

set(CMAKE_C_VISIBILITY_PRESET hidden)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)
set(CMAKE_VISIBILITY_INLINES_HIDDEN ON)

set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)

add_subdirectory(${THIRD_PARTY}/whisper.cpp whisper_build EXCLUDE_FROM_ALL)

add_library(scribe_whisper SHARED
    whisper_jni.cpp
)

target_include_directories(scribe_whisper PRIVATE
    ${THIRD_PARTY}/whisper.cpp/include
    ${THIRD_PARTY}/whisper.cpp/ggml/include
)

target_link_libraries(scribe_whisper PRIVATE
    whisper
    android
    log
)
