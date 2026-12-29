package com.wintercogs.beyonddimensions.util;

import com.github.promeg.pinyinhelper.Pinyin;

import static com.github.promeg.pinyinhelper.Pinyin.isChinese;

public class TinyPinyinUtils
{

    static
    {
        // Initialize TinyPinyin configuration
        Pinyin.init(Pinyin.newConfig());
    }

    /**
     * Get the pinyin initials of Chinese characters
     *
     * @param hanyu Chinese string
     * @return pinyin initials string
     */
    public static String getFirstPinYin(String hanyu)
    {
        StringBuilder firstPinyin = new StringBuilder();
        char[] chars = hanyu.trim().toCharArray();
        for (char c : chars)
        {
            if (isChinese(c))
            {
                String pinyin = Pinyin.toPinyin(c);
                if (!pinyin.isEmpty())
                {
                    firstPinyin.append(pinyin.charAt(0));
                }
            }
            else
            {
                firstPinyin.append(c);
            }
        }
        return firstPinyin.toString();
    }

    /**
     * Convert Chinese characters to full pinyin
     *
     * @param hanzi    Chinese string
     * @param addSpace whether to separate pinyin with spaces
     * @return full pinyin string
     */
    public static String getAllPinyin(String hanzi, boolean addSpace)
    {
        StringBuilder result = new StringBuilder();
        char[] chars = hanzi.trim().toCharArray();
        for (char c : chars)
        {
            if (isChinese(c))
            {
                result.append(Pinyin.toPinyin(c));
            }
            else
            {
                result.append(c);
            }
            if (addSpace)
            {
                result.append(' ');
            }
        }
        if (addSpace && result.length() > 0)
        {
            result.deleteCharAt(result.length() - 1);
        }
        return result.toString();
    }
}
