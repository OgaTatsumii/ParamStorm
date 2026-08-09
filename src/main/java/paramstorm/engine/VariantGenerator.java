package paramstorm.engine;

import paramstorm.core.*;
import java.util.ArrayList;
import java.util.List;

/** Sinh biến thể: mỗi param × (REPLACE+APPEND cho từng payload) + 1 REMOVE. */
public final class VariantGenerator {

    private final RequestMutator mutator = new RequestMutator();

    public List<Variant> generate(RequestParts req, List<FuzzPoint> points, List<String> payloads) {
        List<Variant> variants = new ArrayList<>();
        for (FuzzPoint p : points) {
            for (String payload : payloads) {
                variants.add(new Variant(
                        mutator.mutate(req, p, MutationType.REPLACE, payload),
                        p, MutationType.REPLACE, payload));
                variants.add(new Variant(
                        mutator.mutate(req, p, MutationType.APPEND, payload),
                        p, MutationType.APPEND, payload));
            }
            variants.add(new Variant(
                    mutator.mutate(req, p, MutationType.REMOVE, ""),
                    p, MutationType.REMOVE, "(remove)"));
        }
        return variants;
    }
}
