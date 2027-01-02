cmake_minimum_required(VERSION 3.20)
project(lemuroid_frontend_desktop C)
set(CMAKE_C_STANDARD 11)

add_executable(lemuroid-frontend src/main.c)
add_library(test_core SHARED testcore/test_core.c)

if(WIN32)
  # Cores are .dll, host uses LoadLibraryA; no extra libs needed.
else()
  target_link_libraries(lemuroid-frontend PRIVATE dl)
  target_link_libraries(test_core PRIVATE m)
endif()

# Phase 1 (GUI) adds SDL3 here for window/render/audio/gamepad on both OSes:
#   find_package(SDL3 REQUIRED) / FetchContent SDL, link SDL3::SDL3.
