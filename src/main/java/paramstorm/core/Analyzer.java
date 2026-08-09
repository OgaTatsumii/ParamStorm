package paramstorm.core;

import java.util.List;

/** Phát hiện response đáng nghi: baseline-diff (task 6) + outlier (task 7). */
public final class Analyzer {

    private static final double LENGTH_DELTA_THRESHOLD = 0.30; // 30%
    private static final long TIME_THRESHOLD_MS = 4000;

    public void markBaselineDiff(FuzzResult baseline, FuzzResult candidate) {
        if (candidate.status() != baseline.status()) {
            candidate.setHit(true);
            return;
        }
        int baseLen = Math.max(baseline.length(), 1);
        double delta = Math.abs(candidate.length() - baseLen) / (double) baseLen;
        if (delta > LENGTH_DELTA_THRESHOLD) {
            candidate.setHit(true);
            return;
        }
        if (candidate.timeMs() - baseline.timeMs() > TIME_THRESHOLD_MS) {
            candidate.setHit(true);
        }
    }

    // detectOutliers thêm ở Task 7
    public void detectOutliers(List<FuzzResult> perParamResults) {
        // implement ở Task 7
    }
}
