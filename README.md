# ScribeLocal

100% offline Android AI Voice Notes & Meeting Assistant (Arabic RTL & English).

## Features
- Background 16 kHz mono 16-bit PCM WAV recording (`AudioRecordingService`)
- Offline Speech-to-Text via `whisper.cpp` (pinned `v1.7.1`)
- Offline Summarization & Action Items via `llama.cpp` (pinned `b3800`) + Qwen2.5 GGUF
- Resilient JSON parsing & map-reduce chunking for long recordings
- Offline Arabic ⇄ English translation via Google ML Kit On-Device Translation
- Room + FTS4 fast local search
- Checkable tasks & local `AlarmManager` reminders (with `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` restore)
- On-device Model Manager (HTTP Range resumable download + SAF `.bin`/`.gguf` import)

## Local Submodule Setup (Optional — GitHub Actions handles this automatically)
```bash
mkdir -p third_party
git submodule add https://github.com/ggerganov/whisper.cpp third_party/whisper.cpp
git submodule add https://github.com/ggerganov/llama.cpp third_party/llama.cpp
git -C third_party/whisper.cpp checkout v1.7.1
git -C third_party/llama.cpp checkout b3800
```

## Build APK via GitHub Actions
1. Push this repository to GitHub on branch `main`.
2. Open the **Actions** tab and wait for **Build Debug APK** to finish (or trigger it manually via *Run workflow*).
3. Download `ScribeLocal-debug-apk` from the workflow artifacts.
