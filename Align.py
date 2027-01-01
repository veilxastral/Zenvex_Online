# Her kaydın her harfinin anını bulur (CTC hizalama). Align.py <dil,dil> <çıktı>
import sys,json,struct,subprocess,unicodedata,time,os,io,torch,torchaudio,numpy as np
from fairseq2.nn import BatchLayout
from omnilingual_asr.models.inference.pipeline import ASRInferencePipeline
import uroman; U=uroman.Uroman()
NAMES=json.load(open('Names.json')); ISO=json.load(open('Iso.json'))
p=ASRInferencePipeline(model_card=os.environ['CARD'],device='cpu',dtype=torch.float32); enc=p.token_encoder; info=p.tokenizer.vocab_info; print(info,flush=True)
def tok(c):
    i=[int(v) for v in enc(c)]; i=[v for v in i if v not in (info.bos_idx,info.eos_idx,info.pad_idx,info.unk_idx)]; return i
KANA=None
def roman(L,text):  # her harfin okunuşu: [(harf, latin)]
    global KANA
    if L=='ja':
        if KANA is None:
            import pykakasi; KANA=pykakasi.kakasi()
        o=[]
        for s in KANA.convert(text):
            r=s['hepburn']; n=len(s['orig']); k=[r[round(i*len(r)/n):round((i+1)*len(r)/n)] for i in range(n)]; o+=list(zip(s['orig'],k))
        return o
    E=U.romanize_string(text,lcode=ISO[L],rom_format=uroman.RomFormat.EDGES); o=[[c,''] for c in text]
    for e in E:
        r=e.txt; a,b=e.start,e.end; n=b-a
        for i in range(n): o[a+i][1]=r[round(i*len(r)/n):round((i+1)*len(r)/n)]
    return o
R={}
for L in sys.argv[1].split(','):
    b=open(f'Code/Android/Main/Assets/Voices/{NAMES[L]}.pack','rb').read(); n=struct.unpack('>i',b[:4])[0]; h=json.loads(b[4:4+n]); blob=b[4+n:]; R[L]=[]; t0=time.time(); S=[]
    for r in h['lines']:
        x=np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i','pipe:0','-ac','1','-ar','16000','-f','f32le','-'],input=blob[r['from']:r['from']+r['size']],capture_output=True,check=True).stdout,np.float32).copy()
        w=torch.tensor(x); w=(w-w.mean())/(w.std()+1e-5)
        with torch.inference_mode(): g,l=p.model(w[None],BatchLayout((1,len(w)),seq_lens=[len(w)],device=torch.device('cpu')))
        lp=torch.log_softmax(g[0].float(),-1); N=lp.shape[0]; blank=int(lp.mean(0).argmax()) if not R.get('blank') else R['blank']
        text=unicodedata.normalize('NFC',r['text']); ids=[]; who=[]
        for i,c in enumerate(text):
            if unicodedata.category(c)[0] in 'PSCZ' : continue
            k=tok(c.lower())
            for v in k: ids.append(v); who.append(i)
        out=[]; score=-9.
        try:
            a,s=torchaudio.functional.forced_align(lp[None],torch.tensor([ids],dtype=torch.int32),blank=0 if os.environ.get('B')=='0' else info.pad_idx if os.environ.get('B')=='pad' else blank); sp=torchaudio.functional.merge_tokens(a[0],s[0].exp(),blank=0 if os.environ.get('B')=='0' else info.pad_idx if os.environ.get('B')=='pad' else blank)
            k=len(x)/16000/N; score=float(s.mean()); rom=roman(L,text)
            for q,i in zip(sp,who): out.append([i,text[i],rom[i][1],round(q.start*k,3),round(q.end*k,3),round(float(q.score),3)])
        except Exception as e: print('HATA',L,repr(e)[:200],flush=True)
        R[L].append(dict(time=round(len(x)/16000,3),score=round(score,2),marks=out)); S.append(score)
    print(L,'blank',blank,'ort',round(float(np.mean(S)),2),'en kötü',sorted((round(s,2),i+1) for i,s in enumerate(S))[:5],round(time.time()-t0),'sn',R[L][9]['marks'][:12],flush=True)
    json.dump(R,open(sys.argv[2],'w'),ensure_ascii=False)
