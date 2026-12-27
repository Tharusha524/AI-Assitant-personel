cmake_minimum_required(VERSION 3.22.1)
project("lifepilot_llm" LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# llama.cpp (MIT), pinned as a git submodule in third_party/llama.cpp.
# The CPU code is built in several variants (plain ARMv8, dot product, i8mm, ...) and the
# fastest one the phone supports is chosen when the app runs (GGML_BACKEND_DL).
set(LLAMA_SRC ${CMAKE_CURRENT_LIST_DIR}/../../../../../third_party/llama.cpp)
add_subdirectory(${LLAMA_SRC} build-llama)

add_library(lifepilot_llm SHARED lifepilot_llm.cpp)

target_include_directories(lifepilot_llm PRIVATE
        ${LLAMA_SRC}/include
        ${LLAMA_SRC}/common
        ${LLAMA_SRC}/ggml/include)

target_link_libraries(lifepilot_llm llama llama-common android log)

# whisper.cpp (MIT), pinned as a git submodule in third_party/whisper.cpp. Only its model code
# is built here, against llama.cpp's ggml above, so the app carries one copy of ggml and
# speech recognition uses the same fast CPU variant as the text model.
set(WHISPER_SRC ${CMAKE_CURRENT_LIST_DIR}/../../../../../third_party/whisper.cpp)

add_library(lifepilot_whisper SHARED
        lifepilot_whisper.cpp
        ${WHISPER_SRC}/src/whisper.cpp
        ${WHISPER_SRC}/src/aneforge/whisper-aneforge.cpp)

target_include_directories(lifepilot_whisper PRIVATE
        ${WHISPER_SRC}/include
        ${WHISPER_SRC}/src
        ${LLAMA_SRC}/ggml/include)

# whisper.cpp reads its version from its own CMake; the value is only printed.
target_compile_definitions(lifepilot_whisper PRIVATE WHISPER_VERSION="whisper.cpp")

target_link_libraries(lifepilot_whisper ggml android log)
