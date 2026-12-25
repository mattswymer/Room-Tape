# Testing guide

## Automated checks

Run from the repository root:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

On Windows PowerShell:

```powershell
.gradlew.bat testDebugUnitTest
.gradlew.bat assembleDebug
```

GitHub Actions runs these checks on pushes, pull requests, and manual workflow dispatch. The APK artifact is published only after both build and unit tests pass.

## Device test checklist

For changes involving AR, camera, calibration, or measurement UI, check on a physical ARCore-capable device:

- Camera permission grant, denial, and retry.
- AR tracking startup, temporary tracking loss, and recovery.
- Crosshair capture and tap-to-place capture.
- Repeatability with a long known reference and a short reference (note that short references are sensitive to endpoint placement).
- Distance, open path, polygon closure, area/perimeter, height, and box modes as applicable.
- Surface orientation: verify whether the result is intended to be horizontal plan area or actual surface area.
- Room capture, openings, review/edit, and save/restore.
- Room joining through openings and manual geometry refinement.
- Multi-level project organization and export.
- Export files can be opened by another application and shared via Android's share sheet.

Record device model, Android version, app commit/build, steps, and observed results. Treat measurements as estimates and compare against a physical measuring tool.
