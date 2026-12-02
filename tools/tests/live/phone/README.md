# Live tests on a phone

Runs `tools/tests/live/*.py` on a connected arm64 phone with the runtimes of the installed Hazel GitHub build (Python, ffmpeg, Deno, QuickJS), not the PC's. Use it after a runtime bump or a yt-dlp bump.

```
tools/tests/live/phone/setup.sh          # copy and start every script in the background
tools/tests/live/phone/setup.sh status   # results so far; "ALL DONE" at the end (about 40 minutes)
tools/tests/live/phone/setup.sh clean    # stop the run and delete everything it put on the phone
```

Run it from the repository root, in Git Bash or Linux, with `adb` and Python on the PATH. The installed Hazel must be a GitHub build, so that Deno is present.

| File | What it does |
|---|---|
| `setup.sh` | Finds the app's native library folder and unpacks the bundled `res/raw/ytdlp`, adding a `yt_dlp/__main__.py` so `python -m yt_dlp` works. Pushes everything to `/data/local/tmp/hzlive` and starts `run_all.sh`. |
| `runtime_env.sh` | Sets the app's environment and puts `yt-dlp`, `python3`, `ffmpeg` and `ffprobe` shims on PATH. Writes a yt-dlp config with the JS runtimes: Deno then QuickJS (Auto), or QuickJS only with `JS=quickjs`. |
| `run_all.sh` | Runs every script in order, then Instant and SponsorBlock again with QuickJS only. Logs go to `/data/local/tmp/hzlive/logs`, one line per script in `summary.txt`. |

Notes:

- The scripts start with their `--static` check, which reads the Kotlin sources, so `setup.sh` pushes `app/src/main/java` and `res/values` next to them.
- Everything runs as the shell user, inside `/data/local/tmp/hzlive`. Nothing touches the app's data, cookies or downloads.
- A `SKIP` is a site refusing the run (sign-in, 403, removed post). A `FAIL` that also fails on the PC with the same yt-dlp is an upstream site issue, not a runtime one.
- Reading a log while a script runs shows nothing: Python buffers its output until the script ends.
