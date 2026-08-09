package paramstorm.core;

public enum MutationType {
    REPLACE,  // thay value = payload
    APPEND,   // nối payload vào cuối value gốc
    REMOVE    // xóa hẳn param
}
