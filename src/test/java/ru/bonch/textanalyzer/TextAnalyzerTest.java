package ru.bonch.textanalyzer;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Проверки алгоритма с небольшими примерами, посчитанными вручную. */
class TextAnalyzerTest {
    private final TextAnalyzer analyzer = new TextAnalyzer();

    /** Возвращает результат анализа с заданным словарём без чтения файла. */
    private AnalysisResult analyze(String text, boolean variants, Keyword... words) {
        return analyzer.analyze(text, List.of(words), Path.of("input.txt"), null, variants);
    }

    /** Регистр и ё не меняют результат поиска. */
    @Test
    void ignoresCaseAndYo() {
        AnalysisResult result = analyze("ОТЧЁТ отчёт отчет", true, new Keyword("Финансы", "отчет", ""));
        assertEquals(3, result.getTopics().get(0).getCounts().get("отчет"));
        assertEquals(100.0, result.getTopics().get(0).getPercent());
    }

    /** Короткий термин не находится внутри длинного слова. */
    @Test
    void matchesWholeWords() {
        AnalysisResult result = analyze("java javascript javabeans", true,
                new Keyword("Программирование", "java", ""));
        assertEquals(1, result.getTopics().get(0).getTotalHits());
        assertEquals(100.0 / 3, result.getTopics().get(0).getPercent(), 0.0001);
    }

    /** Словоформы можно включить и выключить. */
    @Test
    void switchesVariants() {
        Keyword keyword = new Keyword("Медицина", "врач", "врача|врачу");
        assertEquals(2, analyze("Врача врачу", true, keyword).getTopics().get(0).getTotalHits());
        assertEquals(0, analyze("Врача врачу", false, keyword).getTopics().get(0).getTotalHits());
    }

    /** Два термина, покрывающие одно слово, не завышают процент. */
    @Test
    void mergesOverlapForCoverage() {
        AnalysisResult result = analyze("Анализ крови готов", true,
                new Keyword("Медицина", "анализ крови", ""), new Keyword("Медицина", "кровь", "крови"));
        TopicResult topic = result.getTopics().get(0);
        assertEquals(2, topic.getTotalHits());
        assertEquals(2, topic.getCoveredWords());
        assertEquals(200.0 / 3, topic.getPercent(), 0.0001);
    }

    /** Выражение не склеивается через запятую или точку. */
    @Test
    void phraseDoesNotCrossPunctuation() {
        Keyword phrase = new Keyword("Медицина", "анализ крови", "");
        assertEquals(0, analyze("Анализ, крови. Анализ. Крови", true, phrase).getTopics().get(0).getTotalHits());
    }

    /** Внутрисловный дефис не мешает распознаванию профессионального выражения. */
    @Test
    void acceptsInternalHyphen() {
        Keyword phrase = new Keyword("Медицина", "магнитно резонансная томография", "");
        assertEquals(3, analyze("магнитно-резонансная томография", true, phrase)
                .getTopics().get(0).getCoveredWords());
        assertEquals(0, analyze("магнитно — резонансная томография", true, phrase)
                .getTopics().get(0).getCoveredWords());
    }

    /** Перенос строки и неразрывный пробел работают как пробел. */
    @Test
    void acceptsWhitespaceInPhrase() {
        Keyword phrase = new Keyword("Медицина", "анализ крови", "");
        assertEquals(2, analyze("анализ\nкрови анализ\u00A0крови", true, phrase).getTopics().get(0).getTotalHits());
    }

    /** Повторные вхождения одного термина не теряются. */
    @Test
    void countsRepeatedOccurrences() {
        TopicResult topic = analyze("врач врач врач", true, new Keyword("Медицина", "врач", "")).getTopics().get(0);
        assertEquals(3, topic.getTotalHits());
        assertEquals(3, topic.getCoveredWords());
    }

    /** Равенство покрытий не превращается в случайно выбранного победителя. */
    @Test
    void returnsAllLeadersOnTie() {
        AnalysisResult result = analyze("Врач банк", true,
                new Keyword("Медицина", "врач", ""), new Keyword("Финансы", "банк", ""));
        assertEquals("Несколько лидеров: Медицина, Финансы", result.getConclusion());
        assertEquals(50.0, result.getTopics().get(0).getPercent());
    }

    /** Самая покрывающая тема побеждает, даже если её слов меньше по числу записей. */
    @Test
    void selectsLargestCoverage() {
        AnalysisResult result = analyze("анализ крови банк", true,
                new Keyword("Медицина", "анализ крови", ""), new Keyword("Финансы", "банк", ""));
        assertEquals("Медицина", result.getConclusion());
    }

    /** Пустой текст обрабатывается без деления на ноль. */
    @Test
    void handlesEmptyText() {
        AnalysisResult result = analyze("", true, new Keyword("Медицина", "врач", ""));
        assertEquals(0, result.getTotalWords());
        assertEquals(0.0, result.getTopics().get(0).getPercent());
        assertTrue(result.getConclusion().startsWith("Тематика не определена"));
    }

    /** Текст вне словаря не объявляется текстом первой тематики. */
    @Test
    void handlesUnknownTextAndZeroCounts() {
        AnalysisResult result = analyze("облака музыка", true, new Keyword("Медицина", "врач", ""));
        assertEquals(0, result.getTopics().get(0).getCounts().get("врач"));
        assertTrue(result.getConclusion().startsWith("Тематика не определена"));
    }

    /** Цифры считаются токенами; знаки препинания не входят в знаменатель. */
    @Test
    void definesWordDenominator() {
        AnalysisResult result = analyze("врач, 2026!", true, new Keyword("Медицина", "врач", ""));
        assertEquals(2, result.getTotalWords());
        assertEquals(50.0, result.getTopics().get(0).getPercent());
    }

    /** Перекрывающиеся альтернативы одного термина дают одно совпадение на позицию. */
    @Test
    void doesNotDoubleCountVariantsAtSamePosition() {
        AnalysisResult result = analyze("анализ крови", true,
                new Keyword("Медицина", "анализ", "анализ крови|АНАЛИЗ"));
        assertEquals(1, result.getTopics().get(0).getTotalHits());
        assertEquals(2, result.getTopics().get(0).getCoveredWords());
    }

    /** Отбор и сортировка для интерфейса не позволяют изменить модель результата. */
    @Test
    void exposesSortedImmutablePresentationData() {
        AnalysisResult result = analyze("банк врач врач", true,
                new Keyword("Финансы", "банк", ""), new Keyword("Медицина", "врач", ""),
                new Keyword("Медицина", "лечение", ""));
        assertEquals("Медицина", result.getRankedTopics().get(0).getTopic());
        assertEquals(3, result.getCheckedTermCount());
        assertEquals(2, result.getFoundTermCount());
        TopicResult medicine = result.getRankedTopics().get(0);
        assertEquals(2, medicine.getTotalHits());
        assertEquals(1, medicine.getMatchedTerms().size());
        assertThrows(UnsupportedOperationException.class,
                () -> medicine.getMatchedTerms().get(0).setValue(99));
        assertEquals(2, medicine.getCounts().get("врач"));
    }
    /** Вложенное слово найдено, но не увеличивает покрытие. */
    @Test
    void countsLongestPhraseOnly() {
        TopicResult t = analyze("анализ крови кровь", true,
                new Keyword("Медицина", "анализ", ""), new Keyword("Медицина", "анализ крови", ""),
                new Keyword("Медицина", "кровь", "крови")).getTopics().get(0);
        assertEquals(3, t.getCoveredWords());
        assertEquals(4, t.getTotalHits());
        assertEquals(2, t.getCountedHits());
        assertEquals(0, t.getCountedCounts().get("анализ"));
        assertEquals(1, t.getCountedCounts().get("кровь"));
    }

    /** Побеждает тема с большим покрытием независимо от длины отдельных выражений. */
    @Test
    void coverageDeterminesWinner() {
        AnalysisResult r = analyze("анализ крови банк кредит акция", true,
                new Keyword("Медицина", "анализ крови", ""), new Keyword("Финансы", "банк", ""),
                new Keyword("Финансы", "кредит", ""), new Keyword("Финансы", "акция", ""));
        assertEquals("Финансы", r.getConclusion());
        assertEquals(60.0, r.getRankedTopics().get(0).getPercent());
        assertEquals(40.0, r.getRankedTopics().get(1).getPercent());
    }

    /** Одна выбранная фраза даёт покрытие всем подходящим темам. */
    @Test
    void sharedPhraseAcrossTopics() {
        AnalysisResult r = analyze("открытый ключ", true,
                new Keyword("Криптография", "открытый ключ", ""), new Keyword("Сети", "открытый ключ", ""),
                new Keyword("Программирование", "ключ", ""));
        assertEquals("Несколько лидеров: Криптография, Сети", r.getConclusion());
        assertEquals(2, r.getTopics().get(0).getCoveredWords());
        assertEquals(2, r.getTopics().get(1).getCoveredWords());
        assertEquals(0, r.getTopics().get(2).getCoveredWords());
        assertEquals(0.0, r.getTopics().get(2).getPercent());
        assertEquals(1, r.getTopics().get(2).getTotalHits());
    }

    /** Первый выбранный интервал не заменяется более длинным, начинающимся позже. */
    @Test
    void greedyLeftToRight() {
        TopicResult t = analyze("а б в г", true, new Keyword("Сети", "а б", ""),
                new Keyword("Сети", "б в г", ""), new Keyword("Сети", "г", "")).getTopics().get(0);
        assertEquals(3, t.getCoveredWords());
        assertEquals(0, t.getCountedCounts().get("б в г"));
        assertEquals(75.0, t.getPercent());
    }

    /** Две словарные метки одного совпадения не удваивают покрытие темы. */
    @Test
    void aliasesDoNotDoubleCoverage() {
        TopicResult t = analyze("врач", true, new Keyword("Медицина", "доктор", "врач"),
                new Keyword("Медицина", "врач", "")).getTopics().get(0);
        assertEquals(2, t.getTotalHits());
        assertEquals(1, t.getCountedHits());
        assertEquals(1, t.getCoveredWords());
        assertEquals(1, t.getCountedCounts().get("врач"));
    }

}
