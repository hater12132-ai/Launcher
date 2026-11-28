cmake_minimum_required(VERSION 3.22.1)

project("shin")

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Stub pairipcore (unpaircore) — replaces Google's libpairipcore.so which
# aborts with "RegisterNatives received NULL jclass" outside the official
# com.mojang.minecraftpe process.
add_subdirectory(unpaircore)

add_library(shin SHARED
        NativeLoader.cpp
        ModLoader.cpp
        GotHook.cpp
        MemScan.cpp)

target_include_directories(shin PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
target_link_libraries(shin android log dl)
