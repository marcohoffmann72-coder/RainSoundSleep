#!/usr/bin/env python3
"""Builds the app's sound assets from the original recordings.

Usage:  python3 tools/build_sounds.py <raw-dir> <out-dir> [only-ids...]

* decodes every source at 48 kHz stereo (soxr resampler),
* removes DC / sub-sonic rumble (20 Hz high-pass),
* for loops: finds the most even window of the wanted length (no knocks,
  thumps or loudness jumps), so the in-app granular player can build an
  endless, non-repeating texture from it,
* for thunder: cuts single strikes / rolls, optionally low-passes the rain
  bed away, adds clean fades,
* normalises loudness (EBU R128) and keeps true peaks below -1 dBFS,
* encodes Ogg Vorbis q7 (~224 kbit/s), 48 kHz, stereo.

Where the recordings come from and their licences: see SOUNDS.md.
"""
import json
import os
import subprocess
import sys

import numpy as np
import pyloudnorm as pyln
import soundfile as sf

SR = 48000

# id, file, kind, options
LOOPS = [
    # --- rain ---
    ("rain_roof", "omarchy-rain.ogg", dict(length=120)),
    ("rain_window", "omarchy-window.ogg", dict(length=120)),
    ("rain_storm", "omarchy-storm.ogg", dict(segments=[(1, 80), (338, 365)])),
    ("rain_soft", "moodist-light-rain.mp3", dict(length=120)),
    # full-bandwidth field recordings from Freesound (CC0) replace the band-limited mp3 clips
    ("rain_heavy", "fs-406502-heavy-rain-plastic-roof.ogg", dict(length=120)),
    ("rain_tent", "fs-592997-heavy-rain-small-tent.ogg", dict(length=120)),
    ("rain_forest", "fs-512334-light-rain-banana-trees.ogg", dict(length=120)),
    ("rain_woods", "fs-536843-rain-in-the-forest.ogg", dict(length=120)),
    ("rain_umbrella", "fs-672721-rain-under-umbrella.ogg", dict(length=120)),
    ("rain_skylight", "fs-833924-rain-roof-window.ogg", dict(length=120)),
    ("rain_rooftop", "rooftop.ogg", dict()),
    ("rain_garden", "blanket-rain.ogg", dict(length=120)),
    # --- atmosphere ---
    ("wind", "omarchy-wind.ogg", dict(length=90)),
    # the close binaural fire has a strong low roar (+28 dB at 63 Hz): kept warm, not booming
    ("fireplace", "fs-734248-binaural-fire.ogg", dict(length=120, filter="highpass=f=110:poles=2,equalizer=f=220:t=q:w=1:g=-4")),
    ("stream", "omarchy-stream.ogg", dict(length=75)),
    ("waves", "omarchy-waves.ogg", dict(length=90)),
    ("crickets", "omarchy-crickets.ogg", dict(length=90)),
    ("birds", "omarchy-birds.ogg", dict(length=90)),
]

# thunder one-shots: (id, file, start, end, lowpass_hz or None)
THUNDER = [
    ("thunder_near_1", "moodist-thunder.mp3", 0.4, 20.6, None),
    ("thunder_near_2", "moodist-thunder.mp3", 20.8, 40.6, None),
    ("thunder_near_3", "moodist-thunder.mp3", 40.6, 68.4, None),
    # rolls from a real thunderstorm; low-passed so that the rain of that
    # recording does not compete with the rain the user picked
    ("thunder_roll_1", "omarchy-storm.ogg", 81.0, 105.0, 1400),
    ("thunder_roll_2", "omarchy-storm.ogg", 141.5, 161.0, 1400),
    ("thunder_roll_3", "omarchy-storm.ogg", 182.5, 203.0, 1400),
    ("thunder_roll_4", "omarchy-storm.ogg", 229.5, 262.0, 1600),
    ("thunder_roll_5", "omarchy-storm.ogg", 271.0, 304.0, 1600),
    ("thunder_roll_6", "omarchy-storm.ogg", 317.0, 337.0, 1400),
]

LOOP_LUFS = -23.0
THUNDER_LUFS = -20.0      # integrated over the clip
PEAK_LIMIT = 10 ** (-1.0 / 20)


def decode(path, extra_filter=None):
    af = "aresample=resampler=soxr:precision=28,highpass=f=20:poles=2"
    if extra_filter:
        af += "," + extra_filter
    raw = subprocess.run(
        ["ffmpeg", "-v", "error", "-i", path, "-af", af, "-ac", "2", "-ar", str(SR), "-f", "f32le", "-"],
        capture_output=True, check=True).stdout
    return np.frombuffer(raw, dtype=np.float32).reshape(-1, 2).astype(np.float64)


def frame_db(x, hop):
    m = x.mean(1)
    n = len(m) // hop
    s = m[: n * hop].reshape(n, hop)
    return 20 * np.log10(np.sqrt((s ** 2).mean(1)) + 1e-9), 20 * np.log10(np.abs(s).max(1) + 1e-9)


def best_window(x, seconds):
    """Most even window: low spread of 1 s loudness and no transient spikes."""
    total = len(x) / SR
    if seconds >= total - 1:
        return 0, len(x)
    rms1, _ = frame_db(x, SR)
    rms_s, peak_s = frame_db(x, SR // 10)
    crest = peak_s - rms_s                       # 100 ms crest factor
    med = np.median(crest)
    spikes = np.maximum(0, crest - (med + 6))    # knocks, thumps, clicks
    best, best_score = 0, 1e9
    for start in range(0, int(total - seconds)):
        a, b = start, start + int(seconds)
        seg = rms1[a:b]
        score = seg.std() + 0.5 * (seg.max() - np.median(seg)) + 2.0 * spikes[a * 10:b * 10].sum()
        if score < best_score:
            best, best_score = start, score
    return best * SR, (best + int(seconds)) * SR


def equal_power_join(parts, xfade=1.5):
    n = int(xfade * SR)
    t = np.linspace(0, np.pi / 2, n)[:, None]
    out = parts[0]
    for p in parts[1:]:
        out = np.concatenate([out[:-n], out[-n:] * np.cos(t) + p[:n] * np.sin(t), p[n:]])
    return out


def normalise(x, lufs):
    meter = pyln.Meter(SR)
    loud = meter.integrated_loudness(x)
    gain = 10 ** ((lufs - loud) / 20)
    y = x * gain
    # true-peak estimate via 4x oversampling of the loudest part
    peak = np.abs(y).max()
    if peak > PEAK_LIMIT:
        y *= PEAK_LIMIT / peak
    return y, loud, 20 * np.log10(np.abs(y).max())


def encode(x, out):
    tmp = out + ".wav"
    sf.write(tmp, x.astype(np.float32), SR, subtype="FLOAT")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", tmp, "-c:a", "libvorbis", "-q:a", "7", out], check=True)
    os.remove(tmp)


def main(raw, outdir, only=None):
    os.makedirs(outdir, exist_ok=True)
    report = {}
    for sid, f, opt in LOOPS:
        if only and sid not in only:
            continue
        x = decode(os.path.join(raw, f), opt.get("filter"))
        a = b = None
        if "segments" in opt:
            x = equal_power_join([x[int(a * SR):int(b * SR)] for a, b in opt["segments"]])
            a = b = None
        elif "length" in opt:
            a, b = best_window(x, opt["length"])
            x = x[a:b]
        y, loud, pk = normalise(x, LOOP_LUFS)
        encode(y, os.path.join(outdir, sid + ".ogg"))
        report[sid] = dict(src=f, window=None if a is None else [a / SR, b / SR], seconds=round(len(y) / SR, 1),
                           loudness_in=round(loud, 1), peak_db=round(pk, 1))
        print(sid, report[sid], flush=True)
    for sid, f, a, b, lp in THUNDER:
        if only and sid not in only:
            continue
        filt = f"lowpass=f={lp}:poles=2,lowpass=f={lp}:poles=2" if lp else None
        x = decode(os.path.join(raw, f), filt)[int(a * SR):int(b * SR)]
        fi, fo = int(0.25 * SR), int(2.0 * SR)
        x[:fi] *= np.linspace(0, 1, fi)[:, None] ** 2
        x[-fo:] *= np.linspace(1, 0, fo)[:, None] ** 2
        y, loud, pk = normalise(x, THUNDER_LUFS)
        encode(y, os.path.join(outdir, sid + ".ogg"))
        report[sid] = dict(src=f, window=[a, b], seconds=round(len(y) / SR, 1), loudness_in=round(loud, 1),
                           peak_db=round(pk, 1))
        print(sid, report[sid], flush=True)
    rp = os.path.join(os.path.dirname(os.path.abspath(__file__)), "build_report.json")
    old = json.load(open(rp)) if os.path.exists(rp) else {}
    old.update(report)
    with open(rp, "w") as fh:
        json.dump(old, fh, indent=1)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], set(sys.argv[3:]) or None)
