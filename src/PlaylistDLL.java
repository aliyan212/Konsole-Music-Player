import java.util.ArrayList;
import java.util.List;

public class PlaylistDLL {
    public enum RepeatMode {
        OFF,
        ALL,
        ONE
    }

    private SongNode head;
    private SongNode tail;
    private SongNode current;
    private int size;
    private RepeatMode repeatMode;

    public PlaylistDLL() {
        this.head = null;
        this.tail = null;
        this.current = null;
        this.size = 0;
        this.repeatMode = RepeatMode.OFF;
    }

    // O(1) insertion at the end of the playlist
    public void addLast(Song song) {
        SongNode newNode = new SongNode(song);
        if (size == 0) {
            head = tail = current = newNode;
        } else {
            tail.next = newNode;
            newNode.prev = tail;
            tail = newNode;
        }
        size++;
        syncBoundaryLinks();
    }

    // O(1) insertion immediately after the currently playing song ("Queue Next")
    public void addAfterCurrent(Song song) {
        if (size == 0 || current == null || current == tail) {
            addLast(song);
            return;
        }
        SongNode newNode = new SongNode(song);
        SongNode after = current.next;

        newNode.prev = current;
        newNode.next = after;
        current.next = newNode;
        if (after != null) {
            after.prev = newNode;
        }
        size++;
    }

    // O(1) advance to next song (wraps to head if repeat is ON)
    public Song next() {
        if (current == null || current.next == null) {
            return null;
        }
        current = current.next;
        return current.data;
    }

    // O(1) step back to previous song (wraps to tail if repeat is ON)
    public Song prev() {
        if (current == null || current.prev == null) {
            return null;
        }
        current = current.prev;
        return current.data;
    }

    // O(1) dynamic cycle: Linear DLL (OFF) -> Circular DLL (ALL) -> Single Song (ONE)
    public RepeatMode cycleRepeatMode() {
        repeatMode = switch (repeatMode) {
            case OFF -> RepeatMode.ALL;
            case ALL -> RepeatMode.ONE;
            case ONE -> RepeatMode.OFF;
        };
        syncBoundaryLinks();
        return repeatMode;
    }

    public boolean toggleRepeat() {
        cycleRepeatMode();
        return isRepeatOn();
    }

    private void syncBoundaryLinks() {
        if (size == 0) {
            return;
        }
        if (repeatMode == RepeatMode.ALL) {
            tail.next = head;
            head.prev = tail;
        } else {
            tail.next = null;
            head.prev = null;
        }
    }

    // O(1) deletion of the active node with safe cursor advancement
    public Song removeCurrent() {
        if (current == null) {
            return null;
        }
        Song removed = current.data;

        if (size == 1) {
            head = tail = current = null;
            size = 0;
            return removed;
        }

        SongNode target = current;
        if (target == tail && repeatMode != RepeatMode.ALL) {
            current = target.prev;
        } else {
            current = target.next;
        }

        if (target.prev != null) {
            target.prev.next = target.next;
        }
        if (target.next != null) {
            target.next.prev = target.prev;
        }
        if (target == head) {
            head = target.next;
        }
        if (target == tail) {
            tail = target.prev;
        }

        target.prev = null;
        target.next = null;
        size--;
        syncBoundaryLinks();
        return removed;
    }

    // O(n) bounded search (uses `size` steps so circular mode never infinite-loops)
    public Song jumpToId(int id) {
        SongNode cursor = head;
        for (int i = 0; i < size; i++) {
            if (cursor.data.getId() == id) {
                current = cursor;
                return current.data;
            }
            cursor = cursor.next;
        }
        return null;
    }

    public List<Song> getAllSongs() {
        List<Song> list = new ArrayList<>(size);
        SongNode cursor = head;
        for (int i = 0; i < size; i++) {
            list.add(cursor.data);
            cursor = cursor.next;
        }
        return list;
    }

    // Visualizes live node links and boundary pointers for viva/debugging
    public String getPointerDiagram() {
        if (size == 0) {
            return "  EMPTY LIST: head = null | current = null | tail = null";
        }
        StringBuilder sb = new StringBuilder();
        boolean circular = (repeatMode == RepeatMode.ALL);
        sb.append(circular ? "  [TAIL] <══ " : "  null <── ");

        SongNode cursor = head;
        for (int i = 0; i < size; i++) {
            boolean isCurr = (cursor == current);
            sb.append(isCurr ? "[*" + cursor.data.getId() + "*]" : "[" + cursor.data.getId() + "]");
            if (i < size - 1) {
                sb.append(" <══> ");
            }
            cursor = cursor.next;
        }

        sb.append(circular ? " ══> [HEAD]" : " ──> null");
        String modeLabel = switch (repeatMode) {
            case OFF -> "LINEAR (OFF)";
            case ALL -> "CIRCULAR (REPEAT ALL)";
            case ONE -> "LINEAR (REPEAT ONE)";
        };
        sb.append(String.format("\n  Pointers: head=[%d] | current=[%d] | tail=[%d] | mode=%s",
                head.data.getId(),
                current.data.getId(),
                tail.data.getId(),
                modeLabel));
        return sb.toString();
    }

    public Song getCurrentSong() {
        return current != null ? current.data : null;
    }

    public Song getPreviousSong() {
        return (current != null && current.prev != null) ? current.prev.data : null;
    }

    public Song getNextSong() {
        return (current != null && current.next != null) ? current.next.data : null;
    }

    public int getSize() {
        return size;
    }

    public boolean isRepeatOn() {
        return repeatMode == RepeatMode.ALL;
    }

    public RepeatMode getRepeatMode() {
        return repeatMode;
    }

    public boolean isEmpty() {
        return size == 0;
    }
}
