"""Desktop smoke on the same small Vosk model weights. NOT Android device performance or human speech QA."""
import audioop
import json
import pathlib
import subprocess
import sys
import tempfile
import time
import wave
from vosk import Model, KaldiRecognizer, SetLogLevel

lang, root = sys.argv[1:3]
SetLogLevel(-1)
started = time.perf_counter()
model = Model(root)
load_s = time.perf_counter() - started
cases = {
    "en": [("en-gb", "make a note that i want to make a fashion app"),
           ("en-gb", "remind me to call the dentist tomorrow"),
           ("en-us", "create a task for work to send the presentation"),
           ("en-us", "i already paid the electricity bill")],
    "es": [("es", "quiero hacer una aplicación de moda"),
           ("es", "tengo que llamar al dentista mañana"),
           ("es", "recordar que la reunión fue cancelada"),
           ("es", "comprar leche y pan")],
}
def words(s):
    return s.casefold().split()
def distance(a,b):
    prior=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        row=[i]
        for j,y in enumerate(b,1):
            row.append(min(row[-1]+1,prior[j]+1,prior[j-1]+(x!=y)))
        prior=row
    return prior[-1]

def recognize(pcm):
    recognizer=KaldiRecognizer(model,16000)
    recognizer.SetWords(True)
    segments=[]
    t=time.perf_counter()
    for i in range(0,len(pcm),8000):
        if recognizer.AcceptWaveform(pcm[i:i+8000]):
            segments.append(json.loads(recognizer.Result()).get("text",""))
    segments.append(json.loads(recognizer.FinalResult()).get("text",""))
    return " ".join(x for x in segments if x),round(time.perf_counter()-t,3)

results=[]
with tempfile.TemporaryDirectory() as temp:
    for voice,phrase in cases[lang]:
        p=pathlib.Path(temp)/"synthetic.wav"
        subprocess.run(["espeak-ng","-v",voice,"-s","145","-w",str(p),phrase],check=True)
        with wave.open(str(p),"rb") as f:
            assert f.getnchannels()==1 and f.getsampwidth()==2
            pcm,_=audioop.ratecv(f.readframes(f.getnframes()),2,1,f.getframerate(),16000,None)
        text,sec=recognize(pcm)
        errors=distance(words(phrase),words(text))
        results.append({"expected":phrase,"actual":text,"word_errors":errors,"words":len(words(phrase)),"audio_seconds":round(len(pcm)/32000,3),"desktop_seconds":sec})
    silent,silent_sec=recognize(b"\0"*32000)
report={"language":lang,"model_load_seconds_desktop":round(load_s,3),"synthetic_cases":results,"aggregate_wer":sum(x["word_errors"] for x in results)/sum(x["words"] for x in results),"silence_text":silent,"silence_desktop_seconds":silent_sec,"scope":"Synthetic eSpeak speech on desktop Vosk Python; not a human, Android, accent/noise or on-device speed test"}
print(json.dumps(report,ensure_ascii=False,indent=2))
# Guard against a missing/broken engine, but report accuracy honestly rather than tuning to these four clips.
if any(not r["actual"].strip() for r in results) or silent.strip():
    raise SystemExit("Speech engine smoke failed")
