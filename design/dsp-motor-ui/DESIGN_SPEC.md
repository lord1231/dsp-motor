# DSP MOTOR — Premium Audio DSP UI Design Specification

**Version:** 1.0  
**Status:** Design handoff / prototype  
**Target:** Android application  
**Repository baseline inspected:** `app/src/main/java/com/ornek/dsp/PremiumUi.kt`  
**Implementation boundary:** This package adds design artifacts only. It does not modify existing Kotlin, DSP, service, persistence, manifest, or build files.

## 1. Objective
Establish a consistent, responsive premium automotive-audio interface for DSP MOTOR. Preserve the current application's existing behavior and persisted preference keys when the design is later implemented by the application engineer.

## 2. Visual system
- Canvas: `#080D13`; elevated panels: `#101923` / `#14212D`.
- Primary accent: electric cyan `#00D9FF`; secondary blue `#078BC4`.
- Text: `#EEF7FC`; secondary text: `#8DA2B2`.
- Status colors: green `#35D69A`, amber `#FFC857`, red `#FF6275`.
- 8 px spacing base; cards 14–16 px radius; thin low-contrast borders.
- Typography: compact technical labels, clear numeric values, high contrast.
- Responsive layout: desktop/tablet side navigation; phone bottom navigation; no horizontal page overflow.

## 3. Information architecture
1. Dashboard — DSP service state, master preamp, headroom summary, input/output status, dynamics summary.
2. 33-Band EQ — frequency controls, gain range -12 to +12 dB, flat/reset/bypass affordances.
3. Crossover — front/rear/subwoofer groups; HPF/LPF and slope controls; response plot.
4. Time Alignment — per-channel delay in milliseconds and distance in centimeters.
5. Dynamics — compressor, limiter, DCR, bass-management sections.
6. Output Routing — eight output-to-speaker assignments.
7. Presets — factory and user profiles, active profile state.
8. Premium Audio — one consolidated destination for original DSP MOTOR spatial/tonal processing concepts.

## 4. Existing implementation compatibility
The currently inspected `PremiumUi.kt` exposes Dashboard, 33-Band EQ, Presets, Headroom, and System. It persists `preamp`, `gains`, `auto`, `comp`, `limiter`, and `ceiling` through SharedPreferences and delegates service actions through callbacks. These contracts must not be renamed or silently reinterpreted during UI implementation.

The current UI source explicitly distinguishes service state from verified audio processing. Retain this distinction in all status indicators. A running service is not proof of live PCM processing.

## 5. Interaction and state rules
- Every control must have a defined source of truth and persistence policy before being wired.
- Do not imply that prototype-only controls change the DSP engine.
- Disable or label unavailable features until their processing path is implemented and device-tested.
- Avoid calling a service restart on every slider movement if the eventual audio architecture supports safe parameter updates; define and test the update contract first.
- Preset selection must use existing validation and preset serialization contracts.
- Show units explicitly: dB, Hz/kHz, ms, cm, dB/Oct.

## 6. Accessibility and device behavior
- Minimum touch target: 48 dp.
- Support Android font scaling and narrow portrait screens.
- Use labels in addition to color for status.
- Keep critical values readable at 360 dp width.
- Sliders and numeric inputs must expose current values and units to accessibility services.
- Bottom navigation must remain reachable above system gesture/navigation insets.

## 7. Module acceptance criteria
- Dashboard: service state and audio-processing verification are separate.
- EQ: all 33 bands represented; values constrained to the supported range; reset and flat semantics documented.
- Crossover: filter type, cutoff, slope, channel/group scope and actual DSP availability are explicit.
- Time Alignment: units and distance-to-delay conversion are documented and tested.
- Dynamics: thresholds, ratios, attack/release units and processing order are defined before activation.
- Routing: no duplicate or invalid output assignment unless the engine explicitly supports it.
- Presets: load/save behavior, validation, migration and persistence are tested.
- Premium Audio: no Dolby/DTS/THX certification or licensed-feature claims without authorization; describe original algorithms accurately.

## 8. Delivery and verification
The accompanying `preview.html` is a standalone visual interaction prototype. It is not an Android screen, does not connect to audio, does not persist application settings, and does not verify DSP processing. Use it for visual review and implementation handoff only.

Before production integration:
1. Map each screen to existing Kotlin components and state contracts.
2. Implement on a separate feature branch.
3. Run formatting, unit tests and Android build.
4. Verify service lifecycle and parameter updates on a physical device.
5. Confirm all visible controls either work or are explicitly marked unavailable.
6. Do not merge until CI is green and device verification is recorded.

## 9. Explicit exclusions
No existing application file is changed by this design-only deliverable. No DSP algorithm, native audio path, foreground service, Android manifest, database/preferences schema, or release APK is modified.
