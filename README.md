# Swipe Polish: on-device LLM behind an EditText

A prototype Android app with one chat-style text field. Type a message, **swipe right** on the
field and an on-device model fixes and polishes it. **Swipe left** undoes. No network calls: the
app has no `INTERNET` permission and the model runs locally with
[LiteRT-LM](https://ai.google.dev/edge/litert-lm/android).

- Default model: Gemma 3 270M (instruction tuned). Gemma 3 1B can be selected for comparison.
- Styles: **Fix only** (default: fix typos and grammar, keep tone, slang, emoji, @mentions, links),
  **Formal**, **Casual**. Styles are data (`PolishRule`), so more can be added without new code.
- The model loads on the first swipe and unloads after 10 s without a swipe.
- An overlay shows load time, generation time and memory for every polish, plus a log of raw
  model output so prompts can be tuned.

## Project layout

| Module | What it is |
| --- | --- |
| `polish-core/` | Kotlin Multiplatform module, pure Kotlin (no Android APIs): style rules, prompt building, output guard, undo history, swipe thresholds. Unit tested. This is the part a future iOS app reuses. |
| `app/` | Android app: `PolishEditText` (swipe detection), `LiteRtLmBackend` (LiteRT-LM), `PolishController` (background thread, load on demand, idle unload), memory probe, the one screen. |

The seam between the two is `LlmBackend` (`load` / `generate` / `unload`). For iOS, implement it
with LiteRT-LM's Swift API, enable the iOS targets in `polish-core/build.gradle.kts`, and call
`Polisher` from Swift.

## 1. Get the model files (on your computer)

The Gemma models on Hugging Face are gated: sign in, open the model page and accept the Gemma
license once.

| Model | Hugging Face repo | File | Size |
| --- | --- | --- | --- |
| Gemma 3 270M (default) | [litert-community/gemma-3-270m-it](https://huggingface.co/litert-community/gemma-3-270m-it) | `gemma3-270m-it-q8.litertlm` | ~304 MB |
| Gemma 3 1B (comparison) | [litert-community/Gemma3-1B-IT](https://huggingface.co/litert-community/Gemma3-1B-IT) | `gemma3-1b-it-int4.litertlm` | ~584 MB |

Download in the browser from the "Files and versions" tab, or with the Hugging Face CLI:

```bash
pip install -U huggingface_hub
hf auth login   # paste a read token from huggingface.co/settings/tokens
hf download litert-community/gemma-3-270m-it gemma3-270m-it-q8.litertlm --local-dir ~/models
hf download litert-community/Gemma3-1B-IT gemma3-1b-it-int4.litertlm --local-dir ~/models   # optional
```

Use the plain files above. The repos also contain chip-specific builds (`...qualcomm.sm8650...`,
`...mt6991...`) for NPUs; ignore those for now.

Model files are in `.gitignore` and must never be committed.

## 2. Build and install the app

Requirements: Android Studio (recent stable), a **real arm64 Android phone** (Android 8.0+) with
USB debugging on. The x86 emulator is not supported because LiteRT-LM ships arm64 libraries.

1. Open the repository folder in Android Studio and let Gradle sync.
2. Pick your phone and press Run. Or from a terminal: `./gradlew :app:installDebug`.
3. Open the app once, so its files folder exists.

## 3. Put the model on the phone

**Option A, bundle it in the APK (default, simplest):** before building, put the file here
(the folder is git-ignored, so the model is never committed):

```bash
mkdir -p app/src/main/assets/models
cp ~/models/gemma3-270m-it-q8.litertlm app/src/main/assets/models/
```

Build and run as usual. On first launch the app copies the model out of the APK into its
storage (LiteRT-LM needs a real file path), shows "Unpacking…", and selects it as the default.
The APK grows by ~304 MB, and the phone keeps two copies (APK + unpacked), which is fine for a
prototype but not how a shipping app would do it.

**Option B, adb:**

```bash
adb shell mkdir -p /sdcard/Android/data/com.ondevicellm.demo/files/models
adb push ~/models/gemma3-270m-it-q8.litertlm /sdcard/Android/data/com.ondevicellm.demo/files/models/
adb push ~/models/gemma3-1b-it-int4.litertlm /sdcard/Android/data/com.ondevicellm.demo/files/models/   # optional
```

Then close and reopen the app; the model appears in the dropdown.

**Option C, no adb:** copy the `.litertlm` file to the phone (USB file transfer, Google Drive,
etc.), tap **Import model file…** in the app and pick it. The app copies it into its own folder.

### Which model is the default

`polish.defaultModel` in `gradle.properties` names the file the app selects on launch
(currently Gemma 3 1B). If that file isn't on the phone, the app falls back to the bundled model,
then the smallest one. Picking another model in the dropdown is remembered until the default
in `gradle.properties` changes.

## 4. Try it

1. Pick a style (Fix only is the default).
2. Type something like `hey r u comming tonite? i cant beleive its friday 😄`.
3. Swipe right quickly across the field. The first swipe also loads the model, so it is slower.
4. Swipe left to undo.

The grey box shows the last polish:

- `load` / `generate` / `total`: milliseconds. `warm` means the model was already loaded.
- `anon`: memory the app really holds (heap, KV cache, activations). **This is the number to watch
  against the memory budget.**
- `file`: the memory-mapped model file. These pages are read-only and Android can drop them under
  memory pressure, but they still count in RSS.
- `peak RSS`: the highest point during the polish.

For comparable numbers, measure a cold swipe (wait more than 10 s so the model unloads) and a
warm swipe (swipe again right away). The log under the box shows input, raw model output and
final output for each polish, including why an output was rejected.

## How a polish works

1. `Polisher` refuses empty text and text over 500 characters (chat messages only).
2. The prompt is a plain pattern, with no chat template, that the model continues:
   `Typo: <example>` / `Fixed: <example>` six times, then `Typo: <your message>` / `Fixed:`.
   The first line of the reply is the answer. Decoding is greedy (`topK = 1`). On stock Gemma 3
   270M this was the only format tested that never echoed an example, refused or answered the
   message (chat-template formats did all three).
3. `OutputGuard` cleans the reply (strips "Sure, here's…", quotes, trailing explanations) and
   rejects it if it is too long, too different from the input (the model answered the message
   instead of fixing it), dropped an emoji, link, @mention or #tag, or added a greeting in Fix
   only. A rejected output leaves your text untouched.
4. If you typed while it ran, the result is discarded.

## Guesses to check on a real phone

These are first guesses, marked in the code with `GUESS`:

- **Memory.** The only published 270M `.litertlm` is 8-bit (~304 MB on disk). Most of that is
  mapped file pages, not anon memory, but the RSS number will look big. If the anon number is
  still too high, next steps are an int4 conversion of 270M, a smaller KV cache, or a separate
  `:polish` process that is killed after idle.
- `maxNumTokens = 512` for the KV cache. The model file may ignore it.
- Swipe thresholds: 48 dp, at least 150 dp/s, mostly horizontal.
- Few-shot examples per style. **Quality ceiling:** stock 270M fixes about half the typos in our
  test set and leaves the rest. Formal and Casual are marked experimental because stock 270M
  mostly replies to the message instead of rewriting it. Fine-tuning 270M on typo/fix pairs, or
  comparing against Gemma 3 1B, is the next step.
- Guard limits per style (`maxLengthRatio`, `minSimilarity`) in `BuiltInRules.kt`.
- `minSdk 26`.
- GPU backend: the 270M model card says GPU support is still in progress, so CPU is the default.

## Run the core tests

```bash
./gradlew :polish-core:jvmTest
```
