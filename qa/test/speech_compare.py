"""Exploratory desktop comparison. Speech is synthetic, not a human/Android quality benchmark.
No user data, cloud transcription, or prompts. Model downloads only. Raw hypotheses are reported."""
import audioop
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import tempfile
import time
import wave
import numpy as np
from faster_whisper import WhisperModel
from faster_whisper.utils import download_model
from vosk import Model, KaldiRecognizer, SetLogLevel

lang, root, cache = sys.argv[1:4]
SetLogLevel(-1)
voices = {
    "en": [
        ("en-gb", "make a note that i want to make a fashion app"),
        ("en-gb", "remind me to call the dentist tomorrow"),
        ("en-us", "create a task for work to send the presentation"),
        ("en-us", "i already paid the electricity bill"),
        ("en-gb", "what if we built a shared shopping list for families"),
        ("en-us", "do not cancel my appointment until i speak to the manager"),
        ("en-gb-scotland", "remember that the meeting has already been cancelled"),
        ("en-gb", "a website for repairing old bicycles"),
    ],
    "es": [
        ("es", "quiero hacer una aplicación de moda"),
        ("es", "tengo que llamar al dentista mañana"),
        ("es", "recordar que la reunión fue cancelada"),
        ("es", "comprar leche y pan"),
        ("es", "tengo una idea para organizar las compras"),
        ("es-419", "no canceles la cita hasta hablar con el médico"),
        ("es", "ya he pagado la factura de la luz"),
        ("es-419", "un sitio web para reparar bicicletas"),
    ],
}
def words(s):
    return re.findall(r"[^\W_]+(?:['’][^\W_]+)*", s.casefold(), flags=re.UNICODE)
def distance(a,b):
    prior=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        row=[i]
        for j,y in enumerate(b,1):
            row.append(min(row[-1]+1,prior[j]+1,prior[j-1]+(x!=y)))
        prior=row
    return prior[-1]
def synth(voice, text, speed, path):
    subprocess.run(["espeak-ng","-v",voice,"-s",str(speed),"-w",str(path),text],check=True)
    with wave.open(str(path),"rb") as f:
        assert f.getnchannels()==1 and f.getsampwidth()==2
        pcm,_=audioop.ratecv(f.readframes(f.getnframes()),2,1,f.getframerate(),16000,None)
        return np.frombuffer(pcm,dtype="<i2").astype(np.float32)/32768
def noise(signal, seed, snr):
    rng=np.random.default_rng(seed)
    n=rng.normal(size=len(signal))
    n=n*np.sqrt(np.mean(signal**2)/np.mean(n**2))*10**(-snr/20)
    return np.clip(signal+n,-1,0.99997).astype(np.float32)
def vosk_rec(model, samples):
    rec=KaldiRecognizer(model,16000)
    pcm=(samples*32768).astype("<i2").tobytes()
    parts=[]
    for i in range(0,len(pcm),8000):
        if rec.AcceptWaveform(pcm[i:i+8000]):
            parts.append(json.loads(rec.Result()).get("text",""))
    parts.append(json.loads(rec.FinalResult()).get("text",""))
    return " ".join(x for x in parts if x)
def whisper_rec(model, samples):
    segments,_=model.transcribe(samples,language=lang,task="transcribe",beam_size=1,condition_on_previous_text=False,temperature=0, vad_filter=False)
    return " ".join(x.text.strip() for x in segments).strip()
def eval_model(name, model, recognizer, clips, load_s, metadata):
    rows=[]
    for ident,scenario,expected,samples in clips:
        t=time.perf_counter()
        actual=recognizer(model,samples)
        wall=time.perf_counter()-t
        row=dict(id=ident,scenario=scenario,expected=expected,actual=actual,
                 words=len(words(expected)),errors=distance(words(expected),words(actual)),
                 audio_s=round(len(samples)/16000,3),desktop_s=round(wall,3))
        rows.append(row)
    report={}
    for scenario in ("baseline","extra","noise-12db","fast"):
        cases=[x for x in rows if x["scenario"]==scenario]
        report[scenario]=dict(wer=sum(x["errors"] for x in cases)/sum(x["words"] for x in cases),exact=sum(x["errors"]==0 for x in cases),count=len(cases),rtf=sum(x["desktop_s"] for x in cases)/sum(x["audio_s"] for x in cases))
    return dict(model=name,load_s=round(load_s,3),metadata=metadata,scenarios=report,
                non_speech=[x for x in rows if not x["words"]],cases=rows)
clips=[]
with tempfile.TemporaryDirectory() as temp:
    path=pathlib.Path(temp)/"voice.wav"
    for i,(voice,phrase) in enumerate(voices[lang]):
        clean=synth(voice,phrase,145,path)
        clips.append((f"S{i+1}","baseline" if i<4 else "extra",phrase,clean))
        clips.append((f"N{i+1}","noise-12db",phrase,noise(clean,i+81,12)))
        if i>=4:
            clips.append((f"F{i+1}","fast",phrase,synth(voice,phrase,200,path)))
clips.extend([("Z1","silence","",np.zeros(32000,dtype=np.float32)),("Z2","noise-only","",np.clip(np.random.default_rng(42).normal(0,.025,32000),-1,1).astype(np.float32))])
print(f"Evaluating {len(clips)} clips in {lang}",file=sys.stderr,flush=True)
t=time.perf_counter()
model=Model(root)
reports=[eval_model("vosk-small",model,vosk_rec,clips,time.perf_counter()-t,{"version":"desktop 0.3.45","directory":pathlib.Path(root).name})]
del model
for name in ("tiny","base"):
    path=pathlib.Path(download_model(name,output_dir=str(pathlib.Path(cache)/name)))
    weights=path/"model.bin"
    with weights.open("rb") as f:
        weight_hash=hashlib.file_digest(f,"sha256").hexdigest()
    t=time.perf_counter()
    model=WhisperModel(str(path),device="cpu",compute_type="int8",cpu_threads=2,num_workers=1)
    reports.append(eval_model("whisper-"+name,model,whisper_rec,clips,time.perf_counter()-t,{"weight_bytes":weights.stat().st_size,"weight_sha256":weight_hash,"engine":"faster-whisper 1.1.1 CPU int8"}))
    del model
print(json.dumps({"language":lang,"scope":"Generated eSpeak voices, deterministic white noise, desktop CPU only; not human or Android accuracy, model size on phone, or battery data","models":reports},ensure_ascii=False,indent=2))
