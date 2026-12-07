package ru.bonch.textanalyzer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Проверки конечных файлов и консольного сценария. */
class ExportAndCliTest {
    @TempDir
    Path directory;

    /** Все форматы содержат результат, а нулевой счётчик не исчезает из CSV. */
    @Test
    void exportsTextCsvAndPng() throws IOException {
        Path source = directory.resolve("source.txt");
        Files.writeString(source, "Врач");
        AnalysisResult result = new TextAnalyzer().analyze("Врач", List.of(
                new Keyword("Медицина", "врач", ""), new Keyword("Медицина", "лечение", "")),
                source, null, true);
        ResultExporter exporter = new ResultExporter();
        Path txt = directory.resolve("report.txt");
        Path csv = directory.resolve("report.csv");
        Path png = directory.resolve("chart.png");
        exporter.saveText(result, txt);
        exporter.saveCsv(result, csv);
        exporter.saveChart(result, png);
        String report = Files.readString(txt);
        assertTrue(report.startsWith("Результат: Медицина"));
        assertTrue(report.contains("врач — 1 найдено; 1 учтено"));
        assertTrue(report.contains("покрытие 100.00 %"));
        assertFalse(report.contains("лечение — 0"));
        assertTrue(report.contains("СВОДКА ПО ТЕМАМ"));
        String data = Files.readString(csv);
        assertTrue(data.startsWith("\uFEFF"));
        assertTrue(data.contains("\"лечение\";0;0;1;"));
        assertTrue(data.contains("Найдено;Учтено;Покрытые слова темы"));
        assertEquals(1050, ImageIO.read(png.toFile()).getWidth());
    }

    /** Сохранение не может затереть исходный текст или внешний словарь. */
    @Test
    void protectsBothInputs() throws IOException {
        Path source = directory.resolve("source.txt");
        Path dictionary = directory.resolve("dictionary.csv");
        Files.writeString(source, "Врач");
        Files.writeString(dictionary, "Медицина;врач;\n");
        AnalysisResult result = new TextAnalyzer().analyze("Врач", List.of(new Keyword("Медицина", "врач", "")),
                source, dictionary, true);
        ResultExporter exporter = new ResultExporter();
        assertThrows(IOException.class, () -> exporter.saveText(result, source));
        assertThrows(IOException.class, () -> exporter.saveCsv(result, dictionary));
        assertEquals("Врач", Files.readString(source));
    }

    /** Набор выходных файлов создаётся реальным консольным маршрутом. */
    @Test
    void cliCreatesThreeFiles() throws IOException {
        Path source = directory.resolve("source.txt");
        Path output = directory.resolve("output");
        Files.writeString(source, "Врач назначил лечение.");
        assertEquals(0, Main.runCli(new String[]{"--cli", source.toString(), output.toString()}));
        assertTrue(Files.isRegularFile(output.resolve("analysis.txt")));
        assertTrue(Files.isRegularFile(output.resolve("statistics.csv")));
        assertNotNull(ImageIO.read(output.resolve("chart.png").toFile()));
    }

    /** Повторный консольный запуск не стирает прежние результаты. */
    @Test
    void cliRefusesOverwrite() throws IOException {
        Path source = directory.resolve("source.txt");
        Path output = directory.resolve("output");
        Files.writeString(source, "Врач");
        Files.createDirectories(output);
        Path previous = output.resolve("analysis.txt");
        Files.writeString(previous, "Сохранить меня");
        assertEquals(2, Main.runCli(new String[]{"--cli", source.toString(), output.toString()}));
        assertEquals("Сохранить меня", Files.readString(previous));
    }

    /** Неполные аргументы, неизвестный параметр и кодировка завершаются кодом ошибки. */
    @Test
    void cliRejectsBadArguments() {
        assertEquals(2, Main.runCli(new String[]{"--cli"}));
        assertEquals(2, Main.runCli(new String[]{"--cli", "a.txt", "out", "--oops"}));
        assertEquals(2, Main.runCli(new String[]{"--cli", "a.txt", "out", "--encoding", "BAD"}));
    }

    /** Ошибка во втором выходном имени обнаруживается до записи первого файла. */
    @Test
    void preflightsAllOutputNames() throws IOException {
        Path source = directory.resolve("input.txt");
        Path output = Files.createDirectory(directory.resolve("batch"));
        Files.writeString(source, "Врач");
        Files.writeString(output.resolve("statistics.csv"), "Прежний CSV");
        assertEquals(2, Main.runCli(new String[]{"--cli", source.toString(), output.toString()}));
        assertFalse(Files.exists(output.resolve("analysis.txt")));
        assertEquals("Прежний CSV", Files.readString(output.resolve("statistics.csv")));
    }

    /** Повторные параметры, отсутствие значения и недопустимый путь обрабатываются без падения. */
    @Test
    void handlesAmbiguousOptionsAndInvalidPath() {
        assertEquals(2, Main.runCli(new String[]{"--cli", "a.txt", "out", "--exact", "--exact"}));
        assertEquals(2, Main.runCli(new String[]{"--cli", "a.txt", "out", "--dictionary", "--exact"}));
        assertEquals(2, Main.runCli(new String[]{"--cli", "bad\u0000path.txt", "out"}));
    }

    /** Неподходящий выходной путь и отсутствие результата дают управляемые ошибки. */
    @Test
    void rejectsInvalidSaveTargets() throws IOException {
        AnalysisResult result = new TextAnalyzer().analyze("Врач", List.of(new Keyword("Медицина", "врач", "")),
                directory.resolve("input.txt"), null, true);
        ResultExporter exporter = new ResultExporter();
        assertThrows(IOException.class, () -> exporter.saveText(result, directory));
        assertThrows(IOException.class, () -> exporter.saveCsv(result, directory.resolve("missing/out.csv")));
        assertThrows(IOException.class, () -> exporter.saveChart(null, directory.resolve("out.png")));
        Path parentFile = directory.resolve("parent.txt");
        Files.writeString(parentFile, "Прежние данные");
        assertThrows(IOException.class, () -> exporter.saveText(result, parentFile.resolve("out.txt")));
        assertEquals("Прежние данные", Files.readString(parentFile));
    }

    /** Успешная замена файла не оставляет временных файлов в папке. */
    @Test
    void replacesOutputAndCleansTemporaryFile() throws IOException {
        AnalysisResult result = new TextAnalyzer().analyze("Врач", List.of(new Keyword("Медицина", "врач", "")),
                directory.resolve("input.txt"), null, true);
        Path target = directory.resolve("result.txt");
        Files.writeString(target, "Старый результат");
        new ResultExporter().saveText(result, target);
        assertTrue(Files.readString(target).startsWith("Результат: Медицина"));
        try (var files = Files.list(directory)) {
            assertEquals(1, files.count());
        }
    }

    /** Ссылка на исходный файл также защищена от перезаписи. */
    @Test
    void protectsInputThroughSymbolicLink() throws IOException {
        Path source = directory.resolve("source.txt");
        Files.writeString(source, "Врач");
        Path link = directory.resolve("alias.txt");
        try {
            Files.createSymbolicLink(link, source);
        } catch (UnsupportedOperationException | IOException | SecurityException exception) {
            org.junit.jupiter.api.Assumptions.abort("Создание ссылок недоступно в этой ОС");
        }
        AnalysisResult result = new TextAnalyzer().analyze("Врач", List.of(new Keyword("Медицина", "врач", "")),
                source, null, true);
        assertThrows(IOException.class, () -> new ResultExporter().saveText(result, link));
        assertEquals("Врач", Files.readString(source));
    }
}
