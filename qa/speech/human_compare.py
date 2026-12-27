"""Vosk vs Whisper on real human speech (public LibriSpeech excerpts) plus silence and noise.
Read-aloud audiobook English on a desktop: a fair comparison between engines, NOT a measurement of
dictation, accents, phone microphones, or phone speed. No user data."""
import hashlib, io, json, pathlib, re, subprocess, urllib.request, zipfile
import numpy as np, pyarrow.parquet as pq, soundfile as sf
from vosk import KaldiRecognizer, Model, SetLogLevel

SetLogLevel(-1)
work = pathlib.Path("qa/build/human"); work.mkdir(parents=True, exist_ok=True)
VOSK = "vosk-model-small-en-us-0.15"
WHISPER_SHA = "4baf70dd0d7c4247ba2b81fafd9c01005ac77c2f9ef064e00dcf195d0e2fdd2f"
def get(url, name):
    p = work / name
    if not p.exists():
        with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "pocket-voice-qa"}), timeout=240) as r: p.write_bytes(r.read())
    return p
model = get("https://huggingface.co/ggerganov/whisper.cpp/resolve/f281eb45af861ab5e5297d23694b7d46e090c02c/ggml-base.en-q5_1.bin", "whisper.bin")
assert hashlib.sha256(model.read_bytes()).hexdigest() == WHISPER_SHA
zipfile.ZipFile(get(f"https://alphacephei.com/vosk/models/{VOSK}.zip", "vosk.zip")).extractall(work)
listing = json.load(urllib.request.urlopen("https://huggingface.co/api/datasets/hf-internal-testing/librispeech_asr_dummy/parquet", timeout=60))
print("splits:", {k: list(v) for k, v in listing.items()})
urls = next(iter(next(iter(listing.values())).values()))
rows = [r for i, u in enumerate(urls) for r in pq.read_table(get(u, f"speech{i}.parquet")).to_pylist()]

ONES = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split()
TENS = "x x twenty thirty forty fifty sixty seventy eighty ninety".split()
def number(m):
    n = int(m.group())
    return m.group() if n > 99 else ONES[n] if n < 20 else (TENS[n // 10] + (" " + ONES[n % 10] if n % 10 else ""))
def words(s):
    s = s.lower().replace("’", "'")
    # Same treatment for both engines: abbreviations are not recognition errors.
    for a, b in {"mr": "mister", "mrs": "missus", "dr": "doctor", "st": "saint"}.items(): s = re.sub(rf"\b{a}\b\.?", b + " ", s)
    return re.findall(r"[a-z]+(?:'[a-z]+)*|\d+", re.sub(r"\d+", number, s))
def errors(a, b):
    prior = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        row = [i]
        for j, y in enumerate(b, 1): row.append(min(row[-1] + 1, prior[j] + 1, prior[j - 1] + (x != y)))
        prior = row
    return prior[-1]

clips = []
for i, r in enumerate(rows):
    audio, rate = sf.read(io.BytesIO(r["audio"]["bytes"]), dtype="float32"); assert rate == 16000
    clips.append((f"h{i:03}", r["text"], audio))
rng = np.random.default_rng(7)
noisy = [("n" + n[1:], t, np.clip(a + rng.normal(size=len(a)).astype("float32") * np.sqrt(np.mean(a ** 2)) * 10 ** (-10 / 20), -1, .9999)) for n, t, a in clips]
quiet = [("z-silence", "", np.zeros(48000, "float32")), ("z-hiss", "", rng.normal(0, .02, 48000).astype("float32")), ("z-hum", "", (.05 * np.sin(np.arange(80000) * 2 * np.pi * 50 / 16000)).astype("float32"))]
files = []
for n, _, a in clips + noisy + quiet:
    p = work / f"{n}.pcm"; p.write_bytes((a * 32767).astype("<i2").tobytes()); files.append(str(p))
raw = subprocess.run(["java", "-Djava.library.path=qa/build/whisper", "-cp", "qa/build/whisper-java", "WhisperBench", str(model), *files], check=True, capture_output=True, text=True).stdout
whisper = {}
for line in raw.splitlines():
    name, ms, conf, text = line.split("\t", 3); whisper[name[:-4]] = (text, int(ms), float(conf))
vosk = Model(str(work / VOSK))
def hear(path):
    rec = KaldiRecognizer(vosk, 16000); data = pathlib.Path(path).read_bytes(); out = []
    for i in range(0, len(data), 8000):
        if rec.AcceptWaveform(data[i:i + 8000]): out.append(json.loads(rec.Result())["text"])
    return " ".join(out + [json.loads(rec.FinalResult())["text"]]).strip()
old = {pathlib.Path(f).stem: hear(f) for f in files}

result = {}
for label, group in (("clean", clips), ("noisy 10 dB", noisy)):
    total = sum(len(words(t)) for _, t, _ in group)
    v = sum(errors(words(t), words(old[n])) for n, t, _ in group); w = sum(errors(words(t), words(whisper[n][0])) for n, t, _ in group)
    result[label] = (v / total, w / total)
    print(f"{label}: {len(group)} human clips, {total} words | word errors: Vosk {v / total:.1%}, Whisper {w / total:.1%} | clips with no error: Vosk {sum(words(t) == words(old[n]) for n, t, _ in group)}, Whisper {sum(words(t) == words(whisper[n][0]) for n, t, _ in group)}")
seconds = sum(len(a) for _, _, a in clips) / 16000
print(f"Whisper desktop time including model load per clip: {sum(whisper[n][1] for n, _, _ in clips) / 1000:.0f} s for {seconds:.0f} s of speech")
for label, group in (("clean", clips), ("noisy", noisy)):
    c = sorted((round(whisper[n][2], 2), n, whisper[n][0][:60]) for n, _, _ in group); print(f"Lowest Whisper confidence on {label} speech:", c[:4])
print("Non-speech:", {n: {"vosk": old[n], "whisper": whisper[n][0], "confidence": round(whisper[n][2], 2)} for n, _, _ in quiet})
for n, t, _ in clips[:4]: print(f"\nSAID    {t.lower()}\nVOSK    {old[n]}\nWHISPER {whisper[n][0]}")
worst = max(clips, key=lambda c: errors(words(c[1]), words(whisper[c[0]][0])) / max(1, len(words(c[1]))))
print(f"\nWhisper's worst clip\nSAID    {worst[1].lower()}\nHEARD   {whisper[worst[0]][0]}")
if any(whisper[n][0] for n, _, _ in quiet): raise SystemExit("Whisper invented words for a recording without speech")
if result["clean"][1] >= result["clean"][0]: raise SystemExit("Whisper is not better than Vosk; do not offer it as the more accurate engine")
