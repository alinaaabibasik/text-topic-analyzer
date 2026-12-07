package ru.bonch.textanalyzer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;

/** Читает TXT средствами Java, а DOC и DOCX — через Apache POI. */
public class FileTextReader {
    /** Создаёт читатель поддерживаемых документов. */
    public FileTextReader() {
    }

    /**
     * Извлекает текст с ограничением размера учебного документа.
     * @param path исходный файл
     * @param charset кодировка для TXT; на Word не влияет
     * @return текст без форматирования
     * @throws IOException при неверном пути, формате, кодировке или слишком большом файле
     */
    public String read(Path path, Charset charset) throws IOException {
        validateInput(path, charset);
        String text;
        try {
            text = readContent(path, charset);
        } catch (CharacterCodingException exception) {
            throw new IOException("TXT не соответствует кодировке " + charset.displayName() + ". Выберите верную кодировку", exception);
        } catch (RuntimeException exception) {
            throw new IOException("Документ повреждён, защищён паролем или имеет неподдерживаемое содержимое", exception);
        }
        if (text.length() > 200_000) {
            throw new IOException("В извлечённом тексте более 200 000 символов");
        }
        return text.replace("\uFEFF", "");
    }

    /** Проверяет путь и размер до открытия документа. */
    private void validateInput(Path path, Charset charset) throws IOException {
        if (path == null || !Files.isRegularFile(path)) {
            throw new IOException("Файл не найден или вместо файла выбрана папка: " + path);
        }
        if (charset == null) {
            throw new IOException("Не указана кодировка TXT");
        }
        if (Files.size(path) > 10 * 1024 * 1024) {
            throw new IOException("Максимальный размер исходного файла — 10 МиБ");
        }
    }

    /** Выбирает извлекатель по расширению; расширение не заменяет проверку содержимого POI. */
    private String readContent(Path path, Charset charset) throws IOException {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".txt")) {
            return Files.readString(path, charset);
        }
        if (name.endsWith(".docx")) {
            return readDocx(path);
        }
        if (name.endsWith(".doc")) {
            return readDoc(path);
        }
        throw new IOException("Поддерживаются только TXT, DOC и DOCX");
    }

    /**
     * Извлекает текст современного Word, включая таблицы.
     * @param path путь к DOCX
     * @return текст документа
     * @throws IOException при ошибке чтения
     */
    private String readDocx(Path path) throws IOException {
        try (InputStream input = Files.newInputStream(path);
             XWPFDocument document = new XWPFDocument(input);
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            return extractor.getText();
        }
    }

    /**
     * Извлекает текст двоичного Word 97–2003.
     * @param path путь к настоящему DOC
     * @return текст документа
     * @throws IOException при ошибке чтения
     */
    private String readDoc(Path path) throws IOException {
        try (InputStream input = Files.newInputStream(path);
             HWPFDocument document = new HWPFDocument(input);
             WordExtractor extractor = new WordExtractor(document)) {
            return extractor.getText();
        }
    }
}
