Feature: Bugs related to invalid cell value content in SODS

  Scenario: SODS ignore empty cells
    When load a spreadsheet from the resource "cellEmptyValues"
    When get the first sheet
    Then the cell values are:
      | content | content |         | content |
      | content | content | content |         |
      | content |         |         |         |

  Scenario: Cross formula cells ignore symbols
    Given an empty Spreadsheet
    Given a sheet "A", size 2x2 and random data
    When the client appends the sheet contained in World.sheet
    Given a sheet "B", size 2x2 and random data
    When the client creates a Range with 1,1,1,1
    When the client sets the formula in the range to "SUM(Operations!C:C)"
    When the client appends the sheet contained in World.sheet
    And save the spreadsheet in the memory
    And save the spreadsheet in a file test.ods
    And load a spreadsheet from memory
    And get the sheet "B" from the spreadsheet
    When the client creates a Range with 1,1,1,1
    Then the formula of the range is "SUM(Operations!C:C)"

  Scenario: Data tags returns a null value
    When load a spreadsheet from the resource "emptyCell"
    When get the first sheet
    Then the cell values are:
      | Test 1 |
      | A      |

  Scenario: Repeated rows were ignoring cell data
    When load a spreadsheet from the resource "repeatedRows"
    When get the first sheet
    Then the cell values are:
      | header1	|  header2	| header3 |
      | 1       | 2             | 3       |
      | 2       | 3             | 1       |
      | 1       | 2             | 2       |
      | 1       | 2             | 3       |
      | 1       | 2             | 3       |
      | 5       | 5             | 5       |
      | 3       | 3             | 3       |
      | 3       | 3             | 3       |
      | 3       | 3             | 3       |
      | 3       | 3             | 3       |
      | 3       | 3             | 3       |
      | 3       | 3             | 3       |
      | 2       | 2             | 2       |
      | 1       | 1             | 1       |

  Scenario: Setting the last row of a repeated block changed the whole block
    Given an empty Spreadsheet
    Given a sheet "A", size 4x1
    When set the value "x" in cell 0,0
    When set the value "x" in cell 1,0
    When set the value "x" in cell 2,0
    When set the value "x" in cell 3,0
    When the client appends the sheet contained in World.sheet
    And save the spreadsheet in the memory
    And load a spreadsheet from memory
    When get the first sheet
    When set the value "changed" in cell 3,0
    Then the cell values are:
      | x       |
      | x       |
      | x       |
      | changed |

  Scenario: Inserting a column inside repeated cells put it at the start of the run
    When load a spreadsheet from the resource "repeatedCellsAndRows"
    When get the first sheet
    When the client inserts a column before the index 2
    Then the cell values are:
      | Name | v |  | v | v | v | Total |

  Scenario: Inserting a row inside repeated rows put it at the start of the run
    When load a spreadsheet from the resource "repeatedCellsAndRows"
    When get the first sheet
    When the client inserts a row before the index 3
    Then the cell values are:
      | Name  |
      | v     |
      | v     |
      |       |
      | v     |
      | v     |
      | Total |

  Scenario: Spaces and tabs in cell text are written as ODF elements
    # the value holds a real tab character between "b" and "c"; the first of the three
    # spaces follows text, so it is written as is and the other two as text:s
    Given an empty Spreadsheet
    Given a sheet "A", size 1x1
    When set the value "a   b	c" in cell 0,0
    When the client appends the sheet contained in World.sheet
    And save the spreadsheet in the memory
    Then gets the "content.xml" entry in the spreadsheet saved in the memory
    When gets the first tag "text:s" of the xml entry
    Then the tag has the attribute "text:c" with the value "2"
    Then gets the "content.xml" entry in the spreadsheet saved in the memory
    When gets the first tag "text:tab" of the xml entry

  Scenario Outline: A leading or trailing space, or a space after a tab, is written as text:s
    # the second value starts with a real tab character
    Given an empty Spreadsheet
    Given a sheet "A", size 1x1
    When set the value <value> in cell 0,0
    When the client appends the sheet contained in World.sheet
    And save the spreadsheet in the memory
    Then gets the "content.xml" entry in the spreadsheet saved in the memory
    When gets the first tag "text:s" of the xml entry

    Examples:
      | value  |
      | " a"   |
      | "a "   |
      | "	 a" |
