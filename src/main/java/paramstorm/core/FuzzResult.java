package paramstorm.core;

/** Kết quả một lần bắn: metadata + số đo response + cờ phát hiện. */
public final class FuzzResult {
    private String requestLabel = "";   // vd "GET /search"
    private FuzzPoint point;
    private MutationType mutation;
    private String payload = "";
    private int status;
    private int length;
    private int words;
    private int lines;
    private long timeMs;
    private boolean hit;
    private boolean outlier;
    private String rawRequest = "";     // raw request đã bắn, để xem trong viewer
    private String rawResponse = "";    // raw response nhận về, để xem trong viewer
    private double lengthDeltaPercent;  // % lệch độ dài so với baseline (có dấu)

    public String requestLabel() { return requestLabel; }
    public void setRequestLabel(String v) { this.requestLabel = v; }
    public FuzzPoint point() { return point; }
    public void setPoint(FuzzPoint v) { this.point = v; }
    public MutationType mutation() { return mutation; }
    public void setMutation(MutationType v) { this.mutation = v; }
    public String payload() { return payload; }
    public void setPayload(String v) { this.payload = v; }
    public int status() { return status; }
    public void setStatus(int v) { this.status = v; }
    public int length() { return length; }
    public void setLength(int v) { this.length = v; }
    public int words() { return words; }
    public void setWords(int v) { this.words = v; }
    public int lines() { return lines; }
    public void setLines(int v) { this.lines = v; }
    public long timeMs() { return timeMs; }
    public void setTimeMs(long v) { this.timeMs = v; }
    public boolean isHit() { return hit; }
    public void setHit(boolean v) { this.hit = v; }
    public boolean isOutlier() { return outlier; }
    public void setOutlier(boolean v) { this.outlier = v; }
    public String rawRequest() { return rawRequest; }
    public void setRawRequest(String v) { this.rawRequest = v; }
    public String rawResponse() { return rawResponse; }
    public void setRawResponse(String v) { this.rawResponse = v; }
    public double lengthDeltaPercent() { return lengthDeltaPercent; }
    public void setLengthDeltaPercent(double v) { this.lengthDeltaPercent = v; }
}
