import sys
b = open(sys.argv[1], 'rb').read()
total, frames, i = 0, 0, 0
while i + 5 < len(b):
    if b[i] == 0x21 and b[i + 1] == 0xF9 and b[i + 2] == 0x04:
        d = b[i + 4] | (b[i + 5] << 8)
        total += (10 if d < 2 else d) * 10
        frames += 1
        i += 6
    else:
        i += 1
print(f"::notice title=Splash GIF::frames={frames} duration_ms={total} size={len(b)}")
