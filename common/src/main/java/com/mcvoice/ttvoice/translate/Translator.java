package com.mcvoice.ttvoice.translate;

/** 一条翻译线路。实现类必须线程安全（朗读线程与界面可能同时用）。 */
public interface Translator {
    /** 线路名（日志/界面用）：bing / baidu。 */
    String name();

    /**
     * 把 text 翻译成 target（{@link TranslateLang} 里的代码，如 en / ja）。
     * 源语言一律交给服务端自动检测。失败时抛异常，由 {@link TranslationService} 决定回退。
     */
    String translate(String text, String target) throws Exception;
}
