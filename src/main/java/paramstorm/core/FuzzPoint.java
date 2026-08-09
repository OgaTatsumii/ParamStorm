package paramstorm.core;

/** Một điểm có thể fuzz: vị trí + tên param + value gốc. */
public record FuzzPoint(ParamLocation location, String name, String originalValue) {
}
