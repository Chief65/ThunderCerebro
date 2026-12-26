import os
import subprocess
import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, filtfilt
import imageio_ffmpeg

BASE_DIR = r"C:\Users\PC\Desktop\ThunderCerebro\creator\lab\ThunderTutorial"
OUT_WAV = os.path.join(BASE_DIR, "assets", "intro_bgm_violins_v2.wav")
OUT_OGG = os.path.join(BASE_DIR, "ia_package", "sounds", "lore", "intro_bgm.ogg")
os.makedirs(os.path.dirname(OUT_OGG), exist_ok=True)

SR = 44100
DUR = 135.0
N = int(SR * DUR)

def butter_lowpass(data, cutoff, fs, order=3):
    b, a = butter(order, cutoff / (0.5 * fs), btype="low")
    return filtfilt(b, a, data)

def butter_bandpass(data, lowcut, highcut, fs, order=2):
    b, a = butter(order, [lowcut / (0.5 * fs), highcut / (0.5 * fs)], btype="band")
    return filtfilt(b, a, data)

def bowed_string(freq, dur_s, sr=SR, is_violin=True, amp=0.25, tremolo=False):
    n = int(dur_s * sr)
    t = np.linspace(0, dur_s, n, endpoint=False)
    sig = np.zeros(n)

    detunes = (-0.0038, -0.0012, 0.0014, 0.0040) if is_violin else (-0.0022, 0.0, 0.0025)
    vib_rate = 5.8 if is_violin else 4.2
    vib_depth = 0.0055 if is_violin else 0.0025

    for idx, dt in enumerate(detunes):
        f_inst = freq * (1.0 + dt) * (1.0 + vib_depth * np.sin(2 * np.pi * vib_rate * t + idx * 1.3))
        phase = 2 * np.pi * np.cumsum(f_inst) / sr
        wave = np.zeros(n)
        max_h = 11 if is_violin else 7
        for h in range(1, max_h + 1):
            if freq * h < sr * 0.43:
                w = (1.0 / (h ** 1.05)) * (1.0 if h % 2 == 1 else 0.82)
                wave += w * np.sin(h * phase)
        sig += wave / len(detunes)

    # Envolvente de arco expresiva (con opción de trémolo gótico dramático de violín)
    att = min(n // 3, int((0.10 if is_violin else 0.22) * sr))
    rel = min(n // 3, int((0.20 if is_violin else 0.30) * sr))
    env = np.ones(n)
    if att > 0:
        env[:att] = np.sin(np.linspace(0, np.pi / 2, att)) ** 1.2
    if rel > 0:
        env[-rel:] = np.cos(np.linspace(0, np.pi / 2, rel)) ** 1.2
    if tremolo:
        env *= (0.72 + 0.28 * np.sin(2 * np.pi * 11.5 * t))
    sig *= env

    if is_violin:
        # Formantes brillantes de violín clásico (cuerpo + aire de arco)
        body = butter_bandpass(sig, 300, 3800, sr, order=2)
        air = butter_lowpass(sig, 4600, sr, order=2)
        sig = 0.45 * air + 0.55 * body
    else:
        body = butter_bandpass(sig, 75, 950, sr, order=2)
        warm = butter_lowpass(sig, 1100, sr, order=2)
        sig = 0.55 * warm + 0.45 * body

    return sig * amp

def pizzicato(freq, dur_s=0.42, sr=SR, amp=0.18):
    n = int(dur_s * sr)
    t = np.linspace(0, dur_s, n, endpoint=False)
    sig = np.sin(2 * np.pi * freq * t) + 0.45 * np.sin(2 * np.pi * 2 * freq * t) + 0.22 * np.sin(2 * np.pi * 3 * freq * t)
    env = np.minimum(1.0, t / 0.006) * np.exp(-t * 10.0)
    return butter_lowpass(sig * env, 1500, sr, order=2) * amp

def add_to_mix(mix, clip, start_s):
    s = int(start_s * SR)
    e = min(len(mix), s + len(clip))
    if s < len(mix) and e > s:
        mix[s:e] += clip[: e - s]

NOTE = {
    "D2": 73.42, "E2": 82.41, "F2": 87.31, "G2": 98.00, "A2": 110.00, "Bb2": 116.54, "C#3": 138.59,
    "D3": 146.83, "E3": 164.81, "F3": 174.61, "G3": 196.00, "A3": 220.00, "Bb3": 233.08, "C#4": 277.18,
    "D4": 293.66, "E4": 329.63, "F4": 349.23, "G4": 392.00, "A4": 440.00, "Bb4": 466.16, "C#5": 554.37,
    "D5": 587.33, "E5": 659.25, "F5": 698.46, "G5": 783.99, "A5": 880.00, "Bb5": 932.33,
}

# Vals gótico clásico estilo MediEvil (3/4, 114 BPM)
BEAT = 60.0 / 114.0
BAR = 3 * BEAT

bars_chords = [
    ("D2", ["D3", "F3", "A3"]),
    ("G2", ["G3", "Bb3", "D4"]),
    ("A2", ["E3", "A3", "C#4"]),
    ("D2", ["D3", "F3", "A3"]),
    ("Bb2", ["F3", "Bb3", "D4"]),
    ("G2", ["G3", "Bb3", "D4"]),
    ("A2", ["E3", "G3", "C#4"]),
    ("D2", ["D3", "F3", "A3"]),
]

# Violín 1 solista (melodía más ágil, ornamentada y protagonista estilo MediEvil)
violin_lead_A = [
    (0.0, "A4", 1.0, False), (1.0, "D5", 1.0, False), (2.0, "F5", 1.0, False),
    (3.0, "E5", 0.75, False), (3.75, "D5", 0.75, False), (4.5, "Bb4", 1.5, False),
    (6.0, "A4", 1.0, False), (7.0, "C#5", 1.0, True), (8.0, "E5", 1.0, True),
    (9.0, "D5", 2.2, False), (11.2, "A4", 0.8, False),
    (12.0, "Bb4", 1.0, False), (13.0, "D5", 1.0, False), (14.0, "F5", 1.0, False),
    (15.0, "G5", 1.5, True), (16.5, "E5", 1.5, False),
    (18.0, "C#5", 1.5, True), (19.5, "A4", 0.75, False), (20.25, "C#5", 0.75, False),
    (21.0, "D5", 2.8, False),
]

# Violín 2 en armonía de terceras/sextas para cuerpo orquestal clásico
violin_harm_A = [
    (0.0, "F4", 1.0), (1.0, "A4", 1.0), (2.0, "D5", 1.0),
    (3.0, "Bb4", 1.5), (4.5, "G4", 1.5),
    (6.0, "E4", 1.0), (7.0, "A4", 2.0),
    (9.0, "F4", 2.5),
    (12.0, "F4", 1.0), (13.0, "Bb4", 1.0), (14.0, "D5", 1.0),
    (15.0, "D5", 1.5), (16.5, "Bb4", 1.5),
    (18.0, "A4", 1.5), (19.5, "G4", 1.5),
    (21.0, "F4", 2.8),
]

violin_lead_B = [
    (0.0, "F5", 1.5, True), (1.5, "E5", 0.75, False), (2.25, "D5", 0.75, False),
    (3.0, "G5", 1.5, True), (4.5, "D5", 1.5, False),
    (6.0, "E5", 1.0, False), (7.0, "C#5", 1.0, False), (8.0, "A4", 1.0, False),
    (9.0, "D5", 1.5, False), (10.5, "F5", 1.5, False),
    (12.0, "Bb5", 1.5, True), (13.5, "F5", 1.5, False),
    (15.0, "G5", 1.0, False), (16.0, "F5", 1.0, False), (17.0, "E5", 1.0, False),
    (18.0, "A5", 1.5, True), (19.5, "C#5", 1.5, True),
    (21.0, "D5", 2.8, False),
]

mix = np.zeros(N)
phrase_dur = 8 * BAR
num_phrases = int(DUR // phrase_dur) + 1

for p_idx in range(num_phrases):
    p_start = p_idx * phrase_dur
    for b_idx, (bass, triad) in enumerate(bars_chords):
        t0 = p_start + b_idx * BAR
        if t0 >= DUR:
            break
        add_to_mix(mix, bowed_string(NOTE[bass], BAR * 1.02, is_violin=False, amp=0.19), t0)
        add_to_mix(mix, pizzicato(NOTE[bass] * 2, 0.38, amp=0.13), t0)
        add_to_mix(mix, pizzicato(NOTE[triad[0]], 0.32, amp=0.08), t0 + BEAT)
        add_to_mix(mix, pizzicato(NOTE[triad[2]], 0.32, amp=0.08), t0 + 2 * BEAT)
        for note_name in triad:
            add_to_mix(mix, bowed_string(NOTE[note_name], BAR * 1.03, is_violin=True, amp=0.06), t0)

    lead = violin_lead_A if (p_idx % 2 == 0) else violin_lead_B
    for beat_off, note_name, dur_beats, trem in lead:
        nt = p_start + beat_off * BEAT
        if nt >= DUR:
            break
        add_to_mix(mix, bowed_string(NOTE[note_name], dur_beats * BEAT * 1.04, is_violin=True, amp=0.28, tremolo=trem), nt)

    for beat_off, note_name, dur_beats in violin_harm_A:
        nt = p_start + beat_off * BEAT
        if nt >= DUR:
            break
        add_to_mix(mix, bowed_string(NOTE[note_name], dur_beats * BEAT * 1.04, is_violin=True, amp=0.14), nt)

# Reverb clásico de sala de conciertos / castillo
rev = mix.copy()
for delay_s, gain in ((0.055, 0.24), (0.125, 0.16), (0.220, 0.10)):
    d = int(delay_s * SR)
    rev[d:] += mix[:-d] * gain
mix = butter_lowpass(rev, 5400, SR, order=2)

fi, fo = int(1.8 * SR), int(3.0 * SR)
mix[:fi] *= np.linspace(0, 1, fi)
mix[-fo:] *= np.linspace(1, 0, fo)

peak = np.max(np.abs(mix)) + 1e-6
mix = (mix / peak) * 0.48
wavfile.write(OUT_WAV, SR, np.int16(np.clip(mix, -1.0, 1.0) * 32767))

ffmpeg_exe = imageio_ffmpeg.get_ffmpeg_exe()
subprocess.run(
    [ffmpeg_exe, "-y", "-i", OUT_WAV, "-c:a", "libvorbis", "-q:a", "5", "-ac", "1", "-ar", "44100", OUT_OGG],
    check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL
)
print("[OK] Música clásica con más violín protagonista generada:", OUT_OGG)
