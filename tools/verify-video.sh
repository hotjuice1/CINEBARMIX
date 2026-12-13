#!/usr/bin/env bash
# CC BY 3.0, Blender Foundation and Janus B. Kristensen. See docs/VIDEO_SOURCES.md.
set -euo pipefail
work=$(mktemp -d)
cd "$work"
base=https://ftp.fau.de/xbmc/demo-files/BBB
other=https://mirrors.xmission.com/kodi/demo-files/BBB
for mirror in "$base" "$other"; do
  for h in 2160 1080; do
    url="$mirror/bbb_sunflower_${h}p_30fps_normal.mp4"
    echo "Checking $url"
    curl -fsS --proto '=https' --connect-timeout 8 --max-time 18 --range 0-1023 \
      --max-filesize 1024 -o sample -w 'HTTP %{http_code} %{content_type} bytes=%{size_download}\n' "$url" || continue
    if grep -aq ftyp sample && [[ $h == 2160 && ! -e test.mp4 ]]; then
      if curl -fsS --proto '=https' --connect-timeout 10 --max-time 150 --max-filesize 800000000 \
        -o partial.mp4 "$url"; then
        mv partial.mp4 test.mp4
        echo "Downloaded $url"
      fi
    fi
  done
done
test -s test.mp4
sha256sum test.mp4
ffprobe -v error -show_entries stream=index,codec_name,width,height,r_frame_rate -of compact test.mp4
resolution=$(ffprobe -v error -select_streams v:0 -show_entries stream=width,height -of csv=p=0:s=x test.mp4)
[[ $resolution == 3840x2160 || $resolution == 4096x2160 ]]
# Decode video without a scaling filter. Only the virtual window is smaller.
export SDL_AUDIODRIVER=dummy SDL_RENDER_DRIVER=software
if ! timeout 90 xvfb-run -a ffplay -autoexit -nostats -hide_banner -noframedrop \
  -ss 45 -t 12 -x 960 -y 540 -vf showinfo test.mp4 >playback.log 2>&1; then
  tail -15 playback.log
  exit 1
fi
awk '/showinfo.* n:.* s:(3840|4096)x2160 / {n++; if(n==1)print; last=$0}
  END {print last; print "Decoded UHD frames:", n; if(n<300)exit 1}' playback.log
