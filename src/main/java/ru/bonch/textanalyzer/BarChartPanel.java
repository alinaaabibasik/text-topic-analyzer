package ru.bonch.textanalyzer;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Rectangle;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.JPanel;
import javax.swing.Scrollable;

/** Показывает покрытие тематик и частоты не более 12 найденных терминов. */
public class BarChartPanel extends JPanel implements Scrollable {
    private static final long serialVersionUID = 1L;
    private AnalysisResult result;

    /** Создаёт светлую панель диаграммы. */
    public BarChartPanel() {
        setBackground(new Color(255, 249, 253));
        setPreferredSize(new Dimension(1000, 380));
    }

    /**
     * Обновляет статистику и высоту панели; окно позволяет прокручивать её.
     * @param result результат анализа или null для пустой панели
     */
    public void setResult(AnalysisResult result) {
        this.result = result;
        int topics = result == null ? 6 : result.getTopics().size();
        setPreferredSize(new Dimension(1000, 175 + topics * 38 + topTerms().size() * 30));
        revalidate();
        repaint();
    }

    /**
     * Рисует обе диаграммы; те же данные используются при экспорте PNG.
     * @param graphics графический контекст Swing
     */
    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            prepareCanvas(canvas);
            canvas.drawString("Процент покрытия по темам", 20, 28);
            if (result == null) {
                canvas.drawString("Сначала выполните анализ документа.", 20, 58);
            } else {
                int bottom = drawTopicCoverage(canvas);
                drawFrequencyTitle(canvas, bottom);
                drawTermFrequencies(canvas, bottom + 88);
            }
        } finally {
            canvas.dispose();
        }
    }

    /** Настраивает шрифт, цвет и сглаживание без изменения состояния панели. */
    private void prepareCanvas(Graphics2D canvas) {
        canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        canvas.setFont(InterfaceStyle.font(Font.PLAIN, 14));
        canvas.setColor(InterfaceStyle.INK);
    }

    /** Рисует покрытие и возвращает координату нижней границы строк. */
    private int drawTopicCoverage(Graphics2D canvas) {
        double scale = 100.0;
        int y = 55;
        for (TopicResult topic : result.getRankedTopics()) {
            drawBar(canvas, topic.getTopic(), topic.getPercent(), scale,
                    String.format(Locale.ROOT, "%.1f %%", topic.getPercent()), 215, y);
            y += 38;
        }
        drawAxis(canvas, 215, y + 8, "0", "100 %");
        return y;
    }

    /** Подписывает смысл шкалы и заголовок частот. */
    private void drawFrequencyTitle(Graphics2D canvas, int y) {
        canvas.setFont(InterfaceStyle.font(Font.PLAIN, 12));
        canvas.drawString("Покрытие: доля слов текста, %",
                20, y + 33);
        canvas.setFont(InterfaceStyle.font(Font.PLAIN, 14));
        canvas.drawString("Частоты найденных терминов — до 12 наиболее частых", 20, y + 68);
    }

    /** Рисует частоты или сообщение об отсутствии совпадений. */
    private void drawTermFrequencies(Graphics2D canvas, int y) {
        List<Map.Entry<String, Integer>> terms = topTerms();
        if (terms.isEmpty()) {
            canvas.drawString("Совпадений со словарём нет.", 20, y + 16);
            return;
        }
        int largest = terms.get(0).getValue();
        for (Map.Entry<String, Integer> term : terms) {
            drawBar(canvas, term.getKey(), term.getValue(), largest,
                    Integer.toString(term.getValue()), 395, y);
            y += 30;
        }
        drawAxis(canvas, 395, y + 8, "0", largest + " вхожд.");
    }

    /**
     * Собирает найденные термины с названиями тем и сортирует по частоте.
     * @return не более 12 записей; полный список остаётся в TXT и CSV
     */
    private List<Map.Entry<String, Integer>> topTerms() {
        if (result == null) {
            return List.of();
        }
        return result.getTopics().stream()
                .flatMap(topic -> topic.getMatchedTerms().stream().map(term ->
                        Map.entry(term.getKey() + " [" + topic.getTopic() + "]", term.getValue())))
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(12).toList();
    }

    /** Рисует одну полосу и сокращает слишком длинную подпись по ширине. */
    private void drawBar(Graphics2D canvas, String label, double value, double scale,
                         String valueLabel, int left, int y) {
        int width = Math.max(40, getWidth() - left - 155);
        String shortLabel = label;
        while (canvas.getFontMetrics().stringWidth(shortLabel) > left - 35 && shortLabel.length() > 1) {
            shortLabel = shortLabel.substring(0, shortLabel.length() - 1);
        }
        if (!shortLabel.equals(label) && shortLabel.length() > 1) {
            shortLabel = shortLabel.substring(0, shortLabel.length() - 1) + "…";
        }
        canvas.setColor(InterfaceStyle.INK);
        canvas.drawString(shortLabel, 20, y + 16);
        canvas.setColor(new Color(249, 226, 239));
        canvas.fillRoundRect(left, y, width, 23, 8, 8);
        canvas.setColor(new Color(225, 105, 163));
        canvas.fillRoundRect(left, y, (int) Math.round(width * value / scale), 23, 16, 16);
        canvas.setColor(InterfaceStyle.INK);
        canvas.drawString(valueLabel, left + width + 8, y + 16);
    }

    /** Рисует явно подписанные границы шкалы. */
    private void drawAxis(Graphics2D canvas, int left, int y, String start, String end) {
        int right = getWidth() - 155;
        canvas.drawString(start, left, y);
        canvas.drawString(end, right - canvas.getFontMetrics().stringWidth(end), y);
    }
    /** Возвращает предпочтительный размер видимой области прокрутки. */
    @Override public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    /** Прокручивает по одной строке диаграммы. */
    @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
        return 30;
    }

    /** Прокручивает на одну видимую страницу с небольшим перекрытием. */
    @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
        return Math.max(30, visible.height - 30);
    }

    /** Подстраивает ширину диаграммы под окно, чтобы подписи процентов не обрезались. */
    @Override public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    /** Сохраняет полную высоту диаграммы для вертикальной прокрутки. */
    @Override public boolean getScrollableTracksViewportHeight() {
        return false;
    }
}
