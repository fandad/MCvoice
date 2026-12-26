package com.mcvoice.ttvoice.tts;

import com.mcvoice.ttvoice.McVoiceConstants;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Windows 系统声线（SAPI）。
 *
 * <p>0.2.9 曾只列"能读中文"的系统声线（为了避开"选英文声线读中文没声音"的困惑），
 * 但那会把 {@code Microsoft Zira Desktop - English (United States)} 这类声线整个藏掉；
 * 0.3.0 加入朗读前翻译后，英文声线是有用的，所以 0.3.1 起**恢复列出全部系统声线**，
 * 并把语言显示在名字里（中文 / 英文 / 其它），由用户自己按目标语言选。
 *
 * <p>语言来自 SAPI 的 {@code Language} 属性（LCID 十六进制）：主语言 {@code 0x04} = 中文、
 * {@code 0x09} = 英文；读不到时退回描述里的关键字，再判断不了就按"其它"显示。
 */
public final class SapiVoices {
    private static final String LIST_SCRIPT =
        "$voice = New-Object -ComObject SAPI.SpVoice; "
        + "$voice.GetVoices() | ForEach-Object { "
        + "$lang = ''; "
        + "try { $lang = [string]$_.GetAttribute('Language') } catch { }; "
        + "$lang + '|' + $_.GetDescription() }";
    private static final long CACHE_NANOS = TimeUnit.SECONDS.toNanos(60);
    private static final Object LOCK = new Object();
    /** 描述 → 语言标签（zh / en / other；空串表示判断不出来）。 */
    private static final Map<String, String> LANGUAGE_BY_NAME = new ConcurrentHashMap<>();
    private static volatile List<String> cached = List.of();
    private static volatile long cachedAt;

    private SapiVoices() {
    }

    /** 全部系统声线的描述（顺序与系统返回一致）。 */
    public static List<String> list() {
        if (!isWindows()) {
            return List.of();
        }
        long now = System.nanoTime();
        List<String> current = cached;
        if (now - cachedAt < CACHE_NANOS) {
            return current;
        }
        synchronized (LOCK) {
            now = System.nanoTime();
            current = cached;
            if (now - cachedAt < CACHE_NANOS) {
                return current;
            }
            List<String> loaded = load();
            cached = List.copyOf(loaded);
            cachedAt = now;
            return loaded;
        }
    }

    /** 这条声线的语言标签：{@code zh} / {@code en} / {@code other}；判断不出来返回空串。 */
    public static String languageOf(String description) {
        if (description == null) {
            return "";
        }
        // list() 还没跑过时先触发一次加载，保证标签与列表一致。
        list();
        return LANGUAGE_BY_NAME.getOrDefault(description, "");
    }

    private static List<String> load() {
        List<String> voices = new ArrayList<>();
        if (!isWindows()) {
            return voices;
        }
        try {
            Process process = new ProcessBuilder(
                "powershell.exe", "-NoProfile", "-NonInteractive",
                "-ExecutionPolicy", "Bypass", "-Command", LIST_SCRIPT)
                .redirectErrorStream(true)
                .start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String raw = line.trim();
                    if (raw.isBlank() || raw.equalsIgnoreCase("True")) {
                        continue;
                    }
                    int separator = raw.indexOf('|');
                    String language = separator < 0 ? "" : raw.substring(0, separator).trim();
                    String description = separator < 0 ? raw : raw.substring(separator + 1).trim();
                    if (description.isBlank()) {
                        continue;
                    }
                    voices.add(description);
                    LANGUAGE_BY_NAME.put(description, languageTag(language, description));
                }
            }
            if (!process.waitFor(15, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        } catch (Exception e) {
            McVoiceConstants.LOGGER.warn("无法读取 Windows SAPI 声线", e);
        }
        return voices;
    }

    /**
     * LCID → 语言标签。主语言 id 位于低 10 位：0x04 中文、0x09 英文，其余归为 other；
     * 属性缺失时按描述兜底，都判断不出来返回空串。
     */
    static String languageTag(String language, String description) {
        String lang = language == null ? "" : language.trim().toLowerCase(Locale.ROOT);
        if (!lang.isEmpty()) {
            String hex = lang.startsWith("0x") ? lang.substring(2) : lang;
            try {
                int primary = Integer.parseInt(hex, 16) & 0x3FF;
                if (primary == 0x04) {
                    return "zh";
                }
                if (primary == 0x09) {
                    return "en";
                }
                return "other";
            } catch (NumberFormatException ignored) {
                // 少数驱动会给非十六进制值 → 落到描述判断
            }
        }
        String text = description == null ? "" : description.toLowerCase(Locale.ROOT);
        if (text.contains("chinese") || text.contains("中文") || text.contains("普通话") || text.contains("粤语")) {
            return "zh";
        }
        if (text.contains("english") || text.contains("united states") || text.contains("united kingdom")) {
            return "en";
        }
        return "";
    }

    private static boolean isWindows() {
        String os = System.getProperty("os.name", "");
        return os.toLowerCase(Locale.ROOT).contains("win");
    }
}
