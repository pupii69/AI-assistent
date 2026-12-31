# AI-assistent

A personal Android voice assistant with a phone-first runtime and a Wear OS companion.

## Project modules

- `phone` — Android phone app and assistant runtime host.
- `watch` — Wear OS companion app for voice requests, responses and phone/watch status.
- `assistant-core` — shared Kotlin assistant logic, conversation models and local memory interfaces.

## Development status

Initial project scaffold. Voice interaction, local model integration, persistent memory, device actions and phone/watch Data Layer messaging are being developed in stages.

## Build

Requires JDK 17 and Android SDK. Open this repository in Android Studio and allow Gradle sync. Build variants and SDK requirements will be documented as the project is verified.

## Design principles

- Phone is the primary processing device.
- Keep conversations and memory local by default.
- Request Android permissions only when a feature needs them.
- Use explicit user actions for sensitive device operations.
- Watch communicates with the phone; it is not a second independent AI runtime.
