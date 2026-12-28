package com.github.miachm.sods;

import java.util.*;

/**
 * This a class which represents the formatting of a cell (background color, font size, font style, etc...)
 */

public final class Style implements Cloneable {
    static final Style default_style = new Style();
    static final String PLAIN_DATA_STYLE = "@";
    static final String ISO_DATE_DATA_STYLE = "YYYY-MM-DD";

    private boolean bold;
    private boolean italic;
    private boolean underline;
    private boolean lineThrough;
    private Color fontColor;
    private Color backgroundColor;
    private int fontSize = -1;
    private String fontFamily = null;
    private Borders borders = null;
    private boolean wrap = false;
    private TEXT_ALIGMENT horizontal_alignment = null;
    private VERTICAL_TEXT_ALIGMENT vertical_alignment = null;
    private String dataStyle;
    private List<ConditionalFormat> conditionalFormats = new ArrayList<>();

    /** Defines the text position of a Cell
     */
    public enum TEXT_ALIGMENT {
        Left, Center, Right
    }
    /** Defines the text position of a Cell in a vertical axis
     */
    public enum VERTICAL_TEXT_ALIGMENT {
        Top, Middle, Bottom
    }

    /**
     * Constructs an empty-default Style.
     */
    public Style() {

    }

    @Deprecated
    public Style(boolean bold, boolean italic, boolean underline, Color fontColor, Color backgroundColor, int fontSize) {
        this.bold = bold;
        this.italic = italic;
        this.underline = underline;
        this.fontColor = fontColor;
        this.backgroundColor = backgroundColor;
        this.fontSize = fontSize;
    }

    @Deprecated
    public Style(boolean bold, boolean italic, boolean underline, Color fontColor, Color backgroundColor, 
    		int fontSize, Borders borders, boolean wrap) {
		super();
		this.bold = bold;
		this.italic = italic;
		this.underline = underline;
		this.fontColor = fontColor;
		this.backgroundColor = backgroundColor;
		this.fontSize = fontSize;
		this.borders = borders;
		this.wrap = wrap;
	}
    
	/**
     * Determine if this has default rules or not
     *
     * @return True if the style is not modified.
     */
    public boolean isDefault()
    {
        return this.equals(new Style());
    }

    /**
     * Determines if the font has bold style or not.
     *
     * @return True if the font has bold style
     */
    public boolean isBold() {
        return bold;
    }

    /**
     * Determines if the font has italic style or not.
     *
     * @return True if the font has italic style
     */
    public boolean isItalic() {
        return italic;
    }

    /**
     * Returns the font color.
     *
     * @return The font color. It can be null if it doesn't have a setted font color
     */
    public Color getFontColor() {
        return fontColor;
    }

    /**
     * Returns the cell background color.
     *
     * @return The background color. It can be null if it doesn't have a setted background color
     */
    public Color getBackgroundColor() {
        return backgroundColor;
    }

    /**
     * Returns the font size
     *
     * @return The font size. It will be -1 if it doesn't have a setted font size
     */
    public int getFontSize() {
        return fontSize;
    }

    /**
     * Add a conditional format subrule in the style.
     * Conditional format rules are specific properties which are applied if the cell fullfills a specific condition
     * @param format The conditional format rule to be added
     */
    public void addCondition(ConditionalFormat format)
    {
        this.conditionalFormats.add(format);
    }

    /**
     * Get a list of all conditional format rules
     * Conditional format rules are specific properties which are applied if the cell fullfills a specific condition
     * @return The list of conditional format rule to be added
     */
    public List<ConditionalFormat> getConditions()
    {
        return this.conditionalFormats;
    }

    /**
     * Remove a specific condition rule in an index
     * @param i The index of the condition rule.
     * @throws IndexOutOfBoundsException if the index is invalid
     */
    public void removeCondition(int i)
    {
        this.conditionalFormats.remove(i);
    }

    /**
     * Set the background color
     *
     * @param backgroundColor The background color of the cell. It can be null.
     */
    public void setBackgroundColor(Color backgroundColor) {
        this.backgroundColor = backgroundColor;
    }

    /**
     * Set the font color
     *
     * @param fontColor The font color of the cell. It can be null.
     */
    public void setFontColor(Color fontColor) {
        this.fontColor = fontColor;
    }

    /**
     * Set a bold font style
     *
     * @param bold True for sets a bold style font.
     */
    public void setBold(boolean bold)
    {
        this.bold = bold;
    }

    /**
     * Set a italic font style
     *
     * @param italic True for sets a italic style font.
     */
    public void setItalic(boolean italic)
    {
        this.italic = italic;
    }

    /**
     * Returns if the font has a underline style or not
     *
     * @return Returns true if the font has an underline style
     */
    public boolean isUnderline() {
        return underline;
    }

    /**
     * Set a underline font style
     *
     * @param underline True for sets a underline style font.
     */
    public void setUnderline(boolean underline) {
        this.underline = underline;
    }

    /**
     * Returns if the font has a lineThrough style or not
     *
     * @return Returns true if the font has an lineThrough style
     */
    public boolean isLineThrough() {
        return lineThrough;
    }

    /**
     * Set a lineThrough font style
     *
     * @param lineThrough True for sets a lineThrough style font.
     */
    public void setLineThrough(boolean lineThrough) {
        this.lineThrough = lineThrough;
    }

    /**
     * Sets the font size
     *
     * @param fontSize The font size to set. It must be greater of -1, a -1 value indicates no font size.
     * @throws IllegalArgumentException if the font size is less of -1
     */
    public void setFontSize(int fontSize) {
        if (fontSize < -1)
            throw new IllegalArgumentException("Error, font size can be less of -1");
        this.fontSize = fontSize;
    }
	
    /**
     * Returns the font family name, or null if none is set.
     *
     * @return The font family name, e.g. "Arial", or null
     */
    public String getFontFamily() {
        return fontFamily;
    }

    /**
     * Sets the font family for the cell text.
     * Pass null to remove the font family override.
     *
     * @param fontFamily The font family name, e.g. "Arial", "Times New Roman", or null to clear
     * @throws IllegalArgumentException if the font family name is empty
     */
    public void setFontFamily(String fontFamily) {
        if (fontFamily != null && fontFamily.isEmpty())
            throw new IllegalArgumentException("Font family name cannot be empty");
        this.fontFamily = fontFamily;
    }

    /**
     * Returns the borders properties.
     *
     * @return Borders properties
     */
	public Borders getBorders() {
		return borders;
	}

	/**
	 * Sets the borders properties.
	 * 
	 * @param borders Borders properties.
	 */
	public void setBorders(Borders borders) {
		this.borders = borders;
	}

	/**
	 * Gets the wrapping nature.
	 * 
	 * @return true if the text must be wrapped inside the cell, false otherwise.
	 */
	public boolean isWrap() {
		return wrap;
	}

	/**
	 * Sets the wrapping nature.
	 * 
	 * @param wrap Specifies if the text must be wrapped inside the cell.
	 */
	public void setWrap(boolean wrap) {
		this.wrap = wrap;
	}
	
	/**
	 * Tells whether the style has table cell properties.
	 *  
	 * @return true if the style has table cell properties, false otherwise.
	 */
	public boolean hasTableCellProperties() {
		return backgroundColor != null || hasBorders() || wrap || vertical_alignment != null;
	}
	
	/**
	 * Tells if the style has any border.
	 * 
	 * @return true if the style has any border, false otherwise.
	 */
	public boolean hasBorders() {
		return borders != null && borders.anyBorder();
	}

    /**
     * Set text's aligment of the cell's text.
     * @param p {@link TEXT_ALIGMENT} Left, Center, Right
     */
    public void setTextAligment (TEXT_ALIGMENT p) {
        horizontal_alignment = p;
    }

    /**
     * Get text aligment of the cell
     * @return p {@link TEXT_ALIGMENT} Left, Center, Right
     */
    public TEXT_ALIGMENT getTextAligment() {
        return horizontal_alignment;
    }

    /**
     * Set text's aligment of the cell's text in a vertical axis.
     * @param p {@link VERTICAL_TEXT_ALIGMENT} Top, Middle, Bottom
     */
    public void setVerticalTextAligment (VERTICAL_TEXT_ALIGMENT p) {
        vertical_alignment = p;
    }

    /**
     * Get the vertical text aligment of the cell
     * @return p {@link VERTICAL_TEXT_ALIGMENT} Top, Middle, Bottom
     */
    public VERTICAL_TEXT_ALIGMENT getVerticalTextAligment() { return vertical_alignment;}

    /**
     * Returns the data style: the format code of the values of the cell.
     * When a spreadsheet is loaded, this is null for the general format and for the formats SODS does not support.
     *
     * @return The format code, or null if there is none
     * @see #setDataStyle(String)
     */
    public String getDataStyle() {
        return dataStyle;
    }

    /**
     * Sets the data style that tells office software how to interpret and format content entered into a cell.
     * It is a format code like the ones of LibreOffice and Excel, in English notation. For example:
     *
     * <ul>
     *     <li>{@code null} or {@code General}, the default value, which permits interpretation.</li>
     *     <li>{@code @}, which forces all content to be interpreted as plain text.</li>
     *     <li>{@code 0.00}, {@code #,##0.##} and {@code 0.00E+00} for numbers.</li>
     *     <li>{@code 0.00%} for percentages.</li>
     *     <li>{@code #,##0.00 [$EUR-es-ES]} and {@code $0.00} for currencies.</li>
     *     <li>{@code YYYY-MM-DD}, {@code D MMMM YYYY} and {@code DD/MM/YY HH:MM} for dates.</li>
     *     <li>{@code [$-th-TH][~buddhist]D MMMM YYYY} for dates in a language and a calendar, and
     *     {@code [$-ja-JP][~gengou]GGGYY.M.D} with the name of the era.
     *     The calendar is ignored if the language does not use it.</li>
     *     <li>{@code HH:MM:SS}, {@code H:MM AM/PM} and {@code [HH]:MM} for times and durations.</li>
     *     <li>{@code 0.00;[RED]-0.00}, with a section for each kind of value: positive, negative, zero and text.</li>
     * </ul>
     *
     * Text goes in quotes, as in {@code 0.0" kg"}. Fractions are not supported.
     *
     * @param dataStyle The format code, or null for the default one
     * @throws IllegalArgumentException if the format code is wrong or not supported
     */
    public void setDataStyle(String dataStyle) {
        if (dataStyle != null) {
            if (DataFormat.isGeneral(dataStyle)) dataStyle = null;
            else DataFormat.validate(dataStyle);
        }
        this.dataStyle = dataStyle;
    }

    public Object clone() throws CloneNotSupportedException {
        Style copy = (Style) super.clone();
        if (borders != null) {
            copy.borders = (Borders) borders.clone();
        }
        if (conditionalFormats != null) {
            List<ConditionalFormat> clonedFormats = new ArrayList<>(conditionalFormats.size());
            for (ConditionalFormat format : conditionalFormats) {
                if (format == null) {
                    clonedFormats.add(null);
                    continue;
                }
                Style applied = format.getStyleApplied();
                Style appliedCopy = applied == null ? null : (Style) applied.clone();
                clonedFormats.add(new ConditionalFormat(appliedCopy, format.getRawCondition()));
            }
            copy.conditionalFormats = clonedFormats;
        } else {
            copy.conditionalFormats = new ArrayList<>();
        }
        return copy;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        Style style = (Style) o;

        if (bold != style.bold) return false;
        if (italic != style.italic) return false;
        if (underline != style.underline) return false;
        if (lineThrough != style.lineThrough) return false;
        if (fontSize != style.fontSize) return false;
        if (!Objects.equals(borders, style.borders)) return false;
        if (wrap != style.wrap) return false;
        if (!Objects.equals(fontColor, style.fontColor)) return false;
        if (!Objects.equals(backgroundColor, style.backgroundColor))
            return false;
        if (!Objects.equals(dataStyle, style.dataStyle)) return false;
        if (!Objects.equals(fontFamily, style.fontFamily)) return false;
        if (horizontal_alignment != style.horizontal_alignment)
            return false;
        if (!conditionalFormats.equals(style.conditionalFormats))
            return false;

        return vertical_alignment == style.vertical_alignment;
    }

    @Override
    public int hashCode() {
        int result = (bold ? 1 : 0);
        result = 31 * result + (italic ? 1 : 0);
        result = 31 * result + (underline ? 1 : 0);
        result = 31 * result + (lineThrough ? 1 : 0);
        result = 31 * result + (fontColor != null ? fontColor.hashCode() : 0);
        result = 31 * result + (backgroundColor != null ? backgroundColor.hashCode() : 0);
        result = 31 * result + fontSize;
        result = 31 * result + (borders != null ? borders.hashCode() : 0);
        result = 31 * result + (wrap ? 1 : 0);
        result = 31 * result + (dataStyle != null ? dataStyle.hashCode() : 0);
        result = 31 * result + (fontFamily != null ? fontFamily.hashCode() : 0);
        result = 31 * result + conditionalFormats.hashCode();
        result = 31 * result + (horizontal_alignment != null ? horizontal_alignment.hashCode() : 0);
        result = 31 * result + (vertical_alignment != null ? vertical_alignment.hashCode() : 0);
        return result;
    }

    /**
     * Returns a Map representing this class as css-styles.
     * For example, if you setted a bold font and a italic font. You will get a Map with 2 keys:
     *
     * font-weight = bold
     * font-style  = italic
     *
     * @return A map with the CSS representation of this class
     */
    public Map<String, String> getCssStyles()
    {
        Map<String, String> result = new HashMap<>();
        if (isBold()) {
            result.put("font-weight", "bold");
        }

        if (isItalic()) {
            result.put("font-style", "italic");
        }

        if (isUnderline()) {
            result.put("text-decoration", "underline");
        }

        if (isLineThrough()) {
            String currentTextDecoration = result.get("text-decoration");
            if (currentTextDecoration != null) {
                result.put("text-decoration", currentTextDecoration + " line-through");
            }
        }

        if (getFontSize() != -1) {
            result.put("font-size", "" + getFontSize());
        }

        if (getFontColor() != null) {
            result.put("color", "" + getFontColor().toString() + ";");
        }

        if (getBackgroundColor() != null) {
            result.put("background-color", getBackgroundColor().toString());
        }
        
        if(hasBorders()) {
        	result.putAll(borders.getCssStyles());
        }
        
        if (isWrap()) {
        	result.put("white-space", "normal");
        }

        if(horizontal_alignment != null)
            result.put("text-align", getTextAligment().toString());

        if(vertical_alignment != null)
            result.put("vertical-align", getVerticalTextAligment().toString().toLowerCase());

        if (dataStyle != null) {
            result.put("data-style", dataStyle);
        }

        if (fontFamily != null) {
            result.put("font-family", fontFamily);
        }

        return result;
    }

    /**
     * Returns a String of this class in a CSS way.
     * For example, if you setted a bold font and a italic font. You will get:
     *
     * font-weight: bold;
     * font-style: italic;
     *
     * @return A String with the CSS representation of this class
     */
    @Override
    public String toString()
    {
        return toString("");
    }

    /**
     * Overloaded method of toString(), it allows a slight customization in the output.
     *
     * <pre>
     *     style.setBold(true);
     *     style.setItalic(true);
     *     style.toString("-fx-");
     *
     *     // It returns:
     *     //
     *     // -fx-font-weight: bold;
     *     // -fx-font-style: italic;
     * </pre>
     *
     * @param prefix a prefix to add in every CSS key. For example: "-fx-"
     * @return A String with the CSS representation of this class
     */
    public String toString(String prefix)
    {
        String result = "";
        Map<String,String> styles = getCssStyles();
        for (Map.Entry<String,String> style : styles.entrySet())
            result += prefix + style.getKey() + ": " + style.getValue() + ";\n";

        return result;
    }
}
