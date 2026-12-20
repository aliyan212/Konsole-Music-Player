# Konsole Music Player

A lightweight, cross-platform terminal music player built in Java with queue management, metadata display, and repeat modes.

## Features

- **Queue Management**
  - Add tracks to the end of the queue or queue them up next
  - Next / previous navigation, jump to any track by ID, or remove the current track
  - Automatic playback advance when a track finishes
- **Three Repeat Modes (`[4] Repeat`)**
  - **OFF**: Stops at the end of the queue
  - **ALL**: Loops the entire playlist
  - **ONE**: Loops the current track continuously; Next/Previous restart it instead of moving (press `4` to leave repeat-ONE and skip)
- **Now Playing Dashboard**
  - Displays `Title`, `Artist`, `Album`, duration, playback status, and `Previous` / `Up Next` previews
- **Folder & File Loading**
  - Opens a folder picker on startup (or anytime via `[8] Load Dir`), with automatic fallback to `songs/`
  - Drag-and-drop or paste individual audio file paths via `[5] Add File`
  - Reads embedded metadata (`Title`, `Artist`, `Album`, `Duration`) and falls back to `Artist - Title` filename parsing

---

## Project Structure

```text
Konsole-Music-Player/
├── src/
│   ├── Song.java          # Track model (id, title, artist, album, duration, path)
│   ├── SongNode.java      # Doubly linked list node (data, prev, next)
│   ├── PlaylistDLL.java   # Playlist queue & repeat mode state
│   ├── AudioLoader.java   # Folder picker, parallel metadata & duration extraction
│   ├── AudioPlayer.java   # Cross-platform audio playback & track-end watcher
│   ├── ConsoleUI.java     # ANSI terminal dashboard & interactive controls
│   └── Main.java          # Entrypoint, shutdown hook, startup folder load
├── songs/                 # Default fallback folder for local audio files
├── .gitignore
└── README.md
```

---

## Requirements & Installation

### 1. Java (Required on all platforms)
- **Java 17 or newer** (`javac` and `java` on your `PATH`).

### 2. Platform Audio & Metadata Support

| Platform | Playback | Metadata & Duration | Folder Picker |
| :--- | :--- | :--- | :--- |
| **macOS** | Built-in `afplay` + `kill` (pause/resume) | Built-in `mdls` + `afinfo` | Native Finder (`osascript`) |
| **Windows** | `ffplay` (FFmpeg) or built-in Java Sound (`WAV`/`AIFF`/`AU`) | `ffprobe` (FFmpeg) or filename fallback | Swing `JFileChooser` |
| **Linux** | `ffplay` (FFmpeg) + `kill` (pause/resume), or Java Sound | `ffprobe` (FFmpeg) or filename fallback | Swing `JFileChooser` |

- **macOS**: Works out of the box with zero extra dependencies for `.mp3`, `.m4a`, `.wav`, `.flac`, and `.aac`.
- **Windows / Linux**:
  - `.wav`, `.aiff`, and `.au` work with **zero extra dependencies** via Java Sound (`Clip`).
  - For `.mp3`, `.m4a`, `.flac`, and `.aac`, install **FFmpeg** (`ffplay` and `ffprobe` on `PATH`):
    - **Windows (winget)**: `winget install Gyan.FFmpeg`
    - **Ubuntu / Debian**: `sudo apt install ffmpeg`
    - **Fedora**: `sudo dnf install ffmpeg`
    - **Arch**: `sudo pacman -S ffmpeg`

---

## Quick Start

1. **Clone the repository:**
   ```bash
   git clone https://github.com/<your-username>/Konsole-Music-Player.git
   cd Konsole-Music-Player
   ```

2. **Compile:**
   ```bash
   cd src
   javac *.java
   ```

3. **Run:**
   ```bash
   java Main
   ```
   - Select your music folder in the popup dialog (or cancel to use the default `songs/` folder).

---

## Controls

| Key | Action |
| :---: | :--- |
| `1` | Next track |
| `2` | Previous track |
| `3` | Play / Pause (macOS, Linux, and Java Sound `Clip`) |
| `4` | Cycle Repeat mode: `OFF` → `ALL` → `ONE` |
| `5` | Add a single audio file (append to queue or queue up next) |
| `6` | Remove currently playing song from the queue |
| `7` | View full queue and jump to any song by ID |
| `8` | Browse and load a music folder |
| `0` | Stop playback and exit |

---

## Notes

- **Pause/Resume on Windows**: When using `ffplay` on Windows, POSIX `SIGSTOP`/`SIGCONT` signals are unavailable, so pause/resume is only active for Java Sound `Clip` (`.wav`/`.aiff`/`.au`) on Windows. macOS and Linux support pause/resume for all formats.
- **Terminal Colors**: Uses ANSI escape codes; works natively on macOS Terminal, iTerm2, Linux terminals, and Windows Terminal (Windows 10/11).
