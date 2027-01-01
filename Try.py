# Zonos yükleniyor mu, referans sesle konuşuyor mu
import torch,time,numpy as np,transformers,soundfile as sf,sys
print('transformers',transformers.__version__)
from transformers import AutoProcessor,Zonos3MiniForConditionalGeneration
I='Zyphra/ZONOS3-Mini'; p=AutoProcessor.from_pretrained(I); m=Zonos3MiniForConditionalGeneration.from_pretrained(I,dtype=torch.float32).eval()
for L,t,w in (('ka','ხვალ თევზაობას მასწავლი?','Child'),('ta','நாளைக்கு எனக்கு மீன் பிடிக்கக் கற்றுத் தருவாயா?','Silas')):
    q=p.apply_chat_template([{"role":"user","content":[{"type":"audio","url":f"Cast/{w}.wav"},{"type":"text","text":t}]}],tokenize=True,return_dict=True,processor_kwargs={"language":L,"text_normalization":False}); b=time.time()
    with torch.no_grad(): o=m.generate(**q,guidance_scale=1.5,return_dict_in_generate=True)
    a=p.decode(o.audio_sequences,o.sequences); print(L,type(a),getattr(a,'shape',None) or [getattr(z,'shape',None) for z in a],getattr(getattr(p,'feature_extractor',None),'sampling_rate',None),time.time()-b)
