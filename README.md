# Galaxy S25 Ultra LiDAR

A 3D scanner for the Samsung Galaxy S25 Ultra, based on its built-in ToF range sensor. The app combines depth measurements, spatial tracking, and camera images to build a textured polygonal model. All measurements, reconstruction, texturing, and optional neural inference run locally on the phone.

## Modes

- **Standard scanning** — hardware 8×8 ToF, ARCore, and real-time mesh generation. Before entering this mode, you can enable **Use neural network to assist LiDAR**. It is off by default.
- **Macro scanning** — a reserved mode for small objects; not yet implemented.

## Settings

The offset of the main RGB camera relative to the ToF sensor is set in millimeters along the phone's axes, viewed from the screen side: +X is right, +Y is up, and +Z points toward the screen. The default S25 Ultra profile is (+16, −18, 0) mm with zero rotation angles. The in-plane offset is estimated from the positions of the modules on the back of the phone; depth and angles are user-configurable. Extrinsic calibration is saved on the device. The ToF-to-camera transform accounts for the inverse offset vector and rotation around all three axes.

## How the scanner works

1. **Data acquisition.** Camera2 reads Samsung vendor metadata `dofMultiInfo` and `dofMultiData`, from which it extracts 64 depth measurements and a timestamp. `ZoneGeometry` converts Z-depth to XYZ using zone-angle tables from [STMicroelectronics](https://community.st.com/imaging-sensors-49/vl53l5cx-multi-zone-sensor-get-x-y-z-of-points-relative-to-origin-29010). The menu also offers the previous radial model for comparison. RGB frames are saved with the camera projection parameters.
2. **Phone pose.** ARCore and the IMU track translation and rotation. Measurements are paired with poses by timestamp, with pose interpolation when needed. Frames with unstable tracking, sudden motion, or implausible distances are discarded.
3. **Measurement fusion.** ToF rays are transformed into scan coordinates. `ScanMap` fuses repeated observations into a spatial surfel map, refines existing elements along their normals with weighted averaging, and aligns new frames to the existing surface. `PlaneMap` accumulates stable planes as shared equations bounded by measured UV cells (8 mm). Repeated frames refine plane parameters and confirm existing cells; neighboring measurements reuse an existing vertex, while new elements are added only in previously unmeasured cells. Independent physical passes confirm the surface. A confirmed green surface acts as a geometric anchor: repeated outliers do not create another layer, and a new protrusion within its region requires agreement from neighboring zones and independent observations. `EdgeRefinement` refines plane boundaries from consistent depth changes in neighboring zones observed from multiple phone positions. A confirmed edge constrains the displayed and final geometry without deleting the original measurements or resetting coverage within the plane. Coverage is tied to local surface patches and progresses from red to green (five independent observations, with residual-error checks).
4. **Geometry.** `SurfaceMesh` builds connected regions using Delaunay triangulation, separates depth layers, aligns neighboring measurement heights, repairs isolated holes and spikes using the surrounding surface, and joins boundaries. `MeshPolish` performs bidirectional smoothing, while `SurfaceRefinement` refines existing vertices from a consistent displacement field without retriangulating. Vertices on confirmed planes are projected onto their shared plane equation to preserve consistent geometry across repeated passes. As the scan area expands, triangles from confirmed regions are preserved and new faces are added outside their measured area; overlapping faces are removed. During preview generation and scan completion, `MeshUnify` joins nearby boundaries, fills local gaps with existing vertices, merges nearby boundary vertices, removes T-junctions, and joins compatible edges. Overlapping faces are then removed, enclosed interior holes are filled, and the mesh is smoothed with local outlier correction based on spatial neighborhoods. Branching internal contours are also checked for local holes, and the mesh is smoothed again after adaptive detailing. `SpikeFilter` removes isolated spikes and pits, while `WaveFilter` smooths grouped irregularities using multi-ring robust regression. `MeshDetail` adaptively subdivides faces based on confidence: red regions remain coarser and green regions become finer; new vertices are corrected using consistent measurements. The base topology is retained for further refinement. After scanning, `FinalRetopology` performs a separate volumetric reconstruction: triangles are rasterized into an adaptive voxel grid, gaps are morphologically closed, the scalar field is smoothed, the largest connected region is selected, enclosed interior volumes are filled, and an isosurface is extracted using Marching Tetrahedra. An open measured surface becomes a thin, closed shell. OBJ files use shared geometry indices and separate UV coordinates.
5. **Optional neural assistance.** Depth Anything V2 Small estimates relative inverse depth from several saved RGB frames. Predictions are anchored to confirmed physical ToF measurements; multi-view fusion refines surface relief, outer edges, and missing regions before retopology. This step is skipped entirely unless the option is enabled.
6. **Texturing.** `PhotoMesh` projects 512×384 RGB frames using the physical camera parameters, checks occlusion with a 256×192 Z-buffer, and selects primary views based on visibility, angle, detail, and sharpness. Views are jointly optimized for neighboring faces. Exposure is matched across shared visible 3D points; narrow transition bands blend photos along face boundaries while preserving each face's primary view. A 3072×3072 atlas is populated for all faces; missing texels are reconstructed from neighboring observed colors on a connected grid. Textures are built after final smoothing and removal of overlapping surfaces.
7. **Viewing and export.** The finished model can be rotated and scaled. PLY and OBJ are exported; when a texture is available, MTL and PNG files are also saved with the OBJ. Files are saved in the **Downloads** folder.

## Neural network

[Depth Anything V2 Small](https://huggingface.co/depth-anything/Depth-Anything-V2-Small) (Apache-2.0) supplements hardware ToF with surface-shape information inferred from RGB images. Inference runs locally through ONNX Runtime for Android, using NNAPI with CPU fallback. The app uses the [ONNX version of the model](https://huggingface.co/onnx-community/depth-anything-v2-small).

When AI assistance is enabled, up to 96 varied RGB frames are captured. The number of frames used for inference is selected automatically based on surface area and scene scale (12–96, capped by the number available). Views are selected for coverage of measured scene regions, spatial diversity, and sharpness; texturing uses up to 32 frames. The model input resolution is 392×294 (or 280×210, or the model's fixed input size, if necessary). The scale and offset of each depth map are calibrated against confirmed ToF points, converting predictions to metric coordinates.

NeuralFusion combines metric maps from at least three independent views without blending depths across sharp discontinuities. Measured vertices take priority; corrections to weakly confirmed geometry are limited to 22 mm. The outer contour is refined only toward a surface supported by multiple views, away from reliable ToF points. Interior holes are filled with new faces only when multiple views agree and neighboring regions have been measured. The viewer displays the number of agreeing maps, refined vertices, edge corrections, and added faces.

The model weights (~99 MB, FP32) are included in the APK. Download them manually before building; `build.cmd` verifies the file's SHA-256 hash. Processing runs without a network connection. The neural network is loaded into memory only when neural assistance is enabled.

## How to use

Choose **Standard scanning** and optionally enable neural assistance. Tap **Start scanning** and slowly move the phone around the object. The **AF** button controls autofocus. Make additional passes over red and yellow regions until they turn green, then tap **Finish scanning**.

Scanning can be finished at any coverage percentage. The viewer opens immediately after scanning, with a processing indicator. You can rotate the model while it is being processed; saving becomes available after retopology and texturing are complete. The system **Back** button returns to the menu.

## Build

Requirements: Windows, JDK 17, Android SDK Platform 35, Build-Tools 35.0.0, and Platform-Tools.

To create a branch prerelease, manually run **Build Galaxy LiDAR APK** in GitHub Actions and select the desired branch. The workflow builds a debug-signed APK and creates a GitHub prerelease with a branch- and run-specific tag. These builds are for testing; the runner's debug signing key may differ between runs, so a later APK may not update an earlier installation.

Download the model:

```powershell
New-Item -ItemType Directory -Force .\build\generated\depthAssets | Out-Null
curl.exe -L --fail --connect-timeout 15 --progress-bar "https://huggingface.co/onnx-community/depth-anything-v2-small/resolve/f7421df/onnx/model.onnx" -o ".\build\generated\depthAssets\depth_anything_v2_small.onnx"
```

Build:

```powershell
.\build.cmd
```

Install with ADB:

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb devices
$apk = (Get-ChildItem .\build\outputs\apk\debug\*.apk | Select-Object -First 1).FullName
& $adb install -r $apk
```

### Surface scanning (experimental)

The separate `SurfaceAtlas` mode stores finite planes and sparse UV cells (10–25 mm spacing depending on distance), rather than an accumulated point cloud. The centers of the 64 zones are used only while processing each frame. Neighboring zones are merged when their normals and depths are consistent; planes are not extended beyond the measured contour. Repeated frames refine plane coefficients and coverage. A cell turns green after five spatially separated observations and a direct measurement. Single interior UV cells and small boundary gaps are filled; large contours are not closed automatically. Final boundaries are stitched, followed by one constrained smoothing pass (up to 1.5 mm). This mode does not use volumetric thickening or discard all but the largest region. Viewing, progress display, photo overlay, and export are retained. Neural assistance is disabled in this mode regardless of the standard-mode checkbox. Limits: 512 surfaces and 45,000 cells; ARCore remains the pose source.
