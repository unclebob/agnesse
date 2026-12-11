{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
A scenario call on a test result stays collapsible, and the collapsed row spans every column of its table. The symbol is still `$C1=` in the cell. Its value is on the cell for an instant tooltip, and the JSON result still carries the name and the value.

````agnesse
define WidthChild
{ "type": "test" }

| scenario | greet | name |
| --- | --- | --- |
| check | echo | hello @name | hello @name |

| script | agnesse.fixtures.EchoFixture |
| --- |
| $C1= | echo | hello |
| check | echo | wide | wide | extra |
| greet | world |
````

| script | page driver |
| --- | --- |
| given page | WidthChild | with content | ${WidthChild} |
| make | WidthChild | a test page |
| check | request page | WidthChild?test&format=json | 200 |
| ensure | content contains | "symbol":"C1" |
| ensure | content contains | "value":"hello" |
| reject | content contains | "value":"*****" |

| script | result view |
| --- | --- |
| ensure | rendered result contains; | class="scenario-call |
| ensure | rendered result contains; | colspan="5" |
| reject | rendered result contains; | colspan="2" |
| ensure | rendered result contains; | tabindex="0" data-value="hello" |
| ensure | rendered result contains; | >$C1=</span> |
| reject | rendered result contains; | class="symbol" title= |
| reject | rendered result contains; | <-[ |
