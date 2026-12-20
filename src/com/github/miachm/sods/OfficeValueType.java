package com.github.miachm.sods;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Currency;
import java.util.regex.Pattern;

import static com.github.miachm.sods.OpenDocumentNamespaces.OFFICE;

/**
 * see
 * http://docs.oasis-open.org/office/v1.2/part1/cd04/OpenDocument-v1.2-part1-cd04.html#a_19_387_office_value-type
 */
enum OfficeValueType {

    BOOLEAN("boolean", Boolean.class) {
        @Override
        public Object read(XmlReaderInstance reader) {
            String raw = reader.getAttribValue("office:boolean-value");
            if (raw == null) {
                return null;
            }
            switch (raw) {
                case "true":
                    return true;
                case "false":
                    return false;
                default:
                    return null;
            }
        }

        @Override
        public void write(Object value, XMLStreamWriter writer) throws XMLStreamException {
            if (value instanceof Boolean) {
                writer.writeAttribute(OFFICE, "value-type", getId());
                writer.writeAttribute(OFFICE, "boolean-value", value.toString());
            }
        }
    },
    CURRENCY("currency", OfficeCurrency.class) {
        @Override
        public Object read(XmlReaderInstance reader) {
            String tag = reader.getAttribValue("office:currency");
            Currency currency = null;
			if (tag != null) {
                currency = Currency.getInstance(tag);
			}

            Double value = parseDouble(reader.getAttribValue("office:value"));

            return new OfficeCurrency(currency, value);
        }

        @Override
        public void write(Object value, XMLStreamWriter writer) throws XMLStreamException {
            if (value instanceof OfficeCurrency) {
                writer.writeAttribute(OFFICE, "value-type", getId());

                OfficeCurrency currency = (OfficeCurrency) value;

                if (currency.getValue() != null) {
                    writer.writeAttribute(OFFICE, "value", formatDouble(currency.getValue()));
                }

                if (currency.getCurrency() != null)
                    writer.writeAttribute(OFFICE, "currency", currency.getCurrency().getCurrencyCode());
            }
        }
    },
    DATE("date", LocalDateTime.class, LocalDate.class) {
        @Override
        public Object read(XmlReaderInstance reader) {
            String raw = reader.getAttribValue("office:date-value");
            if (raw == null) {
                return null;
            }
            try {
                return LocalDateTime.parse(raw, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            } catch (DateTimeParseException dateTimeEx) {
                try {
                    return LocalDate.parse(raw, DateTimeFormatter.ISO_LOCAL_DATE);
                } catch (DateTimeParseException dateEx) {
                    return null;
                }
            }
        }

        @Override
        public void write(Object value, XMLStreamWriter writer) throws XMLStreamException {
            if (value instanceof LocalDateTime) {
                writer.writeAttribute(OFFICE, "value-type", getId());
                writer.writeAttribute(OFFICE, "date-value", ((LocalDateTime) value).format(Dates.ISO_LOCAL_DATE_TIME_WITH_SECONDS));
            } else if (value instanceof LocalDate) {
                writer.writeAttribute(OFFICE, "value-type", getId());
                writer.writeAttribute(OFFICE, "date-value", ((LocalDate) value).format(DateTimeFormatter.ISO_LOCAL_DATE));
            }
        }
    },
    FLOAT("float", Number.class) {
        @Override
        public Object read(XmlReaderInstance reader) {
            String raw = reader.getAttribValue("office:value");
            if (raw == null) {
                return null;
            }

            Double value = parseDouble(reader.getAttribValue("office:value"));
            return value;
        }

        @Override
        public void write(Object value, XMLStreamWriter writer) throws XMLStreamException {
            if (value instanceof Number) {
                writer.writeAttribute(OFFICE, "value-type", getId());
                boolean infinite = (value instanceof Double || value instanceof Float)
                        && Double.isInfinite(((Number) value).doubleValue());
                writer.writeAttribute(OFFICE, "value",
                        infinite ? formatDouble(((Number) value).doubleValue()) : value.toString());
            }
        }
    },
    PERCENTAGE("percentage", OfficePercentage.class) {
        @Override
        public Object read(XmlReaderInstance reader) {
            String raw = reader.getAttribValue("office:value");
            Double value = parseDouble(raw);
            return new OfficePercentage(value);
        }

        @Override
        public void write(Object value, XMLStreamWriter writer) throws XMLStreamException {
            if (value instanceof OfficePercentage) {
                writer.writeAttribute(OFFICE, "value-type", getId());

                OfficePercentage percentage = (OfficePercentage) value;

                if (percentage.getValue() != null) {
                    writer.writeAttribute(OFFICE, "value", formatDouble(percentage.getValue()));
                }
            }
        }
    },
    STRING("string", String.class) {
        @Override
        public Object read(XmlReaderInstance reader) {
            return reader.getAttribValue("office:string-value");
        }

        @Override
        public void write(Object value, XMLStreamWriter writer) throws XMLStreamException {
            if (value instanceof String) {
                writer.writeAttribute(OFFICE, "value-type", this.getId());
                String text = XmlText.clean(value.toString());
                // not every StAX writer escapes newlines and tabs in attributes, and readers
                // turn raw ones into spaces; the cell's text:p keeps them instead
                if (text.indexOf('\n') < 0 && text.indexOf('\t') < 0) {
                    writer.writeAttribute(OFFICE, "string-value", text);
                }
            }
        }
    },
    TIME("time", Duration.class) {
        @Override
        public Object read(XmlReaderInstance reader) {
            String raw = reader.getAttribValue("office:time-value");
            if (raw == null) {
                return null;
            }
            try {
                return Duration.parse(raw);
            } catch (DateTimeParseException dateEx) {
                return null;
            }
        }

        @Override
        public void write(Object value, XMLStreamWriter writer) throws XMLStreamException {
            if (value instanceof Duration) {
                writer.writeAttribute(OFFICE, "value-type", getId());
                writer.writeAttribute(OFFICE, "time-value", toXsdDuration((Duration) value));
            }
        }
    },
    VOID("void") {
        @Override
        public Object read(XmlReaderInstance reader) {
            return null;
        }

        @Override
        public void write(Object value, XMLStreamWriter writer) throws XMLStreamException {
            // nothing to do
        }
    };

    private final String id;
    private final Class<?>[] javaTypes;

    private OfficeValueType(String id, Class<?>... javaTypes) {
        this.id = id;
        this.javaTypes = javaTypes;
    }

    public String getId() {
        return id;
    }

    public boolean canHandle(Class<?> type) {
        for (Class<?> javaType : javaTypes) {
            if (javaType.isAssignableFrom(type)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Reads the current cell value.
     *
     * @param reader input
     * @return a value if possible, null otherwise
     */
    abstract public Object read(XmlReaderInstance reader);

    private static final Pattern XSD_DOUBLE = Pattern.compile("[+-]?(\\d+(\\.\\d*)?|\\.\\d+)([eE][+-]?\\d+)?|NaN");
    // SODS 1.10.2 and earlier wrote percentages of 1000 and more with grouping ("12,345.6")
    private static final Pattern GROUPED = Pattern.compile("-?\\d{1,3}(,\\d{3})+(\\.\\d+)?");

    /** Parses an xsd:double {@code office:value}, or a value older SODS wrote; null if missing or malformed. */
    static Double parseDouble(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        switch (value) {
            case "INF": case "+INF": case "\u221E": case "+\u221E": case "Infinity": // the infinity sign and "Infinity": SODS 1.10.2
                return Double.POSITIVE_INFINITY;
            case "-INF": case "-\u221E": case "-Infinity":
                return Double.NEGATIVE_INFINITY;
            default:
        }
        if (XSD_DOUBLE.matcher(value).matches()) {
            return Double.valueOf(value);
        }
        return GROUPED.matcher(value).matches() ? Double.valueOf(value.replace(",", "")) : null;
    }

    static String toXsdDuration(Duration duration) {
        // Duration.toString() gives "PT-1H-30M"; xsd:duration wants "-PT1H30M"
        return duration.isNegative() ? "-" + duration.toString().replace("-", "") : duration.toString();
    }

    /** Formats an xsd:double without losing precision; infinity is INF or -INF. */
    static String formatDouble(double value) {
        if (Double.isInfinite(value)) {
            return value > 0 ? "INF" : "-INF";
        }
        return Double.toString(value);
    }

    /**
     * Writes the current cell value
     *
     * @param value a non-null value
     * @param writer output
     * @throws XMLStreamException
     */
    abstract public void write(Object value, XMLStreamWriter writer) throws XMLStreamException;

    public static OfficeValueType ofReader(XmlReaderInstance reader) {
        String raw = reader.getAttribValue("office:value-type");
        return raw != null ? ofId(raw) : DEFAULT_VALUE;
    }

    public static OfficeValueType ofId(String id) {
        for (OfficeValueType valueType : values()) {
            if (valueType.getId().equals(id)) {
                return valueType;
            }
        }
        return DEFAULT_VALUE;
    }

    public static OfficeValueType ofJavaType(Class<?> type) {
        for (OfficeValueType valueType : values()) {
            if (valueType.canHandle(type)) {
                return valueType;
            }
        }
        return DEFAULT_VALUE;
    }

    private static final OfficeValueType DEFAULT_VALUE = OfficeValueType.STRING;
}
