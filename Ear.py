# İkinci kulak: whisper'ın bilmediği diller omniASR ile geri yazdırılır. Ear.py <klasör> <dil,dil> <çıktı>
import sys,json,glob,os,time,unicodedata,difflib,subprocess
from omnilingual_asr.models.inference.pipeline import ASRInferencePipeline
C={'ta':'tam_Taml','te':'tel_Telu','mr':'mar_Deva','gu':'guj_Gujr','kn':'kan_Knda','hi':'hin_Deva','ja':'jpn_Jpan','th':'tha_Thai','ms':'zsm_Latn','ur':'urd_Arab','or':'ory_Orya','my':'mya_Mymr','km':'khm_Khmr','lo':'lao_Laoo','ka':'kat_Geor','bn':'ben_Beng','sw':'swh_Latn','tl':'tgl_Latn','yue':'yue_Hant','tr':'tur_Latn','pa':'pan_Guru','ml':'mal_Mlym'}
p=ASRInferencePipeline(model_card=os.environ.get('CARD','omniASR_LLM_1B_v2'),device='cpu')
def clean(s): s=unicodedata.normalize('NFKC',s).lower(); return ''.join(c for c in s if unicodedata.category(c)[0] in 'LMN')
R={}
for L in sys.argv[2].split(','):
    T=[l.rstrip('\n') for l in open(f'Lines/{L}.txt',encoding='utf8')][:53]; F=sorted(glob.glob(f'{sys.argv[1]}/{L}/*.opus')); W=[]
    for f in F:
        w='/tmp/'+L+'_'+os.path.basename(f)[:-5]+'.wav'; subprocess.run(['ffmpeg','-v','error','-y','-i',f,'-ac','1','-ar','16000','-af','apad=pad_dur=0.3',w],check=True); W.append(w)
    t=time.time(); R[L]={}
    for a in range(0,len(W),4):
        try: H=p.transcribe(W[a:a+4],lang=[C[L]]*len(W[a:a+4]),batch_size=4)
        except Exception as e: print('HATA',repr(e)[:300],flush=True); continue
        for f,h in zip(F[a:a+4],H):
            b=os.path.basename(f)[:-5]; i=int(b.split('_')[0]); m=difflib.SequenceMatcher(None,clean(T[i-1]),clean(h),autojunk=False).ratio(); R[L][b]=dict(match=round(m,3),heard=h,want=T[i-1]); print(L,b,round(m,3),h,'|',T[i-1],flush=True)
    v=[r['match'] for r in R[L].values()]; print('ORTALAMA',L,len(v),round(sum(v)/max(1,len(v)),3),'sn',round(time.time()-t),flush=True)
    json.dump(R,open(sys.argv[3],'w'),ensure_ascii=False,indent=1)
