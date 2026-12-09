# Yonbox — Brand Kit

Approved reference: latest gamer-headset YB brand board (included in PNG/reference). Production artwork is a simplified vector reconstruction of the approved design, not pixel-identical: glow, bevel, and raster shading have been intentionally flattened. Custom YONBOX lettering is outlined, no font dependency for the logo. Supporting captions are ordinary SVG text.

## Palette
- Mint #00E3B6
- Off-white #F8FAFC
- Deep navy #0B1116
- Slate #3B4752
- Dark teal #006B5B (light backgrounds)

Tagline: Performance, in your control.
Developer: Karisyono.

## Agy integration
- Copy the relevant density directories from PNG/android/res into app/src/main/res. Legacy launcher is 48dp; adaptive foreground/background is 108dp. Use matching dark/light assets; Android adaptive foreground mark is centered within the safe zone.
- Configure an adaptive-icon XML in mipmap-anydpi-v26, referencing drawable/yonbox_adaptive_foreground_dark and drawable/yonbox_adaptive_background_dark; add the monochrome drawable for Android 13+ in a v33 resource variant. Use the launcher-icon PNG for legacy devices. Choose resource names and manifest icon references to fit the project.
- Splash artwork is a concept for a custom in-app screen, not a direct Android 12 system splash background. Use the adaptive/logo drawable and a solid color for the system splash; keep the system icon centered.
- GitHub: copy readme-banner-dark.svg or PNG into docs/assets, then use `![Yonbox](docs/assets/readme-banner-dark.svg)`; social preview PNG is 1280×640, feature graphic PNG is 1024×500.
- Each standalone SVG is self-contained. Use Android Studio vector import for simple paths, or export paths as VectorDrawable manually; supporting text and transforms may require conversion.

## Animation layers
`letter-y`, `letter-b`, `gamer-silhouette`, `gamepad-headset`, `speed-orbit`, `speed-highlight`, `wordmark`, `word-letter-1` … `word-letter-x`. Suggested timing: 0–240ms Y/B enter; 180–420ms silhouette and headset fade; 300–550ms orbit sweep; 420–650ms wordmark fade. Support reduced motion.

## Notes
Artwork is an original reconstruction from the approved generated concept. If publishing a design recognizable as a real person, confirm necessary permissions and avoid suggesting endorsement. No claim of guaranteed anti-ban or measured performance improvement is made by the branding.
