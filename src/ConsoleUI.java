import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;

public class ConsoleUI {
    private static final String RESET  = "\u001B[0m";
    private static final String BOLD   = "\u001B[1m";
    private static final String DIM    = "\u001B[2m";
    private static final String CYAN   = "\u001B[36m";
    private static final String GREEN  = "\u001B[32m";
    private static final String YELLOW = "\u001B[33m";
    private static final String RED    = "\u001B[31m";

    private final PlaylistDLL playlist;
    private final AudioPlayer player;
    private final Scanner scanner;
    private String statusMessage;
    private volatile boolean atMainMenu;

    public ConsoleUI(PlaylistDLL playlist, AudioPlayer player, String initialStatus) {
        this.playlist = playlist;
        this.player = player;
        this.scanner = new Scanner(System.in);
        this.statusMessage = initialStatus;
        this.player.setOnTrackEnd(this::handleTrackEnd);
    }

    public void start() {
        if (!playlist.isEmpty()) {
            player.play(playlist.getCurrentSong());
        }

        boolean running = true;
        while (running) {
            renderDashboardPrompt();
            atMainMenu = true;
            String choice = scanner.nextLine().trim();
            atMainMenu = false;

            switch (choice) {
                case "1" -> handleNext();
                case "2" -> handlePrev();
                case "3" -> handlePlayPause();
                case "4" -> handleToggleRepeat();
                case "5" -> handleAddSong();
                case "6" -> handleRemoveCurrent();
                case "7" -> handleViewQueue();
                case "8" -> handleLoadFolder();
                case "0" -> {
                    player.stop();
                    running = false;
                    System.out.println(CYAN + "\n  Playback stopped. Goodbye!\n" + RESET);
                }
                default -> statusMessage = RED + "Invalid option. Choose 0-8." + RESET;
            }
        }
    }

    // In repeat-ONE, Next/Previous restart the current song instead of moving.
    // Press [4] to leave repeat-ONE if you want to skip to another track.
    private boolean restartIfRepeatOne() {
        if (playlist.getRepeatMode() != PlaylistDLL.RepeatMode.ONE) {
            return false;
        }
        Song curr = playlist.getCurrentSong();
        if (curr == null) {
            return false;
        }
        boolean ok = player.play(curr);
        statusMessage = ok
                ? GREEN + "Restarting: " + curr.getTitle() + RESET
                : RED + "Audio file missing on disk: " + curr.getFilePath() + RESET;
        return true;
    }

    private void handleNext() {
        if (restartIfRepeatOne()) {
            return;
        }
        Song next = playlist.next();
        if (next == null) {
            player.stop();
            statusMessage = YELLOW + "Reached end of playlist (Enable Repeat for circular loop)." + RESET;
        } else {
            boolean ok = player.play(next);
            statusMessage = ok
                    ? GREEN + "Playing next: " + next.getTitle() + RESET
                    : RED + "Audio file missing on disk: " + next.getFilePath() + RESET;
        }
    }

    private void handlePrev() {
        if (restartIfRepeatOne()) {
            return;
        }
        Song prev = playlist.prev();
        if (prev == null) {
            statusMessage = YELLOW + "Already at the first song (Enable Repeat to wrap to tail)." + RESET;
        } else {
            boolean ok = player.play(prev);
            statusMessage = ok
                    ? GREEN + "Playing previous: " + prev.getTitle() + RESET
                    : RED + "Audio file missing on disk: " + prev.getFilePath() + RESET;
        }
    }

    private void handlePlayPause() {
        if (playlist.isEmpty()) {
            statusMessage = YELLOW + "Playlist is empty." + RESET;
            return;
        }
        if (player.isPlaying() || player.isPaused()) {
            player.togglePause();
            statusMessage = player.isPaused() ? YELLOW + "Playback paused." + RESET : GREEN + "Playback resumed." + RESET;
        } else {
            player.play(playlist.getCurrentSong());
            statusMessage = GREEN + "Started playback." + RESET;
        }
    }

    private void handleToggleRepeat() {
        PlaylistDLL.RepeatMode mode = playlist.cycleRepeatMode();
        statusMessage = switch (mode) {
            case OFF -> CYAN + "Repeat OFF." + RESET;
            case ALL -> CYAN + "Repeat ALL: playlist will loop." + RESET;
            case ONE -> GREEN + "Repeat ONE: current song will loop continuously." + RESET;
        };
    }

    private synchronized void handleTrackEnd() {
        if (playlist.getRepeatMode() == PlaylistDLL.RepeatMode.ONE) {
            Song curr = playlist.getCurrentSong();
            if (curr != null) {
                player.play(curr);
                statusMessage = GREEN + "Repeating: " + curr.getTitle() + RESET;
            }
        } else {
            Song next = playlist.next();
            if (next != null) {
                boolean ok = player.play(next);
                statusMessage = ok
                        ? GREEN + "Now playing: " + next.getTitle() + RESET
                        : RED + "Audio file missing on disk: " + next.getFilePath() + RESET;
            } else {
                statusMessage = YELLOW + "Reached end of playlist." + RESET;
            }
        }
        if (atMainMenu) {
            renderDashboardPrompt();
        }
    }

    private synchronized void renderDashboardPrompt() {
        renderDashboard();
        System.out.print(BOLD + "  Enter choice: " + RESET);
        System.out.flush();
    }

    private void handleAddSong() {
        System.out.print("  Drag & drop audio file here (or paste path): ");
        String rawPath = scanner.nextLine();
        Path file = Path.of(cleanMacTerminalPath(rawPath));

        if (!Files.isRegularFile(file) || !AudioLoader.isSupportedAudio(file)) {
            statusMessage = RED + "Invalid or unsupported audio file (.mp3/.m4a/.wav/.flac)." + RESET;
            return;
        }

        System.out.print("  Insert [1] At End (tail) or [2] Up Next (after current)? ");
        String pos = scanner.nextLine().trim();

        boolean wasEmpty = playlist.isEmpty();
        Song song = AudioLoader.parseSong(file);
        if ("2".equals(pos)) {
            playlist.addAfterCurrent(song);
            statusMessage = GREEN + "Queued up next: " + song.getTitle() + RESET;
        } else {
            playlist.addLast(song);
            statusMessage = GREEN + "Added to queue: " + song.getTitle() + RESET;
        }

        if (wasEmpty) {
            player.play(playlist.getCurrentSong());
        }
    }

    private void handleRemoveCurrent() {
        Song removed = playlist.removeCurrent();
        if (removed == null) {
            statusMessage = YELLOW + "Playlist is already empty." + RESET;
            return;
        }
        Song nowPlaying = playlist.getCurrentSong();
        if (nowPlaying != null) {
            player.play(nowPlaying);
            statusMessage = YELLOW + "Removed '" + removed.getTitle() + "' -> Now playing: " + nowPlaying.getTitle() + RESET;
        } else {
            player.stop();
            statusMessage = YELLOW + "Removed '" + removed.getTitle() + "'. Playlist is now empty." + RESET;
        }
    }

    private void handleViewQueue() {
        System.out.println("\n" + BOLD + "  === FULL PLAYLIST QUEUE (" + playlist.getSize() + " tracks) ===" + RESET);
        List<Song> songs = playlist.getAllSongs();
        Song curr = playlist.getCurrentSong();

        if (songs.isEmpty()) {
            System.out.println("  (No songs in playlist)");
        } else {
            for (Song s : songs) {
                boolean active = (curr != null && s.getId() == curr.getId());
                String marker = active ? GREEN + "▶ " : "  ";
                String endTag = active ? " [NOW PLAYING]" + RESET : "";
                System.out.printf("  %s[%d] %s%s%n", marker, s.getId(), s, endTag);
            }
        }

        System.out.print("\n  Enter Song ID to jump to (or press Enter to return): ");
        String input = scanner.nextLine().trim();
        if (!input.isEmpty()) {
            try {
                int id = Integer.parseInt(input);
                Song jumped = playlist.jumpToId(id);
                if (jumped != null) {
                    player.play(jumped);
                    statusMessage = GREEN + "Jumped to [" + id + "] " + jumped.getTitle() + RESET;
                } else {
                    statusMessage = RED + "Song ID " + id + " not found." + RESET;
                }
            } catch (NumberFormatException e) {
                statusMessage = RED + "Invalid numeric ID." + RESET;
            }
        }
    }

    private void handleLoadFolder() {
        System.out.println("  Waiting for folder selection...");
        Path folder = AudioLoader.chooseFolder();
        if (folder == null) {
            statusMessage = YELLOW + "Folder selection cancelled." + RESET;
            return;
        }
        System.out.println("  Scanning " + folder.toAbsolutePath().normalize() + "...");
        boolean wasEmpty = playlist.isEmpty();
        int loaded = AudioLoader.loadFolder(folder, playlist);
        if (loaded > 0) {
            statusMessage = GREEN + "Loaded " + loaded + " track(s) from " + folder.getFileName() + RESET;
            if (wasEmpty) {
                player.play(playlist.getCurrentSong());
            }
        } else {
            statusMessage = YELLOW + "No supported audio files found in " + folder.toAbsolutePath().normalize() + RESET;
        }
    }

    private synchronized void renderDashboard() {
        System.out.print("\u001B[2J\u001B[H");
        Song curr = playlist.getCurrentSong();
        Song prev = playlist.getPreviousSong();
        Song next = playlist.getNextSong();

        String stateBadge = player.isPlaying()
                ? GREEN + "[▶ PLAYING]" + RESET
                : (player.isPaused() ? YELLOW + "[⏸ PAUSED] " + RESET : DIM + "[■ STOPPED]" + RESET);

        String repeatBadge = switch (playlist.getRepeatMode()) {
            case OFF -> DIM + "[OFF]          " + RESET;
            case ALL -> CYAN + "[ALL]          " + RESET;
            case ONE -> GREEN + "[ONE]          " + RESET;
        };

        String nowPlayingMeta = (curr != null) ? "(" + curr.getFormattedDuration() + ")" : "";
        String titleText = (curr != null) ? truncate(curr.getTitle(), 44) : "(No track loaded)";
        String artistText = (curr != null) ? truncate(curr.getArtist(), 44) : "-";
        String albumText = (curr != null) ? truncate(curr.getAlbum(), 44) : "-";

        String prevText = (prev != null) ? prev.getTitle() : (playlist.isEmpty() ? "-" : "(Start of list)");
        String nextText = (next != null) ? next.getTitle() : (playlist.isEmpty() ? "-" : "(End of list)");

        System.out.println(CYAN + "╔══════════════════════════════════════════════════════════════╗" + RESET);
        System.out.println(CYAN + "║" + BOLD + "                     KONSOLE MUSIC PLAYER                     " + RESET + CYAN + "║" + RESET);
        System.out.println(CYAN + "╠══════════════════════════════════════════════════════════════╣" + RESET);
        System.out.printf (CYAN + "║" + RESET + "  NOW PLAYING %-46.46s  " + CYAN + "║%n" + RESET, nowPlayingMeta);
        System.out.printf (CYAN + "║" + RESET + "  Title       : " + BOLD + "%-44.44s" + RESET + CYAN + "  ║%n" + RESET, titleText);
        System.out.printf (CYAN + "║" + RESET + "  Artist      : %-44.44s" + CYAN + "  ║%n" + RESET, artistText);
        System.out.printf (CYAN + "║" + RESET + "  Album       : %-44.44s" + CYAN + "  ║%n" + RESET, albumText);
        System.out.println(CYAN + "║" + RESET + "  STATUS      : " + stateBadge + "   |   REPEAT: " + repeatBadge + CYAN + "     ║" + RESET);
        System.out.println(CYAN + "╠──────────────────────────────────────────────────────────────╣" + RESET);
        System.out.printf (CYAN + "║" + RESET + "  Previous    : %-44.44s" + CYAN + "  ║%n" + RESET, prevText);
        System.out.printf (CYAN + "║" + RESET + "  Up Next     : %-44.44s" + CYAN + "  ║%n" + RESET, nextText);
        System.out.printf (CYAN + "║" + RESET + "  Queue Size  : %-44.44s" + CYAN + "  ║%n" + RESET, playlist.getSize() + " track(s)");
        System.out.println(CYAN + "╠══════════════════════════════════════════════════════════════╣" + RESET);
        System.out.println(CYAN + "║" + RESET + "  [1] Next       [2] Previous    [3] Play/Pause  [4] Repeat   " + CYAN + "║" + RESET);
        System.out.println(CYAN + "║" + RESET + "  [5] Add File   [6] Remove Cur  [7] View Queue  [8] Load Dir " + CYAN + "║" + RESET);
        System.out.println(CYAN + "║" + RESET + "  [0] Exit                                                    " + CYAN + "║" + RESET);
        System.out.println(CYAN + "╚══════════════════════════════════════════════════════════════╝" + RESET);
        System.out.println("  " + statusMessage + "\n");
    }

    private String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        return text.length() <= maxLen ? text : text.substring(0, maxLen - 1) + "…";
    }

    // Cleans drag-and-drop file paths pasted into macOS Terminal (e.g. '/Users/me/My\ Song.mp3')
    private String cleanMacTerminalPath(String raw) {
        String s = raw.trim();
        if ((s.startsWith("'") && s.endsWith("'")) || (s.startsWith("\"") && s.endsWith("\""))) {
            s = s.substring(1, s.length() - 1);
        }
        return s.replace("\\ ", " ");
    }
}
