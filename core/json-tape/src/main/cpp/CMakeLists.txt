cmake_minimum_required(VERSION 3.22)
project(simdjson_tape CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(simdjson_tape SHARED tape_jni.cpp simdjson/src/simdjson.cpp)

target_include_directories(simdjson_tape PRIVATE simdjson/include simdjson/src)

# the whole point is one bulk transfer, so nothing but the jni entry points may leak
target_compile_options(simdjson_tape PRIVATE -fvisibility=hidden -fvisibility-inlines-hidden -ffunction-sections -fdata-sections -Os)
target_link_options(simdjson_tape PRIVATE -Wl,--gc-sections)

if (ANDROID)
    # android 16 target needs 16kb page alignment
    target_link_options(simdjson_tape PRIVATE -Wl,-z,max-page-size=16384)
    target_link_libraries(simdjson_tape log)
else ()
    # host build, only used by the unit tests
    find_package(JNI REQUIRED)
    target_include_directories(simdjson_tape PRIVATE ${JNI_INCLUDE_DIRS})
endif ()
