public class SongNode {
    Song data;
    SongNode prev;
    SongNode next;

    public SongNode(Song data) {
        this.data = data;
        this.prev = null;
        this.next = null;
    }
}
