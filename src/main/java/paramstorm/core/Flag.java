package paramstorm.core;

/** Mức độ đáng chú ý của một kết quả fuzz. */
public enum Flag {
    NONE,
    HIT,
    OUTLIER,
    /** Payload phản chiếu nguyên vẹn trong response -> khả năng XSS. */
    REFLECTED,
    /** Có interaction out-of-band (Collaborator) -> xác nhận SSRF/blind. */
    OOB,
    ERROR
}
