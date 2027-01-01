# Bir dilin bütün repliklerini söyletir, her kaydı geri yazdırıp karşılaştırır, en iyisini tutar
import sys,os,json,time,re,unicodedata,difflib,subprocess,numpy as np,torch,soundfile as sf,librosa
L=sys.argv[1]; ROWS=[int(v) for v in sys.argv[2].split(',')]; torch.set_num_threads(4); os.makedirs(f'Out/{L}',exist_ok=True)
ENGINE={**dict.fromkeys('ka ta te mr gu kn ml pa or'.split(),'zonos'),**dict.fromkeys('fa cs uk ur bn'.split(),'pokka'),**dict.fromkeys('hr hu ro sk bg'.split(),'supertonic')}.get(L,'voxcpm')
WHO='Officer Dispatch Officer Anchor Anchor Doctor Reporter Mother Doctor Reporter Anchor General Anchor Anchor Child Child Child Child Speaker Child Child Child Child Child Child Child Child Mother Child Child Child Child Child Mother Mother General Mother Root Root Root Root Root Root Silas Silas Silas Silas Silas Silas Silas Silas Silas Root'.split()
HOW={1:'quiet, shaken, talking into a radio',2:'confused, professional',3:'whispering in disbelief',4:'warm, composed news presenter',5:'warm, hopeful',6:'proud, gentle, slow',7:'hushed, tense',8:'crying, desperate, trembling',9:'tired, full of regret',10:'weak, breathless, strangely calm',11:'grave, serious',12:'cold, absolute, slow',13:'quiet, resolute',14:'urgent, pleading, louder',15:'curious, innocent',16:'hopeful, sweet',17:'soft, serious',18:'soft wonder',19:'flat, mechanical announcement',20:'shouting, terrified',21:'shouting, crying, begging',22:'panicked, crying',23:'pleading, trusting',24:'shouting, urgent',25:'screaming, scared',26:'quick, brave',27:'relieved, then alarmed',28:'screaming, desperate',29:'shouting, urging',30:'shouting, excited',31:'shouting, hopeful',32:'shouting, scared but brave',33:'shouting, crying with relief',34:'weak, loving, in tears',35:'urgent, loving',36:'cold, over a radio',37:'screaming, desperate',38:'whispering, slow, mournful',39:'whispering, slow',40:'whispering, slow',41:'whispering, very slow',42:'whispering, slow',43:'whispering, slow',44:'alarmed, rough',45:'astonished, hushed',46:'slow, grave',47:'hushed, wary',48:'calm, warm, tired',49:'low, warning',50:'slow, awed',51:'slow, grave',52:'quiet, certain',53:'whispering, distant'}
T=[l.rstrip('\n') for l in open(f'Lines/{L}.txt',encoding='utf8')][:53]
say=lambda s: re.sub(r'\s+([!?:;»])',r' \1',s.replace('……','...').replace('…','...')).strip()
ref=lambda w:f'Cast/{w}.wav'
t=time.time()
if ENGINE=='voxcpm':
    from voxcpm import VoxCPM
    m=VoxCPM.from_pretrained('openbmb/VoxCPM2',load_denoiser=False); SR=m.tts_model.sample_rate
    def talk(i,s,k):
        # ilk iki deneme oyunculuk tarifiyle, sonrakiler düz
        x=m.generate(text=(f'({HOW[i]})' if k<2 else '')+s,reference_wav_path=ref(WHO[i-1]),cfg_value=2.0,inference_timesteps=10); return np.asarray(x,np.float32).squeeze()
elif ENGINE=='zonos':
    from transformers import AutoProcessor,Zonos3MiniForConditionalGeneration
    I='Zyphra/ZONOS3-Mini'; p=AutoProcessor.from_pretrained(I); m=Zonos3MiniForConditionalGeneration.from_pretrained(I,dtype=torch.float32).eval(); SR=44100
    from transformers.audio_utils import load_audio
    MODE=os.environ.get('MODE','emb'); RATE=float(os.environ.get('RATE','0')); E={}
    def emb(w):
        if w not in E:
            r=p.feature_extractor.sampling_rate; f=p.feature_extractor(load_audio(ref(w),sampling_rate=r),sampling_rate=r,return_tensors='pt')
            with torch.no_grad(): E[w]=m.get_speaker_embeddings(f.input_features,f.input_features_mask).speaker_embeddings
        return E[w]
    def talk(i,s,k):
        w=WHO[i-1]; kw=dict(text_normalization=False)
        if RATE: kw['condition_values']={'speaking_rate':RATE,'fmax':19900.0}
        if MODE=='emb': kw['speaker_embeddings']=emb(w); a={"type":"audio"}
        else: a={"type":"audio","url":ref(w)}
        q=p.apply_chat_template([{"role":"user","content":[a,{"type":"text","text":s}]}],tokenize=True,return_dict=True,processor_kwargs=kw)
        with torch.no_grad(): o=m.generate(**q,guidance_scale=float(os.environ.get('GUIDE','1.5')),return_dict_in_generate=True)
        a=p.decode(o.audio_sequences,o.sequences); a=a[0] if isinstance(a,(list,tuple)) else a; return np.asarray(a.float().cpu() if hasattr(a,'cpu') else a,np.float32).squeeze()
elif ENGINE=='pokka':
    from pokka import PokkaTTS
    m=PokkaTTS.from_pretrained('bgub/pokka',variant='pokka',backend='cpu'); SR=m.SAMPLE_RATE; V={}
    def talk(i,s,k):
        w=WHO[i-1]; V.setdefault(w,m.encode_voice(ref(w))); x,_=m.generate(s,lang=L,voice=V[w],temp=.25+.15*k); return np.asarray(x,np.float32).squeeze()
else:
    from supertonic import TTS
    m=TTS(auto_download=True); SR=getattr(m,'sample_rate',44100); S=dict(Anchor='F2',Dispatch='F1',Mother='F3',Child='F5',Officer='M3',Reporter='M1',Doctor='M4',General='M5',Speaker='M2',Silas='M5',Root='M4'); PITCH=dict(Child=4,Silas=-2,General=-2,Root=-1)
    def talk(i,s,k):
        w=WHO[i-1]; x,d=m.synthesize(s,voice_style=m.get_voice_style(voice_name=S[w]),lang=L); x=np.asarray(x,np.float32).squeeze()
        return librosa.effects.pitch_shift(x,sr=SR,n_steps=PITCH[w]) if w in PITCH else x
print('motor',ENGINE,SR,time.time()-t,flush=True)
def clean(s):
    s=unicodedata.normalize('NFKC',s).lower(); return ''.join(c for c in s if unicodedata.category(c)[0] in 'LMN')
def trim(x):
    a=np.abs(x); e=np.convolve(a,np.ones(480)/480,'same'); on=np.where(e>max(e.max()*.02,1e-4))[0]
    return x[max(0,on[0]-int(.04*SR)):on[-1]+int(.12*SR)] if len(on) else x
N=int(sys.argv[3])
for i in ROWS:
    s=say(T[i-1])
    # model uzun satırı erken kesiyor: cümle cümle söylenir, hızı akla yatmayan cümle yenilenir
    P=[s] if ENGINE=='voxcpm' else [q.strip() for q in re.findall(r'[^।?!….]+(?:\.\.\.|[।?!….])*',s) if clean(q)]
    for k in range(N):
        X=[]
        for j,q in enumerate(P):
            b=None
            for z in range(int(os.environ.get('TRY','5'))):
                torch.manual_seed(9000*i+100*k+10*j+z)
                try: x=trim(talk(i,q,0 if ENGINE=='voxcpm' and k==N-1 else k+2))
                except Exception as e: print('HATA',repr(e)[:150],flush=True); continue
                v=abs(np.log(len(clean(q))/max(len(x)/SR,.05)/10.5))
                if b is None or v<b[0]: b=(v,x)
                if v<.3: break
            if b: X+=[b[1],np.zeros(int(.22*SR),np.float32)]
        if not X: continue
        x=np.concatenate(X[:-1]); sec=len(x)/SR; f=f'Out/{L}/{i:02d}_{k}'; sf.write(f+'.wav',x/max(1,np.abs(x).max()),SR); subprocess.run(['ffmpeg','-v','error','-y','-i',f+'.wav','-ac','1','-ar','48000','-c:a','libopus','-b:a','96k',f+'.opus'],check=True); os.remove(f+'.wav'); print(i,k,len(P),round(sec,2),round(len(clean(s))/sec,1),flush=True)
