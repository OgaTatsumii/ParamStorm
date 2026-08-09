package paramstorm.engine;

import paramstorm.core.FuzzPoint;
import paramstorm.core.MutationType;

/** Một request biến thể đã dựng sẵn (raw) + metadata để dựng FuzzResult. */
public record Variant(String rawRequest, FuzzPoint point, MutationType mutation, String payload) {
}
