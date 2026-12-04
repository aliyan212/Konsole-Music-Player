import java.nio.file.Files;
import java.nio.file.Path;

public class Main {
    public static void main(String[] args) {
        PlaylistDLL playlist = new PlaylistDLL();
        AudioPlayer player = new AudioPlayer();

        // Ensure background afplay process terminates cleanly on exit or Ctrl+C
        Runtime.getRuntime().addShutdownHook(new Thread(player::stop));

        // Let user browse for a music folder via Finder, or fall back to ../songs / ./songs
        System.out.println("  Waiting for folder selection...");
        Path songsDir = AudioLoader.chooseFolder();
        if (songsDir == null) {
            songsDir = Files.isDirectory(Path.of("../songs"))
                    ? Path.of("../songs")
                    : Path.of("songs");
        }

        System.out.println("  Scanning " + songsDir.toAbsolutePath().normalize() + "...");
        int count = AudioLoader.loadFolder(songsDir, playlist);
        String initialStatus = (count > 0)
                ? "Loaded " + count + " track(s) from " + songsDir.toAbsolutePath().normalize()
                : "No songs found in " + songsDir.toAbsolutePath().normalize() + " — press [5] to add files.";

        ConsoleUI ui = new ConsoleUI(playlist, player, initialStatus);
        ui.start();
    }
}
