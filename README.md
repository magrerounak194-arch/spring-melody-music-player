# Spring Melody Glass Player

A full-featured native Android Music Player (Kotlin + Media3 ExoPlayer) combining a frosted-glass **Now Playing** screen with an animated **3D Floating Glass Music Cards** stage.

## Features

- **Dual Glass Modes + Dancing Cat Companion:**
  - **Now Playing Mode:** Full-screen blurred ambient backdrop, rounded glass-framed artwork, animated mirrored **Waveform Seek Bar**, iridescent **prismatic circular Play/Pause button**, Heart, Add to Playlist, Track Info, Shuffle, Repeat, and bottom frosted dock (`Equalizer`, `Lyrics`, `Sleep Timer`, `Share`, `Queue`, `Volume`).
  - **3D Floating Glass Cards Mode:** Animated translucent frosted-glass cards floating at perspective depth layers with swipe-to-change-song spring physics, inline card controls, gyroscope 3D parallax, and **5 card layouts** (`3D Floating Glass`, `Glass Carousel`, `Coverflow Tilt`, `Card Stack Deck`, `Orbit Ring`).
  - **🐱 Dancing Cat Companion (New in v1.1.0):** Animated DJ kitten character (4 high-res transparent cutout poses + original photo card mode) that dances continuously to the beat until the entire song ends! Choose **Floating Cat** (draggable anywhere on screen), **Center Stage** (`🐱 Cat` tab), or **Off**, with 5 dance styles (`Hip-Hop Groove`, `Beat Drop Jump`, `Chill Vibe Sway`, `Party Flip & Spark`, `Original Photo`), size slider, glowing beat halo, and floating music notes (`♪ ♫ ✦`).
- **Studio HD Audio Engine:**
  - **Media3 ExoPlayer** foreground playback service with lock screen/notification controls, audio focus/ducking, headset unplug pause, gapless playback, and crossfade (0–12 s).
  - **10-Band HD Equalizer** (`DynamicsProcessing` on Android 9+ with `Equalizer` fallback), **Crystal Clarity Soft-Limiter**, **Bass Boost**, **3D Surround Virtualizer**, **Loudness Enhancer**, **Acoustic Reverb presets**, **Stereo Balance (L ↔ R)**, **Speed (0.5x–2.0x)**, and **Pitch control**.
  - **11 Audiophile Presets** including Hi-Res Crystal, Deep Bass, Vocal Clarity, 3D Surround, Bollywood Pop, Warm Vinyl, and Classical Hall.
- **Built-in Tracks + Device Music Scanner:**
  - Ships with **6 stereo AAC-LC 44.1 kHz studio instrumental tracks** and synced `.lrc` lyrics so playback works immediately on install.
  - Scans all local phone audio (`MP3`, `FLAC`, `WAV`, `M4A`, `AAC`, `OGG`, `OPUS`) via `MediaStore` plus SAF `+ Pick File` support.
- **Live Themes, Transparent Glass & Effects:**
  - **8 Live Themes** (Spring Blossom, Midnight Aurora, Rose Gold Velvet, Ocean Crystal, Cyberpunk Neon, Golden Amber, Pure Clear Glass, Adaptive Album Art).
  - Custom gallery photo background picker, frosted opacity / glow / corner radius / dim sliders, blur vs. crisp toggles.
  - **7 Live Background Effects** (Blossom Petals, Soft Bokeh Orbs, Magic Stardust, Aurora Ribbons, Glass Raindrops, Shooting Stars, None).
  - **5 Waveform Visualizer Styles**, **4 Play Button Halo Effects**, **3 Artwork Frame Shapes** (Rounded Glass, Circle Glow, Spinning Vinyl).
- **Complete Player Suite:** Library (Songs, Favorites, Albums, Artists, Folders, Playlists, Recently Played), Search, Sort, Synced Lyrics editor, Sleep Timer with 30s fade-out & End of Track, Queue Manager with reordering, Audio Specs inspector, Share, and JSON Backup/Restore.

## Download APK

- **Direct Download (16 MB, v2-signed, Android 7.0+):** [Download SpringMelodyMusicPlayer.apk](https://github.com/magrerounak194-arch/spring-melody-music-player/raw/main/releases/SpringMelodyMusicPlayer.apk)
- **File location in repo:** [`releases/SpringMelodyMusicPlayer.apk`](releases/SpringMelodyMusicPlayer.apk)

## Build from Source

Requires Android SDK (API 35), JDK 17+, and Gradle 8.8+:

```bash
gradle assembleDebug
```
