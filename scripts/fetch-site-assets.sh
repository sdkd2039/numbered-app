#!/usr/bin/env bash
# ينزّل ملفات الموقع التي يستخدمها التطبيق (شعارات الأقسام، مقدمة GIF، الخط) قبل البناء.
# المصدر نفس ملفات موقع معدودات حتى يكون الشكل مطابقًا.
set -euo pipefail
BASE="https://file.garden/aoLQp-Z9knG33grX/%D8%B4%D8%B9%D8%A7%D8%B1%D8%A7%D8%AA%20%D8%A7%D9%84%D8%B5%D9%88%D8%B1"
fetch() {
  local dest="$1" name="$2"
  mkdir -p "$(dirname "$dest")"
  if [ ! -s "$dest" ]; then
    # إعادة المحاولة عند أي خطأ (ومنها انقطاع HTTP/2 الذي أفشل البناء)
    curl -fsSL --http1.1 --retry 6 --retry-delay 5 --retry-all-errors --connect-timeout 20 "$BASE/$name" -o "$dest"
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
