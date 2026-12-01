cmake_minimum_required(VERSION 3.22.1)
project(reheinz338 LANGUAGES CXX)
set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

find_package(oboe REQUIRED CONFIG)

add_library(reheinz338 SHARED jni.cpp)
target_include_directories(reheinz338 PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/../../../../engine)
target_link_libraries(reheinz338 oboe::oboe log android)
