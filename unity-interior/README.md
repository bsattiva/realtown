# Unity Interior

Unity project scaffold for the apartment interior. The Babylon street app loads the WebGL build from `real/public/unity-interior/index.html`.

## Intended flow

1. Open this folder in Unity Hub.
2. Create/open a scene and add an empty `InteriorBootstrap` object.
3. Attach `InteriorSceneBuilder` to build a simple collider-backed apartment at runtime.
4. Attach `InteriorWebBridge` to receive entry payloads and send exit events.
5. Build as WebGL into `real/public/unity-interior`.

The temporary placeholder at `real/public/unity-interior/index.html` should be replaced by Unity's WebGL output when ready.

