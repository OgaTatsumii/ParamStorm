package paramstorm.core;

import java.util.List;

/** Phát hiện response đáng nghi: baseline-diff (task 6) + outlier (task 7). */
public final class Analyzer {

    private static final double LENGTH_DELTA_THRESHOLD = 0.30; // 30%
    private static final long TIME_THRESHOLD_MS = 4000;

    /**
     * Độ dài tối thiểu để coi payload là "đặc thù" đủ để tin reflection là thật.
     * Ký tự đơn/ngắn như {@code " { < ' ( } >} gần như luôn có sẵn trong mọi response,
     * nên nếu tính chúng là reflected sẽ báo nhầm hàng loạt.
     */
    private static final int MIN_REFLECT_LEN = 4;

    /**
     * Payload có phản chiếu NGUYÊN VẸN trong response không (-> khả năng XSS).
     * Chỉ so khớp đúng chuỗi payload với response; bỏ qua payload ngắn (< {@value MIN_REFLECT_LEN}
     * ký tự) để tránh báo nhầm với ký tự đặc biệt đơn lẻ vốn có sẵn trong response.
     */
    public static boolean isReflected(String responseBody, String payload) {
        if (responseBody == null || payload == null || payload.length() < MIN_REFLECT_LEN) {
            return false;
        }
        return responseBody.contains(payload);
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
