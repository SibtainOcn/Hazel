# Runs the live scripts one after another on the phone; logs in /data/local/tmp/hzlive/logs.
# Usage: nohup sh /data/local/tmp/hzlive/run_all.sh <nativeLibraryDir> > /dev/null 2>&1 &
N="$1"; T=/data/local/tmp/hzlive; L=$T/logs
rm -rf $L; mkdir -p $L
run() { # js name args...
  js=$1; name=$2; shift 2
  start=$(date +%s)
  JS=$js sh $T/runtime_env.sh "$N" "$name" "$@" > "$L/${name%.py}-$js.log" 2>&1
  code=$?
  echo "$js $name $* | exit $code | $(( $(date +%s) - start ))s | $(grep -E 'PASSED:|passed,|RESULT|[0-9]+ (pass|PASS)' "$L/${name%.py}-$js.log" | tail -1 | cut -c1-120)" >> $L/summary.txt
}
run auto test_thumbnail_embed_live.py --quick
run auto test_sponsorblock_live.py
run auto test_instant_live.py --quick
run auto test_best_worst_live.py
run auto test_shared_links_live.py --download
run auto test_format_fallback_live.py --quick
run auto test_playback_live.py
run quickjs test_instant_live.py --quick --site youtube
run quickjs test_sponsorblock_live.py
echo "ALL DONE" >> $L/summary.txt
