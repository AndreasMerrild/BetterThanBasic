package Application;

import Fit.FitActivity;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.util.Collections;
import java.util.List;

/**
 * The console app's graph window: one measure over time, a best-power curve, or power, heart rate
 * and cadence together.
 */
public final class Graph extends JPanel {
    private static final int AXIS_TICK_COUNT = 5;
    private static final int LEFT_MARGIN = 70;
    private static final int RIGHT_MARGIN = 25;
    private static final int COMBINED_RIGHT_MARGIN = 140;
    private static final int TOP_MARGIN = 30;
    private static final int BOTTOM_MARGIN = 55;
    private static final Color LINE_COLOR = new Color(35, 100, 190);
    private static final Color GRID_COLOR = new Color(225, 225, 225);

    /** What a single-line graph shows: its labels, and the step between its value ticks. */
    private enum Kind {
        POWER("No power data with timestamps available.", "Power (W)", 100, false),
        HEART_RATE("No heart-rate data with timestamps available.", "Heart rate (bpm)", 10, false),
        CADENCE("No cadence data with timestamps available.", "Cadence (rpm)", 10, false),
        BEST_POWER("No power data for the requested intervals available.", "Power (W)", 100, true),
        BEST_POWER_PER_KG("No power data for the requested intervals available.", "Power/Weight (W/kg)", 1, true);

        final String emptyMessage;
        final String valueLabel;
        final int tickStep;
        /** Best-power curves have one evenly spaced point per duration instead of a time axis. */
        final boolean perInterval;

        Kind(String emptyMessage, String valueLabel, int tickStep, boolean perInterval) {
            this.emptyMessage = emptyMessage;
            this.valueLabel = valueLabel;
            this.tickStep = tickStep;
            this.perInterval = perInterval;
        }

        /** Top of the value axis: one tick step above the highest value, rounded up to a whole step. */
        double axisMaximum(double highestValue) {
            return Math.ceil(highestValue / tickStep) * tickStep + tickStep;
        }
    }

    /** One line of the combined graph. */
    private record GraphSeries(String label, List<PowerPoint> points, Color color) {
        private GraphSeries {
            points = List.copyOf(points);
        }
    }

    private final Kind kind;
    private final List<PowerPoint> points;
    private final List<GraphSeries> series;

    /** A power-over-time graph of these points. */
    public Graph(List<PowerPoint> points) {
        this(Kind.POWER, points, List.of());
    }

    private Graph(Kind kind, List<PowerPoint> points, List<GraphSeries> series) {
        this.kind = kind;
        this.points = List.copyOf(points);
        this.series = List.copyOf(series);
        setPreferredSize(new Dimension(900, 550));
        setBackground(Color.WHITE);
    }

    // ---- Opening windows ----

    public static void showPowerGraph(FitActivity activity) {
        Windows.open("Power over time", "the power graph",
                () -> new Graph(Kind.POWER, BestPowerNumbers.powerPoints(activity), List.of()));
    }

    public static void showHeartRateGraph(FitActivity activity) {
        Windows.open("Heart rate over time", "the heart-rate graph",
                () -> new Graph(Kind.HEART_RATE, BestPowerNumbers.heartRatePoints(activity), List.of()));
    }

    public static void showCadenceGraph(FitActivity activity) {
        Windows.open("Cadence over time", "the cadence graph",
                () -> new Graph(Kind.CADENCE, BestPowerNumbers.cadencePoints(activity), List.of()));
    }

    /** Power, heart rate and cadence of one activity in one graph, each with its own scale. */
    public static void showCombinedGraph(FitActivity activity) {
        List<GraphSeries> series = List.of(
                new GraphSeries("Power (W)", BestPowerNumbers.powerPoints(activity), LINE_COLOR),
                new GraphSeries("Heart rate (bpm)", BestPowerNumbers.heartRatePoints(activity), new Color(190, 65, 50)),
                new GraphSeries("Cadence (rpm)", BestPowerNumbers.cadencePoints(activity), new Color(45, 145, 75)));
        Windows.open("Power, heart rate and cadence over time", "the combined graph",
                () -> new Graph(Kind.POWER, List.of(), series));
    }

    public static void showBestPowerGraph(FitActivity activity) {
        showBestPowerGraph(Collections.singletonList(activity), 0);
    }

    /** Best power per duration over the activities of the last {@code days} days (0 = all). */
    public static void showBestPowerGraph(List<FitActivity> activities, int days) {
        Windows.open("Best power duration curve", "the power graph",
                () -> new Graph(Kind.BEST_POWER, BestPowerNumbers.bestPowerPoints(activities, days), List.of()));
    }

    public static void showPowerWeightGraph(FitActivity activity, int weight) {
        showPowerWeightGraph(Collections.singletonList(activity), weight, 0);
    }

    /** Best power per kg per duration over the activities of the last {@code days} days (0 = all). */
    public static void showPowerWeightGraph(List<FitActivity> activities, int weight, int days) {
        if (weight <= 0) {
            throw new IllegalArgumentException("Weight must be greater than zero.");
        }
        Windows.open("Power/Weight over time", "the power graph",
                () -> new Graph(Kind.BEST_POWER_PER_KG,
                        BestPowerNumbers.bestPowerPointsWeight(activities, weight, days), List.of()));
    }

    // ---- Painting ----

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (!series.isEmpty()) {
                paintCombinedGraph(g);
            } else if (points.isEmpty()) {
                drawCenteredMessage(g, kind.emptyMessage);
            } else {
                paintSingleGraph(g);
            }
        } finally {
            g.dispose();
        }
    }

    private void paintSingleGraph(Graphics2D g) {
        int plotWidth = getWidth() - LEFT_MARGIN - RIGHT_MARGIN;
        int plotHeight = getHeight() - TOP_MARGIN - BOTTOM_MARGIN;
        double maxTimeMinutes = Math.max(points.get(points.size() - 1).seconds() / 60.0, 1);
        double highestValue = Math.max(points.stream().mapToDouble(PowerPoint::power).max().orElse(1), 1);
        double axisMaximum = kind.axisMaximum(highestValue);

        drawAxes(g, plotWidth, plotHeight);
        if (kind.perInterval) {
            drawIntervalTicks(g, plotWidth, plotHeight);
        } else {
            drawTimeTicks(g, maxTimeMinutes, plotWidth, plotHeight);
        }
        drawValueTicks(g, axisMaximum, kind.tickStep, plotWidth, plotHeight);
        drawSingleLine(g, maxTimeMinutes, axisMaximum, plotWidth, plotHeight);
        drawAxisLabels(g, kind.perInterval ? "Interval" : "Time (minutes)", kind.valueLabel, plotWidth, plotHeight);
    }

    private void drawSingleLine(Graphics2D g, double maxTimeMinutes, double axisMaximum, int plotWidth, int plotHeight) {
        g.setColor(LINE_COLOR);
        g.setStroke(new BasicStroke(2f));
        for (int i = 1; i < points.size(); i++) {
            PowerPoint previous = points.get(i - 1);
            PowerPoint current = points.get(i);
            double previousX = kind.perInterval
                    ? xOfIndex(i - 1, points.size() - 1, plotWidth)
                    : xOfMinutes(previous.seconds() / 60.0, maxTimeMinutes, plotWidth);
            double currentX = kind.perInterval
                    ? xOfIndex(i, points.size() - 1, plotWidth)
                    : xOfMinutes(current.seconds() / 60.0, maxTimeMinutes, plotWidth);
            g.draw(new Line2D.Double(previousX, y(previous.power(), axisMaximum, plotHeight),
                    currentX, y(current.power(), axisMaximum, plotHeight)));
        }
    }

    private void paintCombinedGraph(Graphics2D g) {
        List<GraphSeries> visibleSeries = series.stream().filter(line -> !line.points().isEmpty()).toList();
        if (visibleSeries.isEmpty()) {
            drawCenteredMessage(g, "No power, heart-rate, or cadence data with timestamps available.");
            return;
        }

        int plotWidth = getWidth() - LEFT_MARGIN - COMBINED_RIGHT_MARGIN;
        int plotHeight = getHeight() - TOP_MARGIN - BOTTOM_MARGIN;
        double maxTimeMinutes = Math.max(visibleSeries.stream()
                .mapToDouble(line -> line.points().getLast().seconds() / 60.0)
                .max()
                .orElse(1), 1);
        double[] maxima = visibleSeries.stream()
                .mapToDouble(line -> Math.max(line.points().stream().mapToDouble(PowerPoint::power).max().orElse(1), 1))
                .toArray();

        drawAxes(g, plotWidth, plotHeight);
        drawTimeTicks(g, maxTimeMinutes, plotWidth, plotHeight);
        for (int index = 0; index < visibleSeries.size(); index++) {
            drawSeriesScale(g, visibleSeries.get(index), index, maxima[index], plotWidth, plotHeight);
        }
        for (int index = 0; index < visibleSeries.size(); index++) {
            drawSeriesLine(g, visibleSeries.get(index), maxima[index], maxTimeMinutes, plotWidth, plotHeight);
        }
        drawTimeLabel(g, plotWidth);
        drawLegend(g, visibleSeries);
    }

    private void drawSeriesLine(Graphics2D g, GraphSeries line, double maximum, double maxTimeMinutes,
                                int plotWidth, int plotHeight) {
        g.setColor(line.color());
        g.setStroke(new BasicStroke(2f));
        List<PowerPoint> linePoints = line.points();
        for (int index = 1; index < linePoints.size(); index++) {
            PowerPoint previous = linePoints.get(index - 1);
            PowerPoint current = linePoints.get(index);
            g.draw(new Line2D.Double(
                    xOfMinutes(previous.seconds() / 60.0, maxTimeMinutes, plotWidth),
                    y(previous.power(), maximum, plotHeight),
                    xOfMinutes(current.seconds() / 60.0, maxTimeMinutes, plotWidth),
                    y(current.power(), maximum, plotHeight)));
        }
    }

    /** The value scale of one combined-graph line: the first on the left, the others to the right. */
    private void drawSeriesScale(Graphics2D g, GraphSeries line, int index, double maximum,
                                 int plotWidth, int plotHeight) {
        FontMetrics metrics = g.getFontMetrics();
        int rightX = LEFT_MARGIN + plotWidth + 8 + (index - 1) * 55;
        g.setColor(line.color());
        int step = maximum <= 200 ? 20 : 100;
        for (int tick = 0; tick <= maximum; tick += step) {
            int y = (int) Math.round(TOP_MARGIN + plotHeight - tick / maximum * plotHeight);
            String label = Integer.toString(tick);
            int labelX = index == 0 ? LEFT_MARGIN - metrics.stringWidth(label) - 8 : rightX;
            g.drawString(label, labelX, y + metrics.getAscent() / 2);
        }
        g.rotate(-Math.PI / 2);
        g.drawString(line.label(), -(TOP_MARGIN + plotHeight / 2 + metrics.stringWidth(line.label()) / 2),
                index == 0 ? 12 : rightX);
        g.rotate(Math.PI / 2);
    }

    private void drawLegend(Graphics2D g, List<GraphSeries> visibleSeries) {
        FontMetrics metrics = g.getFontMetrics();
        int legendX = LEFT_MARGIN;
        int legendY = TOP_MARGIN - 10;
        for (GraphSeries line : visibleSeries) {
            g.setColor(line.color());
            g.fillRect(legendX, legendY - metrics.getAscent() + 2, 12, 12);
            g.setColor(Color.DARK_GRAY);
            g.drawString(line.label(), legendX + 16, legendY + 2);
            legendX += metrics.stringWidth(line.label()) + 38;
        }
    }

    // ---- Axes ----

    private void drawAxes(Graphics2D g, int plotWidth, int plotHeight) {
        g.setColor(Color.DARK_GRAY);
        g.drawLine(LEFT_MARGIN, TOP_MARGIN, LEFT_MARGIN, TOP_MARGIN + plotHeight);
        g.drawLine(LEFT_MARGIN, TOP_MARGIN + plotHeight, LEFT_MARGIN + plotWidth, TOP_MARGIN + plotHeight);
    }

    /** Evenly spaced minute ticks along the time axis, with vertical grid lines. */
    private void drawTimeTicks(Graphics2D g, double maxTimeMinutes, int plotWidth, int plotHeight) {
        for (int i = 0; i <= AXIS_TICK_COUNT; i++) {
            double fraction = (double) i / AXIS_TICK_COUNT;
            int x = (int) Math.round(LEFT_MARGIN + fraction * plotWidth);
            drawXTick(g, x, Integer.toString((int) Math.round(fraction * maxTimeMinutes)), plotHeight);
        }
    }

    /** One tick per best-power duration (1s, 5m, 1h ...), with vertical grid lines. */
    private void drawIntervalTicks(Graphics2D g, int plotWidth, int plotHeight) {
        for (int index = 0; index < points.size(); index++) {
            int x = (int) Math.round(xOfIndex(index, Math.max(points.size() - 1, 1), plotWidth));
            drawXTick(g, x, FitFileUsage.formatInterval((int) points.get(index).seconds()), plotHeight);
        }
    }

    private void drawXTick(Graphics2D g, int x, String label, int plotHeight) {
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(GRID_COLOR);
        g.drawLine(x, TOP_MARGIN, x, TOP_MARGIN + plotHeight);
        g.setColor(Color.DARK_GRAY);
        g.drawString(label, x - metrics.stringWidth(label) / 2, TOP_MARGIN + plotHeight + metrics.getAscent() + 8);
    }

    /** Ticks every {@code step} up the value axis, with horizontal grid lines. */
    private void drawValueTicks(Graphics2D g, double axisMaximum, int step, int plotWidth, int plotHeight) {
        FontMetrics metrics = g.getFontMetrics();
        for (int value = 0; value <= axisMaximum; value += step) {
            int y = (int) Math.round(TOP_MARGIN + plotHeight - value / axisMaximum * plotHeight);
            g.setColor(GRID_COLOR);
            g.drawLine(LEFT_MARGIN, y, LEFT_MARGIN + plotWidth, y);
            g.setColor(Color.DARK_GRAY);
            String label = Integer.toString(value);
            g.drawString(label, LEFT_MARGIN - metrics.stringWidth(label) - 8, y + metrics.getAscent() / 2);
        }
    }

    private void drawAxisLabels(Graphics2D g, String xLabel, String yLabel, int plotWidth, int plotHeight) {
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(Color.DARK_GRAY);
        g.drawString(xLabel, LEFT_MARGIN + (plotWidth - metrics.stringWidth(xLabel)) / 2, getHeight() - 15);
        g.rotate(-Math.PI / 2);
        g.drawString(yLabel, -(TOP_MARGIN + plotHeight / 2 + metrics.stringWidth(yLabel) / 2), 20);
    }

    private void drawTimeLabel(Graphics2D g, int plotWidth) {
        FontMetrics metrics = g.getFontMetrics();
        String label = "Time (minutes)";
        g.setColor(Color.DARK_GRAY);
        g.drawString(label, LEFT_MARGIN + (plotWidth - metrics.stringWidth(label)) / 2, getHeight() - 15);
    }

    private void drawCenteredMessage(Graphics2D g, String message) {
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(Color.DARK_GRAY);
        g.drawString(message, (getWidth() - metrics.stringWidth(message)) / 2, getHeight() / 2);
    }

    // ---- Coordinates ----

    private static double xOfMinutes(double minutes, double maxTimeMinutes, int plotWidth) {
        return LEFT_MARGIN + minutes / maxTimeMinutes * plotWidth;
    }

    private static double xOfIndex(int index, int lastIndex, int plotWidth) {
        return LEFT_MARGIN + (double) index / lastIndex * plotWidth;
    }

    private static double y(double value, double axisMaximum, int plotHeight) {
        return TOP_MARGIN + plotHeight - value / axisMaximum * plotHeight;
    }
}
