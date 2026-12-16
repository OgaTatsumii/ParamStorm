package paramstorm.core;

import java.util.List;

/** Phát hiện response đáng nghi: baseline-diff (task 6) + outlier (task 7). */
public final class Analyzer {

    private static final double LENGTH_DELTA_THRESHOLD = 0.30; // 30%
    private static final long TIME_THRESHOLD_MS = 4000;

    /** Ký tự "đáng ngờ" cho XSS; payload chứa chúng mà phản chiếu nguyên vẹn là tín hiệu mạnh. */
    private static final String XSS_CHARS = "<>\"'(){}";

    /**
     * Payload có phản chiếu nguyên vẹn trong response không (-> khả năng XSS).
     * Bỏ qua payload rỗng và payload quá ngắn/tầm thường (1-3 ký tự không chứa ký tự đặc biệt)
     * để giảm nhiễu — ký tự đơn gần như luôn xuất hiện trong mọi response.
     */
    public static boolean isReflected(String responseBody, String payload) {
        if (responseBody == null || payload == null || payload.isBlank()) {
            return false;
        }
        boolean distinctive = payload.length() >= 4
                || payload.chars().anyMatch(c -> XSS_CHARS.indexOf(c) >= 0);
        return distinctive && responseBody.contains(payload);
    }

    public void markBaselineDiff(FuzzResult baseline, FuzzResult candidate) {
        int baseLen = Math.max(baseline.length(), 1);
        double signedDelta = (candidate.length() - baseLen) / (double) baseLen;
        candidate.setLengthDeltaPercent(signedDelta * 100);

        if (candidate.status() != baseline.status()) {
            candidate.setHit(true);
            return;
        }
        if (Math.abs(signedDelta) > LENGTH_DELTA_THRESHOLD) {
            candidate.setHit(true);
            return;
        }
        if (candidate.timeMs() - baseline.timeMs() > TIME_THRESHOLD_MS) {
            candidate.setHit(true);
        }
    }

    /**
     * Gom response theo "chữ ký" (status + length làm tròn theo bucket).
     * Trong một nhóm >= 5 response, chữ ký nào chỉ xuất hiện đúng 1 lần → outlier.
     */
    public void detectOutliers(List<FuzzResult> perParamResults) {
        if (perParamResults.size() < 5) {
            return;
        }
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        for (FuzzResult r : perParamResults) {
            counts.merge(signature(r), 1, Integer::sum);
        }
        for (FuzzResult r : perParamResults) {
            if (counts.get(signature(r)) == 1) {
                r.setOutlier(true);
            }
        }
    }

    private String signature(FuzzResult r) {
        int bucket = r.length() / 32;   // gộp chênh lệch nhỏ
        return r.status() + ":" + bucket;
    }
}
