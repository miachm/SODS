package com.github.miachm.sods;

import java.io.*;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;

/**
 * Spreadsheet is the base class for handle a Spreadsheet.
 *
 * You can create an empty Spreadsheet or load an existing one.
 */

public class SpreadSheet implements Cloneable {

    private List<Sheet> sheets = new ArrayList<Sheet>();
    private MacroRegistry macroRegistry = new MacroRegistry();
    private String documentPassword;

    /**
     * Set where the StAX parsers used to read documents come from, instead of
     * {@link XMLInputFactory#newInstance()}.
     * <p>
     * Only needed where that lookup fails or picks an unusable implementation, as can
     * happen on Android when another library registers its own StAX provider.
     * The setting is global: it applies to every spreadsheet loaded afterwards.
     * <p>
     * The supplier should return a new factory on each call, because SODS changes
     * the properties of the factories it gets.
     *
     * @param supplier The source of factories, or null to restore the default
     */
    public static void setXmlInputFactory(Supplier<? extends XMLInputFactory> supplier) {
        XmlFactories.setInput(supplier);
    }

    /**
     * Set where the StAX writers used to save documents come from, instead of
     * {@link XMLOutputFactory#newInstance()}. The setting is global.
     *
     * @param supplier The source of factories, or null to restore the default
     * @see #setXmlInputFactory(Supplier)
     */
    public static void setXmlOutputFactory(Supplier<? extends XMLOutputFactory> supplier) {
        XmlFactories.setOutput(supplier);
    }

    /**
     * Create an empty spreadsheet
     */

    public SpreadSheet()
    {
    }

    /**
     * Load a Spreadsheet from an ODS file.
     *
     * @param file The file to load. It must be a valid readable file
     * @throws NullPointerException If the file is null
     * @throws FileNotFoundException If the file doesn't exist or it can be readed
     * @throws NotAnOdsException If the file isn't an ODS file.
     * @throws OperationNotSupportedException If the ODS file has a feature which it's not implemented in this library
     * @throws IOException If an unexpected IO error is produced
     * @see #SpreadSheet(InputStream)
     */
    public SpreadSheet(File file) throws IOException {
        OdsReader.load(file, this);
    }

   /**
     * Load a Spreadsheet from an ODS file specifying options.
     *
     * @param file The file to load. It must be a valid readable file
     * @param options The options to use when loading the spreadsheet
     * @throws NullPointerException If the file is null
     * @throws FileNotFoundException If the file doesn't exist or it can be readed
     * @throws NotAnOdsException If the file isn't an ODS file.
     * @throws OperationNotSupportedException If the ODS file has a feature which it's not implemented in this library
     * @throws IOException If an unexpected IO error is produced
     * @see #SpreadSheet(InputStream)
     */
    public SpreadSheet(File file, OdsOptionParameters options) throws IOException {
        if (options == null) {
            throw new NullPointerException("OdsOptionParameters cannot be null");
        }
        OdsReader.load(file, this, options);
    }

    /**
     * Load a Spreadsheet from an inputstream.
     * @param in The inputstream to read
     * @throws NullPointerException If the inputstream is null
     * @throws NotAnOdsException If the file isn't an ODS file.
     * @throws OperationNotSupportedException If the ODS file has a feature which it's not implemented in this library
     * @throws IOException If an unexpected IO error is produced
     * @see #SpreadSheet(InputStream)
     */
    public SpreadSheet(InputStream in) throws IOException {
        OdsReader.load(in,this);
    }

    public SpreadSheet(InputStream in, OdsOptionParameters options) throws IOException {
        if (options == null) {
            throw new NullPointerException("OdsOptionParameters cannot be null");
        }
        OdsReader.load(in, this, options);
    }
    /**
     * Append a new sheet at the end of the book
     *
     * @param sheet A valid not-null sheet
     * @throws NullPointerException if the sheet is null
     */
    public void appendSheet(Sheet sheet)
    {
        addSheet(sheet,sheets.size());
    }

    /**
     * Add a new sheet in a specific position
     * @param sheet A valid not-null sheet.
     * @param pos Position where insert. It must be in the range [0, getNumSheets()]
     * @throws NullPointerException if the sheet is null
     * @throws IndexOutOfBoundsException If the position is out of range
     */
    public void addSheet(Sheet sheet,int pos) {
        if (sheet == null)
            throw new NullPointerException();

        sheets.add(pos,sheet);
    }

    /**
     * Remove all sheets of the book. This only remove the link, the sheets objects are not modified in any way.
     */
    public void clear(){
        sheets.clear();
    }

    /**
     * Remove a specific sheet from the book
     *
     * @param pos The index of the sheet
     * @throws IndexOutOfBoundsException if the index is out of range
     */
    public void deleteSheet(int pos) {
        sheets.remove(pos);
    }

    /**
     * Remove a specific sheet from the book specified by the name.
     *
     * @param name The name of the sheet.
     * @return True if the sheet was removed, false otherwise
     * @see #deleteSheet(Sheet)
     */
    public boolean deleteSheet(String name){
        boolean removed = false;
        for (int i = sheets.size() - 1; i >= 0; i--) {
            Sheet sheet = sheets.get(i);
            if (sheet.getName().equals(name)) {
                sheets.remove(i);
                removed = true;
            }
        }
        return removed;
    }

    /**
     * Remove the specified sheet of the book.
     * @param sheet sheet to remove.
     * @return True if the sheet was removed.
     * @see #deleteSheet(String)
     */
    public boolean deleteSheet(Sheet sheet){
        return sheets.remove(sheet);
    }

    /**
     * Return all the sheets of the book in a list.
     *
     * @return An unmodifiable sheets list.
     */
    public List<Sheet> getSheets()
    {
        return Collections.unmodifiableList(sheets);
    }

    /**
     * Return the number of sheets in the book
     *
     * @return The number of sheets in the book
     */
    public int getNumSheets(){
        return sheets.size();
    }

    /**
     * Return a sheet with a given name. If the sheet doesn't exist will return null
     *
     * @param name The name to look up.
     * @return The sheet with a given name, if it doesn't exist return null
     */
    public Sheet getSheet(String name)
    {
        for (Sheet sheet : sheets)
            if (sheet.getName().equals(name))
                return sheet;

        return null;
    }

    /**
     * Return a sheet with a given index.
     *
     * @param index Position of the sheet
     * @return The sheet
     * @throws IndexOutOfBoundsException If the position is invalid.
     */
    public Sheet getSheet(int index) {
        return sheets.get(index);
    }

    /**
     * Replace the sheet in the position pos.
     *
     * @param sheet The new sheet, it must be not-null.
     * @param pos The position where insert the sheet
     * @throws NullPointerException if the sheet is null
     * @throws IndexOutOfBoundsException if the position is invalid
     */
    public void setSheet(Sheet sheet, int pos)
    {
        if (sheet == null)
            throw new NullPointerException();
        sheets.set(pos,sheet);
    }

    // -------------------------------------------------------------------------
    // Macro API
    // -------------------------------------------------------------------------

    /**
     * Returns an unmodifiable list of all macros stored in this spreadsheet.
     *
     * @return unmodifiable list of {@link Macro} objects, never null.
     */
    public List<Macro> getMacros() {
        return macroRegistry.getMacros();
    }

    /**
     * Adds a macro to this spreadsheet. If a macro with the same name already
     * exists it will be replaced.
     *
     * @param macro the macro to add; must not be null.
     * @throws NullPointerException if {@code macro} is null.
     */
    public void addMacro(Macro macro) {
        macroRegistry.addMacro(macro);
    }

    /**
     * Removes the macro with the given name.
     *
     * @param name the module name to remove.
     * @return {@code true} if a macro was removed, {@code false} otherwise.
     */
    public boolean removeMacro(String name) {
        return macroRegistry.removeMacro(name);
    }

    /**
     * Replaces all macros with the provided list.
     *
     * @param macros list of macros; must not be null and must not contain null elements.
     * @throws NullPointerException if {@code macros} or any element is null.
     */
    public void setMacros(List<Macro> macros) {
        macroRegistry.setMacros(macros);
    }

    /** Package-private accessor used by {@code OdsReader} and {@code OdsWritter}. */
    MacroRegistry getMacroRegistry() {
        return macroRegistry;
    }

    // -------------------------------------------------------------------------
    // Document password (ODF package encryption)
    // -------------------------------------------------------------------------

    /**
     * Sets the password used to encrypt the ODS file when {@link #save(File)} or
     * {@link #save(OutputStream)} is called. This is document-level encryption (the whole file
     * is unreadable without the password in LibreOffice and other ODF consumers), not the same
     * as {@link Sheet#setPassword(String)} which only protects individual sheets.
     *
     * @param password the password, or {@code null} to save without encryption
     * @throws IllegalArgumentException if the password is empty
     */
    public void setDocumentPassword(String password) {
        if (password != null && password.isEmpty()) {
            throw new IllegalArgumentException("Password is empty");
        }
        this.documentPassword = password;
    }

    /**
     * @return the document password set for saving, or {@code null} if the file will not be encrypted
     */
    public String getDocumentPassword() {
        return documentPassword;
    }

    // -------------------------------------------------------------------------
    // Persistence
    // -------------------------------------------------------------------------

    /**
     * Save this SpreadSheet in a ODS file.
     *
     * @param out The file to be writted. It must be no-null and be in a valid path
     * @throws NullPointerException If the file is null
     * @throws FileNotFoundException If the file is an invalid path
     * @throws IOException In case of an io error.
     */
    public void save(File out) throws IOException {
        try (OutputStream stream = Files.newOutputStream(out.toPath())) {
            save(stream);
        }
    }

    /**
     * Save this Spreadsheet to the stream in the ODS format
     *
     * @param out The outputstream to be writted. It must be no-null
     * @throws NullPointerException If the OutputStream is null
     * @throws IOException In case of an io error.
     */
    public void save(OutputStream out) throws IOException {
        OdsWritter.save(out, this, documentPassword);
    }

    /**
     * Sort the sheets by name
     *
     * @deprecated This operation will be discarded for simplicity. You can easily recreate it with client code
     */
    @Deprecated
    public void sortSheets(){
        Collections.sort(sheets);
    }

    /**
     * Sort the sheets by a custom comparator
     *
     * @param comparator The comparator used in the sorting
     * @deprecated This operation will be discarded for simplicity. You can easily recreate it with client code
     */
    @Deprecated
    public void sortSheets(Comparator<Sheet> comparator){
        sheets.sort(comparator);
    }

    /** Trim the sheets to the minimum dimensions possible
     * This method is equivalent to call sheet.trim() to each sheet of the spreadsheet
     * 
     * @deprecated this operation relay in sheet.trim(), which is also deprecated
     */
    @Deprecated
    public void trimSheets()
    {
        compactSheets();
    }

    /** Compacts the internal representation of every sheet (see {@link Sheet#compact()}). */
    void compactSheets()
    {
        for (Sheet sheet : sheets)
            sheet.compact();
    }
    /**
     * Compare two spreadsheets. Two spreadsheets are equals if they have the same sheets and in the same order
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        SpreadSheet that = (SpreadSheet) o;

        return sheets.equals(that.sheets);
    }

    @Override
    public int hashCode() {
        return sheets.hashCode();
    }

    /**
     * Deep copy of every sheet and macro.
     *
     * @throws CloneNotSupportedException never; kept for compatibility
     */
    @Override
    public Object clone() throws CloneNotSupportedException
    {
        SpreadSheet copy = (SpreadSheet) super.clone();
        copy.sheets = new ArrayList<>(sheets.size());
        for (Sheet sheet : sheets) {
            copy.sheets.add((Sheet) sheet.clone());
        }
        copy.macroRegistry = new MacroRegistry();
        for (Macro macro : macroRegistry.getMacros()) {
            copy.macroRegistry.addMacro(macro.clone());
        }
        return copy;
    }

    @Override
    public String toString() {
        return "SpreadSheet{" +
                "sheets=" + sheets +
                '}';
    }
}
