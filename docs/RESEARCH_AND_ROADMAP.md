# External research and implementation plan

Last reviewed: 2027-01-01

This document records public projects and research that inform AI-assistent. We borrow architecture ideas and implement our own code; we do not copy third-party source code into this repository.

## Projects worth learning from

| Project | Useful ideas | Licence / reuse note |
|---|---|---|
| [Faraday](https://github.com/battlesbudz/Faraday) | Kotlin/Compose voice agent, on-device Gemma via LiteRT-LM, Whisper input, Piper output, long-term memory, tool calling, wake word and interruption. Its README recommends 12 GB RAM and reports its performance on a Galaxy Z Fold 6. | PolyForm Noncommercial 1.0.0. Treat as research/reference only; do not copy code or assets without checking the licence and intended use. |
| [Vesta](https://github.com/RisorseArtificiali/vesta) | Offline-first Android assistant, llama.cpp/GGUF, persistent memory, document RAG, model manager, explicit confirmations for risky device actions. | MIT. Attribution and licence notice required if code is reused. Its current app stack is Expo/React Native plus native Kotlin, unlike this repository. |
| [PalmClaw](https://github.com/ModalityDance/PalmClaw) | Native Android agent architecture: separate runtime, agent loop, session/context management, structured device tools, permission boundaries, memory and MCP integrations. | AGPL-3.0. Architecture reference only unless we deliberately accept its copyleft obligations. |
| [Google LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) | Production-oriented on-device LLM runtime, Kotlin APIs, hardware acceleration, model support and tool/function calling. | Apache-2.0. Strong candidate for a native Kotlin integration after a device compatibility spike. |
| [SmartRAG: Native Graph-Based RAG for Mobile Device](https://arxiv.org/abs/2607.14661) | Perception, Memory, Focus and Thinking roles; provenance-preserving knowledge graph; hybrid graph, lexical and dense retrieval; incremental entity recognition. | Research inspiration. We have implemented a small lexical memory foundation, not the paper's complete system. |
| [PalmClaw: A Native On-Device Agent Framework for Mobile Phones](https://arxiv.org/abs/2607.13027) | Structured device tools with explicit arguments/results and clear execution boundaries. | Research inspiration; source project is AGPL-3.0. |

## What has been adopted in AI-assistent

- The phone remains the primary runtime; the watch remains a companion interface.
- User-approved facts are now structured records with IDs, category, timestamp, source and confidence.
- Existing newline-based facts are migrated to the new record format on first access.
- Local lexical retrieval can answer questions such as "What do you know about my watch?" using saved facts.
- Memory is bounded to 100 records, deduplicated, and remains in private app storage.
- The memory index is deterministic and independently unit tested. It does not train or fine-tune the language model.
- The optional ElevenLabs MCP voice service remains a speech-output provider, not the assistant's reasoning engine.

## Recommended architecture

1. **Phone runtime:** Keep Android/Kotlin as the source of truth for sessions, permissions, memory and tool execution.
2. **Local model:** Prototype LiteRT-LM first because this project is already Kotlin/Android. Keep a runtime interface so llama.cpp/GGUF remains a possible alternative.
3. **Memory:** Grow from structured records to provenance-aware relations and hybrid retrieval. Add embeddings only after measuring storage, latency and RAM.
4. **Agent loop:** Add typed tools with explicit schemas, permission checks, confirmation for consequential actions, bounded execution and an audit trail.
5. **Voice:** Keep the existing optional ElevenLabs MCP voice; later add offline speech recognition and offline TTS so basic conversation works without a network.
6. **Watch:** Keep the watch lightweight; route requests to the phone and return results. Add watch-side inference only if real device testing shows it is useful.

## Device and model validation gates

The target phone is a Galaxy Note20 Ultra. Do not assume that benchmarks from a Pixel 10 Pro or Galaxy Z Fold 6 apply to it. Before selecting a model or runtime:

- Identify the exact chipset, available RAM and Android build on the target handset.
- Test CPU and GPU backends separately.
- Measure cold start, first-token latency, tokens/second, peak memory, thermal throttling and battery drain.
- Start with a small quantized model; test a 1B–2B class candidate before considering larger models.
- Keep a deterministic non-LLM fallback if model loading fails or memory is low.
- Download model files only after the user chooses a model and has enough free storage.

## Next milestones

- [x] Structured local memory records and lexical retrieval.
- [x] Backward-compatible migration of saved facts.
- [ ] Add a proper model-runtime interface and model download/selection screen.
- [ ] Run a LiteRT-LM Android compatibility spike on the actual Note20 Ultra.
- [ ] Add local inference and conversation context injection.
- [ ] Add typed, permission-gated Android tools with confirmation and tests.
- [ ] Add offline speech input/output and user-controlled wake-word activation.
- [ ] Validate phone/watch messaging and voice playback on physical devices.

## Important limitations

The current assistant is still a deterministic command-and-memory engine, not a generative local LLM. The new memory retrieval is lexical rather than semantic. No Faraday, Vesta or PalmClaw source code has been copied. A successful CI build will verify compilation and tests, not performance or compatibility on the user's phone.


## Memory context preparation

The shared core now includes `MemoryContextBuilder`, which selects relevant explicitly saved facts, labels them by category, strips embedded line breaks, and applies a character budget. This is a tested prompt-context boundary for the future on-device model; the current deterministic reply engine does not yet call an LLM or consume this context. It is deliberately retrieval, not model training.
