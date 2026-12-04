package com.github.miachm.sods;

class A1NotationCord {

    private String a1Notation;
    private Pair<Integer, Integer> origen;
    private Pair<Integer, Integer> dest;

    A1NotationCord(String a1Notation)
    {
        if (a1Notation == null)
            throw new NullPointerException("a1Notation can not be null");

        if (a1Notation.isEmpty())
            throw new IllegalArgumentException("a1Notation can not be empty");

        this.a1Notation = a1Notation;
        parse();
    }

    private void parse()
    {
        String[] parts = a1Notation.split(":", -1);
        if (parts.length > 2)
            throw new IllegalArgumentException("Only a symbol ':' is allowed in a1Notation. Input: " + a1Notation);

        origen = parsePart(parts[0], 0);
        if (parts.length == 2)
        {
            dest = parsePart(parts[1], parts[0].length() + 1);
            normalize();
        }
        else
            dest = origen;
    }

    private void normalize()
    {
        if (dest.first < origen.first)
        {
            int aux = dest.first;
            dest.first = origen.first;
            origen.first = aux;
        }
        if (dest.second < origen.second)
        {
            int aux = dest.second;
            dest.second = origen.second;
            origen.second = aux;
        }
    }

    // Column letters A-Z (any case), then the row number, e.g. "B2" or "aa10".
    private Pair<Integer, Integer> parsePart(String part, int offset)
    {
        int i = 0;
        long column = 0;
        while (i < part.length() && isAsciiLetter(part.charAt(i))) {
            column = column * 26 + (Character.toUpperCase(part.charAt(i)) - 'A' + 1);
            if (column > Integer.MAX_VALUE)
                throw error("Column out of range", offset);
            i++;
        }
        if (i == 0)
            throw error("Missing column letters", offset);

        int digitsStart = i;
        long row = 0;
        while (i < part.length() && part.charAt(i) >= '0' && part.charAt(i) <= '9') {
            row = row * 10 + (part.charAt(i) - '0');
            if (row > Integer.MAX_VALUE)
                throw error("Row out of range", offset + digitsStart);
            i++;
        }
        if (i < part.length())
            throw error("Invalid character '" + part.charAt(i) + "'", offset + i);
        if (i == digitsStart)
            throw error("Missing row number", offset + i);
        if (row == 0)
            throw error("Row numbers start at 1", offset + digitsStart);

        return new Pair<>((int) row - 1, (int) column - 1);
    }

    private IllegalArgumentException error(String message, int position)
    {
        return new IllegalArgumentException(message + " at position " + position + " in a1Notation: " + a1Notation);
    }

    private static boolean isAsciiLetter(char c)
    {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
    }

    int getInitRow()
    {
        return origen.first;
    }

    int getInitColumn()
    {
        return origen.second;
    }

    int getLastRow()
    {
        return dest.first;
    }

    int getLastColumn()
    {
        return dest.second;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        A1NotationCord that = (A1NotationCord) o;

        return a1Notation.equals(that.a1Notation);
    }

    @Override
    public int hashCode() {
        return a1Notation.hashCode();
    }
}
