package com.mcvoice.ttvoice.translate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Locale;

/**
 * 百度翻译官方 API（需要用户自己在百度开放平台申请 appid + 密钥，有免费额度）。
 *
 * <p>为什么不是"扒网页版"：2026-12-06 实测百度网页接口已经被反爬封死——
 * {@code POST https://fanyi.baidu.com/transapi}（query/from/to）返回
 * {@code errno 1022 "访问出现异常，请刷新后重试"}；带上旧版 {@code appid+salt+sign} 仍是 1022；
 * 新版页面 {@code /mtpe-individual/transText} 是页面路由不是 API，
 * {@code /ait/text/translate} 返回 {@code errno 995 "request is not authorized"}。
 * 所以百度这条走官方 API，网页版不再内置。
 *
 * <p>签名规则（官方文档）：{@code sign = MD5(appid + q + salt + 密钥)}，全小写。
 */
public final class BaiduApiTranslator implements Translator {
    private static final String API = "https://fanyi-api.baidu.com/api/trans/vip/translate";
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .build();

    private final String appId;
    private final String secret;

    public BaiduApiTranslator(String appId, String secret) {
        this.appId = appId == null ? "" : appId.trim();
        this.secret = secret == null ? "" : secret.trim();
    }

    @Override
    public String name() {
        return "baidu";
    }

    public boolean isConfigured() {
        return !appId.isBlank() && !secret.isBlank();
    }

    @Override
    public String translate(String text, String target) throws Exception {
        if (!isConfigured()) {
            throw new IllegalStateException("百度翻译 API 未配置 appid / 密钥");
        }
        TranslateLang.Lang lang = TranslateLang.byCode(target);
        String salt = Long.toString(System.currentTimeMillis());
        String sign = md5(appId + text + salt + secret);
        String form = "q=" + URLEncoder.encode(text, StandardCharsets.UTF_8)
            + "&from=auto&to=" + URLEncoder.encode(lang.baidu(), StandardCharsets.UTF_8)
            + "&appid=" + URLEncoder.encode(appId, StandardCharsets.UTF_8)
            + "&salt=" + salt
            + "&sign=" + sign;
        HttpRequest req = HttpRequest.newBuilder(URI.create(API))
            .timeout(Duration.ofSeconds(10))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
            .build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("百度翻译 HTTP " + resp.statusCode());
        }
        JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
        if (root.has("error_code")) {
            throw new IllegalStateException("百度翻译错误 " + root.get("error_code").getAsString()
                + ": " + (root.has("error_msg") ? root.get("error_msg").getAsString() : ""));
        }
        JsonArray results = root.getAsJsonArray("trans_result");
        if (results == null || results.isEmpty()) {
            throw new IllegalStateException("百度翻译没有返回 trans_result");
        }
        StringBuilder builder = new StringBuilder();
        for (JsonElement element : results) {
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(element.getAsJsonObject().get("dst").getAsString());
        }
        return builder.toString();
    }

    private static String md5(String text) throws Exception {
        byte[] digest = MessageDigest.getInstance("MD5").digest(text.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) {
            hex.append(String.format(Locale.ROOT, "%02x", b));
        }
        return hex.toString();
    }
}
