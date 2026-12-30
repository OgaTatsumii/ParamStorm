package paramstorm.engine;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.ByteArray;
import burp.api.montoya.http.HttpService;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.http.message.responses.HttpResponse;
import paramstorm.core.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Bắn baseline + toàn bộ variant qua Montoya, dựng FuzzResult, chạy Analyzer. */
public final class FuzzEngine {

    private final MontoyaApi api;
    private final int threads;
    private final RatePacer pacer;
    private volatile boolean cancelled;
    private volatile ExecutorService pool;

    /**
     * @param threads         số luồng gửi đồng thời (giới hạn số request đang bay)
     * @param ratePerSecond   trần tốc độ req/s cho cả phiên; &lt;= 0 = không giới hạn
     */
    public FuzzEngine(MontoyaApi api, int threads, double ratePerSecond) {
        this.api = api;
        this.threads = threads;
        this.pacer = new RatePacer(ratePerSecond);
    }

    /** Yêu cầu dừng ngay: bỏ các request chưa bắn, cố interrupt request đang bắn dở. */
    public void cancel() {
        cancelled = true;
        ExecutorService current = pool;
        if (current != null) {
            current.shutdownNow();
        }
    }

    public boolean isCancelled() {
        return cancelled;
    }

    /**
     * @param requestKey  khoá request gốc, gắn vào từng kết quả để UI lọc theo request
     * @param rawBaseline raw request gốc
     * @param service     đích HTTP (host/port/tls) lấy từ request gốc trong Burp
     * @param payloads    tập payload đang chọn ở sidebar
     * @param paramFilter tên param được chọn riêng cho request này; rỗng/null = fuzz hết
     * @param onResult    callback mỗi khi có 1 FuzzResult (để UI cập nhật dần)
     * @param onProgress  callback tiến độ (số variant đã xong, tổng số variant)
     */
    public void run(String requestKey, String rawBaseline, HttpService service, List<String> payloads,
                    Set<String> paramFilter, List<FuzzPoint> manualPoints, OobSession oob,
                    Consumer<FuzzResult> onResult, ProgressListener onProgress) {
        if (cancelled) {
            return;
        }
        RequestParts req = RequestParts.parse(rawBaseline);
        List<FuzzPoint> points = pointsToFuzz(req, paramFilter, manualPoints);
        List<Variant> variants = new VariantGenerator().generate(req, points, payloads);
        Analyzer analyzer = new Analyzer();

        String label = req.requestLine();
        FuzzResult baseline = send(requestKey, rawBaseline, service, null, null, "", label);

        pool = Executors.newFixedThreadPool(threads);
        List<Future<FuzzResult>> futures = new ArrayList<>();
        for (Variant v : variants) {
            if (cancelled) {
                break;
            }
            futures.add(pool.submit(() -> {
                long wait = pacer.waitMillis(System.currentTimeMillis());
                if (wait > 0) {
                    Thread.sleep(wait);
                }
                return send(requestKey, v.rawRequest(), service, v.point(), v.mutation(), v.payload(), label);
            }));
        }
        pool.shutdown();

        // Gom theo param để chạy outlier
        java.util.Map<String, List<FuzzResult>> byParam = new java.util.LinkedHashMap<>();
        int done = 0;
        for (Future<FuzzResult> f : futures) {
            if (cancelled) {
                f.cancel(true);
                continue;
            }
            try {
                FuzzResult r = f.get();
                analyzer.markBaselineDiff(baseline, r);
                if (r.point() != null) {
                    byParam.computeIfAbsent(r.point().name(), k -> new ArrayList<>()).add(r);
                }
                onResult.accept(r);
            } catch (InterruptedException | ExecutionException | CancellationException e) {
                api.logging().logToError("Variant failed: " + e.getMessage());
            }
            onProgress.onProgress(++done, futures.size());
        }
        for (List<FuzzResult> group : byParam.values()) {
            analyzer.detectOutliers(group);
        }

        // Out-of-band pass: inject a unique collaborator domain per (point × OOB template),
        // send it, and remember the interaction id so the UI can poll for callbacks later.
        if (oob != null && !cancelled) {
            RequestMutator mutator = new RequestMutator();
            for (FuzzPoint p : points) {
                for (String template : oob.templates()) {
                    if (cancelled) {
                        return;
                    }
                    OobSession.Generated g = oob.generate();
                    String payload = template.replace(OobSession.HOST, g.domain());
                    String raw = mutator.mutate(req, p, MutationType.REPLACE, payload);
                    try {
                        long wait = pacer.waitMillis(System.currentTimeMillis());
                        if (wait > 0) {
                            Thread.sleep(wait);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    FuzzResult r = send(requestKey, raw, service, p, MutationType.REPLACE, payload, label);
                    oob.track(g.id(), g.domain(), r);
                    onResult.accept(r);
                }
            }
        }
    }

    /** Một param cần bơm thử: tên + giá trị probe (giá trị mẫu đã thấy, hoặc canary). */
    public record Probe(String name, String value) { }

    /**
     * Mass-assignment pass: bơm THÊM từng param trong {@code probes} vào request (vị trí tự đoán),
     * bắn, so với baseline và chạy outlier để nổi bật param nào làm server phản ứng khác đi —
     * dấu hiệu server âm thầm nhận param lạ.
     */
    public void runInjection(String requestKey, String rawBaseline, HttpService service,
                             List<Probe> probes, Consumer<FuzzResult> onResult, ProgressListener onProgress) {
        if (cancelled) {
            return;
        }
        RequestParts req = RequestParts.parse(rawBaseline);
        ParamInjector injector = new ParamInjector();
        ParamInjector.Target target = injector.detect(req);
        Analyzer analyzer = new Analyzer();
        String label = req.requestLine();

        FuzzResult baseline = send(requestKey, rawBaseline, service, null, null, "", label);

        pool = Executors.newFixedThreadPool(threads);
        List<Future<FuzzResult>> futures = new ArrayList<>();
        for (Probe probe : probes) {
            if (cancelled) {
                break;
            }
            FuzzPoint point = new FuzzPoint(locationOf(target), probe.name(), probe.value());
            String raw = injector.inject(req, probe.name(), probe.value(), target);
            futures.add(pool.submit(() -> {
                long wait = pacer.waitMillis(System.currentTimeMillis());
                if (wait > 0) {
                    Thread.sleep(wait);
                }
                return send(requestKey, raw, service, point, MutationType.REPLACE, probe.value(), label);
            }));
        }
        pool.shutdown();

        List<FuzzResult> group = new ArrayList<>();
        int done = 0;
        for (Future<FuzzResult> f : futures) {
            if (cancelled) {
                f.cancel(true);
                continue;
            }
            try {
                FuzzResult r = f.get();
                r.setInject(true);
                analyzer.markBaselineDiff(baseline, r);
                group.add(r);
                onResult.accept(r);
            } catch (InterruptedException | ExecutionException | CancellationException e) {
                api.logging().logToError("Inject failed: " + e.getMessage());
            }
            onProgress.onProgress(++done, futures.size());
        }
        analyzer.detectOutliers(group);
    }

    /** Ánh xạ vị trí bơm -> ParamLocation để hiển thị cột Param cho đúng dạng. */
    private static ParamLocation locationOf(ParamInjector.Target target) {
        return switch (target) {
            case JSON -> ParamLocation.JSON_BODY;
            case FORM -> ParamLocation.FORM_BODY;
            case QUERY -> ParamLocation.QUERY;
        };
    }

    /** Số variant sẽ bắn cho một request với tập payload + param filter cho trước (để tính tiến độ). */
    public static int variantCount(String rawBaseline, List<String> payloads,
                                   Set<String> paramFilter, List<FuzzPoint> manualPoints) {
        RequestParts req = RequestParts.parse(rawBaseline);
        List<FuzzPoint> points = pointsToFuzz(req, paramFilter, manualPoints);
        return new VariantGenerator().generate(req, points, payloads).size();
    }

    /**
     * Điểm sẽ fuzz: nếu có manualPoints (vd vùng bôi đen) thì dùng đúng nó, không tự bóc param;
     * ngược lại tự bóc mọi param rồi lọc theo paramFilter (rỗng/null = fuzz hết).
     */
    private static List<FuzzPoint> pointsToFuzz(RequestParts req, Set<String> paramFilter,
                                                List<FuzzPoint> manualPoints) {
        if (manualPoints != null && !manualPoints.isEmpty()) {
            return manualPoints;
        }
        List<FuzzPoint> points = new ParamExtractor().extract(req);
        if (paramFilter == null || paramFilter.isEmpty()) {
            return points;
        }
        return points.stream().filter(p -> paramFilter.contains(p.name())).toList();
    }

    private FuzzResult send(String requestKey, String raw, HttpService service, FuzzPoint point,
                            MutationType mutation, String payload, String label) {
        HttpRequest request = HttpRequest.httpRequest(service, ByteArray.byteArray(raw));
        long start = System.currentTimeMillis();
        HttpResponse response = api.http().sendRequest(request).response();
        long elapsed = System.currentTimeMillis() - start;

        FuzzResult r = new FuzzResult();
        r.setRequestKey(requestKey);
        r.setRequestLabel(label);
        r.setPoint(point);
        r.setMutation(mutation);
        r.setPayload(payload);
        r.setTimeMs(elapsed);
        r.setRawRequest(raw);
        if (response != null) {
            String body = response.bodyToString();
            r.setStatus(response.statusCode());
            r.setLength(body.length());
            r.setWords(body.isBlank() ? 0 : body.trim().split("\\s+").length);
            r.setLines((int) body.chars().filter(c -> c == '\n').count());
            r.setRawResponse(response.toString());
            // reflection: payload xuất hiện nguyên vẹn trong response -> khả năng XSS
            if (payload != null && !payload.isEmpty()) {
                r.setReflected(Analyzer.isReflected(body, payload));
            }
        }
        return r;
    }

    /** Tiến độ: đã xong bao nhiêu / tổng bao nhiêu variant của request hiện tại. */
    @FunctionalInterface
    public interface ProgressListener {
        void onProgress(int done, int total);
    }
}
