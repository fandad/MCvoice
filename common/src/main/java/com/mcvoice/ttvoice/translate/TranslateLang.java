package com.mcvoice.ttvoice.translate;

import java.util.List;

/**
 * 翻译目标语言表：界面显示用翻译 key，请求时用各家的短码。
 *
 * <p>只放"翻译后能被 TTS 读出来"的语言；代码里用 BCP-47 的短形式（en / ja / ko …），
 * 各家 API 的差异在 {@link #bing()} / {@link #baidu()} 里映射。
 */
public final class TranslateLang {
    /** 一条目标语言：代码、界面 key 后缀、Bing 用的 to、百度用的 to。 */
    public record Lang(String code, String keySuffix, String bing, String baidu) {
    }

    public static final List<Lang> ALL = List.of(
        new Lang("en", "en", "en", "en"),
        new Lang("ja", "ja", "ja", "jp"),
        new Lang("ko", "ko", "ko", "kor"),
        new Lang("ru", "ru", "ru", "ru"),
        new Lang("fr", "fr", "fr", "fra"),
        new Lang("de", "de", "de", "de"),
        new Lang("es", "es", "es", "spa"),
        new Lang("pt", "pt", "pt", "pt"),
        new Lang("it", "it", "it", "it"),
        new Lang("ar", "ar", "ar", "ara"),
        new Lang("th", "th", "th", "th"),
        new Lang("vi", "vi", "vi", "vie"),
        new Lang("zh-Hant", "zhtw", "zh-Hant", "cht")
    );

    private TranslateLang() {
    }

    public static Lang byCode(String code) {
        for (Lang lang : ALL) {
            if (lang.code().equalsIgnoreCase(code)) {
                return lang;
            }
        }
        return ALL.get(0);
    }

    /** 循环切换用：当前语言的下一个。 */
    public static Lang next(String code) {
        for (int i = 0; i < ALL.size(); i++) {
            if (ALL.get(i).code().equalsIgnoreCase(code)) {
                return ALL.get((i + 1) % ALL.size());
            }
        }
        return ALL.get(0);
    }
}
