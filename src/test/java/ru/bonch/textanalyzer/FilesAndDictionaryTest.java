package ru.bonch.textanalyzer;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Проверки реальных файлов, форматов и расширения словаря. */
class FilesAndDictionaryTest {
    @TempDir
    Path directory;

    /** Встроенный словарь содержит все шесть требуемых тематик. */
    @Test
    void loadsSixTopics() throws IOException {
        List<Keyword> words = new DictionaryLoader().load(null);
        assertEquals(1500, words.size());
        for (String topic : List.of("Медицина", "История", "Программирование", "Сети", "Криптография", "Финансы")) {
            int count = 0;
            for (Keyword word : words) {
                if (word.getTopic().equals(topic)) {
                    count++;
                }
            }
            assertEquals(250, count, topic);
        }
    }

    /** Внешний термин добавляется к встроенным, а комментарии и BOM допускаются. */
    @Test
    void addsExternalEntry() throws IOException {
        Path file = directory.resolve("dictionary.csv");
        Files.writeString(file, "\uFEFF# словарь\nМедицина;флеболог;флебологу\n");
        List<Keyword> words = new DictionaryLoader().load(file);
        AnalysisResult result = new TextAnalyzer().analyze("флебологу", words, file, null, true);
        assertEquals(1501, words.size());
        assertEquals("Медицина", result.getConclusion());
    }

    /** Повторный ключ объединяет словоформы; регистр темы не создаёт новую тему. */
    @Test
    void mergesDuplicateEntry() throws IOException {
        Path file = directory.resolve("dictionary.csv");
        Files.writeString(file, "мЕДИЦИНА;врач;доктору\n");
        List<Keyword> words = new DictionaryLoader().load(file);
        assertEquals(1500, words.size());
        AnalysisResult result = new TextAnalyzer().analyze("доктору", words, file, null, true);
        assertEquals("Медицина", result.getConclusion());
        result = new TextAnalyzer().analyze("врачом врачу доктору", words, file, null, true);
        assertEquals(3, result.getTopics().stream().filter(t -> t.getTopic().equals("Медицина"))
                .findFirst().orElseThrow().getCoveredWords());
    }

    /** Нейтральные бытовые слова и английские омонимы больше не дают совпадений. */
    @Test
    void avoidsAmbiguousEverydayTerms() throws IOException {
        List<Keyword> words = new DictionaryLoader().load(null);
        for (String text : List.of("Я нашла рецепт пирога и купила продукты по акции",
                "Я читала историю и смотрела программу передач", "I can see a man in the park")) {
            AnalysisResult result = new TextAnalyzer().analyze(text, words, directory.resolve("input.txt"), null, true);
            assertEquals(0, result.getFoundTermCount());
        }
    }

    /** Общая терминология учитывается в обеих тематиках встроенного словаря. */
    @Test
    void recognizesSharedDictionaryTerms() throws IOException {
        AnalysisResult result = new TextAnalyzer().analyze("Хеширование TLS VPN", new DictionaryLoader().load(null),
                directory.resolve("input.txt"), null, true);
        assertEquals(3, result.getTopics().stream().filter(t -> t.getTopic().equals("Криптография"))
                .findFirst().orElseThrow().getCoveredWords());
        assertEquals(2, result.getTopics().stream().filter(t -> t.getTopic().equals("Сети"))
                .findFirst().orElseThrow().getCoveredWords());
    }

    /** Ошибочная строка словаря сообщает свой номер. */
    @Test
    void rejectsMalformedDictionary() throws IOException {
        Path file = directory.resolve("bad.csv");
        Files.writeString(file, "# комментарий\nМедицина;врач\n");
        IOException error = assertThrows(IOException.class, () -> new DictionaryLoader().load(file));
        assertTrue(error.getMessage().contains("строка 2"));
    }

    /** Пунктуация в термине не создаёт неочевидного правила поиска. */
    @Test
    void rejectsPunctuationInEntry() throws IOException {
        Path file = directory.resolve("bad.csv");
        Files.writeString(file, "Медицина;анализ, крови;\n");
        assertThrows(IOException.class, () -> new DictionaryLoader().load(file));
    }

    /** UTF-8 и Windows-1251 читаются только с явно выбранной кодировкой. */
    @Test
    void readsBothTextEncodings() throws IOException {
        FileTextReader reader = new FileTextReader();
        Path utf = directory.resolve("utf.txt");
        Path win = directory.resolve("win.txt");
        Files.writeString(utf, "Врач", StandardCharsets.UTF_8);
        Files.writeString(win, "Врач", Charset.forName("windows-1251"));
        assertEquals("Врач", reader.read(utf, StandardCharsets.UTF_8));
        assertEquals("Врач", reader.read(win, Charset.forName("windows-1251")));
        assertThrows(IOException.class, () -> reader.read(win, StandardCharsets.UTF_8));
    }

    /** У корректного DOCX извлекаются параграф и содержимое таблицы. */
    @Test
    void readsDocxParagraphAndTable() throws IOException {
        Path path = directory.resolve("text.docx");
        try (XWPFDocument document = new XWPFDocument(); OutputStream output = Files.newOutputStream(path)) {
            document.createParagraph().createRun().setText("Врач назначил лечение.");
            document.createTable(1, 1).getRow(0).getCell(0).setText("Анализ крови");
            document.write(output);
        }
        String text = new FileTextReader().read(path, StandardCharsets.UTF_8);
        assertTrue(text.contains("Врач назначил лечение"));
        assertTrue(text.contains("Анализ крови"));
    }

    /** Читается настоящий двоичный DOC, подготовленный в Word-совместимом редакторе. */
    @Test
    void readsRealBinaryDoc() throws IOException {
        String text = new FileTextReader().read(Path.of("examples", "medicine.doc"), StandardCharsets.UTF_8);
        assertTrue(text.contains("Врач назначил пациенту лечение"));
        assertTrue(text.contains("Анализ крови"));
    }

    /** Отсутствующий файл, папка и неподдерживаемый формат дают управляемую ошибку. */
    @Test
    void rejectsMissingDirectoryAndUnsupported() throws IOException {
        FileTextReader reader = new FileTextReader();
        Path unsupported = directory.resolve("file.pdf");
        Files.writeString(unsupported, "Врач");
        assertThrows(IOException.class, () -> reader.read(directory.resolve("none.txt"), StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> reader.read(directory, StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> reader.read(unsupported, StandardCharsets.UTF_8));
    }

    /** Переименование обычного текста в Word не считается поддержкой формата. */
    @Test
    void rejectsFakeWordFiles() throws IOException {
        for (String extension : List.of("doc", "docx")) {
            Path file = directory.resolve("fake." + extension);
            Files.writeString(file, "Врач назначил лечение");
            assertThrows(IOException.class, () -> new FileTextReader().read(file, StandardCharsets.UTF_8));
        }
    }

    /** Ограничение извлечённого текста контролируется отдельно от размера файла. */
    @Test
    void rejectsOverlongText() throws IOException {
        Path file = directory.resolve("long.txt");
        Files.writeString(file, "а".repeat(200_001));
        assertThrows(IOException.class, () -> new FileTextReader().read(file, StandardCharsets.UTF_8));
    }

    /** По одному подготовленному примеру на каждую тему проходит весь конвейер. */
    @Test
    void classifiesSixExampleFiles() throws IOException {
        String[][] cases = {{"medicine", "Медицина"}, {"history", "История"},
                {"programming", "Программирование"}, {"networks", "Сети"},
                {"cryptography", "Криптография"}, {"finance", "Финансы"}};
        for (String[] item : cases) {
            AnalysisResult result = new AnalysisService().analyze(Path.of("examples", item[0] + ".txt"),
                    null, StandardCharsets.UTF_8, true);
            assertEquals(item[1], result.getConclusion());
        }
    }

    /** Базовые финансовые слова и множественное число бюджета есть в расширенном словаре. */
    @Test
    void recognizesCommonFinanceForms() throws IOException {
        AnalysisResult result = new TextAnalyzer().analyze("Финансами деньгами капиталом бюджеты",
                new DictionaryLoader().load(null), directory.resolve("input.txt"), null, true);
        assertEquals("Финансы", result.getConclusion());
        for (TopicResult topic : result.getTopics()) {
            if (topic.getTopic().equals("Финансы")) {
                assertEquals(4, topic.getTotalHits());
                assertEquals(100.0, topic.getPercent());
            }
        }
    }

    /** Общая функция финансов сама по себе не становится программированием. */
    @Test
    void avoidsGenericFunctionFalsePositive() throws IOException {
        AnalysisResult result = new TextAnalyzer().analyze("Финансы выполняют распределительную функцию",
                new DictionaryLoader().load(null), directory.resolve("input.txt"), null, true);
        assertEquals("Финансы", result.getConclusion());
        for (TopicResult topic : result.getTopics()) {
            if (topic.getTopic().equals("Программирование")) {
                assertEquals(0, topic.getTotalHits());
            }
        }
    }

    /** Размер внешнего словаря и кодировка проверяются до анализа терминов. */
    @Test
    void rejectsOversizedAndInvalidUtf8Dictionary() throws IOException {
        Path large = directory.resolve("large.csv");
        Files.writeString(large, "a".repeat(1_000_001));
        assertThrows(IOException.class, () -> new DictionaryLoader().load(large));
        Path broken = directory.resolve("encoding.csv");
        Files.write(broken, new byte[]{(byte) 0xD0});
        assertThrows(IOException.class, () -> new DictionaryLoader().load(broken));
    }

    /** Слишком большой документ и отсутствующие обязательные параметры отклоняются. */
    @Test
    void rejectsOversizedInputAndMissingArguments() throws IOException {
        Path large = directory.resolve("large.txt");
        try (var output = Files.newOutputStream(large)) {
            output.write(new byte[10 * 1024 * 1024 + 1]);
        }
        FileTextReader reader = new FileTextReader();
        assertThrows(IOException.class, () -> reader.read(large, StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> reader.read(null, StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> reader.read(large, null));
    }
}
