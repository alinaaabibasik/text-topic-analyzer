package ru.bonch.textanalyzer;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Окно выбора файлов, запуска анализа, просмотра и сохранения статистики. */
public class AnalyzerFrame extends JFrame {
    private static final long serialVersionUID = 1L;
    private static final Logger LOG = LogManager.getLogger(AnalyzerFrame.class);
    private final JTextField sourceField = new JTextField();
    private final JTextField dictionaryField = new JTextField();
    private final JComboBox<String> encodingBox = new JComboBox<>(new String[]{"UTF-8", "windows-1251"});
    private final JCheckBox variantsBox = new JCheckBox("Учитывать словоформы из словаря", true);
    private final JButton sourceButton = new JButton("Выбрать документ");
    private final JButton dictionaryButton = new JButton("Выбрать CSV");
    private final JButton analyzeButton = new JButton("Определить тематику");
    private final JButton textButton = new JButton("Сохранить TXT");
    private final JButton csvButton = new JButton("Сохранить CSV");
    private final JButton helpButton = new JButton("Как читать результат?");
    private final JButton pngButton = new JButton("Сохранить PNG");
    private final JLabel statusLabel = new JLabel("Выберите документ TXT, DOC или DOCX и нажмите «Определить тематику».");
    private final JTextArea resultArea = new JTextArea();
    private final BarChartPanel chart = new BarChartPanel();
    private AnalysisResult result;

    /** Создаёт элементы окна и связывает кнопки с действиями. */
    public AnalyzerFrame() {
        super("Анализатор тематики текста — Иванова А. Р., ИБ-2515");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1200, 800);
        setMinimumSize(new java.awt.Dimension(1000, 650));
        setLocationRelativeTo(null);
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        setContentPane(root);
        root.add(createInputPanel(), BorderLayout.NORTH);
        root.add(createResultTabs(), BorderLayout.CENTER);
        root.add(createFooter(), BorderLayout.SOUTH);
        InterfaceStyle.apply(root);
        chart.setBackground(new java.awt.Color(255, 249, 253));
        bindActions();
        setBusy(false);
    }

    /** @return вкладки статистики и диаграммы без логики анализа */
    private JTabbedPane createResultTabs() {
        resultArea.setEditable(false);
        resultArea.setLineWrap(true);
        resultArea.setWrapStyleWord(true);
        resultArea.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        resultArea.setFont(InterfaceStyle.font(Font.PLAIN, 14));
        JTabbedPane tabs = new JTabbedPane();
        JScrollPane resultScroll = new JScrollPane(resultArea);
        resultScroll.setBorder(BorderFactory.createLineBorder(new java.awt.Color(162, 188, 158)));
        tabs.addTab("Статистика и термины", resultScroll);
        tabs.addTab("Диаграмма", new JScrollPane(chart));
        return tabs;
    }

    /** @return нижняя панель состояния и сохранения */
    private JPanel createFooter() {
        JPanel bottom = new JPanel(new BorderLayout(6, 8));
        bottom.add(statusLabel, BorderLayout.NORTH);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(textButton);
        buttons.add(csvButton);
        buttons.add(pngButton);
        buttons.add(helpButton);
        bottom.add(buttons, BorderLayout.SOUTH);
        return bottom;
    }

    /** Связывает кнопки с действиями; вычисления остаются в отдельных классах. */
    private void bindActions() {
        sourceButton.addActionListener(event -> chooseFile(sourceField, false));
        dictionaryButton.addActionListener(event -> chooseFile(dictionaryField, true));
        analyzeButton.addActionListener(event -> startAnalysis());
        textButton.addActionListener(event -> saveResult("txt"));
        csvButton.addActionListener(event -> saveResult("csv"));
        pngButton.addActionListener(event -> saveResult("png"));
        helpButton.addActionListener(event -> showCoverageHelp());
    }

    /** Показывает пояснения отдельно от статистики. */
    private void showCoverageHelp() {
        JOptionPane.showMessageDialog(this, ResultExporter.explanation(),
                "Как читать результат?", JOptionPane.INFORMATION_MESSAGE);
    }

    /** @return панель путей и параметров */
    private JPanel createInputPanel() {
        JPanel inputs = new JPanel(new GridLayout(0, 1, 5, 5));
        JLabel title = new JLabel("Определение тематики документа");
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 21));
        inputs.add(title);
        inputs.add(new JLabel("Исходный документ — TXT / DOC / DOCX:"));
        inputs.add(createFileRow(sourceField, sourceButton));
        inputs.add(new JLabel("Внешний словарь CSV, необязательно. Пустое поле — только встроенный словарь:"));
        inputs.add(createFileRow(dictionaryField, dictionaryButton));
        inputs.add(createOptionsPanel());
        return inputs;
    }

    /** @return строка с полем пути и кнопкой выбора */
    private JPanel createFileRow(JTextField field, JButton button) {
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.add(field, BorderLayout.CENTER);
        row.add(button, BorderLayout.EAST);
        return row;
    }

    /** @return параметры кодировки, словоформ и кнопка запуска */
    private JPanel createOptionsPanel() {
        JPanel options = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        options.add(new JLabel("Кодировка TXT:"));
        options.add(encodingBox);
        options.add(variantsBox);
        options.add(analyzeButton);
        return options;
    }

    /** Открывает выбор документа или словаря; отмена сохраняет прежний путь. */
    private void chooseFile(JTextField field, boolean dictionary) {
        try {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(dictionary ? new FileNameExtensionFilter("Словарь UTF-8 (*.csv)", "csv")
                    : new FileNameExtensionFilter("Документы (*.txt, *.doc, *.docx)", "txt", "doc", "docx"));
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                field.setText(chooser.getSelectedFile().getAbsolutePath());
            }
        } catch (RuntimeException exception) {
            showError(exception);
        }
    }

    /** Сбрасывает прежний результат даже при ошибке новых параметров. */
    private void clearResult() {
        result = null;
        resultArea.setText("");
        chart.setResult(null);
        setBusy(false);
    }

    /** Проверяет ввод и запускает фоновый анализ. */
    private void startAnalysis() {
        clearResult();
        try {
            if (sourceField.getText().isBlank()) {
                throw new IllegalArgumentException("Сначала выберите исходный документ");
            }
            Path source = Path.of(sourceField.getText().trim());
            Path dictionary = dictionaryField.getText().isBlank() ? null : Path.of(dictionaryField.getText().trim());
            Charset charset = Charset.forName((String) encodingBox.getSelectedItem());
            SwingWorker<AnalysisResult, Void> worker = createWorker(source, dictionary, charset, variantsBox.isSelected());
            setBusy(true);
            statusLabel.setText("Анализ выполняется…");
            worker.execute();
        } catch (RuntimeException exception) {
            setBusy(false);
            showError(exception);
        }
    }

    /** Создаёт задачу; чтение и сравнения выполняются вне потока событий Swing. */
    private SwingWorker<AnalysisResult, Void> createWorker(Path source, Path dictionary,
                                                           Charset charset, boolean useVariants) {
        return new SwingWorker<>() {
            /**
             * @return результат анализа
             * @throws IOException при ошибке чтения
             */
            @Override
            protected AnalysisResult doInBackground() throws IOException {
                return new AnalysisService().analyze(source, dictionary, charset, useVariants);
            }

            /** Передаёт завершение в обработчик интерфейса. */
            @Override
            protected void done() {
                finishAnalysis(this);
            }
        };
    }

    /** Получает результат или ошибку задачи и восстанавливает доступность кнопок. */
    private void finishAnalysis(SwingWorker<AnalysisResult, Void> worker) {
        try {
            showResult(worker.get());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            clearResult();
            showError(exception);
        } catch (ExecutionException exception) {
            clearResult();
            showError(exception.getCause());
        } catch (RuntimeException exception) {
            clearResult();
            showError(exception);
        } finally {
            setBusy(false);
        }
    }

    /** Показывает одну готовую модель результата. */
    private void showResult(AnalysisResult completed) {
        result = completed;
        resultArea.setText(new ResultExporter().toText(result));
        resultArea.setCaretPosition(0);
        chart.setResult(result);
        statusLabel.setText("Готово. " + result.getConclusion());
    }

    /**
     * Согласованно блокирует действия во время работы и до первого результата.
     * @param busy выполняется ли анализ
     */
    private void setBusy(boolean busy) {
        sourceField.setEnabled(!busy);
        dictionaryField.setEnabled(!busy);
        sourceButton.setEnabled(!busy);
        dictionaryButton.setEnabled(!busy);
        encodingBox.setEnabled(!busy);
        variantsBox.setEnabled(!busy);
        analyzeButton.setEnabled(!busy);
        textButton.setEnabled(!busy && result != null);
        csvButton.setEnabled(!busy && result != null);
        pngButton.setEnabled(!busy && result != null);
    }

    /**
     * Выбирает конечный путь, подтверждает замену и сохраняет указанный формат.
     * @param extension txt, csv или png
     */
    private void saveResult(String extension) {
        try {
            if (result == null) {
                throw new IllegalStateException("Сначала выполните анализ документа");
            }
            Path output = chooseOutput(extension);
            if (output == null) {
                return;
            }
            ResultExporter exporter = new ResultExporter();
            exporter.checkOutput(result, output);
            if (confirmReplacement(output)) {
                saveFormat(exporter, output, extension);
                statusLabel.setText("Сохранено: " + output.getFileName());
            }
        } catch (IOException | RuntimeException exception) {
            showError(exception);
        }
    }

    /** @return выбранный путь с расширением или null при отмене */
    private Path chooseOutput(String extension) {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new java.io.File("analysis." + extension));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        Path output = chooser.getSelectedFile().toPath();
        return output.toString().toLowerCase(java.util.Locale.ROOT).endsWith("." + extension)
                ? output : Path.of(output + "." + extension);
    }

    /** @return разрешена ли запись нового файла или замена существующего */
    private boolean confirmReplacement(Path output) {
        return !Files.exists(output) || JOptionPane.showConfirmDialog(this,
                "Заменить существующий файл?\n" + output, "Сохранение",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    /** Вызывает сохранение нужного формата с общей моделью результата. */
    private void saveFormat(ResultExporter exporter, Path output, String extension) throws IOException {
        switch (extension) {
            case "txt" -> exporter.saveText(result, output);
            case "csv" -> exporter.saveCsv(result, output);
            case "png" -> exporter.saveChart(result, output);
            default -> throw new IllegalArgumentException("Неизвестный формат: " + extension);
        }
    }

    /**
     * Записывает подробную ошибку в журнал, а в окне показывает её сообщение.
     * @param exception причина ошибки
     */
    private void showError(Throwable exception) {
        LOG.error("Ошибка в окне приложения", exception);
        statusLabel.setText("Операция не выполнена. Исправьте причину и повторите.");
        JOptionPane.showMessageDialog(this, errorMessage(exception), "Ошибка", JOptionPane.ERROR_MESSAGE);
    }

    /** Возвращает непустое сообщение даже у исключения без описания. */
    private String errorMessage(Throwable exception) {
        String message = exception == null ? null : exception.getMessage();
        return message == null || message.isBlank()
                ? "Не удалось выполнить операцию. Подробности записаны в журнал." : message;
    }

}
