# Validation baseline — 2026-12-12

Base: Beta 27, commit 6334e31631abb7491d58ce82f5eedaebbc1a2b32. Successful CI run 48944470106. Compilation is not device validation.

## Findings from source review
- TranscriptionService uses foreground notification and partial wake lock; no current screen-off failure established.
- Busy service silently ignores incoming requests; investigate explicit feedback or queue.
- Recognition timing includes model preparation and initialization; separate import, decode, model preparation, initialization, inference and total.
- Preserve Whisper Small, language selection and chunking until comparative evidence supports changes.

## Regression gates
- WhatsApp audio import, gallery image import, long audio, screen-off, scroll, independent package identity.
- Record existing user-confirmed results before requesting new tests. Do not mark unverified behavior as broken or passing.
- Keep main unchanged; no release before validation. No paid services.

## Implemented in Beta 28 (2026-12-12)
- Stage timing: import, decode, model preparation, recognizer initialization, recognition/cleanup and total. No device measurements yet.
- Busy service shows a toast asking to reshare; no queue implemented.
- Independent application ID, version, activity label, manifest and CI artifact naming.
- CI and device regression validation pending. Do not distribute intermediate builds.

## Decoder audit
- Existing maximum decoded duration: 120 seconds; preserve until memory and duration requirements are validated.
- Windowed sinc resampling computes trigonometric weights per output sample. Candidate optimization: cache weights by rational resampling phase, preserving cutoff, boundary normalization and clipping. Require numerical equivalence tests before changing production decoder.
- CI run 48993402470 was in progress at review. Avoid changing production code while establishing this baseline.

## Experimental numerical check
Python/NumPy host-side experiment, 0.5 seconds of seeded uniform random samples per rate, comparing direct sinc weights with cached rational phase weights. Maximum absolute double-precision difference: 16 kHz 0, 24 kHz 0, 44.1 kHz 8.64e-13, 48 kHz 0. Single-run host timings are not Android benchmarks. Production Kotlin unchanged; still require Kotlin equivalence, real audio and device validation.

## Cached filter implementation validation
Commit 9358eb9ee1165f5a75dc09e82e00e50d59ca472e implements cached rational phase weights. Host NumPy test: seeded uniform float32 input, 50 ms each at 8, 16, 24, 44.1, 48, 96 and 192 kHz; 800 output samples per rate. Direct and cached formulas had maximum absolute float32 difference 0.0 at all seven rates. This is a formula-level test, not execution of Kotlin or Android. CI run 48993712511 in progress when checked. Device speed and transcription accuracy remain unverified.

## Session checkpoint — 2026-12-12
- Photo preview: release superseded bitmap, commit 04c263986790000604a5a863323698d1af89dc69.
- CI snapshot: [{"id":48993864476,"status":"in_progress","conclusion":null,"sha":"04c263986790000604a5a863323698d1af89dc69"},{"id":48993712511,"status":"completed","conclusion":"success","sha":"9358eb9ee1165f5a75dc09e82e00e50d59ca472e"},{"id":48993402470,"status":"completed","conclusion":"success","sha":"e84e61b83472576242eca8935c0412e86a4ac785"}]
- Prior numerical claims are formula-level only; reproducible executable test and actual Android benchmarks remain required. Do not infer screen-off failure from older versions.
- Next: verify latest CI and artifact identity, add reproducible regression tests, then assess device performance. Preserve Beta 27 and main; no release or paid services.

## Beta 28 device screenshot — 2026-12-12
User screenshot confirms Beta 28 displayed transcription and timings: import 0.118 s, decode 1.464 s, model preparation 2.862 s, model load 4.886 s, recognition and cleanup 77.456 s, total 86.797 s. Recognition/cleanup accounts for 89.2% of total. Audio duration, screen-off status and transcription fidelity not yet confirmed for this test. Prioritize profiling recognition, preserve model quality; do not infer speedup without matched baseline.

User confirmed both conditions: 65-second WhatsApp audio and screen off. Beta 28 completed in 86.797 s (1.335x audio duration). Transcription fidelity not yet confirmed. Preserve screen-off behavior and prioritize recognition performance.

## Alfa 20 — 2026-12-13
- 6196f7d: reject empty audio before decoding.
- 0f785f1: clear photo preview and invalidate pending results on activity destruction.
- Both changes committed; compilation and device tests for these commits not yet verified. No release. Photo metadata is not proof of AI generation.
