{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
A scenario call on the page, before the test is run, is only the call row. The definition's steps stay in the scenario table. They are not copied under the call, and nothing is wrapped in a collapsible. `@name` stays as written.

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
| ensure | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | <tr><td data-slim="from the library"> |
| ensure | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | hello @name |
| reject | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | class="scenario-call" |
| reject | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | class="scenario-toggle" |
| reject | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | class="scenario-body" |
| reject | bundled html contains; | AgNesse.SuiteAcceptanceTests.SuiteSlimTests.ScenarioExpand | class="agnesse-table scenario-line" |
