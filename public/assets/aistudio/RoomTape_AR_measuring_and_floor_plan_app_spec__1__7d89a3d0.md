# RoomTape: AR measuring and floor plan app spec

Prepared for Matt’s developer · December 25, 2026 · “RoomTape” is a placeholder name

## 1. Summary

RoomTape is an Android app with two jobs: measure anything you aim the camera at, and build editable, multi-level floor plans that can be saved and continued later.

Five decisions shape the whole design:

1. **Native Android (Kotlin, Jetpack Compose, ARCore).** The app depends on close control of tracking, depth and the camera.
2. **Capture one room at a time, then join rooms in a 2D editor.** AR tracking drifts over long walks, so a whole house should never depend on one continuous scan.
3. **AR captures, the editor owns the truth.** A saved plan is plain geometry. It does not depend on AR anchors surviving between sessions.
4. **Every number can be corrected by hand.** Phone AR is an estimate. A tape-measured value always wins.
5. **Store metres, display anything.** Units are a formatting choice and never change saved data.

## 2. Goals and limits

**Version 1 includes:** quick measuring (distance, path, area, height, box), room capture, a floor plan editor, doors, windows and fixtures, multiple levels, saved projects, unit conversion, and PDF/PNG export.

**Version 1 leaves out:** automatic recognition of walls or furniture, cloud accounts and sync, collaboration, iOS and a 3D walkthrough.

**Accuracy limits to state openly in the app:**

- Depth is most accurate from about 0.5 to 5 m, and error grows quickly with distance.
- Blank walls, glass, mirrors, shiny or very dark surfaces and poor light all reduce accuracy.
- Very small objects are a poor fit.
- The app is suitable for planning and furniture fit. It is not for cutting material, ordering countertops or legal survey work.

## 3. Who uses it and what they need

| User moment | What they want | What the app does |
| --- | --- | --- |
| “Will this couch fit?” | An answer in seconds | Quick Measure opens straight to the camera |
| “I need a plan of my house” | Guidance, and no lost work | Room-by-room wizard with autosave |
| “I did downstairs last week” | Pick up where they left off | Open project, choose level, add a room at a doorway |
| “That wall is wrong” | A quick fix without rescanning | Tap the dimension and type the real value |
| “Send this to someone” | A clean, readable drawing | Scaled PDF or image through the share sheet |

## 4. Screens and navigation

```
Home (Projects)
├── Quick Measure (AR)
│     └── Save to project / Quick saves
├── New Floor Plan
│     └── Name, units, first level
├── Project
│     ├── Level tabs: Basement | Ground | Upper | +
│     ├── Plan editor (2D)
│     │     ├── Add room: Scan | Draw | Type dimensions
│     │     └── Add door, window, stairs, fixture, note
│     ├── Measurements and photos
│     └── Export
├── Unit converter
└── Settings
```

**Home.** Two large buttons, **Measure** and **New floor plan**, above a list of recent projects with a thumbnail, level count and last-edited date. The most recent project has a **Continue** button. Long-press offers rename, duplicate, back up and delete (with undo).

**AR screen.** The same layout is used for measuring and scanning so people learn it once.

```
┌──────────────────────────────┐
│ ✕     Living Room     ft-in  │
│   “Aim at a floor corner”    │
│                    [minimap] │
│                              │
│             ⌖                │
│          12′ 4½″             │
│        ● Good tracking       │
│                              │
│   ↶        ( ＋ )      Done  │
│ Distance Path Area Height Box│
└──────────────────────────────┘
```

- Points are placed with the **centre crosshair and a large ＋ button**, not by tapping the object. A finger never covers the target and the phone shakes less.
- A live line and length follow the crosshair from the last point.
- The crosshair changes shape and the phone gives a light vibration when it snaps to an existing point, edge or right angle.
- There is one instruction at a time, in plain language: “Move your phone slowly side to side,” or “Too dark, turn on a light.”
- Undo is always in the same place.
- The mode strip appears only in Quick Measure. Scanning a room shows the current step there.

**Plan editor.** A full-screen canvas with pan and pinch zoom. Tapping an item opens a bottom sheet with its properties. A floating **＋** adds things. Top bar: level picker, undo, redo, layers, export. It supports landscape.

## 5. User flows

### 5.1 First launch

1. One screen explains the two things the app does.
2. Camera permission is requested only when the person first opens an AR screen.
3. The app checks ARCore support and installs or updates Google Play Services for AR if needed.
4. A short animation shows how to move the phone.
5. On unsupported phones, AR buttons explain why they are off. Drawing, typing dimensions, editing and export still work.

### 5.2 Quick Measure

| Mode | Steps | Result |
| --- | --- | --- |
| Distance | Mark A, mark B | Straight-line length, plus horizontal and vertical parts |
| Path | Mark several points | Each segment and the total |
| Area | Outline a shape on one surface, close it | Area and perimeter |
| Height | Mark the base, tilt up to the top, mark | Height above the base |
| Box | Mark two base corners, drag out the depth, then the height | Length × width × height, footprint and volume |

Tap any result to change units, rename it, attach a photo, copy it or save it.

### 5.3 Scanning a room

1. **Find the floor.** The app waits for a stable floor plane.
2. **Mark corners** in order around the room. A minimap draws the outline as it grows.
3. **Close the room** by snapping to the first corner.
4. **Set ceiling height** by aiming where a wall meets the ceiling, typing it, or using the level default.
5. **Add doors and windows.** Tap a wall on the minimap, then mark the left and right sides. For windows also mark the sill and top.
6. **Review.** A 2D preview offers **Square up corners**, warns about odd results (crossing walls, very short walls) and lets the user fix any dimension.
7. **Name the room** and save.

**When a corner is hidden by furniture:** switch to **Wall mode**. The user marks two points along each visible wall base and the app calculates where neighbouring walls meet. A corner can also be dragged or typed afterwards.

**If tracking is lost:** freeze capture, say why, and ask the user to aim back at an area already scanned. Never silently accept points while tracking is poor. If the AR session had to restart, the user re-aims at two earlier corners to line the draft back up.

### 5.4 Joining rooms

After the second room, the app asks **“Which doorway connects these?”** The user taps the door in each room. The app rotates and moves the new room so the doors face each other, separated by the wall thickness. The user can nudge or rotate it. Without a shared door, they drag it into place and edges snap.

### 5.5 Continuing a saved project

Open the project, pick a level, tap **Add room**, then scan and join it at an existing doorway. To recheck an old room, choose **Remeasure wall** from that wall’s menu. The app shows old and new values and changes nothing until the user accepts.

### 5.6 Levels and stairs

- Each level has a name, order, floor elevation and default ceiling height.
- A new level can start empty or copy the outline of the level below.
- The level below appears as a faint underlay for alignment.
- A staircase is one object linked to two levels, drawn with an up or down arrow on each.

### 5.7 Calibration

Calibration compares the app with something whose true length is known. A **Calibrate** ruler button sits on every AR screen.

**Quick method, before measuring**

1. The app asks for a reference at least 1 m (about 3 ft) long, ideally 2 m. An extended tape measure works well.
2. The user types its true length, then marks both ends three times.
3. The app shows the result in plain words, such as “Reading 2% long. Apply correction?”
4. A **Calibrated** badge stays on screen until the AR session ends.

**Easiest method, after scanning a room**

The user measures one long wall with a tape and types it in. The app asks **“Fix this wall only, or adjust the whole room to match?”** and previews the change before applying it.

**Rules for the developer**

- Correction factor = true length ÷ measured length, using the median of the trials.
- Ask the user to retry if trials differ by more than 1%. Refuse a correction over 5%, because something else is probably wrong. Treat both limits as starting values to tune.
- Save the factor with the room, not as a permanent phone setting. A new session starts uncalibrated.
- Scale AR-derived points in all directions. Keep the raw points so it can be undone.
- Never change typed (Verified) values.
- Do not offer small references such as a bank card. A tiny tapping error would become a large correction.

Calibration can only remove a consistent over- or under-reading. It cannot fix shaky points or drift, so stage 0 should test how much it helps.

## 6. Floor plan contents

| Category | Items | Editable properties |
| --- | --- | --- |
| Structure | Walls, half walls, columns | Length, thickness, interior or exterior |
| Openings | Single, double, sliding, pocket, bifold and garage doors; cased openings | Width, height, position, hinge side, swing direction |
| Windows | Fixed, sliding, hung, casement, bay (later) | Width, height, sill height, position |
| Circulation | Straight, L and U stairs | Width, step count, direction, linked level |
| Bathroom | Toilet, sink, vanity, tub, shower | Size, rotation |
| Kitchen and laundry | Fridge, range, sink, dishwasher, counters, washer, dryer | Size, rotation |
| Furniture | Bed, sofa, table, desk, custom box | Size, rotation, label |
| Utilities (optional layer) | Outlets, switches, lights, water heater, electrical panel | Position, note |
| Annotation | Room names, areas, dimension lines, notes, photos, scale bar, north arrow | Visibility, text |

Layers can be shown or hidden on screen and at export. Totals are labelled “measured floor area” and are not presented as official square footage.

## 7. Units and conversion

**Display formats:** feet and inches (12′ 4½″), inches only (148.5 in), decimal feet (12.38 ft), yards, metres, centimetres. Areas in sq ft, sq yd or m². Volumes in cu ft, cu yd or m³.

- One global default, a per-project override, and tap-to-cycle on any reading.
- Fraction precision: ½, ¼ (default), ⅛ or 1/16 inch. A finer setting does not make the measurement more accurate.
- A converter screen updates every unit as the user types.
- Input accepts forms such as `12' 6"`, `12ft 6.5in`, `6 1/2 in` and `3.2 m`.

Use exact constants: 1 in = 0.0254 m, 1 ft = 0.3048 m, 1 yd = 0.9144 m, 1 sq ft = 0.09290304 m². Round the **total** inches first and then split into feet, so the app never shows 5′ 12″.

## 8. Visual and interaction design

- **Camera first.** Controls sit at the edges on dark translucent surfaces, readable over white walls and dark rooms.
- **One-handed use.** Primary actions sit in the bottom third, with touch targets of at least 48 dp.
- **One accent colour.** Red is kept for problems.
- **Show trust.** Each value is marked Estimated (from AR, dashed line, “\~”) or Verified (typed by the user, solid line, check mark). AR values also carry Good, Fair or Poor quality.
- **Never colour alone.** Pair it with an icon or text.
- **Accessibility.** TalkBack labels, spoken measurement readout, scalable text and reduced motion.
- **Forgiving.** Autosave, undo and redo everywhere, and no destructive action without a way back.
- Use Material 3, with light and dark themes outside the camera.

## 9. Technical architecture

### 9.1 Stack

| Concern | Choice |
| --- | --- |
| Language and UI | Kotlin, Jetpack Compose, Material 3 |
| Tracking | ARCore with Depth enabled where supported |
| AR rendering | SceneView `arsceneview`, behind the app’s own interface |
| State | ViewModel, StateFlow, one-way data flow |
| Async | Coroutines and Flow |
| Dependency injection | Hilt |
| Storage | Room for projects, DataStore for settings, files for photos |
| Serialisation | kotlinx.serialization |
| 2D plan | Compose Canvas |
| Export | Android `PdfDocument` and Bitmap; own SVG writer later |

**Platform notes.** New Google Play apps must target API 36 or higher. Use a minimum SDK of 26 unless there is a need to go lower. Mark ARCore as **optional** in the manifest so the editor works on every phone. Check that all native libraries support 16 KB memory pages.

**SceneView caution.** It is actively developed and releases very often. Pin an exact version, upgrade on purpose, and keep its types inside one module. Set the depth mode once when the session is configured: its release notes report ARCore crashes when the mode is switched mid-session. If it becomes a problem, replace that module with a direct ARCore renderer.

### 9.2 Modules

```
:app                 navigation, DI setup
:core:model          data classes (pure Kotlin)
:core:geometry       all measuring and plan maths (pure Kotlin)
:core:units          formatting and parsing (pure Kotlin)
:core:data           Room, repositories, backup, migrations
:core:design         theme and shared components
:core:diagnostics    logging, debug bundle
:ar:api              AR interfaces and result types (pure Kotlin)
:ar:arcore           the only module that imports ARCore or SceneView
:feature:projects
:feature:measure
:feature:capture
:feature:editor
:feature:settings    includes the converter
:export
```

Feature modules depend on core modules and `:ar:api`, never on each other. Most bugs can then be reproduced in plain unit tests with no phone or camera.

### 9.3 The AR boundary

```kotlin
interface ArEngine {
    val tracking: StateFlow<TrackingStatus>
    val aim: StateFlow<AimSample?>      // what the crosshair hits now
    suspend fun capturePoint(): CaptureResult
    fun release(id: AnchorId)
}

sealed interface CaptureResult {
    data class Success(
        val anchor: AnchorId,
        val position: Vec3,
        val source: HitSource,          // SNAP, PLANE, DEPTH, FEATURE
        val spreadMetres: Double
    ) : CaptureResult

    data class Failure(val reason: CaptureError) : CaptureResult
}
```

A `FakeArEngine` returns scripted points, so capture screens can be built and tested on an emulator.

### 9.4 Screen state

Each screen has one immutable state object, a set of user actions and a single reducer. Capture is an explicit state machine:

```
FindingFloor → Corners → CeilingHeight → Openings → Review → Saved
      ↑___________ TrackingLost (returns to previous step) ______|
```

This prevents impossible states, such as adding a door before the room is closed.

## 10. Data model

```kotlin
data class Project(val id: Id, val name: String, val units: UnitPrefs,
                   val levels: List<Level>)

data class Level(val id: Id, val name: String, val order: Int,
                 val elevationM: Double, val ceilingM: Double,
                 val rooms: List<Room>, val objects: List<PlacedObject>)

data class Room(val id: Id, val name: String,
                val vertices: List<Vertex>, val walls: List<Wall>,
                val ceilingM: Double?, val transform: Transform2D,
                val rawCapture: List<Vec3>)

data class Wall(val id: Id, val startVertex: Id, val endVertex: Id,
                val thicknessM: Double, val length: Dimension,
                val openings: List<Opening>)

data class Opening(val id: Id, val type: OpeningType,
                   val offsetM: Double, val widthM: Double,
                   val heightM: Double, val sillM: Double,
                   val swing: Swing?, val linkedOpeningId: Id?)

data class Dimension(val metres: Double, val source: Source,
                     val quality: Quality)
```

Rules that prevent later pain:

- Use stable IDs, never list positions. A door must stay on its wall when a corner is inserted.
- Openings are stored as an offset along a wall, so they move with it.
- Each room keeps its own local coordinates plus a transform into the level.
- Keep the raw captured points so **Square up** can always be reversed.
- Wall geometry comes from the vertices. `Dimension` records where a length came from and whether it is verified.

**Storage.** A Room table for projects, and one row per level holding the plan as versioned JSON. A level loads and saves as one unit, which keeps undo, backup and debugging simple. Include `schemaVersion` from the first build, write a migration for every change, and keep sample old files as tests. Autosave after every edit in one transaction. Persist an unfinished capture as a draft.

**Backup.** Export a project as a single zip file containing JSON and photos, and import it again. This matters because there is no cloud account in version 1.

## 11. Measuring and geometry

### 11.1 Picking a point

1. Snap to an existing point or edge within a small screen radius.
2. Otherwise use a detected plane.
3. Otherwise use a depth hit.
4. Otherwise use a feature point, marked lower quality.
5. Never use Instant Placement for a measurement, because its distance starts as a guess.

On ＋, sample about 10 to 20 frames, take the median position and record the spread. If the spread is too large, ask the user to hold steady. Attach an anchor and recompute lengths from anchor positions as ARCore refines them. Freeze the values when the capture is saved.

### 11.2 Core calculations

- **Distance:** `length(B - A)`.
- **Plan coordinates:** for ARCore’s Y-up world, use plan x = world X and plan y = world Z, drawn with screen y pointing down. Test this with an L-shaped room, because mirrored plans are an easy mistake.
- **Area:** project points onto the surface, then use the shoelace formula. Reject outlines that cross themselves.
- **Height:** with base point P, camera position o and aim direction d, make a vertical plane through P facing the camera. With n the horizontal unit vector from o to P, `t = dot(n, P - o) / dot(n, d)` and `height = (o + t*d).y - P.y`. No ceiling detection is needed. Refuse if the denominator is near zero or t is negative.
- **Doors and windows:** intersect the aim ray with the already known wall plane.
- **Wall mode:** fit a line to each wall’s points and intersect neighbouring lines. Warn if they are nearly parallel.
- **Square up:** find the length-weighted dominant wall angle, rotate to it, classify walls within a tolerance (start at 7°) as horizontal or vertical, give each such wall one shared x or y value, then rotate back. Leave angled walls alone.
- **Typed wall length:** move the far end along the wall direction, carrying connected walls in a squared room. Verified walls stay locked. If two verified values conflict, show the conflict and change nothing.
- **Joining doorways:** rotate room B until the two door normals are opposite, then translate B’s door midpoint to A’s midpoint plus the wall thickness along A’s outward normal.

## 12. Reliability and debugging

- **Editing:** every change is a pure function from old plan to new plan, stored in an undo history.
- **Errors:** use typed failures such as `TrackingLost`, `NoSurface`, `TooDark`, `Unstable` and `DepthUnavailable`. Each maps to one plain-language message. No empty catch blocks.
- **Logging:** structured events with a tag per module (capture started, point accepted with source and spread, tracking changed, project saved).
- **Debug overlay** (developer setting): tracking state, planes, depth on or off, hit source, sample spread and frame rate.
- **Debug bundle:** one button shares recent logs, project JSON, phone model, Android version and ARCore version. The user sees what is included before sending.
- **Performance:** avoid allocations in the frame loop, close every camera and depth image, limit number updates to about 10 to 15 per second, and pause AR when off screen to save battery and heat.
- **Privacy:** everything stays on the phone unless the user shares it.

## 13. Testing

| Layer | What to test |
| --- | --- |
| Unit | Geometry, unit formatting and parsing, rounding edges, undo, migrations |
| State machine | Every capture transition, including tracking loss and back |
| UI | Main flows using `FakeArEngine` |
| AR regression | ARCore recorded sessions, compared within tolerances since replay can vary |
| Field accuracy | Known distances at 0.5, 2 and 5 m, plus one real room, against a tape measure |
| Devices | With and without a depth sensor, a mid-range phone, and an unsupported phone |

## 14. Build order

Each stage ends with something installable.

| Stage | Build | Done when |
| --- | --- | --- |
| 0. Feasibility | One AR screen, two-point distance, debug overlay | Error is logged at all test distances on the target phone, with and without calibration, and judged acceptable |
| 1. Measure | All Quick Measure modes, calibration, units, converter, saves | Saves survive an app restart |
| 2. One room | Room capture, review, 2D editor, typed corrections | A real room can be scanned, fixed and reopened |
| 3. Whole house | Doors, windows, objects, room joining, levels, stairs | A two-level home can be built over several sessions |
| 4. Release | Export, backup, onboarding, accessibility, error states | A first-time user completes a room without help |

**Stage 0 comes first.** A starting goal is a typical error of 2% or less between 1 and 5 m on textured surfaces. That is a target to test, not a promise from ARCore. If results fall short, lean harder on typed corrections before building more scanning features.

**Later:** DXF export, 3D view, cloud sync, automatic wall and door suggestions, Bluetooth laser measure input, furniture fit-check.

## 15. Decisions to confirm

- Which phone is the main target? It affects depth support and testing.
- Is this for personal use or a Google Play release?
- “Imperial conversions” is read here as imperial units plus imperial to metric. Is that right?
- Are electrical and plumbing symbols needed in version 1?

## Sources

- [ARCore Depth API overview](https://developers.google.com/ar/develop/depth)
- [ARCore Frame reference](https://developers.google.com/ar/reference/java/com/google/ar/core/Frame)
- [SceneView repository](https://github.com/sceneview/sceneview)
- [SceneView 4.82.1 release notes](https://github.com/sceneview/sceneview/releases/tag/v4.82.1)
- [Google Play target API requirements](https://developer.android.com/google/play/requirements/target-sdk)
