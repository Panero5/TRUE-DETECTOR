# Audio analysis validation

## Current limitations
The browser decodes audio and measures amplitude, quiet intervals and abrupt level changes. These are not evidence of deception, editing or synthetic speech. Decoded sample rate is not necessarily the original sample rate.

## Acceptance tests
- WhatsApp Opus/OGG, M4A, MP3 and WAV: import, playback, duration and analysis on Android Chrome.
- Silence and low-volume speech: no manipulation verdict.
- Natural pauses and abrupt speech onset: no manipulation verdict.
- Corrupt or unsupported files: actionable error, no fabricated report.
- Repeated file selection: no stale results or retained object URLs.
- Long compressed files: enforce decoded duration and memory budget before expensive analysis where feasible.

## Next implementation: transcription
Evaluate local multilingual Whisper-compatible inference on Android (Spanish, English, German, French). Measure download size, latency, memory, accuracy and offline behavior on OPPO Reno 10. Do not silently upload audio. Browser microphone speech recognition is not a reliable substitute for transcription of imported files.

## Synthetic voice detection
Evaluate separately on real and synthetic speech, including WhatsApp recompression, multiple languages and unseen generators. Report uncertainty and abstain when evidence is insufficient. Never infer truthfulness from vocal characteristics.

## Release gate
No advanced detection claim until validated. No paid dependency without approval. No real user audio in the public repository.

## Android benchmark — 2026-11-29
Same user-selected WhatsApp recording, Whisper Small, Spanish, WASM: 1 thread 62.2 s total (56.1 inference); 4 threads 33.0 and 34.2 s; 8 threads 30.3 s (23.4 inference). User confirmed accuracy for 1 and 4 threads; visible 8-thread transcript matches earlier excerpt, full accuracy not independently verified. Keep four-thread default; eight-thread experimental. Next compare warm model latency and WebGPU only where supported, with identical audio and full transcript verification. Target 15 s is aspirational. No private transcript or audio stored here.
