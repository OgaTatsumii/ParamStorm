package paramstorm.core;

/** Kết quả một lần bắn: metadata + số đo response + cờ phát hiện. */
public final class FuzzResult {
    private String requestKey = "";     // khoá request gốc, để lọc theo request (không hiển thị)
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
    private boolean reflected;           // payload phản chiếu trong response -> khả năng XSS
    private boolean oob;                 // có interaction Collaborator -> OOB
    private boolean inject;              // kết quả của Param Store (bơm param) thay vì Payload fuzz
    private String rawRequest = "";     // raw request đã bắn, để xem trong viewer
    private String rawResponse = "";    // raw response nhận về, để xem trong viewer
    private double lengthDeltaPercent;  // % lệch độ dài so với baseline (có dấu)

    public String requestKey() { return requestKey; }
    public void setRequestKey(String v) { this.requestKey = v; }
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

    /** Không có response (status 0) coi như lỗi; ngoài ra outlier ưu tiên hơn hit. */
    public boolean isReflected() { return reflected; }
    public void setReflected(boolean v) { this.reflected = v; }
    public boolean isOob() { return oob; }
    public void setOob(boolean v) { this.oob = v; }
    public boolean isInject() { return inject; }
    public void setInject(boolean v) { this.inject = v; }

    public Flag flag() {
        if (oob) {
            return Flag.OOB;          // mạnh nhất: xác nhận out-of-band
        }
        if (status == 0) {
            return Flag.ERROR;
        }
        if (outlier) {
            return Flag.OUTLIER;
        }
        if (hit) {
            return Flag.HIT;
        }
        return reflected ? Flag.REFLECTED : Flag.NONE;
    }
}
