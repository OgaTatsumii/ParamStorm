package paramstorm.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Chuyển {@link Project} &lt;-&gt; JSON (dùng {@link Json}). Round-trip ổn với raw HTTP (Base64) và unicode. */
public final class ProjectCodec {

    private ProjectCodec() {
    }

    public static String toJson(Project p) {
        StringBuilder b = new StringBuilder();
        b.append('{');
        b.append("\"schema\":").append(Project.SCHEMA).append(',');
        b.append("\"id\":").append(Json.quote(p.id())).append(',');
        b.append("\"name\":").append(Json.quote(p.name())).append(',');
        b.append("\"createdAt\":").append(p.createdAt()).append(',');
        b.append("\"updatedAt\":").append(p.updatedAt()).append(',');

        b.append("\"requests\":[");
        List<Project.Req> reqs = p.requests();
        for (int i = 0; i < reqs.size(); i++) {
            if (i > 0) {
                b.append(',');
            }
            Project.Req r = reqs.get(i);
            b.append('{');
            b.append("\"key\":").append(Json.quote(r.key())).append(',');
            b.append("\"host\":").append(Json.quote(r.host())).append(',');
            b.append("\"port\":").append(r.port()).append(',');
            b.append("\"secure\":").append(r.secure()).append(',');
            b.append("\"method\":").append(Json.quote(r.method())).append(',');
            b.append("\"path\":").append(Json.quote(r.path())).append(',');
            b.append("\"request\":").append(Json.quote(r.rawRequestB64())).append(',');
            b.append("\"response\":").append(Json.quote(r.rawResponseB64())).append(',');
            b.append("\"included\":").append(r.included()).append(',');
            b.append("\"selectedParams\":").append(strArray(r.selectedParams()));
            b.append('}');
        }
        b.append("],");

        b.append("\"params\":[");
        List<Project.Param> params = p.params();
        for (int i = 0; i < params.size(); i++) {
            if (i > 0) {
                b.append(',');
            }
            Project.Param pm = params.get(i);
            b.append('{');
            b.append("\"name\":").append(Json.quote(pm.name())).append(',');
            b.append("\"value\":").append(Json.quote(pm.value())).append(',');
            b.append("\"locations\":").append(strArray(pm.locations())).append(',');
            b.append("\"enabled\":").append(pm.enabled()).append(',');
            b.append("\"seenCount\":").append(pm.seenCount());
            b.append('}');
        }
        b.append("]}");
        return b.toString();
    }

    public static Project fromJson(String json) {
        Map<String, Object> o = Json.obj(Json.parse(json));
        String id = Json.str(o.get("id"), "");
        String name = Json.str(o.get("name"), "Untitled");
        long created = Json.longOf(o.get("createdAt"), System.currentTimeMillis());
        long updated = Json.longOf(o.get("updatedAt"), created);

        List<Project.Req> reqs = new ArrayList<>();
        for (Object ro : Json.arr(o.get("requests"))) {
            Map<String, Object> rm = Json.obj(ro);
            reqs.add(new Project.Req(
                    Json.str(rm.get("key"), ""),
                    Json.str(rm.get("host"), ""),
                    Json.intOf(rm.get("port"), 443),
                    Json.boolOf(rm.get("secure"), true),
                    Json.str(rm.get("method"), "GET"),
                    Json.str(rm.get("path"), "/"),
                    Json.str(rm.get("request"), ""),
                    Json.str(rm.get("response"), null),
                    Json.boolOf(rm.get("included"), true),
                    Json.strList(rm.get("selectedParams"))));
        }

        List<Project.Param> params = new ArrayList<>();
        for (Object po : Json.arr(o.get("params"))) {
            Map<String, Object> pm = Json.obj(po);
            params.add(new Project.Param(
                    Json.str(pm.get("name"), ""),
                    Json.str(pm.get("value"), ""),
                    Json.strList(pm.get("locations")),
                    Json.boolOf(pm.get("enabled"), true),
                    Json.intOf(pm.get("seenCount"), 0)));
        }

        return new Project(id, name, created, updated, reqs, params);
    }

    private static String strArray(List<String> xs) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < xs.size(); i++) {
            if (i > 0) {
                b.append(',');
            }
            b.append(Json.quote(xs.get(i)));
        }
        return b.append(']').toString();
    }
}
