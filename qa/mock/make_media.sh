#!/usr/bin/env bash
# Makes the mock provider's test clips: one per channel with its name burned in, so a screenshot
# proves which channel is playing. Usage: make_media.sh <out dir>
set -eu
OUT="$1"; mkdir -p "$OUT"
FONT=$(fc-match -f '%{file}' 'DejaVu Sans:bold' 2>/dev/null || echo /usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf)
clip() { # name colour label
  ffmpeg -loglevel error -y -f lavfi -i "color=c=$2:s=960x540:r=25:d=60" -f lavfi -i "sine=frequency=440:d=60" \
    -vf "drawtext=fontfile=$FONT:text='$3':fontsize=72:fontcolor=white:x=(w-tw)/2:y=(h-th)/2-40,drawtext=fontfile=$FONT:text='%{pts\\:hms}':fontsize=40:fontcolor=white:x=(w-tw)/2:y=h/2+60" \
    -c:v libx264 -preset veryfast -g 50 -b:v 600k -c:a aac -b:a 64k -f mpegts "$OUT/$1.ts"
}
clip ch1 0x3b0a6b "QA CH 1"
clip ch2 0x0a3b6b "QA CH 2"
clip ch3 0x6b0a3b "QA CH 3"
clip ch4 0x333333 "QA CH 4"
clip catchup 0x6b4a0a "QA CATCH-UP"
for c in ch1 ch2 ch3 ch4; do
  mkdir -p "$OUT/${c}_hls"
  ffmpeg -loglevel error -y -i "$OUT/$c.ts" -c copy -f hls -hls_time 4 -hls_list_size 0 \
    -hls_segment_filename "$OUT/${c}_hls/seg%03d.ts" "$OUT/${c}_hls/index.m3u8"
done
ffmpeg -loglevel error -y -i "$OUT/ch1.ts" -t 120 -c:v copy -c:a copy -movflags +faststart "$OUT/vod.mp4" || \
  ffmpeg -loglevel error -y -i "$OUT/ch1.ts" -c:v libx264 -c:a aac -movflags +faststart "$OUT/vod.mp4"
ffmpeg -loglevel error -y -f lavfi -i "color=c=0x7c3aed:s=256x256" -frames:v 1 "$OUT/logo.png"
ls -la "$OUT"
# Logos that test the guide's logo handling: a black logo (must be inverted on dark themes), a white
# one (inverted on light themes), and a colour one. Channel 103's logo is missing on purpose.
python3 - "$OUT" <<'PY'
import sys
from PIL import Image, ImageDraw
out = sys.argv[1]
for name, colour in (("logo_black", (0, 0, 0, 255)), ("logo_white", (255, 255, 255, 255))):
    im = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.ellipse((28, 28, 228, 228), outline=colour, width=28)
    d.rectangle((100, 70, 156, 186), fill=colour)
    im.save(f"{out}/{name}.png")
PY
