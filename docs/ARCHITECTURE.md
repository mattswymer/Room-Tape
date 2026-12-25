# Architecture overview

RoomTape is an Android application written in Kotlin with Jetpack Compose. Its product model separates AR-captured estimates from editable plan geometry.

## Main areas

- `core/model`: domain models for dimensions, points, rooms, walls, openings, and project structures.
- `core/geometry`: reusable geometric operations, room construction, calibration evaluation, and plan calculations.
- `feature/measure`: AR viewport and quick measurement modes.
- `feature/capture`: room-capture flow and state machine.
- `feature/editor`: editable 2D floor-plan surface and room editing.
- `feature/projects`: project entry and project navigation.
- `feature/settings`: preferences and unit conversion.
- `export`: plan and project output formats.
- `app/src/test`: JVM tests for core geometry, unit math, and flow behavior.

## Design principles

1. **AR measurements are estimates.** Tracking and point capture are device- and environment-dependent.
2. **Geometry remains editable.** Users should be able to inspect, refine, and enter verified dimensions.
3. **Keep core calculations testable.** Prefer pure Kotlin operations where possible rather than embedding geometry in UI composables.
4. **Persist project work locally.** Export/backup paths should be explicit and user-controlled.
5. **Represent uncertainty honestly.** Calibration can improve scale consistency but cannot remove point-placement errors or AR drift.

This document is a guide to the current repository layout, not a guarantee that every planned feature is complete.
