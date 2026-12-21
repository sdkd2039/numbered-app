#!/usr/bin/env bash
# ينزّل ملفات الموقع التي يستخدمها التطبيق (شعارات الأقسام، مقدمة GIF، الخط) قبل البناء.
# المصدر نفس ملفات موقع معدودات حتى يكون الشكل مطابقًا.
set -euo pipefail
BASE="https://file.garden/aoLQp-Z9knG33grX/%D8%B4%D8%B9%D8%A7%D8%B1%D8%A7%D8%AA%20%D8%A7%D9%84%D8%B5%D9%88%D8%B1"
fetch() {
  local dest="$1" name="$2"
  mkdir -p "$(dirname "$dest")"
  if [ ! -s "$dest" ]; then
    curl -fsSL --retry 3 "$BASE/$name" -o "$dest"
    echo "fetched $dest ($(wc -c < "$dest") bytes)"
  fi
}
fetch app/src/main/res/drawable-nodpi/logo_telawat.png   "telawat.png"
fetch app/src/main/res/drawable-nodpi/logo_remaining.png "residual.png"
fetch app/src/main/res/drawable-nodpi/logo_dhikr.png     "Dhikr.png"
fetch app/src/main/res/drawable-nodpi/logo_pulse.png     "throb%20equipment.png"
fetch app/src/main/res/drawable-nodpi/logo_numbered.png  "numbered.png"
fetch app/src/main/res/raw/splash_intro.gif              "Counted%20(1).gif"
fetch app/src/main/assets/fonts/TheYearofHandicrafts-Bold.otf "TheYearofHandicrafts-Bold.otf"

# نسخة التلفزيون: نفس شعارات الأقسام، ومقدمة GIF العرضية. اختيارية؛ التطبيق يُبنى ويعمل بدونها.
mkdir -p tv/src/main/res/drawable-nodpi tv/src/main/res/raw
for logo in telawat remaining dhikr pulse; do
  src="app/src/main/res/drawable-nodpi/logo_$logo.png"
  dest="tv/src/main/res/drawable-nodpi/logo_$logo.png"
  # الشعار يظهر صغيرًا في القائمة؛ الصورة الأصلية الكبيرة تبطئ فتحها على التلفزيون
  if command -v convert >/dev/null; then convert "$src" -resize 160x160 "$dest"; else cp "$src" "$dest"; fi
done
tv_intro=tv/src/main/res/raw/splash_intro.gif
if [ ! -s "$tv_intro" ]; then
  if curl -fsSL --retry 3 "$BASE/Counted%20(3).gif" -o "$tv_intro.tmp"; then
    mv "$tv_intro.tmp" "$tv_intro"
  else
    rm -f "$tv_intro.tmp"
    echo "TV intro unavailable; using the bundled logo"
  fi
fi
