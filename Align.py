import json,glob,os,unicodedata,torch,torchaudio,librosa
from fairseq2.nn import BatchLayout
from omnilingual_asr.models.inference.pipeline import ASRInferencePipeline
S='On yıldır ölü duran kuzey ormanı bir gecede yeşerdi!'
p=ASRInferencePipeline(model_card='omniASR_CTC_1B',device='cpu',dtype=torch.float32); enc=p.token_encoder; info=p.tokenizer.vocab_info; bad=(info.bos_idx,info.eos_idx,info.pad_idx,info.unk_idx); R={}
for f in sorted(glob.glob('Out/*.wav')):
    x,_=librosa.load(f,sr=16000,mono=True); w=torch.tensor(x); w=(w-w.mean())/(w.std()+1e-5)
    with torch.inference_mode(): g,_=p.model(w[None],BatchLayout((1,len(w)),seq_lens=[len(w)],device=torch.device('cpu')))
    lp=torch.log_softmax(g[0].float(),-1); blank=int(lp.mean(0).argmax()); ids=[]; who=[]
    for i,c in enumerate(S):
        if unicodedata.category(c)[0] in 'PSCZ': continue
        for v in [int(v) for v in enc(c.lower()) if int(v) not in bad]: ids.append(v); who.append(i)
    a,s=torchaudio.functional.forced_align(lp[None],torch.tensor([ids],dtype=torch.int32),blank=blank); sp=torchaudio.functional.merge_tokens(a[0],s[0].exp(),blank=blank); k=len(x)/16000/lp.shape[0]
    R[os.path.basename(f)]=dict(time=len(x)/16000,score=float(s.mean()),marks=[[i,S[i],S[i],round(q.start*k,3),round(q.end*k,3),round(float(q.score),3)] for q,i in zip(sp,who)]); print(f,R[os.path.basename(f)],flush=True)
json.dump(R,open('Out/Align.json','w'),ensure_ascii=False)
