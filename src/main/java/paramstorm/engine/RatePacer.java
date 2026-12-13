package paramstorm.engine;

/**
 * Giới hạn tốc độ gửi request toàn cục theo "request/giây".
 * Nhiều luồng cùng gọi {@link #waitMillis(long)}; mỗi lần được cấp một "slot" cách nhau
 * đều 1000/rate ms, trả về số ms cần nghỉ trước khi gửi để đạt đúng nhịp đó.
 *
 * <p>rate &lt;= 0 nghĩa là không giới hạn (luôn trả 0).
 */
public final class RatePacer {

    private final double intervalMs;
    private long nextSlot = Long.MIN_VALUE;

    public RatePacer(double ratePerSecond) {
        this.intervalMs = ratePerSecond <= 0 ? 0 : 1000.0 / ratePerSecond;
    }

    public boolean isUnlimited() {
        return intervalMs == 0;
    }

    /**
     * @param now thời điểm hiện tại (ms)
     * @return số ms cần nghỉ trước khi gửi; 0 nếu được gửi ngay
     */
    public synchronized long waitMillis(long now) {
        if (intervalMs == 0) {
            return 0;
        }
        long slot = nextSlot == Long.MIN_VALUE ? now : Math.max(now, nextSlot);
        nextSlot = slot + Math.round(intervalMs);
        return slot - now;
    }
}
