#!/usr/bin/env python3
"""Synthesises the goal sounds (own work, no third-party audio) into app/src/main/res/raw. Needs macOS afconvert."""
import math, os, struct, subprocess, tempfile, wave

RATE = 44100
RAW = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")

def envelope(t, length, attack=0.03, release=0.12):
    return max(0.0, min(1.0, t / attack, (length - t) / release))

def horn():
    """Arena air horn: a low chord of buzzy tones, one short and one long blast."""
    out = []
    for length, pause in ((0.8, 0.15), (2.4, 0.0)):
        phases = [0.0] * 6
        freqs = [138.6, 139.5, 174.6, 175.7, 207.7, 277.2]
        for i in range(int(length * RATE)):
            t = i / RATE
            bend = 1 - 0.06 * math.exp(-t * 25)  # the pitch rises as the air comes in
            v = 0.0
            for k, f in enumerate(freqs):
                phases[k] += f * bend / RATE
                v += sum(math.sin(2 * math.pi * n * phases[k]) / n for n in range(1, 12))
            out.append(math.tanh(v * 0.55) * envelope(t, length))
        out += [0.0] * int(pause * RATE)
    return out

def siren():
    out, phase = [], 0.0
    length = 3.0
    for i in range(int(length * RATE)):
        t = i / RATE
        phase += (900 - 350 * math.cos(2 * math.pi * t / 1.0)) / RATE
        v = math.sin(2 * math.pi * phase) + 0.35 * math.sin(6 * math.pi * phase)
        out.append(math.tanh(v) * envelope(t, length, 0.05, 0.25))
    return out

def fanfare():
    """Stadium organ call."""
    out = []
    for note, length in ((392.0, .14), (523.3, .14), (659.3, .14), (784.0, .32), (659.3, .16), (784.0, .9)):
        for i in range(int(length * RATE)):
            t = i / RATE
            v = sum(a * math.sin(2 * math.pi * note * n * t) for n, a in ((1, 1), (2, .5), (3, .35), (4, .2), (6, .15)))
            out.append(v / 2.2 * envelope(t, length, 0.008, 0.04))
        out += [0.0] * int(0.02 * RATE)
    return out

os.makedirs(RAW, exist_ok=True)
for name, make in (("goal_horn", horn), ("goal_siren", siren), ("goal_fanfare", fanfare)):
    data = make()
    peak = max(abs(x) for x in data)
    with tempfile.TemporaryDirectory() as tmp:
        wav = os.path.join(tmp, name + ".wav")
        with wave.open(wav, "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
            w.writeframes(b"".join(struct.pack("<h", int(x / peak * 0.95 * 32767)) for x in data))
        subprocess.run(["afconvert", "-f", "m4af", "-d", "aac", "-b", "96000", wav, os.path.join(RAW, name + ".m4a")], check=True)
    print(name, round(len(data) / RATE, 2), "s")
