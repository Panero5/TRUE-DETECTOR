let recognizer, key;
self.onmessage=async({data:m})=>{
 try {
  if(!(m.pcm instanceof Float32Array)||!m.pcm.length)throw Error('Audio vacío');
  if(!['spanish','english','german','french'].includes(m.lang))throw Error('Idioma no compatible');
  let peak=0,sum=0;
  for(const sample of m.pcm){if(!Number.isFinite(sample))throw Error('Audio no válido');peak=Math.max(peak,Math.abs(sample));sum+=sample*sample;}
  if(peak<0.0001){self.postMessage({type:'loaded',threads:1});self.postMessage({type:'done',text:''});return;}
  // Apply conservative gain only to quiet recordings; preserve timing and avoid clipping.
  const rms=Math.sqrt(sum/m.pcm.length);
  const gain=Math.min(4,0.85/peak,0.06/Math.max(rms,0.00001));
  if(gain>1.2)for(let i=0;i<m.pcm.length;i++)m.pcm[i]*=gain;
  const {pipeline,env}=await import('https://cdn.jsdelivr.net/npm/@huggingface/transformers@3.7.2');
  env.allowLocalModels=false;
  env.backends.onnx.wasm.numThreads=self.crossOriginIsolated?Math.min([4,6,8].includes(m.threads)?m.threads:4,navigator.hardwareConcurrency||1):1;
  if(m.device==='webgpu' && (!navigator.gpu || !(await navigator.gpu.requestAdapter()))) throw Error('WebGPU no disponible');
  const next=m.model+':'+m.device;
  if(key!==next){if(recognizer)await recognizer.dispose();recognizer=null;key=next;}
  if(!recognizer) recognizer=await pipeline('automatic-speech-recognition','onnx-community/whisper-'+m.model,{device:m.device,dtype:m.device==='webgpu'?'fp32':'q8',progress_callback:p=>self.postMessage({type:'progress',status:p.status,file:p.file,loaded:p.loaded,total:p.total})});
  self.postMessage({type:'loaded',threads:env.backends.onnx.wasm.numThreads});
  const answer=await recognizer(m.pcm,{language:m.lang,task:'transcribe',...(m.pcm.length>480000?{chunk_length_s:30,stride_length_s:5}:{}),num_beams:1,do_sample:false,return_timestamps:false});
  self.postMessage({type:'done',text:answer.text||''});
 }catch(e){self.postMessage({type:'error',message:String(e.message||e)});}
};