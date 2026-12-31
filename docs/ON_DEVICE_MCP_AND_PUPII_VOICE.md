# On-device MCP and Pupii voice

## What can run on the Galaxy Note20 Ultra

The Android phone can host the assistant's local tool runtime and an MCP-compatible endpoint. This is a better fit for Android than trying to launch the current Python server unchanged: the existing server depends on FastMCP, Uvicorn and httpx, and is packaged as a conventional Python web service. Android lifecycle, background execution and local-network security need explicit handling.

Recommended design:

- Keep the Android app and Kotlin assistant runtime as the owner of local state, permissions, memory and tool execution.
- Add a Kotlin local MCP bridge/service on loopback (or an in-process transport where possible). Bind only to localhost, not 0.0.0.0.
- Start it only while the assistant feature is active; stop it cleanly with the app/service lifecycle.
- Expose typed, allow-listed phone tools. Require Android runtime permissions and user confirmation for sensitive actions. Never expose arbitrary shell, file-system or unrestricted intent execution.
- Keep the Wear OS app as a client of the phone assistant over the Wearable Data Layer; do not run the main model or MCP server on the watch.

## What the existing Pupii MCP server actually does

The separate `Pupii-Sol-s/mcp/server.py` server exposes `speak(text)` and `voice_info()`. The `speak` tool sends text to the ElevenLabs Text-to-Speech API using the configured voice ID `siAKe4zCXHlXZLImxDof` and model `eleven_multilingual_v2`, then returns MP3 audio as base64.

Therefore:

- Running that Python MCP server on the phone would not make speech generation offline. It still calls ElevenLabs over the internet.
- The ElevenLabs voice ID is a reference to a hosted voice, not a downloadable voice model. It cannot by itself be copied into an offline Android app.
- To reproduce the same voice fully offline, we need an authorised/exportable voice model compatible with an Android TTS runtime, or a local voice-cloning model and suitable reference recordings. The existing ElevenLabs voice ID is not sufficient.
- If no exportable model is available, the practical first version is a local Kotlin MCP/tool bridge on the phone that securely calls the existing remote TTS service and plays the returned MP3. The phone still owns the conversation, memory and tool routing; only speech synthesis needs internet.

## Security and resource constraints

- Never embed an ElevenLabs API key or MCP bearer token in the APK, assets, source code or logs. Android Keystore encryption helps protect local user settings but does not make a provider API key safe to distribute in an app.
- Keep provider credentials on a trusted backend. The phone should authenticate to that backend using a revocable user/device credential.
- Add request timeouts, audio-size limits, cancellation, playback cleanup and clear offline/error states.
- Benchmark model RAM, cold start, generation speed, heat and battery on the exact Note20 Ultra variant before selecting a local speech or language model.
- Do not claim offline voice until speech synthesis has been tested with networking disabled.

## Implementation order

1. Add the Kotlin local tool/MCP boundary and lifecycle management.
2. Route assistant speech through a provider interface with Android TTS fallback.
3. Connect the existing Pupii voice endpoint as an optional online provider; keep credentials off-device.
4. Add a separate local TTS provider only after confirming a legally usable model and compatible runtime.
5. Add Watch5 playback/control through the phone, rather than duplicating the voice engine on the watch.

This is an architecture and feasibility note; it does not claim that an on-device MCP server or offline Pupii voice has already been implemented.

## Kotlin local tool boundary (implemented)

The shared `assistant-core` module now includes `LocalToolRegistry`. Trusted app code registers named handlers with a description, argument-size limit and optional confirmation requirement. Calls to unknown tools, malformed/oversized arguments and unconfirmed sensitive actions are rejected before a handler runs. Handler exceptions are converted to a generic failure result so implementation details are not returned to the assistant.

This is an in-process capability registry, not yet a network-facing MCP server. That is intentional: the phone app can dispatch tools without exposing a listening port. Android-specific handlers still need to enforce runtime permissions and should require confirmation for actions that send data, change settings or affect other people. The registry does not itself grant permissions or perform Android actions.
