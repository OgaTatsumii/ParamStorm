package paramstorm.engine;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.ByteArray;
import burp.api.montoya.http.HttpService;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.http.message.responses.HttpResponse;
import paramstorm.core.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Bắn baseline + toàn bộ variant qua Montoya, dựng FuzzResult, chạy Analyzer. */
public final class FuzzEngine {

    private final MontoyaApi api;
    private final int threads;
    private final long delayMs;

    public FuzzEngine(MontoyaApi api, int threads, long delayMs) {
        this.api = api;
        this.threads = threads;
        this.delayMs = delayMs;
    }

    /**
     * @param rawBaseline raw request gốc
     * @param service     đích HTTP (host/port/tls) lấy từ request gốc trong Burp
     * @param onResult    callback mỗi khi có 1 FuzzResult (để UI cập nhật dần)
     */
    public void run(String rawBaseline, HttpService service, Consumer<FuzzResult> onResult) {
        RequestParts req = RequestParts.parse(rawBaseline);
        List<FuzzPoint> points = new QueryParamExtractor().extract(req);
        List<String> payloads = PayloadStore.withDefaults().activePayloads();
        List<Variant> variants = new VariantGenerator().generate(req, points, payloads);
        Analyzer analyzer = new Analyzer();

        String label = req.requestLine();
        FuzzResult baseline = send(rawBaseline, service, null, null, "", label);

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<FuzzResult>> futures = new ArrayList<>();
        for (Variant v : variants) {
            futures.add(pool.submit(() -> {
                if (delayMs > 0) {
                    Thread.sleep(delayMs);
                }
                return send(v.rawRequest(), service, v.point(), v.mutation(), v.payload(), label);
            }));
        }
        pool.shutdown();

        // Gom theo param để chạy outlier
        java.util.Map<String, List<FuzzResult>> byParam = new java.util.LinkedHashMap<>();
        for (Future<FuzzResult> f : futures) {
            try {
                FuzzResult r = f.get();
                analyzer.markBaselineDiff(baseline, r);
                if (r.point() != null) {
                    byParam.computeIfAbsent(r.point().name(), k -> new ArrayList<>()).add(r);
                }
                onResult.accept(r);
            } catch (InterruptedException | ExecutionException e) {
                api.logging().logToError("Variant failed: " + e.getMessage());
            }
        }
        for (List<FuzzResult> group : byParam.values()) {
            analyzer.detectOutliers(group);
        }
    }

    private FuzzResult send(String raw, HttpService service, FuzzPoint point,
                            MutationType mutation, String payload, String label) {
        HttpRequest request = HttpRequest.httpRequest(service, ByteArray.byteArray(raw));
        long start = System.currentTimeMillis();
        HttpResponse response = api.http().sendRequest(request).response();
        long elapsed = System.currentTimeMillis() - start;

        FuzzResult r = new FuzzResult();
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
        }
        return r;
    }
}
