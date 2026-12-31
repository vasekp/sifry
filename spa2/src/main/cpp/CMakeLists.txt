cmake_minimum_required(VERSION 3.4.1)

project(SPA2)

add_library( regrep
             SHARED
             regrep.c )

file(GLOB pcre_sources "pcre-mini/*.c")

include_directories(
            .
            pcre-mini/
            pcre-mini/sljit/ )

add_definitions(-DHAVE_CONFIG_H -DPCRE_STATIC -DSLJIT_CONFIG_AUTO)

add_library( pcre-mini
             STATIC
             ${pcre_sources}
             pcre-mini/sljit/sljitLir.c )

find_library(android-lib android)
# zlib reads the downloaded (gzip) dictionary
find_library(z-lib z)

target_link_libraries( regrep
                       pcre-mini
                       ${android-lib}
                       ${z-lib} )
