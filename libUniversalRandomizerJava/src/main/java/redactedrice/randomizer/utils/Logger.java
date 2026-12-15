package redactedrice.randomizer.utils;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// logging utility that can be called from both java and lua
// supports multiple output streams per log level
public class Logger {
    private static final String DEFAULT_FORMAT_STRING = "%TIMESTAMP [%LEVEL] %MODULE: %MESSAGE";
    private static final String DEFAULT_TIMESTAMP_FORMAT = "HH:mm:ss.SSS";
    // -1 means no truncating
    private static final int DEFAULT_MAX_MODULE_NAME_LENGTH = -1;
    private static final boolean DEFAULT_FORCE_MODULE_WIDTH = false;

    private static boolean enabled = true;
    private static boolean showTimestamp = false;
    private static boolean showModuleName = false;
    private static String currentModuleName = null;
    private static LogLevel minLogLevel = LogLevel.INFO;
    private static String formatString = DEFAULT_FORMAT_STRING;
    private static int maxModuleNameLength = DEFAULT_MAX_MODULE_NAME_LENGTH;
    private static boolean forceModuleWidth = DEFAULT_FORCE_MODULE_WIDTH;
    private static String timestampFormat = DEFAULT_TIMESTAMP_FORMAT;
    private static boolean collectWarningsToIssueTracker = true;
    private static boolean collectErrorsToIssueTracker = true;

    // Map of log levels to their output streams
    private static Map<LogLevel, List<OutputStream>> levelStreams = new HashMap<>();

    static {
        // initialize default streams for each log level
        // by default, each level has its own list of output streams
        for (LogLevel level : LogLevel.values()) {
            levelStreams.put(level, new ArrayList<>());
            // errors go to stderr, everything else to stdout by default
            if (level == LogLevel.ERROR) {
                levelStreams.get(level).add(System.err);
            } else {
                levelStreams.get(level).add(System.out);
            }
        }
    }

    public static void addStreamForLevel(LogLevel level, OutputStream stream) {
        if (level == null || stream == null) {
            return; // silently ignore null parameters to avoid errors
        }
        List<OutputStream> streams = levelStreams.get(level);
        // only add if we dont already have this stream to avoid duplicates
        if (streams != null && !streams.contains(stream)) {
            streams.add(stream);
        }
    }

    public static void addStreamForLevels(OutputStream stream, LogLevel... levels) {
        if (stream == null || levels == null || levels.length == 0) {
            return; // silently ignore invalid parameters to avoid errors
        }
        // add stream to multiple levels at once
        for (LogLevel level : levels) {
            if (level != null) {
                List<OutputStream> streams = levelStreams.get(level);
                if (streams != null && !streams.contains(stream)) {
                    streams.add(stream);
                }
            }
        }
    }

    public static void addStreamForAllLevels(OutputStream stream) {
        if (stream == null) {
            return; // silently ignore null parameters to avoid errors
        }
        // add stream to all log levels
        for (LogLevel level : LogLevel.values()) {
            List<OutputStream> streams = levelStreams.get(level);
            if (streams != null && !streams.contains(stream)) {
                streams.add(stream);
            }
        }
    }

    public static void removeAllStreamsForLevel(LogLevel level) {
        if (level == null) {
            return; // silently ignore null parameters to avoid errors
        }
        List<OutputStream> streams = levelStreams.get(level);
        if (streams != null) {
            // always ensure system.out/err remain after clearing
            // this prevents accidental loss of console output
            OutputStream defaultStream = (level == LogLevel.ERROR) ? System.err : System.out;
            streams.clear();
            streams.add(defaultStream);
        }
    }

    public static void clearAllStreams() {
        // clear all custom streams but keep default console outputs
        for (LogLevel level : LogLevel.values()) {
            List<OutputStream> streams = levelStreams.get(level);
            if (streams != null) {
                // always ensure system.out/err remain after clearing
                OutputStream defaultStream = (level == LogLevel.ERROR) ? System.err : System.out;
                streams.clear();
                streams.add(defaultStream);
            }
        }
    }

    public static void setEnabled(boolean enabled) {
        Logger.enabled = enabled;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void setShowTimestamp(boolean show) {
        showTimestamp = show;
    }

    public static void setTimestampFormat(String format) {
        if (format == null || format.isEmpty()) {
            timestampFormat = DEFAULT_TIMESTAMP_FORMAT;
            return;
        }

        // Validate the format string by trying to create a SimpleDateFormat
        try {
            SimpleDateFormat sdf = new SimpleDateFormat(format);
            // Test the format by formatting a date
            sdf.format(new Date());
            timestampFormat = format;
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid timestamp format string: " + format, e);
        }
    }

    public static String getTimestampFormat() {
        return timestampFormat;
    }

    public static void setShowModuleName(boolean show) {
        showModuleName = show;
    }

    public static void setMaxModuleNameLength(int maxLength) {
        if (maxLength == -1 || maxLength > 0) {
            maxModuleNameLength = maxLength;
        }
    }

    public static int getMaxModuleNameLength() {
        return maxModuleNameLength;
    }

    public static void setForceModuleWidth(boolean force) {
        forceModuleWidth = force;
    }

    public static boolean isForceModuleWidth() {
        return forceModuleWidth;
    }

    public static void setCurrentModuleName(String moduleName) {
        currentModuleName = moduleName;
    }

    public static String getCurrentModuleName() {
        return currentModuleName;
    }

    public static void setMinLogLevel(LogLevel level) {
        if (level == null) {
            throw new IllegalArgumentException("LogLevel cannot be null");
        }
        minLogLevel = level;
    }

    public static LogLevel getMinLogLevel() {
        return minLogLevel;
    }

    /** When true, {@link #warn} also records into {@link IssueTracker} for host popups. */
    public static void setCollectWarningsToIssueTracker(boolean collect) {
        collectWarningsToIssueTracker = collect;
    }

    public static boolean isCollectWarningsToIssueTracker() {
        return collectWarningsToIssueTracker;
    }

    /** When true, {@link #error} also records into {@link IssueTracker} for host popups. */
    public static void setCollectErrorsToIssueTracker(boolean collect) {
        collectErrorsToIssueTracker = collect;
    }

    public static boolean isCollectErrorsToIssueTracker() {
        return collectErrorsToIssueTracker;
    }

    public static void setCollectToIssueTracker(boolean collectWarnings, boolean collectErrors) {
        collectWarningsToIssueTracker = collectWarnings;
        collectErrorsToIssueTracker = collectErrors;
    }

    public static void setFormatString(String format) {
        if (format != null && !format.isEmpty()) {
            formatString = format;
        } else {
            formatString = DEFAULT_FORMAT_STRING;
        }
    }

    public static String getFormatString() {
        return formatString;
    }

    public static void debug(String message) {
        log(LogLevel.DEBUG, message);
    }

    public static void info(String message) {
        log(LogLevel.INFO, message);
    }

    public static void warn(String message) {
        if (message == null || message.isBlank()) {
            return;
        }
        String normalized = message.trim();
        if (collectWarningsToIssueTracker) {
            IssueTracker.recordWarning(null, normalized);
        }
        log(LogLevel.WARN, normalized);
    }

    public static void error(String message) {
        if (message == null || message.isBlank()) {
            return;
        }
        String normalized = message.trim();
        if (collectErrorsToIssueTracker) {
            IssueTracker.recordError(null, normalized);
        }
        log(LogLevel.ERROR, normalized);
    }

    public static void log(LogLevel level, String message) {
        if (!enabled || level.getLevel() < minLogLevel.getLevel()) {
            return;
        }

        String formatted = formatMessage(level, message);
        List<OutputStream> streams = levelStreams.get(level);

        if (streams != null && !streams.isEmpty()) {
            byte[] bytes = (formatted + System.lineSeparator()).getBytes();
            for (OutputStream stream : streams) {
                try {
                    stream.write(bytes);
                    stream.flush();
                } catch (java.io.IOException e) {
                    // Silently ignore write errors to avoid infinite loops
                    System.err.println("Logger: Failed to write to stream: " + e.getMessage());
                }
            }
        }
    }

    private static String formatMessage(LogLevel level, String message) {
        // Prepare values for placeholders
        String levelStr = level.getDisplayName();
        String result = formatString;

        // Replace %TIMESTAMP with timestamp (if enabled)
        // Note: timestampFormat is validated when set, so we can safely use it here
        String timestamp = "";
        if (showTimestamp) {
            SimpleDateFormat sdf = new SimpleDateFormat(timestampFormat);
            timestamp = sdf.format(new Date());
        }

        // Replace %MODULE with module name (if enabled, truncated/padded to max length)
        String moduleName = "";
        if (showModuleName && currentModuleName != null) {
            moduleName = currentModuleName;
            // Only truncate if maxModuleNameLength is not -1 (no truncation)
            if (maxModuleNameLength != -1 && moduleName.length() > maxModuleNameLength) {
                moduleName = moduleName.substring(0, maxModuleNameLength);
            } else if (forceModuleWidth && maxModuleNameLength != -1
                    && moduleName.length() < maxModuleNameLength) {
                // Force module width to max for consistent spacing (only if max length is set)
                moduleName = String.format("%-" + maxModuleNameLength + "s", moduleName);
            }
        } else if (forceModuleWidth && showModuleName && maxModuleNameLength != -1) {
            // Even if no module name, pad to max width for consistent spacing (only if max length
            // is set)
            moduleName = String.format("%-" + maxModuleNameLength + "s", "");
        }

        // Process placeholders with width specifiers using regex
        // Pattern matches: %[optional minus][optional width][optional
        // .precision](LEVEL|TIMESTAMP|MODULE|MESSAGE)

        // Process placeholders (only full names, no single letters)
        result = processPlaceholder(result,
                "%(-?)(\\d+)?(?:\\.(\\d+))?(LEVEL|TIMESTAMP|MODULE|MESSAGE)", levelStr, timestamp,
                moduleName, message);

        return result;
    }

    private static String processPlaceholder(String format, String patternRegex, String levelStr,
            String timestamp, String moduleName, String message) {
        Pattern pattern = Pattern.compile(patternRegex);
        Matcher matcher = pattern.matcher(format);
        StringBuffer sb = new StringBuffer();

        while (matcher.find()) {
            String leftAlign = matcher.group(1); // "-" for left align, null for right
            String widthStr = matcher.group(2); // Width number
            String precisionStr = matcher.group(3); // Precision number (for truncation)
            String placeholder = matcher.group(4); // The actual placeholder letter/word

            boolean isLeftAlign = "-".equals(leftAlign);
            int width = widthStr != null ? Integer.parseInt(widthStr) : -1;
            int precision = precisionStr != null ? Integer.parseInt(precisionStr) : -1;

            String value = "";
            switch (placeholder) {
                case "LEVEL" :
                    value = levelStr;
                    break;
                case "TIMESTAMP" :
                    value = timestamp;
                    break;
                case "MODULE" :
                    value = moduleName;
                    break;
                case "MESSAGE" :
                    value = message;
                    break;
                default :
                    value = "";
            }

            // Apply precision (truncation) if specified
            if (precision > 0 && value.length() > precision) {
                value = value.substring(0, precision);
            }

            // Apply width (padding/truncation) if specified
            if (width > 0) {
                if (value.length() > width) {
                    value = value.substring(0, width);
                } else {
                    // Pad to width
                    if (isLeftAlign) {
                        value = String.format("%-" + width + "s", value);
                    } else {
                        value = String.format("%" + width + "s", value);
                    }
                }
            }

            matcher.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(sb);

        return sb.toString();
    }

    // --- ASCII table formatting helpers ---

    public static void findMaxStringLengths(int[] fieldsMaxLengths, String... fields) {
        if (fieldsMaxLengths.length != fields.length) {
            throw new IllegalArgumentException("Lengths array length (" + fieldsMaxLengths.length
                    + ") does not match the passed number of fields (" + fields.length + ")");
        }

        int idx = 0;
        for (String field : fields) {
            if (field.length() > fieldsMaxLengths[idx]) {
                fieldsMaxLengths[idx] = field.length();
            }
            idx++;
        }
    }

    public static String createSeparatorLine(int length) {
        char[] tempArray = new char[length];
        Arrays.fill(tempArray, '-');
        return new String(tempArray);
    }

    public static String createTableTitle(String title, int length) {
        int spacing = length - title.length() - 2; // -2 for the | at each side
        StringBuilder tableNameFormatBuilder = new StringBuilder();
        tableNameFormatBuilder.append("|%");
        tableNameFormatBuilder.append(spacing / 2);
        tableNameFormatBuilder.append("s%s%");
        tableNameFormatBuilder.append(spacing / 2 + spacing % 2); // Handles odd lengths
        tableNameFormatBuilder.append("s|");
        return String.format(tableNameFormatBuilder.toString(), "", title, "");
    }

    public static String createTableFormatString(int[] fieldsMaxLengths, String... formats) {
        if (fieldsMaxLengths.length < formats.length) {
            throw new IllegalArgumentException("Lengths array length (" + fieldsMaxLengths.length
                    + ") is less than the passed number of formats (" + formats.length + ")");
        }

        Iterator<String> formatItr = Arrays.asList(formats).iterator();

        StringBuilder formatBuilder = new StringBuilder();
        formatBuilder.append("|");
        for (int idx = 0; idx < fieldsMaxLengths.length; idx++) {
            formatBuilder.append("%");
            if (formatItr.hasNext()) {
                formatBuilder.append(formatItr.next());
            }
            formatBuilder.append(fieldsMaxLengths[idx]);
            formatBuilder.append("s|");
        }

        formatBuilder.append("\n");
        return formatBuilder.toString();
    }

    public static void reset() {
        enabled = true;
        showTimestamp = false;
        showModuleName = false;
        currentModuleName = null;
        minLogLevel = LogLevel.INFO;
        formatString = DEFAULT_FORMAT_STRING;
        maxModuleNameLength = DEFAULT_MAX_MODULE_NAME_LENGTH;
        forceModuleWidth = DEFAULT_FORCE_MODULE_WIDTH;
        timestampFormat = DEFAULT_TIMESTAMP_FORMAT;
        collectWarningsToIssueTracker = true;
        collectErrorsToIssueTracker = true;

        // Reset streams to defaults (clearAllStreams already ensures System.out/err remain)
        clearAllStreams();
    }
}
