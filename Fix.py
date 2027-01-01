# Zayıf dillerde her karaktere en anlaşılır sesi seçer, sonra her satırı o sesle yeniden dener: Fix.py <dil>
import sys,os,json,time,re,unicodedata,difflib,subprocess,numpy as np,torch,soundfile as sf,librosa
from huggingface_hub import hf_hub_download
from pokka import PokkaTTS
from faster_whisper import WhisperModel
L=sys.argv[1]; torch.set_num_threads(4); os.makedirs(f'Out/{L}',exist_ok=True)
WHO='Officer Dispatch Officer Anchor Anchor Doctor Reporter Mother Doctor Reporter Anchor General Anchor Anchor Child Child Child Child Speaker Child Child Child Child Child Child Child Child Mother Child Child Child Child Child Mother Mother General Mother Root Root Root Root Root Root Silas Silas Silas Silas Silas Silas Silas Silas Silas Root'.split()
T=[l.rstrip('\n') for l in open(f'Lines/{L}.txt',encoding='utf8')][:53]
say=lambda s: re.sub(r'\s+([!?:;»])',r' \1',s.replace('……','...').replace('…','...')).strip()
m=PokkaTTS.from_pretrained('bgub/pokka',variant='pokka',backend='cpu'); SR=m.SAMPLE_RATE; V={}
info=json.load(open(hf_hub_download('bgub/pokka','voices/voices.json')))['voices']; own=[(v['id'],v['gender']) for v in info if v['lang']==L]; print(own,flush=True)
F=['Anchor','Dispatch','Mother']; M=['Officer','Reporter','Doctor','Silas','General']
def options(w):
    o=[(w,0)]
    if w=='Child': o+=[('Dispatch',3.5),('Mother',3.5)]+[(i,4 if g=='F' else 9) for i,g in own]
    elif w in F: o+=[(x,0) for x in F if x!=w]+[(i,0 if g=='F' else 5) for i,g in own]
    else: o+=[(x,0) for x in M if x!=w]+[(i,0 if g=='M' else -6) for i,g in own]
    return o
def talk(s,v,temp,seed):
    torch.manual_seed(seed); n,p=v
    if n not in V: V[n]=m.encode_voice(f'Cast/{n}.wav') if os.path.exists(f'Cast/{n}.wav') else n
    x,_=m.generate(s,lang=L,voice=V[n],temp=temp); x=np.asarray(x,np.float32).squeeze()
    return librosa.effects.pitch_shift(x,sr=SR,n_steps=p) if p else x
W=WhisperModel('large-v3-turbo',device='cpu',compute_type='int8',cpu_threads=4)
def clean(s): s=unicodedata.normalize('NFKC',s).lower(); return ''.join(c for c in s if unicodedata.category(c)[0] in 'LMN')
def check(x,s):
    y=librosa.resample(x,orig_sr=SR,target_sr=16000); g,_=W.transcribe(y,language=L,beam_size=3,condition_on_previous_text=False,without_timestamps=True); h=' '.join(z.text for z in g).strip()
    return difflib.SequenceMatcher(None,clean(s),clean(h),autojunk=False).ratio(),h
def trim(x):
    a=np.abs(x); e=np.convolve(a,np.ones(480)/480,'same'); on=np.where(e>max(e.max()*.02,1e-4))[0]
    return x[max(0,on[0]-int(.04*SR)):on[-1]+int(.12*SR)] if len(on) else x
def one(i,v,temp,seed):
    s=say(T[i]); x=trim(talk(s,v,temp,seed)); sec=len(x)/SR; a,h=check(x,s); rate=len(clean(s))/max(sec,.1)
    bad=(sec<.25)+(sec>14)+(rate>26)+(np.abs(x).max()<.01); return a-.5*bad,a,h,sec,x
rep={}; chosen={}
for w in dict.fromkeys(WHO):
    rows=[i for i in range(53) if WHO[i]==w]; probe=sorted(rows,key=lambda i:-len(T[i]))[:4]; score={}
    for v in options(w):
        r=[]
        for i in probe:
            try: r.append(one(i,v,.2,7)[0])
            except Exception as e: print('HATA',w,v,repr(e)[:200],flush=True); r.append(0)
        score[v]=float(np.mean(r))+(.04 if v==options(w)[0] else 0); print(w,v,round(score[v],3),flush=True)
    v=max(score,key=score.get); chosen[w]=[*v,round(score[v],3)]
    for i in rows:
        b=None
        for k,temp in enumerate((.2,.1,.3,.25,.4,.15,.35,.5)):
            try: z=one(i,v,temp,100*i+k)
            except Exception as e: continue
            if b is None or z[0]>b[0]: b=(*z,k)
            if z[0]>=.92: break
        if b is None: continue
        f=f'Out/{L}/{i+1:02d}'; x=b[4]; sf.write(f+'.wav',x/max(1,np.abs(x).max()),SR); subprocess.run(['ffmpeg','-v','error','-y','-i',f+'.wav','-ac','1','-ar','48000','-c:a','libopus','-b:a','96k',f+'.opus'],check=True); os.remove(f+'.wav')
        rep[i+1]=dict(who=w,voice=v,sec=round(b[3],2),match=round(b[1],3),take=b[5],heard=b[2],want=T[i]); print(i+1,json.dumps(rep[i+1],ensure_ascii=False),flush=True)
        json.dump(dict(engine='pokka',chosen=chosen,lines=rep),open(f'Out/{L}/Report.json','w'),ensure_ascii=False,indent=1)
