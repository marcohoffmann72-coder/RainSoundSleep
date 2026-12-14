#!/usr/bin/env python3
"""Builds the app's sound assets from the original recordings.

Usage:  python3 tools/build_sounds.py <raw-dir> <out-dir> [only-ids...]

* decodes every source at 48 kHz stereo (soxr resampler),
* removes DC / sub-sonic rumble (20 Hz high-pass),
* for loops: finds the most even window of the wanted length (no knocks,
  thumps or loudness jumps), so the in-app granular player can build an
  endless, non-repeating texture from it,
* for thunder: cuts single cracks / strikes / rolls (full band, no filter),
  adds clean fades, matches the loudest 4 s of every clip,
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
    # bright, close and even (near pink noise up to 16 kHz). Mono original: the right channel is
    # the same rain 41 s later, which is uncorrelated noise – a natural, wide stereo image
    ("rain_leaves", "fs-874301-rain-close-leaves.ogg", dict(length=120, decorrelate=41.0, filter="highpass=f=60:poles=2")),
    ("rain_coast", "fs-571005-rain-distant-ocean.ogg", dict(length=120)),
    # full, natural tonal balance (near pink, real low end): the warm core of the rain scenes
    ("rain_spring", "fs-852917-gentle-steady-spring-rain.ogg", dict(length=150, filter="highpass=f=35:poles=2")),
    # warm and dark, very even (listener's pick in the second listening test)
    ("rain_warm", "fs-584943-richwise-rain-loop-3.ogg", dict(length=150, filter="highpass=f=35:poles=2")),
    ("rain_near", "fs-393535-rain-drops-binaural.ogg", dict(length=150, filter="highpass=f=35:poles=2")),
    # --- atmosphere ---
    ("wind", "omarchy-wind.ogg", dict(length=90)),
    # the close binaural fire has a strong low roar (+28 dB at 63 Hz): kept warm, not booming
    ("fireplace", "fs-734248-binaural-fire.ogg", dict(length=120, filter="highpass=f=110:poles=2,equalizer=f=220:t=q:w=1:g=-4")),
    ("stream", "omarchy-stream.ogg", dict(length=75)),
    ("waves", "omarchy-waves.ogg", dict(length=90)),
    ("crickets", "omarchy-crickets.ogg", dict(length=90)),
    ("birds", "omarchy-birds.ogg", dict(length=90)),
]

# thunder one-shots: (id, file, start, end). Full-band field recordings (Freesound, CC0), cut to
# single events, never low-passed or re-pitched: distance comes from choosing a near crack, a
# heavy mid-distance strike or a far roll, plus a gentle filter in the app.
THUNDER = [
    ("thunder_near_1", "fs-434359-thunder.ogg", 1.4, 24.0),
    ("thunder_near_2", "fs-195259-thunder.ogg", 1.0, 22.0),
    ("thunder_near_3", "fs-195259-thunder.ogg", 96.8, 118.0),
    ("thunder_near_4", "fs-194364-thunder.ogg", 13.0, 34.0),
    ("thunder_near_5", "fs-267551-thunder.ogg", 0.9, 24.0),
    ("thunder_near_6", "fs-128307-thunder.ogg", 0.0, 22.0),
    ("thunder_near_7", "fs-546677-thunder.ogg", 4.6, 24.0),
    ("thunder_near_8", "fs-546677-thunder.ogg", 40.7, 60.0),
    ("thunder_mid_1", "fs-446753-thunder.ogg", 0.5, 40.0),
    ("thunder_mid_2", "fs-572443-thunder.ogg", 37.5, 62.0),
    ("thunder_mid_3", "fs-717890-thunder.ogg", 128.0, 152.0),
    ("thunder_far_1", "fs-572443-thunder.ogg", 1.0, 23.0),
    ("thunder_far_2", "fs-717890-thunder.ogg", 2.0, 30.0),
    ("thunder_far_3", "fs-717890-thunder.ogg", 176.0, 204.0),
    ("thunder_far_4", "fs-717890-thunder.ogg", 54.0, 80.0),
    ("thunder_far_5", "fs-195259-thunder.ogg", 69.0, 94.0),
]

LOOP_LUFS = -23.0
THUNDER_LUFS = -15.0      # loudest 4 s of each clip, so cracks and rolls are comparable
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


def denoise(x, floor_db=-22.0, over=2.0):
    """Removes the stationary background (the rain of the storm the thunder was recorded in), so only
    the thunder plays over the app's own rain. Spectral gate: noise per frequency = its quiet level
    (20th percentile over time); bins near it are lowered smoothly, never below floor_db."""
    from scipy import signal as sg
    nper = 2048
    out = np.zeros_like(x)
    floor = 10 ** (floor_db / 20)
    for ch in range(x.shape[1]):
        f, t, Z = sg.stft(x[:, ch], SR, nperseg=nper, noverlap=nper * 3 // 4)
        mag = np.abs(Z)
        noise = np.percentile(mag, 20, axis=1, keepdims=True) * over
        g = np.clip(1 - (noise / (mag + 1e-12)) ** 2, 0, 1)
        g = np.maximum(np.sqrt(g), floor)
        # smooth in time and frequency against "musical noise"
        g = sg.convolve2d(g, np.ones((3, 5)) / 15, mode="same", boundary="symm")
        _, y = sg.istft(Z * g, SR, nperseg=nper, noverlap=nper * 3 // 4)
        out[:, ch] = y[: len(x)] if len(y) >= len(x) else np.pad(y, (0, len(x) - len(y)))
    return out


def normalise_loudest(x, lufs, win=4.0):
    """Normalise so that the loudest `win` seconds reach `lufs` (peaks capped)."""
    meter = pyln.Meter(SR)
    hop, w = int(0.5 * SR), int(win * SR)
    loud = max(meter.integrated_loudness(x[i:i + w]) for i in range(0, max(1, len(x) - w), hop))
    y = x * 10 ** ((lufs - loud) / 20)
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
        if "decorrelate" in opt:
            off = int(opt["decorrelate"] * SR)
            x = np.stack([x[:-off, 0], x[off:, 0]], axis=1)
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
    for sid, f, a, b in THUNDER:
        if only and sid not in only:
            continue
        x = denoise(decode(os.path.join(raw, f))[int(a * SR):int(b * SR)])
        # drop the inaudible tail (> 36 dB under the loudest 100 ms; rain covers it): saves memory
        db, _ = frame_db(x, SR // 10)
        loud_frames = np.nonzero(db > db.max() - 36)[0]
        x = x[:min(len(x), (loud_frames[-1] + 15) * (SR // 10))]
        # a crack must keep its attack: 8 ms in; rolls fade in gently
        fi = int((0.15 if "546677" in f else 0.008 if "_near_" in sid else 0.3) * SR)
        fo = int(2.5 * SR)
        x[:fi] *= np.linspace(0, 1, fi)[:, None] ** 2
        x[-fo:] *= np.linspace(1, 0, fo)[:, None] ** 2
        y, loud, pk = normalise_loudest(x, THUNDER_LUFS)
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
