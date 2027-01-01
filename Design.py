import sys,os,json,time,numpy as np,torch,soundfile as sf,librosa
from Cast import CAST
from voxcpm import VoxCPM
os.makedirs('Out',exist_ok=True); torch.set_num_threads(4)
t=time.time(); m=VoxCPM.from_pretrained('openbmb/VoxCPM2',load_denoiser=False); sr=m.tts_model.sample_rate; print('yükleme',time.time()-t,sr,flush=True)
import whisper
w=whisper.load_model('small')
rep={}
for n in sys.argv[1:]:
    d,text,sex,lo,hi=CAST[n]
    for k in range(10,15):
        torch.manual_seed(100+k); t=time.time()
        x=m.generate(text=f'({d}){text}',cfg_value=2.0,inference_timesteps=10); x=np.asarray(x,dtype=np.float32).squeeze(); el=time.time()-t
        f=f'Out/{n}_{k}.wav'; sf.write(f,x,sr)
        y=librosa.resample(x,orig_sr=sr,target_sr=16000); f0,v,_=librosa.pyin(y,fmin=55,fmax=600,sr=16000); f0=f0[v]
        h=w.transcribe(y,language='en')['text']
        a=text.lower().replace(',','').replace('.','').replace('?','').split(); b=h.lower().replace(',','').replace('.','').replace('?','').split()
        import difflib; s=difflib.SequenceMatcher(None,a,b).ratio()
        rep[f'{n}_{k}']=dict(sec=len(x)/sr,rtf=el/(len(x)/sr),f0=float(np.median(f0)) if len(f0) else 0,spread=float(np.percentile(f0,90)/np.percentile(f0,10)) if len(f0) else 0,asr=s,peak=float(np.abs(x).max()),rms=float(np.sqrt((x**2).mean())),cent=float(librosa.feature.spectral_centroid(y=y,sr=16000).mean()),want=[lo,hi],heard=h)
        print(n,k,json.dumps(rep[f'{n}_{k}'],ensure_ascii=False),flush=True)
json.dump(rep,open(f'Out/{sys.argv[1]}.json','w'),ensure_ascii=False,indent=1)
