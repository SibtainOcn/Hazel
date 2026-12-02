# Runs a tools/tests/live script on the phone with Hazel's INSTALLED runtimes (shell user).
# Usage: [JS=quickjs] sh /data/local/tmp/hzlive/runtime_env.sh <nativeLibraryDir> <script.py|-c code> [args]
# Needs in /data/local/tmp/hzlive: ytdlp_pkg/ (yt-dlp release zip unpacked + yt_dlp/__main__.py), the scripts.
# JS=quickjs: yt-dlp gets QuickJS only; default: Deno then QuickJS, like Auto in the app ($HOME/.config/yt-dlp/config).
N="$1"; shift
T=/data/local/tmp/hzlive
mkdir -p $T/bin $T/tmp $T/.config/yt-dlp
if [ "$JS" = quickjs ]; then
  { echo "--no-js-runtimes"; echo "--js-runtimes quickjs:$N/libqjs.so"; } > $T/.config/yt-dlp/config
else
  { echo "--no-js-runtimes"; echo "--js-runtimes deno:$N/libdeno.so"; echo "--js-runtimes quickjs:$N/libqjs.so"; } > $T/.config/yt-dlp/config
fi
{ echo '#!/system/bin/sh'; echo "exec $N/libpython.so -m yt_dlp \"\$@\""; } > $T/bin/yt-dlp
{ echo '#!/system/bin/sh'; echo "exec $N/libpython.so \"\$@\""; } > $T/bin/python3
chmod 755 $T/bin/yt-dlp $T/bin/python3
rm -f $T/bin/deno
ln -sf $N/libffmpeg.so $T/bin/ffmpeg
ln -sf $N/libffprobe.so $T/bin/ffprobe
export PATH=$T/bin:$PATH LD_LIBRARY_PATH=$N PYTHONHOME=$N SSL_CERT_FILE=$N/libpython_cacert.so
export PYTHONPATH=$T/ytdlp_pkg:$N/libpython_stdlib.so:$N/libpython_site.so
export HOME=$T XDG_CONFIG_HOME=$T/.config TMPDIR=$T/tmp DENO_DIR=$T/tmp/deno DENO_NO_UPDATE_CHECK=1 PYTHONIOENCODING=utf-8
cd $T
case "$1" in
  -c) exec $N/libpython.so "$@" ;;
  *) s="$1"; shift; exec $N/libpython.so "$T/tools/tests/live/$s" "$@" ;;
esac
