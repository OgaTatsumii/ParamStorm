package paramstorm.core;

public enum ParamLocation {
    QUERY, FORM_BODY, JSON_BODY, COOKIE, HEADER,
    /** Value của 1 field text thường trong multipart/form-data (không phải file). */
    MULTIPART_FIELD,
    /** Thuộc tính filename="..." của 1 part có file trong multipart/form-data. */
    MULTIPART_FILENAME,
    /** Một đoạn bôi đen thủ công trong raw request (kiểu marker §...§ của Intruder). */
    SELECTION
}
