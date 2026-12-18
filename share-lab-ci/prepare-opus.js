/* True Detector local prototype. One bounded Ogg/Opus path for Node and Chrome. */
(function(root){
  'use strict';
  function checkOgg(bytes){
    if(bytes.length<47||bytes.length>2*1024*1024)throw Error('Tamaño Ogg/Opus fuera de rango.');
    const d=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength);
    let at=0,serial=-1,eos=false,pages=0,last=-1;
    while(at<bytes.length){
      if(eos||at+27>bytes.length||d.getUint32(at,false)!==0x4f676753||bytes[at+4]!==0)throw Error('Ogg no válido o encadenado.');
      const flags=bytes[at+5], count=bytes[at+26], body=at+27+count;
      if(body>bytes.length||++pages>8000)throw Error('Páginas Ogg fuera de rango.');
      let size=0;for(let i=at+27;i<body;i++)size+=bytes[i];
      if(body+size>bytes.length)throw Error('Página Ogg incompleta.');
      const thisSerial=d.getUint32(at+14,true);
      if(at===0){
        if(!(flags&2)||size<19||d.getUint32(body,false)!==0x4f707573||d.getUint32(body+4,false)!==0x48656164||
            ![1,2].includes(bytes[body+9]))throw Error('Se requiere Ogg/Opus mono o estéreo.');
        serial=thisSerial;
      }else if(thisSerial!==serial||flags&2)throw Error('No se admiten varios flujos Ogg.');
      const hi=d.getUint32(at+10,true),lo=d.getUint32(at+6,true);
      if(hi!==0xffffffff||lo!==0xffffffff){
        if(hi!==0||lo>66*48000||lo<last)throw Error('Duración Ogg fuera de rango.');
        last=lo;
      }
      eos=!!(flags&4);at=body+size;
    }
    if(!eos||last<=0)throw Error('Archivo Ogg sin cierre válido.');
  }
  async function prepareOpus(raw,Decoder){
    const bytes=raw instanceof Uint8Array?raw:new Uint8Array(raw);
    checkOgg(bytes);
    const decoder=new Decoder({sampleRate:16000,forceStereo:false,speechQualityEnhancement:'none'});
    try{
      await decoder.ready;
      const a=await decoder.decodeFile(bytes);
      if(a.errors?.length||a.sampleRate!==16000||a.samplesDecoded>65*16000||
         a.samplesDecoded<24000||![1,2].includes(a.channelData.length))throw Error('No se pudo preparar esta nota.');
      const n=Math.min(a.samplesDecoded,64000), out=new Float32Array(n);
      let energy=0;
      for(let i=0;i<n;i++){
        const s=a.channelData.length===1 ? a.channelData[0][i] : (a.channelData[0][i]+a.channelData[1][i])*.5;
        if(!Number.isFinite(s))throw Error('Muestra de audio no válida.');
        out[i]=s;energy+=s*s;
      }
      if(energy/n<1e-8)throw Error('No hay suficiente sonido al principio de la nota.');
      return out;
    }finally{decoder.free();}
  }
  if(typeof module==='object'&&module.exports)module.exports={prepareOpus};
  else root.tdPrepareOpus=prepareOpus;
})(globalThis);
