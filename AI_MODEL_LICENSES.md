# LifePilot — AI Model Licences

## Runtime

- **llama.cpp / ggml**, tag b13721, MIT licence. Built from source into the app (arm64 only). It runs on the CPU, fully on the phone.
- **whisper.cpp**, commit c331e9c (v1.9.6+), MIT licence. Speech recognition; its model code is built against llama.cpp's ggml, so the app has one copy of ggml.

## Models

No model is bundled in the APK. The user adds one from the AI models screen (More → AI models → Add a model file). The app never downloads a model by itself.

The weights licence is separate from the runtime licence. A model is listed here only if its licence allows free use and redistribution.

| Model | File | Size | Licence | Source | SHA-256 |
|---|---|---|---|---|---|
| Qwen3 0.6B (Q4_0) | `Qwen3-0.6B-Q4_0.gguf` | 428,970,080 bytes | Apache 2.0 | huggingface.co/ggml-org/Qwen3-0.6B-GGUF | `da2572f16c06133561ce56accaa822216f2391ef4d37fba427801cd6736417d4` |
| Qwen3.5 0.8B (Q4_0) | `Qwen3.5-0.8B-Q4_0.gguf` | 563,036,064 bytes | Apache 2.0 | huggingface.co/ggml-org/Qwen3.5-0.8B-GGUF | `57d1997790d1744fba5b40a7317df71ea5e2acee28c47e78f0cce39c0703f8cf` |

### Speech recognition

| Model | File | Size | Licence | Source | SHA-256 |
|---|---|---|---|---|---|
| Whisper base, multilingual (Q5_1) | `ggml-base-q5_1.bin` | 59,707,625 bytes | MIT (OpenAI Whisper weights; ggml conversion by the whisper.cpp project) | huggingface.co/ggerganov/whisper.cpp | `422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898` |

Added in AI models and settings → Voice → Add speech model, and kept in the app's private folder (`files/speech`). The app checks the file starts like a Whisper ggml file before copying. It is loaded when the user taps the microphone and leaves memory after a minute without use.

### Search by meaning

| Model | File | Size | Licence | Source | SHA-256 |
|---|---|---|---|---|---|
| multilingual-e5-small (Q8_0) | `multilingual-e5-small-q8_0.gguf` | 132,439,008 bytes | MIT (intfloat) | huggingface.co/TwinSunsLLC/multilingual-e5-small-gguf | `e011debc1208e31bf7b6aebee2d9fc8bd2ca11694a77ed66ac9d0c9d0a877c93` |

Added in AI models and settings → Search by meaning → Add search model. Not every conversion works: keisuke-miyako/multilingual-e5-small-gguf-q8_0 has the wrong word table and is refused by the app.

The text models are candidates for the test phone (Galaxy A21s, about 3.7 GB RAM, no dot-product instructions). Results from the phone are in TESTING_REPORT.md.

## How a model is checked

1. The app reads the GGUF header before copying. A file that is not GGUF, or uses an unknown version, is refused.
2. It checks free storage (model size plus 300 MB).
3. Before loading, it estimates RAM (file size + about 40 KB per context token + 200 MB) and refuses if the phone has less available.
4. The model loads only when the assistant needs it and unloads after the idle time set in the AI models screen, or when Android asks apps to free memory.
