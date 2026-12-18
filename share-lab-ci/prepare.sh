#!/usr/bin/env bash
set -euo pipefail
mkdir -p tmp receiver/assets fixture/assets
get() {
  local url="$1" out="$2" expected="$3"
  curl -fsSL --retry 3 --connect-timeout 15 --max-time 240 "$url" -o "$out"
  printf '%s  %s\n' "$expected" "$out" | sha256sum -c -
}
get https://registry.npmjs.org/ogg-opus-decoder/-/ogg-opus-decoder-1.7.5.tgz tmp/opus.tgz 7882e95cc80960663388d86a0be8b4e05bde05ec688d33600e4a353e56f92713
get https://registry.npmjs.org/onnxruntime-web/-/onnxruntime-web-1.23.2.tgz tmp/ort.tgz 0b8707d7efab9a2bea63564d66cad79e897cfd0bd627e5ae000488ffc1c45c7d
get 'https://huggingface.co/ali-kuba/tropa-voice-mini-onnx/resolve/25f5b204da15e552c35e4a35cbdc2667b3d7f8eb/model_int8.onnx?download=true' receiver/assets/model.onnx 3fbd370c4087895574ea9c8b4f8651b6888a117fe044cbda88825766fe7baefe
get https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.40.0/ecj-3.40.0.jar tmp/ecj.jar 05cc22a24e7982970f63a405fc6c820bc80b806f27f3c5a6236fc475f8f7152b
base=https://huggingface.co/rhasspy/piper-voices/resolve/v1.0.0/es/es_ES/carlfm/x_low
get "$base/es_ES-carlfm-x_low.onnx" tmp/carlfm.onnx d69677323a907cd4963f42b29c20a98b5d6bfa7f3e64df339915e4650c00d125
get "$base/es_ES-carlfm-x_low.onnx.json" tmp/carlfm.onnx.json d9bdfa9ff01eb2bc9e62e7d2593939d1e4c4d8eb7cf75f972731539d12399966
python3 -m venv tmp/venv
tmp/venv/bin/pip -q install --disable-pip-version-check piper-tts==1.9.2
printf '%s\n' 'Si te apetece salir a dar una vuelta mañana, podemos quedar a las cinco cerca de la estación y tomar algo allí.' | tmp/venv/bin/python -m piper -m tmp/carlfm.onnx -f tmp/synthetic.wav
if ! command -v ffmpeg >/dev/null 2>&1; then
  sudo apt-get update -qq
  sudo apt-get install -y -qq --no-install-recommends ffmpeg
fi
ffmpeg -v error -y -i tmp/synthetic.wav -ac 1 -c:a libopus -b:a 24k fixture/assets/sample.opus
python3 prepare_html.py
