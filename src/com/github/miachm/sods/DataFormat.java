package com.github.miachm.sods;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.github.miachm.sods.OpenDocumentNamespaces.*;

/**
 * Converts between format codes, such as {@code #,##0.00}, and the ODF data styles ({@code number:*-style}).
 */
final class DataFormat {
    private static final int MAX_DIGITS = 100;
    private static final String GENERAL = "General";
    private static final String BOOLEAN = "BOOLEAN";
    private static final String CURRENCY_SIGNS = "$\u20AC\u00A3\u00A5";

    static final String[] STYLE_TAGS = {
            "number:number-style", "number:currency-style", "number:percentage-style", "number:date-style",
            "number:time-style", "number:text-style", "number:boolean-style"
    };
    // every child of a data style; the ones with no format code make the style unsupported
    private static final String[] CHILD_TAGS = {
            "number:number", "number:scientific-number", "number:text", "number:currency-symbol", "number:text-content",
            "number:boolean", "number:era", "number:year", "number:month", "number:day", "number:day-of-week", "number:hours",
            "number:minutes", "number:seconds", "number:am-pm", "number:fill-character", "loext:fill-character",
            "style:text-properties", "style:map",
            "number:fraction", "number:quarter", "number:week-of-year", "number:embedded-text"
    };

    private static final Pattern NUMBER = Pattern.compile("([#0][#0,]*)?(\\.[0#]+)?([eE][+-]0+)?");
    private static final Pattern CONDITION = Pattern.compile("(<=|>=|<>|<|>|=)(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern MAP_CONDITION =
            Pattern.compile("value\\(\\)(<=|>=|<>|!=|<|>|=)(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern CALENDAR = Pattern.compile("~[A-Za-z0-9_-]+");
    private static final Pattern LOCALE = Pattern.compile("[a-z]{2,3}(-[A-Z]{2})?");
    private static final Pattern WITH_LOCALE = Pattern.compile("\\$(.*)-([a-z]{2,3}(?:-[A-Z]{2})?)", Pattern.DOTALL);
    private static final Pattern WITH_LCID = Pattern.compile("\\$(.+)-[0-9A-Fa-f]{3,8}", Pattern.DOTALL);

    private static final Map<String, String> COLORS = new LinkedHashMap<>();
    static {
        COLORS.put("BLACK", "#000000");
        COLORS.put("BLUE", "#0000ff");
        COLORS.put("GREEN", "#00ff00");
        COLORS.put("CYAN", "#00ffff");
        COLORS.put("RED", "#ff0000");
        COLORS.put("MAGENTA", "#ff00ff");
        COLORS.put("YELLOW", "#ffff00");
        COLORS.put("WHITE", "#ffffff");
    }

    private enum Type {
        LITERAL, FILL, NUMBER, PERCENT, CURRENCY, TEXT, BOOLEAN,
        ERA, YEAR, MONTH, DAY, HOURS, MINUTES, SECONDS, AM_PM;

        boolean isDateOrTime() {
            return ordinal() >= ERA.ordinal();
        }

        boolean isDate() {
            return isDateOrTime() && ordinal() <= DAY.ordinal();
        }
    }

    /** A piece of a section. The text is its code, or the plain text of a literal, fill or currency symbol. */
    private static final class Part {
        final Type type;
        final String text;
        // of a currency symbol, the calendar of a date part, or "date" for a literal only dates can have; can be null
        final String locale;

        Part(Type type, String text, String locale) {
            this.type = type;
            this.text = text;
            this.locale = locale;
        }
    }

    /** One of the formats separated by ';' in a code; one data style in ODF. */
    private static final class Section {
        String color;
        String condition;
        String locale;
        String calendar; // while parsing a code: the one of the next date parts
        final List<Part> parts = new ArrayList<>();

        void add(Type type, String text) {
            int last = parts.size() - 1;
            if (type == Type.LITERAL && text.isEmpty()) return;
            if (type == Type.LITERAL && last >= 0 && parts.get(last).type == Type.LITERAL
                    && parts.get(last).locale == null) {
                parts.set(last, new Part(type, parts.get(last).text + text, null));
            } else {
                parts.add(new Part(type, text, null));
            }
        }

        int count(Type type) {
            int count = 0;
            for (Part part : parts) {
                if (part.type == type) count++;
            }
            return count;
        }

        boolean isDateOrTime() {
            for (Part part : parts) {
                if (part.type.isDateOrTime()) return true;
            }
            return false;
        }

        boolean isDate() {
            for (Part part : parts) {
                if (part.type.isDate()) return true;
            }
            return false;
        }

        String toCode() {
            StringBuilder code = new StringBuilder();
            if (color != null) code.append('[').append(color).append(']');
            if (condition != null) code.append('[').append(condition).append(']');
            if (locale != null) code.append("[$-").append(locale).append(']');
            boolean date = isDateOrTime();
            String current = null;
            for (Part part : parts) {
                if (part.type.isDate() && part.locale != null && !part.locale.equals(current)) {
                    current = part.locale;
                    code.append("[~").append(current).append(']');
                }
                switch (part.type) {
                    case LITERAL:
                        appendLiteral(code, part.text, date);
                        break;
                    case FILL:
                        code.append('*').append(part.text);
                        break;
                    case CURRENCY:
                        code.append("[$").append(part.text);
                        if (part.locale != null) code.append('-').append(part.locale);
                        code.append(']');
                        break;
                    default:
                        code.append(part.text);
                }
            }
            return code.toString();
        }
    }

    /** A data style as read from a file; it may refer to others for some of the values. */
    static final class Definition {
        private final Section section = new Section();
        private final List<String[]> maps = new ArrayList<>(); // condition, name of the style to apply
        private String problem;
    }

    private DataFormat() {
    }

    /** Throws IllegalArgumentException if the code is not a supported format. */
    static void validate(String code) {
        parse(code);
    }

    static boolean isGeneral(String code) {
        return GENERAL.equalsIgnoreCase(code);
    }

    // ---- format code -> sections

    private static List<Section> parse(String code) {
        List<Section> sections = new ArrayList<>();
        Section section = new Section();
        sections.add(section);
        int i = 0;
        while (i < code.length()) {
            char c = code.charAt(i);
            if (c == ';') {
                section = new Section();
                sections.add(section);
                i++;
            } else if (c == '"') {
                int end = code.indexOf('"', i + 1);
                if (end < 0) throw invalid(code, "a quote is not closed");
                section.add(Type.LITERAL, code.substring(i + 1, end));
                i = end + 1;
            } else if (c == '\\' || c == '_' || c == '*') {
                if (i + 1 == code.length()) throw invalid(code, "it ends with '" + c + "'");
                int end = code.offsetByCodePoints(i + 1, 1);
                String next = code.substring(i + 1, end);
                if (c == '*') section.add(Type.FILL, next);
                else section.add(Type.LITERAL, c == '_' ? " " : next); // _x is a space as wide as x
                i = end;
            } else if (c == '[') {
                int end = code.indexOf(']', i);
                if (end < 0) throw invalid(code, "a bracket is not closed");
                parseBracket(code, section, code.substring(i + 1, end));
                i = end + 1;
            } else if (code.regionMatches(true, i, GENERAL, 0, GENERAL.length())) {
                section.add(Type.NUMBER, GENERAL);
                i += GENERAL.length();
            } else if (code.regionMatches(true, i, BOOLEAN, 0, BOOLEAN.length())) {
                section.add(Type.BOOLEAN, BOOLEAN);
                i += BOOLEAN.length();
            } else if (code.regionMatches(true, i, "AM/PM", 0, 5)) {
                section.add(Type.AM_PM, "AM/PM");
                i += 5;
            } else if ("GYMDHS".indexOf(Character.toUpperCase(c)) >= 0) {
                int end = endOfRun(code, i);
                String letters = code.substring(i, end).toUpperCase(Locale.ROOT);
                if (letters.charAt(0) == 'S' && end + 1 < code.length() && code.charAt(end) == '.'
                        && code.charAt(end + 1) == '0') {
                    int decimals = endOfRun(code, end + 1);
                    letters += code.substring(end, decimals);
                    end = decimals;
                }
                section.parts.add(datePart(code, letters, section.calendar));
                i = end;
            } else if (c == '#' || c == '0' || (c == '.' && i + 1 < code.length() && "#0".indexOf(code.charAt(i + 1)) >= 0)) {
                Matcher number = NUMBER.matcher(code);
                number.region(i, code.length());
                number.lookingAt();
                int end = number.end();
                String integers = number.group(1) == null ? "" : number.group(1);
                String decimals = number.group(2) == null ? "" : number.group(2).substring(1);
                int scale = 0;
                while (integers.endsWith(",")) {
                    integers = integers.substring(0, integers.length() - 1);
                    scale++;
                }
                if (scale > 0 && number.group(2) != null) throw invalid(code, "misplaced ','");
                while (number.group(3) == null && end < code.length() && code.charAt(end) == ',') {
                    end++;
                    scale++;
                }
                section.add(Type.NUMBER, parseNumber(code, integers, decimals, scale, number.group(3)));
                i = end;
            } else {
                parseSymbol(code, section, c);
                i++;
            }
        }
        for (Section s : sections) {
            findMinutes(s);
        }
        check(code, sections);
        return sections;
    }

    private static int endOfRun(String code, int start) {
        int end = start;
        while (end < code.length()
                && Character.toUpperCase(code.charAt(end)) == Character.toUpperCase(code.charAt(start))) {
            end++;
        }
        return end;
    }

    private static void parseSymbol(String code, Section section, char c) {
        if (c == '%') {
            section.add(Type.PERCENT, "%");
        } else if (c == '@') {
            section.add(Type.TEXT, "@");
        } else if (CURRENCY_SIGNS.indexOf(c) >= 0) {
            section.add(Type.CURRENCY, String.valueOf(c));
        } else if (c == '.' || c == ',') {
            // only a literal in dates; the others are checked once the whole section is read
            section.parts.add(new Part(Type.LITERAL, String.valueOf(c), "date"));
        } else if (c > 127 || " -+/:()!^&'~{}<>=".indexOf(c) >= 0) {
            section.add(Type.LITERAL, String.valueOf(c));
        } else {
            throw invalid(code, "unknown symbol '" + c + "', quote it if it is text");
        }
    }

    private static void parseBracket(String code, Section section, String content) {
        String upper = content.toUpperCase(Locale.ROOT);
        if (COLORS.containsKey(upper)) {
            if (section.color != null) throw invalid(code, "a section has two colors");
            section.color = upper;
        } else if (CONDITION.matcher(content).matches()) {
            if (section.condition != null) throw invalid(code, "a section has two conditions");
            section.condition = content;
        } else if (upper.matches("H{1,2}|M{1,2}|S{1,2}")) {
            Type type = upper.charAt(0) == 'H' ? Type.HOURS : upper.charAt(0) == 'M' ? Type.MINUTES : Type.SECONDS;
            section.add(type, "[" + upper + "]");
        } else if (content.startsWith("$-") && LOCALE.matcher(content.substring(2)).matches()) {
            section.locale = content.substring(2);
        } else if (CALENDAR.matcher(content).matches()) {
            section.calendar = content.substring(1);
        } else if (content.length() > 1 && content.startsWith("$") && !content.startsWith("$-")) {
            Matcher matcher = WITH_LOCALE.matcher(content);
            if (matcher.matches()) {
                section.parts.add(new Part(Type.CURRENCY, matcher.group(1), matcher.group(2)));
                return;
            }
            matcher = WITH_LCID.matcher(content); // a Windows locale number: the symbol is enough
            section.add(Type.CURRENCY, matcher.matches() ? matcher.group(1) : content.substring(1));
        } else {
            throw invalid(code, "unknown [" + content + "]");
        }
    }

    private static Part datePart(String code, String letters, String calendar) {
        int length = letters.length();
        switch (letters.charAt(0)) {
            case 'G':
                if (length <= 3) return new Part(Type.ERA, length <= 2 ? "G" : "GGG", calendar);
                break;
            case 'Y':
                if (length <= 4) return new Part(Type.YEAR, length <= 2 ? "YY" : "YYYY", calendar);
                break;
            case 'M':
                if (length <= 4) return new Part(Type.MONTH, letters, calendar);
                break;
            case 'D':
                if (length <= 4) return new Part(Type.DAY, letters, calendar);
                break;
            case 'H':
                if (length <= 2) return new Part(Type.HOURS, letters, null);
                break;
            default:
                int point = letters.indexOf('.');
                if ((point < 0 ? length : point) <= 2 && length <= MAX_DIGITS) {
                    return new Part(Type.SECONDS, letters, null);
                }
        }
        throw invalid(code, "unknown '" + letters + "'");
    }

    /** M and MM are minutes after the hours or before the seconds, and months elsewhere. */
    private static void findMinutes(Section section) {
        Type previous = null;
        for (int i = 0; i < section.parts.size(); i++) {
            Part part = section.parts.get(i);
            if (!part.type.isDateOrTime()) continue;
            if (part.type == Type.MONTH && part.text.length() <= 2) {
                Type next = null;
                for (int j = i + 1; j < section.parts.size() && next == null; j++) {
                    if (section.parts.get(j).type.isDateOrTime()) next = section.parts.get(j).type;
                }
                if (previous == Type.HOURS || next == Type.SECONDS) {
                    part = new Part(Type.MINUTES, part.text, null);
                    section.parts.set(i, part);
                }
            }
            previous = part.type;
        }
    }

    private static String parseNumber(String code, String integers, String decimals, int scale, String exponent) {
        String digits = integers.replace(",", "");
        boolean grouping = digits.length() != integers.length();
        if (digits.contains("0#") || decimals.contains("#0")) throw invalid(code, "a '#' is misplaced");
        if (digits.length() > MAX_DIGITS || decimals.length() > MAX_DIGITS || scale > 10) {
            throw invalid(code, "too many digits");
        }
        int minIntegers = digits.length() - digits.lastIndexOf('#') - 1;
        int minDecimals = decimals.indexOf('#') < 0 ? decimals.length() : decimals.indexOf('#');
        if (exponent != null && (grouping || digits.length() > 1 || minDecimals != decimals.length())) {
            throw invalid(code, "unsupported scientific format");
        }
        return numberCode(minIntegers, grouping, minDecimals, decimals.length(), scale)
                + (exponent == null ? "" : exponent.toUpperCase(Locale.ROOT));
    }

    private static String numberCode(int minIntegers, boolean grouping, int minDecimals, int decimals, int scale) {
        StringBuilder code = new StringBuilder();
        int length = Math.max(minIntegers, grouping ? 4 : 1);
        for (int left = length; left > 0; left--) {
            code.append(left > minIntegers ? '#' : '0');
            if (grouping && left > 1 && left % 3 == 1) code.append(',');
        }
        if (decimals > 0) code.append('.');
        for (int i = 0; i < decimals; i++) {
            code.append(i < minDecimals ? '0' : '#');
        }
        for (int i = 0; i < scale; i++) {
            code.append(',');
        }
        return code.toString();
    }

    private static void check(String code, List<Section> sections) {
        if (code.isEmpty()) throw invalid(code, "it is empty");
        if (sections.size() > 4) throw invalid(code, "it has more than 4 sections");
        if (sections.get(sections.size() - 1).condition != null) {
            throw invalid(code, "the last section applies to the remaining values, so it cannot have a condition");
        }
        for (int i = 0; i < sections.size(); i++) {
            Section section = sections.get(i);
            boolean date = section.isDateOrTime();
            for (int j = 0; j < section.parts.size(); j++) {
                Part part = section.parts.get(j);
                if (part.type == Type.LITERAL && part.locale != null && !date) {
                    throw invalid(code, "misplaced '" + part.text + "', quote it if it is text");
                }
                boolean elapsed = part.type.isDateOrTime() && part.text.startsWith("[");
                for (int k = 0; elapsed && k < j; k++) {
                    if (section.parts.get(k).type.isDateOrTime()) {
                        throw invalid(code, "only the first unit can be in brackets");
                    }
                }
            }
            joinLiterals(section);
            String calendar = null;
            for (Part part : section.parts) {
                if (part.type.isDate()) calendar = part.locale;
            }
            if (!Objects.equals(section.calendar, calendar)) throw invalid(code, "a calendar goes before a date");

            int numbers = section.count(Type.NUMBER);
            int percents = section.count(Type.PERCENT);
            int currencies = section.count(Type.CURRENCY);
            int texts = section.count(Type.TEXT);
            int values = numbers + texts + section.count(Type.BOOLEAN) + (date ? 1 : 0);
            if (values > 1) throw invalid(code, "a section shows the value more than once");
            if (percents + currencies > 1 || (percents + currencies == 1 && numbers == 0)) {
                throw invalid(code, "a section needs one number for its one percent sign or currency");
            }
            if (sections.size() > 1 && i < 3 && texts > 0) throw invalid(code, "text goes in the fourth section");
            if (i == 3 && (values != texts || section.condition != null)) {
                throw invalid(code, "the fourth section is only for text");
            }
        }
    }

    private static void joinLiterals(Section section) {
        List<Part> parts = new ArrayList<>(section.parts);
        section.parts.clear();
        for (Part part : parts) {
            if (part.type == Type.LITERAL) section.add(part.type, part.text);
            else section.parts.add(part);
        }
    }

    private static IllegalArgumentException invalid(String code, String reason) {
        return new IllegalArgumentException("Unsupported data style '" + code + "': " + reason);
    }

    // ---- sections -> format code

    private static void appendLiteral(StringBuilder code, String text, boolean date) {
        String plain = date ? " -/:()+.," : " -/:()+";
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean quote = plain.indexOf(c) < 0 && c != '"';
            if (quote != quoted) {
                code.append('"');
                quoted = quote;
            }
            if (c == '"') code.append('\\');
            code.append(c);
        }
        if (quoted) code.append('"');
    }

    private static String toCode(List<Section> sections) {
        StringBuilder code = new StringBuilder();
        for (Section section : sections) {
            if (section != sections.get(0)) code.append(';');
            code.append(section.toCode());
        }
        return code.toString();
    }

    /** The condition of a section that does not give one. */
    private static String defaultCondition(int index, int sections) {
        if (index == 0) return sections == 2 ? ">=0" : ">0";
        return index == 1 ? "<0" : "=0";
    }

    // ---- ODF -> format code

    /** Reads a data style element. */
    static Definition read(XmlReaderInstance style) {
        Definition definition = new Definition();
        try {
            readParts(style, definition);
        } catch (IllegalArgumentException e) {
            definition.problem = e.getMessage();
        }
        while (style.nextElement() != null) ; // leave the reader after the style, whatever happened
        return definition;
    }

    private static void readParts(XmlReaderInstance style, Definition definition) {
        Section section = definition.section;
        section.locale = readLocale(style);
        boolean elapsed = "false".equals(style.getAttribValue("number:truncate-on-overflow"));
        XmlReaderInstance child;
        while ((child = style.nextElement(CHILD_TAGS)) != null) {
            boolean isLong = "long".equals(child.getAttribValue("number:style"));
            Type time = null;
            String code = null;
            String calendar = child.getAttribValue("number:calendar");
            switch (child.getTag()) {
                case "number:number":
                    section.add(Type.NUMBER, readNumber(child, style.getTag().equals("number:number-style")));
                    break;
                case "number:scientific-number":
                    section.add(Type.NUMBER, readScientific(child));
                    break;
                case "number:text":
                    readLiteral(section, readText(child), style.getTag().equals("number:percentage-style"));
                    break;
                case "number:currency-symbol":
                    String locale = readLocale(child);
                    section.parts.add(new Part(Type.CURRENCY, readText(child), locale));
                    break;
                case "number:fill-character":
                case "loext:fill-character":
                    section.add(Type.FILL, readText(child));
                    break;
                case "number:text-content":
                    section.add(Type.TEXT, "@");
                    break;
                case "number:boolean":
                    section.add(Type.BOOLEAN, BOOLEAN);
                    break;
                case "number:era":
                    section.parts.add(new Part(Type.ERA, isLong ? "GGG" : "G", calendar));
                    break;
                case "number:year":
                    section.parts.add(new Part(Type.YEAR, isLong ? "YYYY" : "YY", calendar));
                    break;
                case "number:month":
                    boolean name = "true".equals(child.getAttribValue("number:textual"));
                    section.parts.add(new Part(Type.MONTH, name ? (isLong ? "MMMM" : "MMM") : (isLong ? "MM" : "M"), calendar));
                    break;
                case "number:day":
                    section.parts.add(new Part(Type.DAY, isLong ? "DD" : "D", calendar));
                    break;
                case "number:day-of-week":
                    section.parts.add(new Part(Type.DAY, isLong ? "DDDD" : "DDD", calendar));
                    break;
                case "number:hours":
                    time = Type.HOURS;
                    code = isLong ? "HH" : "H";
                    break;
                case "number:minutes":
                    time = Type.MINUTES;
                    code = isLong ? "MM" : "M";
                    break;
                case "number:seconds":
                    time = Type.SECONDS;
                    code = isLong ? "SS" : "S";
                    int decimals = readInt(child, "number:decimal-places", 0);
                    if (decimals > 0) code += "." + repeat('0', decimals);
                    break;
                case "number:am-pm":
                    section.add(Type.AM_PM, "AM/PM");
                    break;
                case "style:text-properties":
                    readColor(section, child.getAttribValue("fo:color"));
                    break;
                case "style:map":
                    definition.maps.add(new String[]{child.getAttribValue("style:condition"),
                            child.getAttribValue("style:apply-style-name")});
                    break;
                default:
                    throw new IllegalArgumentException(child.getTag() + " is not supported");
            }
            if (time != null) {
                section.add(time, elapsed ? "[" + code + "]" : code);
                elapsed = false; // only for the first unit
            }
        }
    }

    /**
     * The code of a data style.
     *
     * @return the code, or null for the general format
     * @throws IllegalArgumentException if no code can express the style
     */
    static String toCode(Definition main, Map<String, Definition> definitions) {
        List<Section> sections = new ArrayList<>();
        int count = main.maps.size() + 1;
        for (int i = 0; i < main.maps.size() && i < 4; i++) {
            Definition applied = definitions.get(main.maps.get(i)[1]);
            if (applied == null) throw new IllegalArgumentException("a style it applies is missing");
            Matcher matcher = MAP_CONDITION.matcher(String.valueOf(main.maps.get(i)[0]).replace(" ", ""));
            if (!matcher.matches()) throw new IllegalArgumentException("unknown condition " + main.maps.get(i)[0]);
            String condition = matcher.group(1).replace("!=", "<>") + matcher.group(2);
            sections.add(copy(applied, condition.equals(defaultCondition(i, count)) ? null : condition));
        }
        sections.add(copy(main, null));

        if (sections.size() == 1 && main.section.parts.size() == 1 && main.section.color == null
                && main.section.parts.get(0).text.equals(GENERAL)) {
            return null;
        }
        String code = toCode(sections);
        // some styles have no exact code, e.g. minutes alone would become months
        if (!toCode(parse(code)).equals(code) || !sameTypes(parse(code), sections)) {
            throw new IllegalArgumentException("no format code can express it");
        }
        return code;
    }

    private static Section copy(Definition definition, String condition) {
        if (definition.problem != null) throw new IllegalArgumentException(definition.problem);
        Section copy = new Section();
        copy.color = definition.section.color;
        copy.locale = definition.section.locale;
        copy.condition = condition;
        copy.parts.addAll(definition.section.parts);
        return copy;
    }

    private static boolean sameTypes(List<Section> a, List<Section> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            List<Part> parts = a.get(i).parts;
            List<Part> others = b.get(i).parts;
            if (parts.size() != others.size()) return false;
            for (int j = 0; j < parts.size(); j++) {
                if (parts.get(j).type != others.get(j).type) return false;
                if (parts.get(j).type.isDate() && !Objects.equals(parts.get(j).locale, others.get(j).locale)) return false;
            }
        }
        return true;
    }

    private static void readLiteral(Section section, String text, boolean percentage) {
        int percent = percentage && section.count(Type.PERCENT) == 0 ? text.indexOf('%') : -1;
        if (percent < 0) {
            section.add(Type.LITERAL, text);
            return;
        }
        section.add(Type.LITERAL, text.substring(0, percent));
        section.add(Type.PERCENT, "%");
        section.add(Type.LITERAL, text.substring(percent + 1));
    }

    private static void readColor(Section section, String color) {
        if (color == null) return;
        for (Map.Entry<String, String> entry : COLORS.entrySet()) {
            if (entry.getValue().equalsIgnoreCase(color)) {
                section.color = entry.getKey();
                return;
            }
        }
        throw new IllegalArgumentException("color " + color + " is not supported");
    }

    private static String readNumber(XmlReaderInstance number, boolean canBeGeneral) {
        boolean grouping = "true".equals(number.getAttribValue("number:grouping"));
        int minIntegers = readInt(number, "number:min-integer-digits", 0);
        int decimals = readInt(number, "number:decimal-places", -1);
        String factor = number.getAttribValue("number:display-factor");
        if (decimals < 0) {
            if (canBeGeneral && !grouping && minIntegers <= 1 && factor == null) return GENERAL;
            decimals = 0;
        }
        String replacement = number.getAttribValue("number:decimal-replacement");
        if (replacement != null && !replacement.isEmpty()) {
            throw new IllegalArgumentException("a decimal replacement is not supported");
        }
        int minDecimals = readInt(number, "number:min-decimal-places",
                readInt(number, "loext:min-decimal-places", replacement == null ? decimals : 0));
        int scale = 0;
        if (factor != null) {
            double value = Double.parseDouble(factor);
            while (value >= 1000 && scale <= 10) {
                value /= 1000;
                scale++;
            }
            if (value != 1) throw new IllegalArgumentException("display factor " + factor + " is not supported");
        }
        return numberCode(minIntegers, grouping, Math.min(minDecimals, decimals), decimals, scale);
    }

    private static String readScientific(XmlReaderInstance number) {
        int minIntegers = readInt(number, "number:min-integer-digits", 1);
        int interval = readInt(number, "number:exponent-interval", readInt(number, "loext:exponent-interval", 1));
        if (minIntegers > 1 || interval > 1 || "true".equals(number.getAttribValue("number:grouping"))) {
            throw new IllegalArgumentException("this scientific format is not supported");
        }
        int decimals = readInt(number, "number:decimal-places", 0);
        boolean optionalSign = "false".equals(number.getAttribValue("number:forced-exponent-sign"))
                || "false".equals(number.getAttribValue("loext:forced-exponent-sign"));
        return numberCode(minIntegers, false, decimals, decimals, 0) + (optionalSign ? "E-" : "E+")
                + repeat('0', Math.max(1, readInt(number, "number:min-exponent-digits", 2)));
    }

    private static int readInt(XmlReaderInstance instance, String attribute, int missing) {
        String raw = instance.getAttribValue(attribute);
        if (raw == null) return missing;
        int value = Integer.parseInt(raw.trim()); // NumberFormatException is an IllegalArgumentException
        if (value < 0 || value > MAX_DIGITS) throw new IllegalArgumentException(attribute + " is " + raw);
        return value;
    }

    private static String readLocale(XmlReaderInstance instance) {
        String language = instance.getAttribValue("number:language");
        String country = instance.getAttribValue("number:country");
        if (language == null || language.isEmpty() || language.equals("none")) return null;
        return country == null || country.isEmpty() || country.equals("none") ? language : language + "-" + country;
    }

    private static String readText(XmlReaderInstance instance) {
        StringBuilder text = new StringBuilder();
        XmlReaderInstance characters;
        while ((characters = instance.nextElement(XmlReaderInstance.CHARACTERS)) != null) {
            text.append(characters.getContent());
        }
        return text.toString();
    }

    private static String repeat(char c, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, c);
        return new String(chars);
    }

    // ---- format code -> ODF

    /** Writes the data style for a code, and before it the ones it applies to some of the values. */
    static void write(XMLStreamWriter out, String name, String code) throws XMLStreamException {
        List<Section> sections = parse(code);
        int last = sections.size() - 1;
        Map<String, String> maps = new LinkedHashMap<>(); // style name -> condition
        for (int i = 0; i < last; i++) {
            Section section = sections.get(i);
            String condition = section.condition != null ? section.condition : defaultCondition(i, sections.size());
            String applied = name + "P" + i;
            writeSection(out, applied, section, false, Collections.<String, String>emptyMap(), true);
            maps.put(applied, "value()" + condition.replace("<>", "!="));
        }
        writeSection(out, name, sections.get(last), last == 3, maps, false);
    }

    private static void writeSection(XMLStreamWriter out, String name, Section section, boolean text,
                                     Map<String, String> maps, boolean applied) throws XMLStreamException {
        out.writeStartElement(DATATYPE, styleElement(section, text));
        out.writeAttribute(STYLE, "name", name);
        if (applied) out.writeAttribute(STYLE, "volatile", "true");
        writeLocale(out, section.locale);
        for (Part part : section.parts) {
            if (part.type.isDateOrTime() && part.text.startsWith("[")) {
                out.writeAttribute(DATATYPE, "truncate-on-overflow", "false");
            }
        }
        if (section.color != null) {
            out.writeEmptyElement(STYLE, "text-properties");
            out.writeAttribute(FONT, "color", COLORS.get(section.color));
        }
        for (Part part : section.parts) {
            writePart(out, part);
            if (part.type.isDate() && part.locale != null) {
                out.writeAttribute(DATATYPE, "calendar", part.locale);
            }
        }
        if (section.parts.isEmpty()) writeTextElement(out, "text", "");
        for (Map.Entry<String, String> map : maps.entrySet()) {
            out.writeEmptyElement(STYLE, "map");
            out.writeAttribute(STYLE, "condition", map.getValue());
            out.writeAttribute(STYLE, "apply-style-name", map.getKey());
        }
        out.writeEndElement();
    }

    private static String styleElement(Section section, boolean text) {
        if (text || section.count(Type.TEXT) > 0) return "text-style";
        if (section.count(Type.BOOLEAN) > 0) return "boolean-style";
        if (section.count(Type.PERCENT) > 0) return "percentage-style";
        if (section.count(Type.CURRENCY) > 0) return "currency-style";
        if (section.isDate()) return "date-style";
        return section.isDateOrTime() ? "time-style" : "number-style";
    }

    private static void writePart(XMLStreamWriter out, Part part) throws XMLStreamException {
        String code = part.text.replace("[", "").replace("]", "");
        switch (part.type) {
            case LITERAL:
            case PERCENT:
                writeTextElement(out, "text", part.text);
                break;
            case FILL:
                writeTextElement(out, "fill-character", part.text);
                break;
            case CURRENCY:
                out.writeStartElement(DATATYPE, "currency-symbol");
                writeLocale(out, part.locale);
                out.writeCharacters(part.text);
                out.writeEndElement();
                break;
            case TEXT:
                out.writeEmptyElement(DATATYPE, "text-content");
                break;
            case BOOLEAN:
                out.writeEmptyElement(DATATYPE, "boolean");
                break;
            case NUMBER:
                writeNumber(out, part.text);
                break;
            case ERA:
                writeUnit(out, "era", code.length() == 3);
                break;
            case YEAR:
                writeUnit(out, "year", code.length() == 4);
                break;
            case MONTH:
                writeUnit(out, "month", code.length() % 2 == 0);
                if (code.length() > 2) out.writeAttribute(DATATYPE, "textual", "true");
                break;
            case DAY:
                writeUnit(out, code.length() > 2 ? "day-of-week" : "day", code.length() % 2 == 0);
                break;
            case HOURS:
                writeUnit(out, "hours", code.length() == 2);
                break;
            case MINUTES:
                writeUnit(out, "minutes", code.length() == 2);
                break;
            case SECONDS:
                writeUnit(out, "seconds", code.startsWith("SS"));
                int point = code.indexOf('.');
                if (point >= 0) {
                    out.writeAttribute(DATATYPE, "decimal-places", String.valueOf(code.length() - point - 1));
                }
                break;
            case AM_PM:
                out.writeEmptyElement(DATATYPE, "am-pm");
                break;
        }
    }

    private static void writeNumber(XMLStreamWriter out, String code) throws XMLStreamException {
        if (code.equals(GENERAL)) {
            out.writeEmptyElement(DATATYPE, "number");
            out.writeAttribute(DATATYPE, "min-integer-digits", "1");
            return;
        }
        int exponent = code.indexOf('E');
        String number = exponent < 0 ? code : code.substring(0, exponent);
        int scale = 0;
        while (number.endsWith(",")) {
            number = number.substring(0, number.length() - 1);
            scale++;
        }
        int point = number.indexOf('.');
        String integers = point < 0 ? number : number.substring(0, point);
        String decimals = point < 0 ? "" : number.substring(point + 1);

        out.writeEmptyElement(DATATYPE, exponent < 0 ? "number" : "scientific-number");
        out.writeAttribute(DATATYPE, "decimal-places", String.valueOf(decimals.length()));
        out.writeAttribute(DATATYPE, "min-decimal-places", String.valueOf(decimals.replace("#", "").length()));
        out.writeAttribute(DATATYPE, "min-integer-digits", String.valueOf(integers.replaceAll("[#,]", "").length()));
        if (integers.contains(",")) out.writeAttribute(DATATYPE, "grouping", "true");
        if (scale > 0) out.writeAttribute(DATATYPE, "display-factor", "1" + repeat('0', 3 * scale));
        if (exponent >= 0) {
            out.writeAttribute(DATATYPE, "min-exponent-digits", String.valueOf(code.length() - exponent - 2));
            out.writeAttribute(DATATYPE, "forced-exponent-sign", String.valueOf(code.charAt(exponent + 1) == '+'));
        }
    }

    private static void writeUnit(XMLStreamWriter out, String element, boolean isLong) throws XMLStreamException {
        out.writeEmptyElement(DATATYPE, element);
        if (isLong) out.writeAttribute(DATATYPE, "style", "long");
    }

    private static void writeTextElement(XMLStreamWriter out, String element, String text) throws XMLStreamException {
        out.writeStartElement(DATATYPE, element);
        out.writeCharacters(text);
        out.writeEndElement();
    }

    private static void writeLocale(XMLStreamWriter out, String locale) throws XMLStreamException {
        if (locale == null) return;
        String[] parts = locale.split("-");
        out.writeAttribute(DATATYPE, "language", parts[0]);
        if (parts.length > 1) out.writeAttribute(DATATYPE, "country", parts[1]);
    }
}
