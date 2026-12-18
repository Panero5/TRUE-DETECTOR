/* True Detector local prototype. One bounded Ogg/Opus path for Node and Chrome. */
(function(root){
  'use strict';
  // Ogg CRC-32, non-reflected polynomial specified by the container.
  const crcTable=Uint32Array.from({length:256},(_,i)=>{
    let c=i<<24;
    for(let b=0;b<8;b++)c=(c<<1)^((c>>>31)?0x04c11db7:0);
    return c>>>0;
  });
  function pageCRC(bytes,at,end){
    let c=0;
    for(let i=at;i<end;i++){
      const v=i>=at+22&&i<at+26?0:bytes[i];
      c=((c<<8)^crcTable[((c>>>24)^v)&255])>>>0;
    }
    return c;
  }
  function checkOgg(bytes){
    if(bytes.length<47||bytes.length>2*1024*1024)throw Error('Tamaño Ogg/Opus fuera de rango.');
    const d=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength);
    let at=0,serial=-1,eos=false,pages=0,last=-1,previousSeq=-1,previousContinues=false;
    let lastAt=-1,finalGranule=-1,preSkip=0,finalCount=0;
    while(at<bytes.length){
      if(eos||at+27>bytes.length||d.getUint32(at,false)!==0x4f676753||bytes[at+4]!==0)throw Error('Ogg no válido o encadenado.');
      const flags=bytes[at+5], count=bytes[at+26], body=at+27+count, seq=d.getUint32(at+18,true);
      if(body>bytes.length||++pages>8000||flags&~7||seq!==((previousSeq+1)>>>0)||Boolean(flags&1)!==previousContinues)
        throw Error('Páginas Ogg fuera de rango o incompletas.');
      let size=0;for(let i=at+27;i<body;i++)size+=bytes[i];
      const end=body+size;
      if(end>bytes.length||pageCRC(bytes,at,end)!==d.getUint32(at+22,true))throw Error('Página Ogg incompleta o dañada.');
      const thisSerial=d.getUint32(at+14,true);
      if(at===0){
        if(!(flags&2)||size<19||d.getUint32(body,false)!==0x4f707573||d.getUint32(body+4,false)!==0x48656164||
            ![1,2].includes(bytes[body+9]))throw Error('Se requiere Ogg/Opus mono o estéreo.');
        serial=thisSerial;preSkip=d.getUint16(body+10,true);
      }else if(thisSerial!==serial||flags&2)throw Error('No se admiten varios flujos Ogg.');
      const hi=d.getUint32(at+10,true),lo=d.getUint32(at+6,true);
      finalGranule=-1;
      if(hi!==0xffffffff||lo!==0xffffffff){
        if(hi!==0||lo>66*48000||lo<last)throw Error('Duración Ogg fuera de rango.');
        last=lo;finalGranule=lo;
      }
      eos=!!(flags&4);previousSeq=seq;previousContinues=count>0&&bytes[body-1]===255;
      lastAt=at;finalCount=count;at=end;
    }
    if(last<=0||previousContinues)throw Error('Archivo Ogg sin cierre válido.');
    if(eos)return bytes;
    // Some original WhatsApp notes contain complete checksummed pages
    // and a valid final granule, but lack only the terminal EOS flag.
    // Accept a complete 4s analytical window; never invent audio or duration.
    if(finalCount===0||finalGranule-preSkip<4*48000||finalGranule-preSkip>65*48000)
      throw Error('La nota no tiene cuatro segundos completos o le falta el cierre.');
    const copy=Uint8Array.from(bytes);copy[lastAt+5]|=4;
    new DataView(copy.buffer,copy.byteOffset,copy.byteLength).setUint32(lastAt+22,pageCRC(copy,lastAt,copy.length),true);
    return copy;
  }
  async function prepareOpus(raw,Decoder){
    const bytes=raw instanceof Uint8Array?raw:new Uint8Array(raw);
    const complete=checkOgg(bytes);
    const decoder=new Decoder({sampleRate:16000,forceStereo:false,speechQualityEnhancement:'none'});
    try{
      await decoder.ready;
      const a=await decoder.decodeFile(complete);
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
