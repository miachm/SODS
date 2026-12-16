Feature: General bugs related to load files in SODS


  Scenario: Exception: Invalid number of columns created
    When load a spreadsheet from the resource "Top5Browsers"
    When load a spreadsheet from the resource "Timelog"
    When load a spreadsheet from the resource "Jay"
    # No crash so far? Then it's fine!

  Scenario: Excel does not provide an office:currency
    When load a spreadsheet from the resource "currency"
    # Not null pointer exception? Good!

  Scenario Outline: The empty rows LibreOffice writes after the data are not loaded
    When load a spreadsheet from the resource "trailingFillerRows"
    When get the sheet "<sheet>" from the spreadsheet
    Then the number of rows is <rows>

    Examples:
      | sheet     | rows |
      | Data      | 1    |
      | Empty     | 1    |
      | Hidden    | 2    |
      | CellStyle | 2    |
      | Note      | 2    |
      | Merge     | 2    |
      | Covered   | 2    |
      | Image     | 2    |

  Scenario: A cell repeated more than 10000 times keeps the cells after it
    When load a spreadsheet from the resource "trailingFillerRows"
    When get the sheet "Columns" from the spreadsheet
    Then the number of columns is 10002
    Then get the Cell in the position 0,10000 as World.range
    Then the range value is not null
    Then get the Cell in the position 0,10001 as World.range
    Then the range value is not null

  Scenario: A row repeated more than 10000 times keeps its content
    When load a spreadsheet from the resource "longRepeatRuns"
    When get the sheet "Rows" from the spreadsheet
    Then the number of rows is 20002
    Then get the Cell in the position 20000,0 as World.range
    Then the range value is not null
    Then get the Cell in the position 20001,1 as World.range
    Then the range value is not null
    When get the sheet "Trailing" from the spreadsheet
    Then the number of rows is 3

  Scenario: Many short repeated rows load fast
    Given a timer started
    When load a spreadsheet from the resource "shortRepeatRuns"
    Then the time elapsed is less than 10 seconds
    When get the sheet "Runs" from the spreadsheet
    Then the number of rows is 40000
