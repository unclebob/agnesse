{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
A scenario call on the page, before the test is run, is an ordinary row. The steps of its definition follow in that same table. Nothing is wrapped in a collapsible or a nested table, and nothing has passed or failed yet. `@name` stays as written.

| scenario | greet | name |
| --- | --- | --- |
| check | echo | hello @name | hello @name |


| scenario | nest |
| --- |
| greet | world |


| scenario | make greeting | name |
| --- | --- | --- |
| check | echo | @name | @name |


| script | echo fixture |
| --- |
| nest |
| from the library |


| make greeting |
| --- |
| name |
| world |


| script | page driver |
| --- |
| ensure | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | <tr><td data-slim="nest"> |
| ensure | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | >library< |
| ensure | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | hello @name |
| reject | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | class="scenario-call" |
| reject | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | class="scenario-toggle" |
| reject | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | class="scenario-body" |
| reject | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | class="agnesse-table scenario-line" |
