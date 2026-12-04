public class Song {
    private static int nextId = 1;

    private final int id;
    private final String title;
    private final String artist;
    private final String album;
    private final int durationSec;
    private final String filePath;

    public Song(String title, String artist, int durationSec, String filePath) {
        this(title, artist, null, durationSec, filePath);
    }

    public Song(String title, String artist, String album, int durationSec, String filePath) {
        this.id = nextId++;
        this.title = (title == null || title.isBlank()) ? "Unknown Title" : title.trim();
        this.artist = (artist == null || artist.isBlank()) ? "Unknown Artist" : artist.trim();
        this.album = (album == null || album.isBlank()) ? "Unknown Album" : album.trim();
        this.durationSec = Math.max(0, durationSec);
        this.filePath = filePath;
    }

    public int getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getArtist() {
        return artist;
    }

    public String getAlbum() {
        return album;
    }

    public int getDurationSec() {
        return durationSec;
    }

    public String getFilePath() {
        return filePath;
    }

    public String getFormattedDuration() {
        int mins = durationSec / 60;
        int secs = durationSec % 60;
        return String.format("%02d:%02d", mins, secs);
    }

    @Override
    public String toString() {
        return String.format("%s - %s (%s)", title, artist, getFormattedDuration());
    }
}
