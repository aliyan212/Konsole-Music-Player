import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioSystem;
import javax.swing.JFileChooser;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

public class AudioLoader {
    private static final Set<String> SUPPORTED_EXT = Set.of(".mp3", ".m4a", ".wav", ".flac", ".aac");
    private static final boolean IS_MAC = System.getProperty("os.name", "").toLowerCase().contains("mac");

    // Opens native macOS Finder picker on Mac, or Swing JFileChooser on Windows/Linux
    public static Path chooseFolder() {
        if (IS_MAC) {
            try {
                Process p = new ProcessBuilder(
                        "osascript", "-e",
                        "POSIX path of (choose folder with prompt \"Select Music Folder\")"
                ).start();
                String output = new String(p.getInputStream().readAllBytes()).trim();
                int exitCode = p.waitFor();
                if (exitCode == 0 && !output.isEmpty()) {
                    Path chosen = Path.of(output);
                    if (Files.isDirectory(chosen)) {
                        return chosen;
                    }
                }
            } catch (Exception ignored) {
            }
            return null;
        }
        return chooseFolderSwing();
    }

    private static Path chooseFolderSwing() {
        final Path[] selected = new Path[1];
        try {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                } catch (Exception ignored) {
                }
                JFileChooser chooser = new JFileChooser();
                chooser.setDialogTitle("Select Music Folder");
                chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
                chooser.setAcceptAllFileFilterUsed(false);
                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                    File dir = chooser.getSelectedFile();
                    if (dir != null && dir.isDirectory()) {
                        selected[0] = dir.toPath();
                    }
                }
            });
        } catch (Exception ignored) {
        }
        return selected[0];
    }

    public static int loadFolder(Path folder, PlaylistDLL playlist) {
        if (!Files.isDirectory(folder)) {
            return 0;
        }
        int loaded = 0;
        try (Stream<Path> stream = Files.list(folder)) {
            List<Path> files = stream
                    .filter(Files::isRegularFile)
                    .filter(AudioLoader::isSupportedAudio)
                    .sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase()))
                    .toList();

            // Parse metadata in parallel, then insert sequentially to preserve sorted Song IDs
            List<SongData> parsed = files.parallelStream()
                    .map(AudioLoader::extractSongData)
                    .toList();

            for (SongData data : parsed) {
                playlist.addLast(new Song(data.title(), data.artist(), data.album(), data.durationSec(), data.filePath()));
                loaded++;
            }
        } catch (Exception e) {
            System.err.println("Warning: Could not scan folder: " + e.getMessage());
        }
        return loaded;
    }

    public static Song parseSong(Path file) {
        SongData data = extractSongData(file);
        return new Song(data.title(), data.artist(), data.album(), data.durationSec(), data.filePath());
    }

    private record SongData(String title, String artist, String album, int durationSec, String filePath) {}

    private static SongData extractSongData(Path file) {
        String absPath = file.toAbsolutePath().normalize().toString();
        String title;
        String artist;
        String album;
        int duration = 0;

        if (IS_MAC) {
            Map<String, String> meta = extractAllMdlsMetadata(absPath);
            title = meta.get("kMDItemTitle");
            artist = meta.get("kMDItemAuthors");
            album = meta.get("kMDItemAlbum");
            duration = parseRoundedSeconds(meta.get("kMDItemDurationSeconds"));
            if (duration == 0) {
                duration = extractDurationSec(absPath);
            }
        } else {
            Map<String, String> meta = extractFfprobeMetadata(absPath);
            title = meta.get("title");
            artist = meta.get("artist");
            album = meta.get("album");
            duration = parseRoundedSeconds(meta.get("duration"));
            if (duration == 0) {
                duration = extractJavaAudioDurationSec(absPath);
            }
        }

        // Cross-check tags against the filename ("Artist - Title.mp3").
        // Downloaded files often have the title/artist tags swapped, which the
        // queue's "title - artist" line hides but the dashboard labels expose.
        // If the tags match the filename parts in the opposite orientation,
        // trust the filename and swap them back. Missing fields are filled
        // from whichever filename part they don't already match.
        String rawName = file.getFileName().toString();
        int dotIdx = rawName.lastIndexOf('.');
        String baseName = (dotIdx > 0) ? rawName.substring(0, dotIdx) : rawName;
        String[] parts = baseName.split(" - ", 2);

        if (parts.length == 2) {
            String fileArtist = parts[0].trim();
            String fileTitle = parts[1].trim();
            boolean titleLooksLikeArtist = matchesPart(title, fileArtist);
            boolean artistLooksLikeTitle = matchesPart(artist, fileTitle);
            boolean tagsAlreadyMatchFilename = matchesPart(title, fileTitle)
                    && matchesPart(artist, fileArtist);

            if (titleLooksLikeArtist && artistLooksLikeTitle && !tagsAlreadyMatchFilename) {
                String tmp = title;
                title = artist;
                artist = tmp;
            } else if (titleLooksLikeArtist && artist == null && !matchesPart(title, fileTitle)) {
                artist = fileArtist;
                title = fileTitle;
            } else if (artistLooksLikeTitle && title == null && !matchesPart(artist, fileArtist)) {
                artist = fileArtist;
                title = fileTitle;
            } else {
                if (artist == null) artist = fileArtist;
                if (title == null) title = fileTitle;
            }
        } else {
            if (title == null) title = baseName.trim();
            if (artist == null) artist = "Unknown Artist";
        }
        return new SongData(title, artist, album, duration, absPath);
    }

    // Loose comparison for tag-vs-filename matching: ignores case, spacing and
    // punctuation, and allows one side to contain the other (track numbers,
    // "(Official Video)" suffixes, featured artists, etc.).
    private static boolean matchesPart(String tag, String filenamePart) {
        if (tag == null || filenamePart == null) {
            return false;
        }
        String a = tag.toLowerCase().replaceAll("[^a-z0-9]", "");
        String b = filenamePart.toLowerCase().replaceAll("[^a-z0-9]", "");
        return !a.isEmpty() && !b.isEmpty() && (a.contains(b) || b.contains(a));
    }

    private static int parseRoundedSeconds(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        try {
            return (int) Math.round(Double.parseDouble(value.trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static Map<String, String> extractFfprobeMetadata(String filePath) {
        Map<String, String> result = new HashMap<>();
        try {
            Process p = new ProcessBuilder(
                    "ffprobe", "-v", "quiet",
                    "-print_format", "default=noprint_wrappers=1",
                    "-show_entries", "format=duration:format_tags=title,artist,album",
                    filePath
            ).redirectErrorStream(true).start();
            String output = new String(p.getInputStream().readAllBytes());
            p.waitFor(2, TimeUnit.SECONDS);

            for (String line : output.split("\\R")) {
                int eqIdx = line.indexOf('=');
                if (eqIdx > 0) {
                    String key = line.substring(0, eqIdx).trim().toLowerCase();
                    if (key.startsWith("tag:")) {
                        key = key.substring(4);
                    }
                    String val = line.substring(eqIdx + 1).trim();
                    if (!val.isEmpty() && !val.equalsIgnoreCase("N/A")) {
                        result.put(key, val);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    private static int extractJavaAudioDurationSec(String filePath) {
        try {
            AudioFileFormat format = AudioSystem.getAudioFileFormat(new File(filePath));
            float frameRate = format.getFormat().getFrameRate();
            int frameLength = format.getFrameLength();
            if (frameRate > 0 && frameLength > 0) {
                return Math.round(frameLength / frameRate);
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    public static boolean isSupportedAudio(Path file) {
        String name = file.getFileName().toString().toLowerCase();
        return SUPPORTED_EXT.stream().anyMatch(name::endsWith);
    }

    // Uses macOS CoreAudio `afinfo` to extract exact track duration
    private static int extractDurationSec(String filePath) {
        try {
            Process p = new ProcessBuilder("afinfo", filePath).redirectErrorStream(true).start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.contains("estimated duration:")) {
                        String numPart = line.split(":")[1].replace("sec", "").trim();
                        p.waitFor(2, TimeUnit.SECONDS);
                        return (int) Math.round(Double.parseDouble(numPart));
                    }
                }
            }
            p.waitFor(2, TimeUnit.SECONDS);
        } catch (Exception ignored) {
        }
        return 0;
    }

    // Uses a single macOS Spotlight `mdls` call to read title, artist, album, and duration
    private static Map<String, String> extractAllMdlsMetadata(String filePath) {
        Map<String, String> result = new HashMap<>();
        try {
            Process p = new ProcessBuilder(
                    "mdls",
                    "-name", "kMDItemTitle",
                    "-name", "kMDItemAuthors",
                    "-name", "kMDItemAlbum",
                    "-name", "kMDItemDurationSeconds",
                    filePath
            ).redirectErrorStream(true).start();

            String output = new String(p.getInputStream().readAllBytes());
            p.waitFor(2, TimeUnit.SECONDS);

            String currentKey = null;
            StringBuilder arrayVal = new StringBuilder();
            boolean inArray = false;

            for (String line : output.split("\n")) {
                if (inArray) {
                    String trimmed = line.trim();
                    if (trimmed.equals(")")) {
                        String val = arrayVal.toString().trim();
                        if (!val.isEmpty()) {
                            result.put(currentKey, val);
                        }
                        inArray = false;
                        currentKey = null;
                        arrayVal.setLength(0);
                    } else {
                        String item = trimmed.replaceAll("^\"|\",?$", "").trim();
                        if (!item.isEmpty()) {
                            if (arrayVal.length() > 0) arrayVal.append(", ");
                            arrayVal.append(item);
                        }
                    }
                    continue;
                }

                int eqIdx = line.indexOf('=');
                if (eqIdx > 0) {
                    String key = line.substring(0, eqIdx).trim();
                    String val = line.substring(eqIdx + 1).trim();
                    if (val.equals("(")) {
                        currentKey = key;
                        inArray = true;
                        arrayVal.setLength(0);
                    } else if (!val.equals("(null)") && !val.isEmpty()) {
                        val = val.replaceAll("^\"|\"$", "").trim();
                        if (!val.isEmpty()) {
                            result.put(key, val);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return result;
    }
}
