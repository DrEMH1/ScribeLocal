cmake_minimum_required(VERSION 3.22.1)
project(scribe_llama LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(THIRD_PARTY ${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party)

if(NOT EXISTS "${THIRD_PARTY}/llama.cpp/CMakeLists.txt")
    message(FATAL_ERROR "llama.cpp submodule missing. Run: git submodule update --init third_party/llama.cpp")
endif()

set(CMAKE_C_VISIBILITY_PRESET hidden)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)
set(CMAKE_VISIBILITY_INLINES_HIDDEN ON)

set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON ON CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)

add_subdirectory(${THIRD_PARTY}/llama.cpp llama_build EXCLUDE_FROM_ALL)

add_library(scribe_llama SHARED
    llama_jni.cpp
)

target_include_directories(scribe_llama PRIVATE
    ${THIRD_PARTY}/llama.cpp/include
    ${THIRD_PARTY}/llama.cpp/ggml/include
    ${THIRD_PARTY}/llama.cpp/common
)

target_link_libraries(scribe_llama PRIVATE
    llama
    common
    android
    log
)
