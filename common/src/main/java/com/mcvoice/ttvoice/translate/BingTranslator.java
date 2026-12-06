package com.mcvoice.ttvoice.translate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mcvoice.ttvoice.McVoiceConstants;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 微软 Bing 翻译的免费线路（不需要 API key）。
 *
 * <p>做法是网页版那一套：先 GET {@code https://cn.bing.com/translator}，从页面里抠出
 * {@code params_AbusePreventionHelper = [<key>,"<token>",…]} 与 {@code IG:"…"}，
 * 再 POST {@code /ttranslatev3}。token 有效期约 1 小时，这里缓存 15 分钟，失败时强刷一次。
 *
 * <p>实测（2026-12-06，本机）：返回 {@code [{"translations":[{"text":"Hello, world. …"}],
 * "detectedLanguage":{"language":"zh-Hans"}}]}，即"源语言自动检测"也可用。
 * 同一天实测：{@code edge.microsoft.com/translate/auth} 已 404（旧的免 key JWT 线路已下线）。
 */
public final class BingTranslator implements Translator {
    private static final String PAGE = "https://cn.bing.com/translator";
    private static final String API = "https://cn.bing.com/ttranslatev3?isVertical=1&&IG=%s&IID=translator.5028.1";
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
        + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";
    private static final Pattern PARAMS = Pattern.compile(
        "params_AbusePreventionHelper\\s*=\\s*\\[\\s*(\\d+)\\s*,\\s*\"([^\"]+)\"");
    private static final Pattern IG = Pattern.compile("IG:\"([0-9A-Fa-f]+)\"");

    private final HttpClient http;
    private volatile String ig;
    private volatile String token;
    private volatile String key;
    private volatile long fetchedAt;

    public BingTranslator() {
        // Bing 会校验会话 cookie，手动带一个 CookieManager 比自己拼 header 可靠。
        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        this.http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .cookieHandler(cookies)
            .build();
    }

    @Override
    public String name() {
        return "bing";
    }

    @Override
    public String translate(String text, String target) throws Exception {
        TranslateLang.Lang lang = TranslateLang.byCode(target);
        ensureTokens(false);
        try {
            return request(text, lang.bing());
        } catch (Exception first) {
            // token 可能刚好过期：强刷一次再试。
            ensureTokens(true);
            return request(text, lang.bing());
        }
    }

    private String request(String text, String to) throws Exception {
        String form = "fromLang=auto-detect"
            + "&text=" + URLEncoder.encode(text, StandardCharsets.UTF_8)
            + "&to=" + URLEncoder.encode(to, StandardCharsets.UTF_8)
            + "&token=" + URLEncoder.encode(token, StandardCharsets.UTF_8)
            + "&key=" + URLEncoder.encode(key, StandardCharsets.UTF_8);
        HttpRequest req = HttpRequest.newBuilder(URI.create(String.format(API, ig)))
            .timeout(Duration.ofSeconds(10))
            .header("User-Agent", UA)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
            .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("Bing 翻译 HTTP " + resp.statusCode());
        }
        JsonElement root = JsonParser.parseString(resp.body());
        if (!root.isJsonArray() || root.getAsJsonArray().isEmpty()) {
            throw new IllegalStateException("Bing 翻译返回格式异常");
        }
        JsonArray arr = root.getAsJsonArray();
        return arr.get(0).getAsJsonObject()
            .getAsJsonArray("translations").get(0).getAsJsonObject()
            .get("text").getAsString();
    }

    private synchronized void ensureTokens(boolean force) throws Exception {
        long age = Instant.now().toEpochMilli() - fetchedAt;
        if (!force && ig != null && token != null && age < 15L * 60L * 1000L) {
            return;
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(PAGE))
            .timeout(Duration.ofSeconds(12))
            .header("User-Agent", UA)
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            .GET()
            .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("Bing 翻译页 HTTP " + resp.statusCode());
        }
        String body = resp.body();
        Matcher params = PARAMS.matcher(body);
        Matcher igMatcher = IG.matcher(body);
        if (!params.find()) {
            throw new IllegalStateException("Bing 页面里找不到 params_AbusePreventionHelper");
        }
        if (!igMatcher.find()) {
            throw new IllegalStateException("Bing 页面里找不到 IG");
        }
        key = params.group(1);
        token = params.group(2);
        ig = igMatcher.group(1);
        fetchedAt = Instant.now().toEpochMilli();
        McVoiceConstants.LOGGER.debug("Bing 翻译 token 已刷新（IG={}）", ig);
    }
}
