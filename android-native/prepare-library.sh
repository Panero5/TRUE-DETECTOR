#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p libs
curl --fail --location --retry 3 https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-2.0.3.aar -o libs/sherpa-onnx-2.0.3.aar
echo '4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50  libs/sherpa-onnx-2.0.3.aar' | sha256sum -c -
