import json,os,difflib,unicodedata,numpy as np,torch,soundfile as sf,librosa
from voxcpm import VoxCPM
S='On yıldır ölü duran kuzey ormanı bir gecede yeşerdi!'; os.makedirs('Out',exist_ok=True); torch.set_num_threads(4)
m=VoxCPM.from_pretrained('openbmb/VoxCPM2',load_denoiser=False); SR=m.tts_model.sample_rate
from faster_whisper import WhisperModel
W=WhisperModel('large-v3-turbo',device='cpu',compute_type='int8',cpu_threads=4)
clean=lambda s:''.join(c for c in unicodedata.normalize('NFKC',s).lower() if unicodedata.category(c)[0] in 'LMN'); rep={}
for k,how in enumerate(['(warm, hopeful news presenter)','(warm, happy, composed news presenter)','(joyful news presenter, clear)','','(warm, hopeful news presenter)','']):
    torch.manual_seed(5000+k); x=np.asarray(m.generate(text=how+S,reference_wav_path='Cast/Anchor.wav',cfg_value=2.0,inference_timesteps=10),np.float32).squeeze()
    e=np.convolve(np.abs(x),np.ones(480)/480,'same'); on=np.where(e>max(e.max()*.02,1e-4))[0]; x=x[max(0,on[0]-int(.04*SR)):on[-1]+int(.12*SR)]
    g,_=W.transcribe(librosa.resample(x,orig_sr=SR,target_sr=16000),language='tr',beam_size=3,without_timestamps=True); h=' '.join(z.text for z in g).strip()
    rep[k]=dict(how=how,sec=round(len(x)/SR,2),match=round(difflib.SequenceMatcher(None,clean(S),clean(h),autojunk=False).ratio(),3),heard=h); print(k,rep[k],flush=True); sf.write(f'Out/{k}.wav',x/max(1,np.abs(x).max()),SR)
json.dump(rep,open('Out/Say.json','w'),ensure_ascii=False,indent=1)
