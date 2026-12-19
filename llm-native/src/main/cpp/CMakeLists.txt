cmake_minimum_required(VERSION 3.22.1)
project("cairn_llm")

# llama.cpp sera intégré ici. Pour l'instant, stub JNI.
add_library(cairn_llm SHARED
    cairn_llm_jni.cpp
)

target_compile_options(cairn_llm PRIVATE
    -O3
    -ffast-math
)

find_library(log-lib log)
target_link_libraries(cairn_llm
    ${log-lib}
)
