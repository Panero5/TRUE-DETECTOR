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
