# AI-assistent

A phone-first Android personal assistant with a Wear OS companion.

## Pupii-Sol-s

![Pupii-Sol-s](assets/anima/file_00000000d43481fa82e97f8c15562e5f.png)

## Modules

- `phone` — Android phone application, speech input/output, local assistant runtime and private memory.
- `watch` — Wear OS companion delivered as the watch-targeted variant of the same `ai.assistent` Play Store app.
- `assistant-core` — shared conversation models, memory and prompt preparation.
- `local-language` — shared on-device language-model contracts and model metadata.
- The phone app integrates Google's LiteRT-LM runtime for local `.litertlm` model inference.
- `assets/anima`, `assets/normal`, `assets/doggy` — reserved asset collections.

## Current implementation

### Phone
- Compose-based assistant interface with Pupii Solís's portrait displayed during conversations, center-cropped with a 5% zoom to remove thin black bands at the top and bottom.
- User-started floating Pupii chat-head overlay, using the same portrait, which can stay above other apps after Android overlay permission is granted.
- The floating portrait can be dragged; tapping it opens a compact chat panel and the minimise control closes the panel without stopping the bubble.
- Floating chat includes a text composer and Send button; the keyboard Send/Enter action submits messages.
- The floating service runs as a foreground service with a persistent notification and does not start background microphone listening.
- The same portrait is packaged from the shared `assets/anima` folder and displayed on the Wear OS companion with the same 5% center crop.
- Android speech recognition through `RecognizerIntent`.
- Spoken responses through Android Text-to-Speech by default.
- Optional ElevenLabs speech through the existing Pupii-Sol-s MCP service, with automatic Android TTS fallback.
- Offline starter responses for greetings, date and time.
- Private structured local memory for saved facts, categories, timestamps and provenance.
- Local keyword retrieval for questions about previously saved facts.
- Shared in-process allow-listed tool registry with bounded arguments and confirmation gates for sensitive actions.
- Phone runtime currently registers local `get_time` and `get_date` tools; users can say `show tools` or `run tool get_time`.
- Bounded conversation prompt builder prepares role-labelled chat history and relevant saved memories. `prepareModelPrompt()` feeds this context to the local inference runtime.
- Users can import a `.litertlm` model from device storage in the phone app. The app copies it into private storage, loads it on a background thread, and uses it for chat; a previously imported model is loaded again on app start.
- Phone chat and the floating Pupii panel share one in-process assistant/model instance, avoiding duplicate model loads and excess RAM use. Explicit memory, saved-name, greeting and device utility commands remain on the deterministic local path.
- Automatic migration of saved facts from the earlier memory format.
- Local conversation history (last 50 turns).
- Wear OS message listener for watch requests.
- The phone app can open the companion app listing directly on connected watches using Wear Remote Interactions. The watch owner confirms installation in Google Play; Android does not silently install watch apps from a phone app.

### Watch
- Wear OS companion screen.
- Voice capture through the system speech recognizer.
- Sends requests to the paired phone using Google Play services Wearable MessageClient.
- Displays the phone's response while the watch app is open.

### Important limitations
- A real on-device inference backend is integrated using Google's LiteRT-LM Android runtime. It runs locally with the CPU backend and accepts `.litertlm` models (not GGUF files). No model is bundled in the APK: import one in the app to enable generative replies. Without a model, the deterministic offline starter remains the fallback.
- Memory retrieval is currently lexical, not semantic, and facts are saved only when explicitly requested.
- Speech recognition is provided by Android's installed recognition service and may require a network connection.
- Phone and watch variants share the `ai.assistent` application ID and are built with distinct version codes for Play multi-APK delivery. The watch declares itself non-standalone because it depends on the phone assistant.
- To distribute both variants, upload the phone and watch APKs to the same Google Play Console listing using the Wear OS multi-APK setup and the same signing key. A locally sideloaded phone APK cannot silently push-install the watch APK; the in-app button opens the Play Store page on the connected watch so the user can confirm installation.
- Watch messaging requires Google Play services and a paired, connected Wear OS device.
- The floating overlay requires the user to explicitly enable it and grant Android's “Display over other apps” permission. Android may restrict foreground services or overlay behaviour depending on device settings and OS version.
- The floating chat uses the same on-device model backend when its service has finished loading the imported model; it falls back to the deterministic engine if no model is loaded.
- The conversation prompt builder sanitizes role-labelled context and prioritizes the current user request and newest conversation history within its character budget before local inference.
- Prompt-builder tests cover relevance filtering, tight context budgets, and exclusion of older history without confusing message numbers that share a text prefix.
- A persistent wake-word service and background microphone listening are not implemented. Model performance and memory use still need validation on the physical Galaxy Note20 Ultra.
- A successful CI build confirms compilation and unit tests, not live ElevenLabs connectivity or physical-device playback.

## Optional ElevenLabs voice

The phone app can use the separate `pupii69/Pupii-Sol-s` MCP service for Pupii's ElevenLabs voice. In the phone app, open **Voice settings** and enter the deployed HTTPS MCP endpoint ending in `/mcp` plus the separate `MCP_ACCESS_TOKEN` configured in the hosting provider. The access token is encrypted at rest using Android Keystore. The ElevenLabs API key stays on the MCP server and must never be entered into the app.

The app performs MCP initialization, discovers the `speak` tool, requests MP3 audio, and plays the returned audio. If the endpoint is not configured or a request fails, it falls back to Android Text-to-Speech. The app cannot verify a live connection until a real endpoint and token are configured on a device. Deploying or changing the MCP service is a separate operation from building this Android app.

## Research and roadmap

See [docs/RESEARCH_AND_ROADMAP.md](docs/RESEARCH_AND_ROADMAP.md) for research into Faraday, Vesta, PalmClaw, Google LiteRT-LM and SmartRAG, including licence notes, the proposed architecture and device-validation milestones. We use their published ideas as references and have not copied their source code.

## Build

Requirements:
- JDK 17
- Android SDK Platform 35
- Android Gradle Plugin 8.10.1 (Gradle 8.11.1)
- Android Studio with Kotlin support

Open the repository in Android Studio and sync Gradle. Build both debug applications with:

```bash
gradle --no-daemon test assembleDebug
```

The phone and watch APKs are generated under their respective `build/outputs/apk/debug/` directories.

## Tests

The shared assistant-core message and reply models have JVM unit tests. GitHub Actions runs the test task before assembling the phone and watch debug APKs.

## Architecture direction

The phone is the primary assistant host. The watch is a lightweight remote interface. The floating chat-head is an optional user-controlled entry point that lets Pupii stay accessible while other phone apps remain in use. The phone now has a real local inference path. Next milestones are device testing and tuning, model download management, streaming UI polish, then safe, permission-gated Android actions.
