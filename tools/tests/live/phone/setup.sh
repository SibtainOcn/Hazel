#!/usr/bin/env bash
# Copies the live scripts to a connected phone and runs them with the runtimes of the installed
# Hazel (GitHub build), from /data/local/tmp/hzlive. Run from the repository root (Git Bash or Linux):
#   tools/tests/live/phone/setup.sh          set up and start every script in the background
#   tools/tests/live/phone/setup.sh status   show the results so far
#   tools/tests/live/phone/setup.sh clean    delete everything it put on the phone
set -euo pipefail
export MSYS_NO_PATHCONV=1
T=/data/local/tmp/hzlive
case "${1:-run}" in
  status) adb shell cat $T/logs/summary.txt; exit ;;
  clean)
    adb shell "for p in \$(ps -A -o PID,USER,ARGS | grep -E '[h]z[l]ive|lib(python|ffmpeg|ffprobe|deno|qjs)\.so' | awk '\$2 == \"shell\" {print \$1}'); do kill \$p; done"
    adb shell rm -rf $T
    exit ;;
esac

N="$(adb shell pm path com.hazel.android | head -1 | sed 's/package://; s|/base.apk||' | tr -d '\r')/lib/arm64"
adb shell ls "$N/libpython.so" > /dev/null
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
PY="$(command -v python3 || command -v python)"
"$PY" - "$work/ytdlp_pkg" <<'EOF'
import sys, zipfile, pathlib
out = pathlib.Path(sys.argv[1])
zipfile.ZipFile("app/src/main/res/raw/ytdlp").extractall(out)
(out / "yt_dlp" / "__main__.py").write_text("import sys, yt_dlp" + chr(10) + "sys.exit(yt_dlp.main())" + chr(10))
EOF

adb shell "rm -rf $T && mkdir -p $T/tools/tests/live $T/app/src/main/java/com/hazel $T/app/src/main/res"
adb push -q "$work/ytdlp_pkg" $T/
adb push -q app/src/main/java/com/hazel/android $T/app/src/main/java/com/hazel/
adb push -q app/src/main/res/values $T/app/src/main/res/
adb push -q tools/tests/live/*.py $T/tools/tests/live/
adb push -q tools/tests/live/phone/runtime_env.sh tools/tests/live/phone/run_all.sh $T/
adb shell "nohup sh $T/run_all.sh '$N' > /dev/null 2>&1 &"
echo "Started. Check with: tools/tests/live/phone/setup.sh status (ALL DONE at the end), then: setup.sh clean"
