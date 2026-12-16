"""Append an experimental JNI target to the pinned upstream CLI CMake project."""
import pathlib
import sys

root = pathlib.Path(sys.argv[1]).resolve()
cli = root / "examples/cli/CMakeLists.txt"
bridge = pathlib.Path(sys.argv[2]).resolve()
assert bridge.is_file()
original = cli.read_text()
marker = "# KARMA unified JNI probe"
if marker in original:
    raise SystemExit("Use a clean upstream checkout")
assert "add_executable(${TARGET}" in original
assert "target_link_libraries(${TARGET}" in original
with cli.open("a") as out:
    out.write(f'''
{marker}
get_target_property(KARMA_CLI_SOURCES sd-cli SOURCES)
get_target_property(KARMA_CLI_LINKS sd-cli LINK_LIBRARIES)
get_target_property(KARMA_CLI_INCLUDES sd-cli INCLUDE_DIRECTORIES)
add_library(karma_unified_jni SHARED ${{KARMA_CLI_SOURCES}} "{bridge.as_posix()}")
target_include_directories(karma_unified_jni PRIVATE ${{KARMA_CLI_INCLUDES}})
target_link_libraries(karma_unified_jni PRIVATE ${{KARMA_CLI_LINKS}} log)
target_compile_features(karma_unified_jni PRIVATE cxx_std_17)
target_compile_definitions(karma_unified_jni PRIVATE main=karma_unified_cli_main)
target_link_options(karma_unified_jni PRIVATE "-Wl,-z,max-page-size=16384")
''')
