from pathlib import Path
from base64 import b64encode
import tarfile, gzip, hashlib

def extract(archive,name,sha):
    with tarfile.open(archive) as a:
        with a.extractfile("package/dist/"+name) as f: v=f.read()
    assert hashlib.sha256(v).hexdigest()==sha,name
    return v

def enc(v): return b64encode(v).decode("ascii")

o="tmp/ort.tgz"
bundle=extract(o,"ort.wasm.bundle.min.mjs","cace3b98bee45c1c40ed04e07b984fb66012acacb702e6aecd9008239bf35e99").decode()
glue=extract(o,"ort-wasm-simd-threaded.mjs","90a557d15c02bac4504d95b67f431d8594635ed2a0a62a7f2cd83d090ff91d3e")
wasm=extract(o,"ort-wasm-simd-threaded.wasm","45eaee27761ad883742a8d4b8fce1538d60ce43b51adf1726fafccc59b8c1a15")
decoder=extract("tmp/opus.tgz","ogg-opus-decoder.min.js","c5055d3410ca02728d10708e154b47219c38ceef52155f18702e34204150651f")
s=Path("receiver/app.template.html").read_text()
for k,v in {"ORT":bundle,"GLUE":enc(glue),"WASM_GZIP":enc(gzip.compress(wasm,mtime=0)),"OPUS":enc(decoder),"PREPARE":Path("prepare-opus.js").read_text()}.items():
    marker="@@" + k + "@@"
    assert s.count(marker)==1 and "</script" not in v.lower()
    s=s.replace(marker,v)
Path("receiver/assets/app.html").write_text(s,encoding="utf-8")
