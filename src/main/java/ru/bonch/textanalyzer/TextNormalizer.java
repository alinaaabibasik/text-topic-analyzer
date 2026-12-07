package ru.bonch.textanalyzer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Приводит текст к единому виду и выделяет слова и знаки препинания. */
public final class TextNormalizer {
    private static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{N}]+|[^\\p{L}\\p{N}\\s]",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");

    /** Запрещает создание объекта: все методы класса статические. */
    private TextNormalizer() {
    }

    /**
     * Убирает различия регистра, букв е/ё, видов пробелов, подчёркиваний и внутрисловных дефисов.
     * @param text исходный текст
     * @return нормализованный текст
     */
    public static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace('ё', 'е').replace('_', ' ')
                .replace('\u00A0', ' ').replace('\u202F', ' ')
                .replaceAll("(?<=\\p{L})[-\u2010\u2011](?=\\p{L})", " ");
    }

    /**
     * Выделяет последовательности букв/цифр, сохраняя пунктуацию отдельными элементами.
     * @param text исходный текст
     * @return список токенов, включая пунктуацию
     */
    public static List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(normalize(text));
        while (matcher.find()) {
            tokens.add(matcher.group());
        }
        return tokens;
    }

    /**
     * Отличает слово или число от знака препинания.
     * @param token проверяемый токен
     * @return true, если токен состоит из букв и/или цифр
     */
    public static boolean isWord(String token) {
        return WORD.matcher(token).matches();
    }
}
