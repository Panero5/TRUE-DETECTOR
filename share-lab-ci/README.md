# Android share laboratory
This branch-only job checks Android 15/API 35 on an x86_64 emulator. A separate
test app creates a content URI for a locally generated synthetic Spanish Piper
sample. The lab rejects an ungranted URI and receives granted Android SEND
events through EXTRA_STREAM and ClipData. After reading, the same offline Opus
preparation and Tropa INT8 run locally in the receiver's Android WebView.
The logs print only the synthetic control's categorical outcomes, not audio.
This is not WhatsApp, not physical hardware and not a release of the application.
No files, artifacts, APKs, keys, ONNX models or audio are uploaded by this job.
Upstream model and decoder bundles are downloaded with pinned hashes into the
runner. Only the ephemeral runner builds the two APKs. Standard public runner.
