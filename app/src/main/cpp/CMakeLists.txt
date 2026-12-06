cmake_minimum_required(VERSION 3.22.1)
project("vphone_native_engine")

add_library(
    vphone_native_engine
    SHARED
    vphone_native_engine.cpp
)

find_library(
    log-lib
    log
)

target_link_libraries(
    vphone_native_engine
    ${log-lib}
)
