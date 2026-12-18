import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

public class AudioPlayer {
    private static final String OS = System.getProperty("os.name", "").toLowerCase();
    private static final boolean IS_MAC = OS.contains("mac");
    private static final boolean IS_WINDOWS = OS.contains("win");

    private Process currentProcess;
    private Clip currentClip;
    private long clipPausePosMicros;
    private boolean isPaused;
    private boolean manualStop;
    private Runnable onTrackEnd;

    public synchronized void setOnTrackEnd(Runnable onTrackEnd) {
        this.onTrackEnd = onTrackEnd;
    }

    public synchronized boolean play(Song song) {
        stop();
        if (song == null || !Files.exists(Path.of(song.getFilePath()))) {
            return false;
        }
        manualStop = false;

        if (IS_MAC) {
            return startProcess(new ProcessBuilder("afplay", song.getFilePath()));
        }

        // Windows / Linux: prefer ffplay (supports mp3/m4a/flac/wav/aac)
        if (startProcess(new ProcessBuilder("ffplay", "-nodisp", "-autoexit", "-loglevel", "quiet", song.getFilePath()))) {
            return true;
        }

        // Fallback to built-in Java Sound Clip (supports WAV/AIFF/AU with zero dependencies)
        return startJavaClip(song.getFilePath());
    }

    private boolean startProcess(ProcessBuilder pb) {
        try {
            Process proc = pb.start();
            currentProcess = proc;
            isPaused = false;

            Thread watcher = new Thread(() -> {
                try {
                    proc.waitFor();
                    Runnable callback = null;
                    synchronized (AudioPlayer.this) {
                        // Track ended on its own: advance/repeat whatever exit
                        // code the player returned. Some players exit non-zero
                        // even after playing fine, and gating on 0 would stall
                        // the queue silently. Skips are filtered out by the
                        // identity check and manualStop flag.
                        if (currentProcess == proc && !manualStop) {
                            currentProcess = null;
                            isPaused = false;
                            callback = onTrackEnd;
                        }
                    }
                    if (callback != null) {
                        callback.run();
                    }
                } catch (InterruptedException ignored) {
                }
            }, "audio-watcher");
            watcher.setDaemon(true);
            watcher.start();
            return true;
        } catch (Exception e) {
            currentProcess = null;
            return false;
        }
    }

    private boolean startJavaClip(String filePath) {
        try {
            AudioInputStream ais = AudioSystem.getAudioInputStream(new File(filePath));
            Clip clip = AudioSystem.getClip();
            clip.open(ais);
            clip.addLineListener(event -> {
                if (event.getType() == LineEvent.Type.STOP) {
                    Runnable callback = null;
                    synchronized (AudioPlayer.this) {
                        if (currentClip == clip && !isPaused && !manualStop) {
                            clip.close();
                            currentClip = null;
                            callback = onTrackEnd;
                        }
                    }
                    if (callback != null) {
                        callback.run();
                    }
                }
            });
            currentClip = clip;
            clipPausePosMicros = 0;
            isPaused = false;
            clip.start();
            return true;
        } catch (Exception e) {
            currentClip = null;
            return false;
        }
    }

    // Pause/resume: POSIX SIGSTOP/SIGCONT on macOS & Linux, or Clip position on Java Sound
    public synchronized void togglePause() {
        if (currentClip != null) {
            if (isPaused) {
                currentClip.setMicrosecondPosition(clipPausePosMicros);
                isPaused = false;
                currentClip.start();
            } else if (currentClip.isRunning()) {
                clipPausePosMicros = currentClip.getMicrosecondPosition();
                isPaused = true;
                currentClip.stop();
            }
            return;
        }

        if (currentProcess == null || !currentProcess.isAlive() || IS_WINDOWS) {
            return;
        }
        try {
            String signal = isPaused ? "-CONT" : "-STOP";
            new ProcessBuilder("kill", signal, String.valueOf(currentProcess.pid()))
                    .start()
                    .waitFor();
            isPaused = !isPaused;
        } catch (Exception ignored) {
        }
    }

    public synchronized void stop() {
        manualStop = true;
        if (currentProcess != null) {
            if (currentProcess.isAlive()) {
                currentProcess.destroyForcibly();
            }
            currentProcess = null;
        }
        if (currentClip != null) {
            currentClip.stop();
            currentClip.close();
            currentClip = null;
        }
        clipPausePosMicros = 0;
        isPaused = false;
    }

    public synchronized boolean isPlaying() {
        boolean procAlive = currentProcess != null && currentProcess.isAlive();
        boolean clipActive = currentClip != null && currentClip.isOpen();
        return (procAlive || clipActive) && !isPaused;
    }

    public synchronized boolean isPaused() {
        boolean procAlive = currentProcess != null && currentProcess.isAlive();
        boolean clipActive = currentClip != null && currentClip.isOpen();
        return (procAlive || clipActive) && isPaused;
    }
}
