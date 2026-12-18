#!/bin/sh
set -eu
cd "$(dirname "$0")"
if [ "$(uname -s)" = Linux ] && [ "$(locale charmap)" != UTF-8 ]; then
    export LC_ALL=C.UTF-8
fi
case "${1:-run}" in
  run|run-only) task=run;;
  build) task=build;;
  test) task=test;;
  gui) task=fxSmoke;;
  editor-gui) task=editorSmoke;;
  *) echo 'Usage: ./run.sh [run|build|test|gui|editor-gui]' >&2; exit 2;;
esac
exec ./gradlew "$task"
