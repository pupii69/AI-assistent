# Installing Pupii's first on-device language model

The phone app uses Google's LiteRT-LM runtime. It runs the model locally on the phone; prompts and generated replies are not sent to a hosted inference API.

## Recommended starter model

Start with **Gemma 3 1B IT, dynamic-int4 QAT** from the LiteRT Community:

- [Model page and licence access](https://huggingface.co/litert-community/Gemma3-1B-IT)
- [Direct model file: gemma3-1b-it-int4.litertlm](https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.litertlm)

The upstream model card lists this variant at about 529 MB. Its published Android memory/performance figures are from a Samsung S24 Ultra, so they are not a promise of equivalent speed or memory use on a Note20 Ultra. Review and accept the Gemma licence on Hugging Face before downloading.

## Install it in AI-assistent

1. Download `gemma3-1b-it-int4.litertlm` to the phone.
2. Open AI-assistent.
3. Tap **Choose local AI model (.litertlm)**.
4. Select the downloaded `.litertlm` file in Android's file picker.
5. Keep AI-assistent open while it copies and loads the model. The first load can take several seconds and uses additional RAM.
6. When the status says **Local model loaded and ready**, send a normal chat message. Pupii will use on-device generation.

The app copies the model into its private files directory, so the original download can be moved or deleted after a successful import. The model is loaded again on later app starts. Use **Replace on-device model** to select another compatible file.

## Compatibility and fallback

- This integration accepts LiteRT-LM `.litertlm` files. It does not load GGUF files.
- The first backend uses the CPU for broad Android compatibility. GPU/NPU selection is deliberately not enabled until it has been tested on the target device.
- If the model is missing, incompatible, or fails to load, Pupii continues using the existing deterministic offline assistant.
- Memory-saving commands such as “remember that…” and local date/time commands stay on the phone's deterministic command path.
- The phone's floating Pupii service loads the same private model file when it starts. Its first response may use the fallback if model loading is still underway.
- No model file is bundled in the APK; this avoids making every app update hundreds of megabytes larger.

## Device validation still required

The project can compile the integration, but successful compilation does not prove the model loads or performs acceptably on the Galaxy Note20 Ultra. Validate first-load time, peak RAM, thermal behaviour, battery drain and response speed on the actual handset before treating it as production-ready.
