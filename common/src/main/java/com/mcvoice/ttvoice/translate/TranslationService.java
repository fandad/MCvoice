package com.mcvoice.ttvoice.translate;

import com.mcvoice.ttvoice.McVoiceConstants;
import com.mcvoice.ttvoice.ModConfig;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 朗读前的翻译：把聊天栏文字先翻成目标语言，再交给 TTS。
 *
 * <p>按用户 2026-12-06 的决定实现：
 * <ul>
 *   <li>目标语言可选（默认英语），源语言交给服务端自动检测；</li>
 *   <li>免费线路 = 微软 Bing（无需 key）；百度走官方 API（需用户填 appid + 密钥）；</li>
 *   <li>配置的线路失败时**自动回退**到另一条，再失败就按原文朗读（不让一次网络抖动把话吞掉）；</li>
 *   <li>翻译结果按"原文 + 目标语言"做 LRU 缓存，重复台词不重复请求。</li>
 * </ul>
 */
public final class TranslationService {
    private static final int CACHE_SIZE = 128;
    private static final BingTranslator BING = new BingTranslator();
    private static final Map<String, String> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    private TranslationService() {
    }

    /**
     * 朗读用：返回"应当读出来"的文字。未启用 / 无需翻译 / 全部线路失败时原样返回 text。
     */
    public static String forSpeech(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        ModConfig.Data cfg = ModConfig.get();
        if (!cfg.translateEnabled) {
            return text;
        }
        String target = cfg.translateTarget == null || cfg.translateTarget.isBlank() ? "en" : cfg.translateTarget;
        if ("zh".equalsIgnoreCase(target)) {
            return text;
        }
        // 便宜的跳过规则：目标英语、原文里没有任何中日韩字符 → 多半本来就是英文，翻它没意义。
        if ("en".equalsIgnoreCase(target) && !hasCjk(text)) {
            return text;
        }
        String key = target + '|' + text;
        String cached;
        synchronized (CACHE) {
            cached = CACHE.get(key);
        }
        if (cached != null) {
            return cached;
        }

        BaiduApiTranslator baidu = new BaiduApiTranslator(cfg.baiduAppId, cfg.baiduKey);
        boolean preferBaidu = "baidu".equalsIgnoreCase(cfg.translateProvider) && baidu.isConfigured();
        Translator[] order = preferBaidu
            ? new Translator[]{baidu, BING}
            : new Translator[]{BING, baidu};

        for (Translator translator : order) {
            if (translator instanceof BaiduApiTranslator b && !b.isConfigured()) {
                continue;
            }
            try {
                String translated = translator.translate(text, target);
                if (translated != null && !translated.isBlank()) {
                    synchronized (CACHE) {
                        CACHE.put(key, translated);
                    }
                    McVoiceConstants.LOGGER.info("翻译（{} → {}）：{}",
                        abbreviate(text), target, abbreviate(translated));
                    return translated;
                }
            } catch (Exception e) {
                McVoiceConstants.LOGGER.warn("翻译线路 {} 失败，尝试下一条（目标 {}）：{}",
                    translator.name(), target, e.toString());
            }
        }
        McVoiceConstants.LOGGER.warn("所有翻译线路都失败，本次按原文朗读（目标 {}）", target);
        return text;
    }

    /** 界面用：明确指定线路翻译一次（失败抛异常，让界面显示原因）。 */
    public static String translateOnce(String text, String target, String provider) throws Exception {
        ModConfig.Data cfg = ModConfig.get();
        if ("baidu".equalsIgnoreCase(provider)) {
            return new BaiduApiTranslator(cfg.baiduAppId, cfg.baiduKey).translate(text, target);
        }
        return BING.translate(text, target);
    }

    private static boolean hasCjk(String text) {
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if ((cp >= 0x4E00 && cp <= 0x9FFF)      // CJK 统一汉字
                || (cp >= 0x3040 && cp <= 0x30FF)   // 日文假名
                || (cp >= 0xAC00 && cp <= 0xD7AF)   // 韩文
                || (cp >= 0x3400 && cp <= 0x4DBF)) {
                return true;
            }
        }
        return false;
    }

    private static String abbreviate(String text) {
        String flat = text.replace('\n', ' ').replace('\r', ' ');
        return flat.length() <= 40 ? flat : flat.substring(0, 37) + "...";
    }
}
