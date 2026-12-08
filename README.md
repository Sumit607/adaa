# Adaa — Instagram post & reel ideas, editor, AI enhance, colour grades

Android app (Android 10+). Everything runs on the phone, offline.

- **Discover** – 47 Shot Cards for men, women, couples, 2 friends and groups, ranked by place, occasion, outfit, time of day and trends. Each card: pose steps, camera angle, framing, outfit tip, light tip, colour grade, post format, reel idea.
- **Guided camera** – live preview with the pose outline on top (drag, resize, opacity), self-timer, front/back camera.
- **Editor** – exposure, contrast, highlights, shadows, saturation, warmth, tint, fade, vignette, grain; Instagram crops (4:5, 1:1, 9:16, 1.91:1); hold to compare; save to Pictures/Adaa; share to Instagram.
- **AI Enhance** – Natural, HD Boost (2x upscale), Night Fix, Old Photo. Noise-adaptive denoise + edge-aware sharpening; never changes face shape.
- **Colour grades** – 15 grades in 5 packs; the app reads light, colours and skin in the photo and suggests the best 5 with a reason. Skin tones are protected.

Build: `./build-apk.sh` (Ubuntu's aapt2/dx/zipalign/apksigner) or `gradle :app:assembleDebug`.
Tests: `gradle :app:testDebugUnitTest`; emulator end-to-end test in `ci/emulator-test.sh` (runs in GitHub Actions).
