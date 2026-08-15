package paramstorm.core;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class MultipartParamExtractorTest {

    private static final String BOUNDARY = "----WebKitFormBoundarydOZHyCXAlHQZ2W48";

    private RequestParts uploadReq() {
        String body = "--" + BOUNDARY + "\r\n"
                + "Content-Disposition: form-data; name=\"uploadFile\"; filename=\"shell.jpg.phar\"\r\n"
                + "Content-Type: image/gif\r\n"
                + "\r\n"
                + "GIF8\r\n"
                + "--" + BOUNDARY + "--";
        String raw = "POST /upload.php HTTP/1.1\r\n"
                + "Host: x\r\n"
                + "Content-Type: multipart/form-data; boundary=" + BOUNDARY + "\r\n"
                + "Content-Length: " + body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length + "\r\n"
                + "\r\n" + body;
        return RequestParts.parse(raw);
    }

    private RequestParts mixedReq() {
        String body = "--" + BOUNDARY + "\r\n"
                + "Content-Disposition: form-data; name=\"title\"\r\n"
                + "\r\n"
                + "hello\r\n"
                + "--" + BOUNDARY + "\r\n"
                + "Content-Disposition: form-data; name=\"uploadFile\"; filename=\"a.gif\"\r\n"
                + "Content-Type: image/gif\r\n"
                + "\r\n"
                + "GIF8\r\n"
                + "--" + BOUNDARY + "--";
        String raw = "POST /upload.php HTTP/1.1\r\n"
                + "Host: x\r\n"
                + "Content-Type: multipart/form-data; boundary=" + BOUNDARY + "\r\n"
                + "Content-Length: " + body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length + "\r\n"
                + "\r\n" + body;
        return RequestParts.parse(raw);
    }

    @Test
    void extractsFilenameOfFilePart() {
        List<FuzzPoint> points = new MultipartParamExtractor().extract(uploadReq());
        assertEquals(1, points.size());
        assertEquals(ParamLocation.MULTIPART_FILENAME, points.get(0).location());
        assertEquals("uploadFile", points.get(0).name());
        assertEquals("shell.jpg.phar", points.get(0).originalValue());
    }

    @Test
    void extractsBothFieldValueAndFilename() {
        List<FuzzPoint> points = new MultipartParamExtractor().extract(mixedReq());
        assertEquals(2, points.size());
        assertEquals(ParamLocation.MULTIPART_FIELD, points.get(0).location());
        assertEquals("title", points.get(0).name());
        assertEquals("hello", points.get(0).originalValue());
        assertEquals(ParamLocation.MULTIPART_FILENAME, points.get(1).location());
    }

    @Test
    void replaceFilenameKeepsFileContentAndOtherPartsIntact() {
        FuzzPoint p = new FuzzPoint(ParamLocation.MULTIPART_FILENAME, "uploadFile", "shell.jpg.phar");
        String out = new RequestMutator().mutate(uploadReq(), p, MutationType.REPLACE, "shell.php");

        assertTrue(out.contains("filename=\"shell.php\""));
        assertTrue(out.contains("GIF8"), "nội dung file phải giữ nguyên");
        assertFalse(out.contains("shell.jpg.phar"));
    }

    @Test
    void replaceFieldValueDoesNotTouchFilePart() {
        FuzzPoint p = new FuzzPoint(ParamLocation.MULTIPART_FIELD, "title", "hello");
        String out = new RequestMutator().mutate(mixedReq(), p, MutationType.REPLACE, "'");

        assertTrue(out.contains("name=\"title\""));
        assertTrue(out.contains("\r\n\r\n'\r\n"), "value của title phải đổi thành payload");
        assertTrue(out.contains("filename=\"a.gif\""), "part file không bị đụng vào");
    }

    @Test
    void mutatedRequestUpdatesContentLength() {
        FuzzPoint p = new FuzzPoint(ParamLocation.MULTIPART_FILENAME, "uploadFile", "shell.jpg.phar");
        String out = new RequestMutator().mutate(uploadReq(), p, MutationType.REPLACE, "x");

        int headerEnd = out.indexOf("\r\n\r\n");
        String body = out.substring(headerEnd + 4);
        int actualLength = body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        assertTrue(out.contains("Content-Length: " + actualLength));
    }
}
