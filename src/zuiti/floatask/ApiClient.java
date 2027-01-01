package zuiti.floatask;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ApiClient {
    public interface Callback {
        void onResult(String text);
        void onError(String text);
    }

    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private ApiClient() {}

    public static ApiClient get() { return Holder.INSTANCE; }
    private static final class Holder { static final ApiClient INSTANCE = new ApiClient(); }

    public void askText(Context ctx, String question, Callback cb) {
        askText(ctx, null, question, cb);
    }

    public void askText(Context ctx, String system, String question, Callback cb) {
        String base = Config.base(ctx);
        String model = Config.model(ctx);
        exec.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("model", model);
                body.put("stream", false);
                JSONArray messages = new JSONArray();
                if (system != null && !system.isEmpty()) {
                    JSONObject sysMsg = new JSONObject();
                    sysMsg.put("role", "system");
                    sysMsg.put("content", system);
                    messages.put(sysMsg);
                }
                JSONObject user = new JSONObject();
                user.put("role", "user");
                user.put("content", question);
                messages.put(user);
                body.put("messages", messages);
                String resp = post(base, body.toString());
                main.post(() -> cb.onResult(extract(resp)));
            } catch (Exception e) {
                main.post(() -> cb.onError(err(e)));
            }
        });
    }

    public void askImage(Context ctx, String question, String base64Jpeg, Callback cb) {
        askImage(ctx, null, question, base64Jpeg, cb);
    }

    public void askImage(Context ctx, String system, String question, String base64Jpeg, Callback cb) {
        String base = Config.base(ctx);
        String model = Config.model(ctx);
        exec.execute(() -> {
            try {
                String prompt = (question == null || question.trim().isEmpty())
                        ? "看懂这张截图，帮我生成一句合适的回复。只输出回复内容，不要解释。"
                        : question;
                JSONObject body = new JSONObject();
                body.put("model", model);
                body.put("stream", false);
                JSONArray messages = new JSONArray();
                if (system != null && !system.isEmpty()) {
                    JSONObject sysMsg = new JSONObject();
                    sysMsg.put("role", "system");
                    sysMsg.put("content", system);
                    messages.put(sysMsg);
                }
                JSONObject user = new JSONObject();
                user.put("role", "user");
                JSONArray content = new JSONArray();
                JSONObject textPart = new JSONObject();
                textPart.put("type", "text");
                textPart.put("text", prompt);
                content.put(textPart);
                JSONObject imagePart = new JSONObject();
                imagePart.put("type", "image_url");
                JSONObject urlObj = new JSONObject();
                urlObj.put("url", "data:image/jpeg;base64," + base64Jpeg);
                imagePart.put("image_url", urlObj);
                content.put(imagePart);
                user.put("content", content);
                messages.put(user);
                body.put("messages", messages);
                String resp = post(base, body.toString());
                main.post(() -> cb.onResult(extract(resp)));
            } catch (Exception e) {
                main.post(() -> cb.onError(err(e)));
            }
        });
    }

    public void testConnection(Context ctx, Callback cb) {
        String base = Config.base(ctx);
        exec.execute(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(base + "/models").openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setRequestMethod("GET");
                int code = c.getResponseCode();
                String body = read(c.getInputStream());
                main.post(() -> cb.onResult("HTTP " + code + "\n" + body.substring(0, Math.min(300, body.length()))));
            } catch (Exception e) {
                main.post(() -> cb.onError(err(e)));
            }
        });
    }

    private static String post(String base, String json) throws Exception {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(base + "/chat/completions").openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(120000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream os = c.getOutputStream()) {
                os.write(json.getBytes(StandardCharsets.UTF_8));
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String body = read(in);
            if (code < 200 || code >= 300) throw new Exception("HTTP " + code + ": " + body);
            return body;
        } catch (Exception e) {
            throw e;
        }
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toString(StandardCharsets.UTF_8);
    }

    private static String extract(String resp) {
        try {
            JSONObject o = new JSONObject(resp);
            JSONArray choices = o.getJSONArray("choices");
            return choices.getJSONObject(0).getJSONObject("message").getString("content").trim();
        } catch (Exception e) {
            return resp;
        }
    }

    private static String err(Exception e) {
        String m = e.getMessage();
        return "出错：" + (m == null ? e.toString() : m);
    }
}
